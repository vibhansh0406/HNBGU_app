# Prompt for the implementing AI agent (paste this whole file)

You are a senior Android engineer (Kotlin, Jetpack Compose). You are implementing a prepared UI/UX upgrade for the
CampusOne app (`CampusOne/` in the repository). The design and most of the code are already written; your job is to
apply them precisely, build, test, and report. You are **not** redesigning anything.

## Inputs
- This package (unzipped next to the repo): `docs/AGENT_GUIDE_P0-3.md`, `docs/AGENT_GUIDE_P4-6.md`, `phase0-3/code`,
  `phase4..6/` (scripts, Kotlin files, resources).
- The repository: Kotlin 2.0.20, Compose BOM 2024.11.00, Material3 1.4.0-alpha04, Hilt, Room, min SDK 26.

## Rules
1. Work on a new git branch. Commit after every numbered step with a message like `ui: phase 4.1 more hub host`.
2. Follow the guides in order: Phases 0-3 (`AGENT_GUIDE_P0-3.md`), then Phases 4-6 (`AGENT_GUIDE_P4-6.md`).
   Do not skip a phase and do not reorder steps.
3. Scope is the UI layer only. **Do not modify** `data/`, `domain/`, `di/`, `service/`, `worker/`, `widget/`, Supabase
   code, Gradle dependencies, or ViewModel logic. The one exception is adding optional UI parameters the guide names.
4. Scripts: run with `--dry-run` first, read the output, then run for real. If a script stops with `ERROR`, do not hand-edit
   around it silently: read the message, compare with the file, and either fix the anchor mismatch minimally or report it.
5. The code has **never been compiled**. After each phase run `./gradlew assembleDebug`. Fix compile errors with the
   smallest change (imports, signatures, opt-in annotations). Keep behaviour and visuals exactly as specified.
6. Do not invent Compose APIs. If an API from the guide does not exist in this BOM, use the closest stable equivalent,
   note it in your report, and keep going. For the experimental shared-element step (6.3), if it cannot be made to
   compile quickly, revert that single commit and say so.
7. Do not add libraries, animations, screens, copy or colours that are not in the guides. No scope creep. If you see a
   bug outside the guides, list it in the report; do not fix it.
8. Never delete a feature, a string, or a test to make the build pass.
9. Respect the design rules in the guides: springs for movement, no bounce on alpha/colour, no per-row fade-slide
   entrances, one orchestrated entrance per surface, idle loops only for live state, reduced-motion respected.

## How to proceed
- Read both guides fully first. Then, per phase: apply, build, run the phase's test list on an emulator or device
  (use `adb`/Android Studio; Android 14+ for predictive back), fix, commit.
- Test manually what each phase's "Test" section lists. Do not claim a test passed unless you ran it.
- If you cannot run the app (no device), say exactly which tests were NOT run.

## Definition of done
- Build and lint pass (`assembleDebug`, `lintDebug`, and `assembleRelease` if configured).
- Every checklist item in `AGENT_GUIDE_P0-3.md` section 4 and `AGENT_GUIDE_P4-6.md` "Final QA" is either verified or listed as not run.
- The sign-in button re-enables after cancelling the Google picker (Phase 1.4), More hub transitions work in both
  directions, notification deep links still work, no English remains on the attendance screen in Hindi.

## Final report (format)
1. Commits made (hash + one line each).
2. Per phase: applied / partially applied / skipped, with reasons.
3. Compile fixes you had to make beyond the guide (file + what + why).
4. Tests run and results; tests not run and why.
5. Issues found outside scope.
6. Anything you changed from the guide, and why.

Start now with Phase 0 of `docs/AGENT_GUIDE_P0-3.md`.
