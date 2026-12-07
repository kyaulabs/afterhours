"""Fill the GitHub release template from the release PR and generated changelog."""

import argparse
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("version")
    parser.add_argument("description", type=Path)
    parser.add_argument("changelog", type=Path)
    parser.add_argument("--bundled-mods", default="epoch journal, Echoes, and Hexagens mods")
    parser.add_argument("--journal", default="Press **J** in your world to open the epoch journal.")
    args = parser.parse_args()

    body = re.sub(r"<!--.*?-->", "", args.description.read_text(encoding="utf-8-sig"), flags=re.S)
    sections = {}
    for part in re.split(r"^## [^\w\n]*", body, flags=re.M)[1:]:
        title, _, content = part.partition("\n")
        sections[title.strip()] = content.strip()

    checksum = "The release workflow built the import and verified the published archive against its SHA-256 checksum."
    verification = sections.get("Verification")
    values = {
        "version": args.version,
        "highlights": sections.get("Summary") or f"AfterHours {args.version} for Minecraft Java 26.3 on Fabric.",
        "features": sections.get("Changes by Phase") or "See the changelog for the changes in this build.",
        "bundled_mods": args.bundled_mods,
        "journal": args.journal,
        "verification": f"{verification}\n\n{checksum}" if verification else checksum,
        "changelog": re.sub(r"^## ", "### ", args.changelog.read_text(encoding="utf-8-sig").strip(), flags=re.M),
    }
    template = (ROOT / ".github/RELEASE.md").read_text(encoding="utf-8")
    print(re.sub(r"\{\{([a-z_]+)\}\}", lambda match: values[match[1]], template).rstrip())


if __name__ == "__main__":
    main()
