"""Package the first-party Echoes mod using the same pinned Java toolchain as Epochs."""
import io
from zipfile import ZipFile, ZipInfo

from epoch_runtime import compile_runtime
from ore_lift import ore_lift_template
from echo_sites import compile_sites


def build_relics(root):
    source = root / "relics"
    resources = source / "resources"
    entries = compile_runtime(source, root / "epochs/compiler-libraries.json")
    entries["LICENSE"] = (root / "LICENSE").read_bytes().replace(b"\r\n", b"\n")
    for path in resources.rglob("*"):
        if path.is_file():
            data = path.read_bytes()
            entries[path.relative_to(resources).as_posix()] = data.replace(b"\r\n", b"\n") if path.suffix == ".json" else data
    entries["data/afterhours_relics/structure/ore_lift.nbt"] = ore_lift_template()
    compile_sites(source, entries)
    result = io.BytesIO()
    with ZipFile(result, "w") as jar:
        for name, data in sorted(entries.items()):
            member = ZipInfo(name)
            member.create_system = 3
            member.external_attr = 0o100644 << 16
            jar.writestr(member, data)
    return result.getvalue()
