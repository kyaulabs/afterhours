# 📘 AfterHours

<img src=".github/media/afterhours.png" alt="AfterHours" width="160" />

[https://kyaulabs.com/](https://kyaulabs.com/)

[![Contributor Covenant](https://img.shields.io/badge/contributor%20covenant-2.1-4baaaa.svg?logo=open-source-initiative&logoColor=4baaaa)](CODE_OF_CONDUCT.md) &nbsp; [![Conventional Commits](https://img.shields.io/badge/conventional%20commits-1.0.0-fe5196?style=flat&logo=conventionalcommits)](https://www.conventionalcommits.org/en/v1.0.0/) &nbsp; [![GitHub](https://img.shields.io/github/license/kyaulabs/afterhours?logo=creativecommons)](LICENSE) &nbsp; [![Gitleaks](https://img.shields.io/badge/protected%20by-gitleaks-blue?logo=git&logoColor=seagreen&color=seagreen)](https://github.com/zricethezav/gitleaks)<br>
[![Semantic Versioning](https://img.shields.io/github/v/release/kyaulabs/afterhours?include_prereleases&logo=semver&sort=semver)](https://semver.org) &nbsp; [![Discord](https://img.shields.io/discord/88713030895943680?logo=discord&color=blue&logoColor=white)](https://discord.gg/DSvUNYm)

## About

AfterHours is a Fabric modpack for Minecraft Java 26.3. Keep your first wooden pick. You’ll refit it with stone, copper, and iron, then use your iron furnace to build a Tech Reborn generator. In the `0.2.0-alpha.2` development build, coal dust from your grinder goes into an Energized Power machine frame. Your metal press then stamps gears for a Blue Craft 3 alloy furnace and transposer. Charcoal burning is optional throughout. [Epochs and workshop recipes](docs/epochs.md)

## Play

1. On the GitHub Releases page, open the AfterHours prerelease you want and download `AfterHours-<version>.mrpack` under **Assets**. The adjacent `.sha256` file contains its checksum. [AfterHours releases](https://github.com/kyaulabs/afterhours/releases)
2. In Prism Launcher, choose **Add Instance → Import** and select the downloaded file. Prism asks whether you trust `mods/afterhours-epochs.jar` because the pack bundles its own quest journal. For the pack from the AfterHours release page, confirm the prompt to install the journal.
3. Use **Launch** with Java 25 while online the first time. Prism needs to resolve Minecraft’s runtime libraries, including LWJGL. Starting a fresh import with **Launch Offline** can fail before the title screen.
4. In the `0.2.0-alpha.2` development build, press **J** to open the epoch journal. Pick an age tab, then a quest icon to see its materials, prerequisite, and reward. In any version, **Quick Actions → Epoch journal** or `/trigger ah_journal` opens the journal. Each player keeps their own progress.

The starting profile uses Complementary Unbound High through Iris and OpenGL, with a 90 FPS cap, 16 chunks of render distance, and 8 chunks of simulation distance. On the reference PC, use the JVM argument `-XX:+UseZGC` with 2048 MiB minimum and 6144 MiB maximum memory. Prism stores these Java settings separately from the pack archive. [Pack settings](docs/vanilla-plus.md)

## Build

Run `python scripts/build.py --verify-downloads` with Python 3.11 or newer and a Java 25 JDK on `PATH` or in `JAVA_HOME`. The importable pack and its SHA-256 checksum appear in `dist/`. The manifest pins Minecraft, Fabric Loader, and each upstream download. Client settings live in `pack/client-overrides/`.

Pull requests build and check the Prism import. To publish, merge a `release/X.Y.Z` PR into `main`. For example, merging `release/0.2.0` with manifest version `0.2.0-alpha.1` tags the merge commit as `v0.2.0-alpha.1` and publishes the import and checksum as a GitHub prerelease. The bot then opens a PR from `main` back into `develop` and merges it after maintainer approval and a successful build. [Development and release instructions](CONTRIBUTING.md)

## Attribution

KYAU Labs maintains the pack and created the AfterHours artwork. The repository license covers the pack's original files. Each mod and shader retains its upstream license.
