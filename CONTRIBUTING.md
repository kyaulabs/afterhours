# Contributing

Start from `develop`. Use a conventional commit type, your username, six random hex digits from `openssl rand -hex 3`, and a short description in the branch name. Follow the repository's commit types, sign commits with GPG, and include a body explaining the change. Enable the supplied hooks with `git config core.hooksPath .github/hooks`. They require Gitleaks and commitlint with the conventional preset. [Maintainer instructions](AGENTS.md)

## Test a pack change

1. Update the pinned entry in `pack/modrinth.index.json` and edit any affected client overrides. Keep saves, launcher identities, generated caches, and third-party archives outside the source tree.
2. For each new gameplay mod, choose where it enters the existing workshop. Use materials or machines from the preceding epoch in its recipes and use its output in a later process. Audit default and alternate routes, including shared item tags, bulk recipes, machine recipes, and automated crafting. Record protected outputs and their prerequisites in `epochs/gates.json`. Test a locked recipe with all ingredients present, then unlock it and test the working route. For a client utility, check that it introduces no survival recipes.
3. Run `python scripts/build.py --verify-downloads` with Python 3.11 or newer and a Java 25 JDK. The builder verifies the upstream downloads and compiles the epoch recipe checks before creating the archive and checksum.
4. For gameplay or rendering changes, run `python scripts/smoke_prism.py "<Prism instance directory>" --download-missing --size 3440x1440` on the reference PC. The Windows runner uses the instance's cached jars and Prism Java 25 JDK. It opens a temporary single-player world, samples the spawn in clear weather and rain, then closes the game. Results and startup diagnostics are in `dist/smoke.log`. To check a different display, pass its resolution.
5. Open a PR into `develop` with the supplied template. Record the build result, the settings the game actually loaded, and the outcome of the affected gameplay check.

For changes to Epochs, Echoes or Hexagens, run the first-party survival checks against the built archive and a cached Prism instance:

```powershell
python scripts/smoke_firstparty.py D:/Apps/PrismLauncher/instances/26.3
python scripts/smoke_firstparty.py D:/Apps/PrismLauncher/instances/26.3 --dedicated --accept-eula
```

Use `--accept-eula` only if you accept the [Minecraft EULA](https://www.minecraft.net/eula). The dedicated check starts a server on loopback, whitelists two disposable players and restarts the server to check their saved progress. Add `--atlas` to play every Echo and check who receives the legendary reward. Logs remain in `dist/firstparty-*.log` after the temporary worlds close.

## Cut a release

Use `release/X.Y.Z` for the tested `develop` commit. Set `versionId` in `pack/modrinth.index.json` to the matching version. On `release/0.2.0`, for example, `0.2.0-alpha.1` publishes as a prerelease and `0.2.0` publishes as stable. Beta and release candidate versions also publish as prereleases. Each promotion needs a fresh version. Open a PR into `main` as `kyaulabs-bot`, finish the test plan, have `kyau` approve, and merge as `kyaulabs-bot`.

After the merge, Actions builds and verifies the pack, tags the merged commit as `v<versionId>`, and publishes the Prism archive and its SHA-256 checksum on GitHub. The workflow can resume a draft or verify an existing release on a rerun. It rejects a tag already assigned to a different commit.

Write the release PR’s Summary, Changes by Phase and Verification sections for players. Actions uses them for the highlights, features and verification in the release description, then adds versioned downloads, Prism instructions and the GitHub changelog. [Release description template](.github/RELEASE.md)

The organization’s `BACKMERGE_TOKEN` lets `kyaulabs-bot` open or reuse a PR from `main` back into `develop`. After `kyau` approves that PR, Actions tests the proposed merge and uses `RELEASE_BOT_TOKEN` to merge the reviewed commit as `kyaulabs-bot`. The merge token needs write access to repository contents and pull requests. If publication succeeds but opening the back-merge fails, rerun the failed job on the release workflow.

## Report an issue

Include the AfterHours version, the steps that reproduce the problem, and the relevant lines from `latest.log`. For graphical problems, include the GPU, resolution, shader profile, and whether the issue persists with shaders disabled. [Open an issue](https://github.com/kyaulabs/afterhours/issues/new/choose)
