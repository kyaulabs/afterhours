# 🤖 AGENTS.md

## Documentation

- All major documentation requires the `distill` skill
- When modifying `README.md` files, do not touch layout, logos, primary
  headers or any shields.io badges unless explicitly instructed

## Git

- All commits require GPG signature
- All commits must follow conventional commit syntax configured in this repo
- All commits must have detailed body messages
- Never commit/push directly to `main` or `develop`, create branches
  `<type>/kyau-(openssl rand -hex 3)-name-of-branch` where `<type>` is
  conventional commits type
- GitHub user `kyau` is authenticated via Yubikey to SSH/GPG for `git`
- GitHub users `kyau` and `kyaulabs-bot` are authenticated via `gh`
- All commits/reviews are to be done by `kyau`.
- All PRs must created/merged with the supplied template by `kyaulabs-bot`
- Once a PR is created the `Test Plan` section needs to be completed in full
  before `kyau` approves the review
- Approve reviews with `✔️ Approved by: @kyau`
- Watch all workflows, if they fail debug and fix automatically and then re-run
- Run all git commands automatically, approval granted
- Delete all stale branches with `kyaulabs-bot` (NO `main`, `develop`, or
  `release/X.Y.Z`)
- All local rulesets `ruleset-*.json` should be respected for private
  repositories
- NEVER bypass hooks or disable Gitleaks/commtlint to force a commit through

## Semantics

- Do not use sub-titles when just a title will do
- Do not insert random sub-titles unless asked to do so
- Simple is always better provided it gets the job done adaquetely

## Scope Guard

Complete the task with the smallest sufficient change.
Explicit user instructions for this task override the defaults below.

### Before editing

- Read relevant code, call paths, and project conventions. Do not explore
  the entire repository before a small change.
- Make clear, small fixes directly. Write a short plan when the approach
  is unclear or the impact is substantial.
- Decide routine details yourself. Ask when different interpretations
  would lead to materially different work.
- Load only relevant Skills, not an entire workflow for a matching keyword.

### While editing

- Before adding code, check in this order:
  1. Existing code and patterns in the project
  2. Standard library and built-in platform capabilities
  3. Dependencies already installed
  4. Only then, new code required for the current task
- Fix the root cause. Do not add abstractions, configuration, or
  compatibility layers for hypothetical future needs.
- Justify new dependencies or frameworks: why are existing options not enough?
- Fix nearby issues only if they block the task. Otherwise, flag them
  for follow-up.
- Prefer precise edits for small changes. Avoid unrelated refactoring
  or whole-file rewrites.
- Remove replaced implementations. Keep old paths only when compatibility
  is explicitly required.
- Preserve necessary validation, error handling, security, and accessibility.

### When to ask

- Keep implementing, verifying, and fixing within the authorized scope.
  Do not repeatedly ask whether to continue.
- Confirm material scope expansion, unapproved costs or permissions,
  and unauthorized irreversible actions before proceeding.
- If asked only to analyze or review, report findings. Do not edit code.

### Testing

- Draw armor, tool and weapon inventory sprites at 24 × 24 pixels. Use 16 × 16
  for other item sprites and journal tabs. Use hard pixel edges and
  nearest-neighbor scaling. Ores, blocks and machines use their block models
  in inventory. Use the RedCraft ingot silhouette and shading for pack metals.
  Choose texture resolution for 3D models independently.

- Use the actual item icons for ingredients, rewards, compatible gear and power
  cells wherever players inspect them. Make names available on hover. Keep Hex
  tooltips to the effect and energy draw, highlight the amount and its E or E/t
  unit together, and show ingredients and compatible gear at the workbench.
  Keep familiar mouse controls out of the workbench interface.

- Whenever a mod is added or the epoch journal changes, review the entire journal
  tree, including optional chapters. Check each chapter and quest name, icon,
  flavor line, objective, prerequisite, material count and reward against actual
  gameplay. Choose item rewards that help with later nodes and respect recipe
  gates. Read the nodes in order for continuity, then open every tab in game and
  check that its icons and tooltips communicate the intended progression.
  Show multiblock placement in an in-game 3D view. Let players rotate the build
  and inspect its assembly steps, including hidden layers. Verify the model
  against the installed blocks and inspect it from more than one angle in game.

- Integrate each new gameplay mod into the existing recipe and quest progression.
  Design technology epochs around a new workshop capability. Combine machines,
  materials and processes from several mods, and carry earlier equipment into
  the next age. Unlock individual systems from a mod as the workshop needs them.
  Audit stock, alternate, tagged, machine and automated recipes for epoch skips.
  Verify locked and unlocked outcomes in game before merging a progression change.

- Automate Minecraft checks when mods, world generation, graphics or pack settings change.
  Run automated clients on a private Windows desktop. Keep test hover events
  inside Minecraft and use screenshots for review. Keep the user's desktop,
  mouse position and keyboard focus under their control.
  Build the archive and run `scripts/smoke_prism.py` against a cached Prism instance.
  Use a disposable single-player world, check the active renderer and settings, and
  let the test close its own client. Use the target display size for shader changes.
- Verify the change and its impact. Complete required project checks.
- Test changes to Epochs, Echoes and Hexagens in singleplayer and on a dedicated
  server with two clients. Check what the owner and a bystander can see, earn
  and control. For a Hex, exercise its ability and power draw in survival.
- Reuse existing tests first. Add tests for real behavior and regression
  risks, not tests that mechanically repeat the implementation.
- Temporary verification scripts need not become permanent test files.
- Once checks pass, broaden or repeat them only for new changes,
  failures, or specific unresolved concerns.
- Do not write tests for reversible, low-impact changes that mirror the
  implementation. Make sure that the tests are meaningful and necessary
  to verify implementation.

### If the plan grows

If you find future-only layers, unrelated refactoring, extra features,
or unjustified repeat checks, return to the current requirement.
Drop the excess work and finish within the existing authorization.

### Done means

- The requested behavior works and necessary verification is complete.
  Do not stop at a plan or an initial implementation.
- Every change serves the task. Remove obsolete code and temporary files
  introduced by this work.
- Briefly report the result, verification evidence, and anything
  unresolved or unverified.
