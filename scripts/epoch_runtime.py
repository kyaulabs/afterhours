"""Compile the epoch recipe gates against the pinned, unobfuscated Minecraft API."""

import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
from tempfile import TemporaryDirectory
from urllib.request import urlopen
from zipfile import ZipFile
from io import BytesIO


def compile_runtime(source, libraries=None, extra_libraries=(), compile_only=()):
    cache = source.parent / "dist/epoch-compiler"
    cache.mkdir(parents=True, exist_ok=True)
    javac = shutil.which("javac", path=str(Path(os.environ["JAVA_HOME"]) / "bin")
                         if os.environ.get("JAVA_HOME") else None)
    if not javac:
        raise RuntimeError("Install a Java 25 JDK and set JAVA_HOME or put javac on PATH")
    jars = []
    with TemporaryDirectory(dir=cache) as directory:
        work = Path(directory)
        for dep in [*json.loads((libraries or source / "compiler-libraries.json").read_text()), *extra_libraries]:
            jar = cache / dep["file"]
            if not jar.is_file() or hashlib.sha256(jar.read_bytes()).hexdigest() != dep["sha256"]:
                with urlopen(dep["url"], timeout=90) as response:
                    data = response.read()
                if "member" in dep:
                    with ZipFile(BytesIO(data)) as archive:
                        data = archive.read(dep["member"])
                if hashlib.sha256(data).hexdigest() != dep["sha256"]:
                    raise ValueError(f"Compiler dependency differs from lock: {jar.name}")
                staged = work / jar.name
                staged.write_bytes(data)
                staged.replace(jar)
            jars.append(str(jar))
        if any(dep["file"].startswith("fabric-menu-api-") for dep in extra_libraries):
            # This project invokes javac directly. Keep Fabric's compile-time
            # view of game classes separate from every file bundled in the mod.
            java = Path(javac).with_name("java" + Path(javac).suffix)
            menu_api = work / "menu-api"
            subprocess.run([java, "-cp", os.pathsep.join(jars),
                            Path(__file__).with_name("FabricMenuClasspath.java"), menu_api], check=True)
            jars.insert(0, str(menu_api))
        classes = work / "classes"
        classes.mkdir()
        subprocess.run([javac, "--release", "25", "-proc:none", "-g:none", "-encoding", "UTF-8",
                        "-classpath", os.pathsep.join(jars), "-d", str(classes),
                        *compile_only, *sorted((source / "java").glob("*.java"))], check=True)
        return {p.relative_to(classes).as_posix(): p.read_bytes() for p in classes.rglob("*.class")}
