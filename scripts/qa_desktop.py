"""Launch Windows QA clients on a separate desktop without switching the user's input."""
import _winapi
import ctypes
import msvcrt
import os
import subprocess
import uuid
from contextlib import contextmanager
from ctypes import wintypes as W


class StartupInfo(ctypes.Structure):
    _fields_ = [("cb", W.DWORD), ("reserved", W.LPWSTR), ("desktop", W.LPWSTR), ("title", W.LPWSTR),
                *((name, W.DWORD) for name in ("x", "y", "width", "height", "cols", "rows", "fill", "flags")),
                ("show", W.WORD), ("reserved_size", W.WORD), ("reserved_ptr", ctypes.c_void_p),
                ("stdin", W.HANDLE), ("stdout", W.HANDLE), ("stderr", W.HANDLE)]


class ProcessInfo(ctypes.Structure):
    _fields_ = [("process", W.HANDLE), ("thread", W.HANDLE), ("pid", W.DWORD), ("tid", W.DWORD)]


class Client:
    def __init__(self, handle):
        self.handle = handle

    def wait(self, timeout):
        if _winapi.WaitForSingleObject(self.handle, int(timeout * 1000)) == _winapi.WAIT_TIMEOUT:
            raise subprocess.TimeoutExpired("Minecraft QA client", timeout)
        return _winapi.GetExitCodeProcess(self.handle)

    def poll(self):
        if _winapi.WaitForSingleObject(self.handle, 0) == _winapi.WAIT_TIMEOUT:
            return None
        return _winapi.GetExitCodeProcess(self.handle)


@contextmanager
def isolated_client(command, cwd, output):
    user = ctypes.WinDLL("user32", use_last_error=True)
    user.CreateDesktopW.argtypes = [W.LPCWSTR, W.LPCWSTR, ctypes.c_void_p, W.DWORD, W.DWORD, ctypes.c_void_p]
    user.CreateDesktopW.restype = W.HANDLE
    user.CloseDesktop.argtypes = [W.HANDLE]
    kernel = ctypes.WinDLL("kernel32", use_last_error=True)
    kernel.CreateProcessW.argtypes = [W.LPCWSTR, W.LPWSTR, ctypes.c_void_p, ctypes.c_void_p, W.BOOL,
                                      W.DWORD, ctypes.c_void_p, W.LPCWSTR, ctypes.POINTER(StartupInfo),
                                      ctypes.POINTER(ProcessInfo)]
    name = "AfterHours-QA-" + uuid.uuid4().hex
    desktop = user.CreateDesktopW(name, None, None, 0, 0x0001 | 0x0002 | 0x0080, None)
    if not desktop:
        raise ctypes.WinError(ctypes.get_last_error())
    try:
        # subprocess.STARTUPINFO does not expose lpDesktop. Set it before Minecraft creates its window.
        si = StartupInfo(cb=ctypes.sizeof(StartupInfo), desktop=name, flags=subprocess.STARTF_USESTDHANDLES)
        proc = ProcessInfo()
        with open(os.devnull, "rb") as null:
            si.stdin = msvcrt.get_osfhandle(null.fileno())
            si.stdout = si.stderr = msvcrt.get_osfhandle(output.fileno())
            handles = (si.stdin, si.stdout)
            previous = [os.get_handle_inheritable(h) for h in handles]
            try:
                for h in handles:
                    os.set_handle_inheritable(h, True)
                args = ctypes.create_unicode_buffer(subprocess.list2cmdline(command))
                if not kernel.CreateProcessW(str(command[0]), args, None, None, True, subprocess.CREATE_NO_WINDOW,
                                             None, str(cwd), ctypes.byref(si), ctypes.byref(proc)):
                    raise ctypes.WinError(ctypes.get_last_error())
            finally:
                for h, inherited in zip(handles, previous):
                    os.set_handle_inheritable(h, inherited)
        _winapi.CloseHandle(proc.thread)
        client = Client(proc.process)
        try:
            print(f"Started PID {proc.pid} on private desktop {name}", flush=True)
            yield client
        finally:
            try:
                if client.poll() is None:
                    _winapi.TerminateProcess(proc.process, 1)
                    client.wait(15)
            finally:
                _winapi.CloseHandle(proc.process)
    finally:
        user.CloseDesktop(desktop)
