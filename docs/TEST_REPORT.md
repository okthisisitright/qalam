# Verification report

## Merged checkpoint

Commit `6b62ae1` built successfully and passed unit tests, lint, API 35 instrumentation and API 29 smoke tests. The earlier encrypted media tests verified cross-vault backup and restore, image and artwork chunks, preference preservation, damaged backup rollback and cascading removal. [Merged checkpoint](https://github.com/okthisisitright/qalam/actions/runs/47267183144) · [Media backup run](https://github.com/okthisisitright/qalam/actions/runs/47262546144)

## Acceptance continuation

- The first run built both APK variants and passed JVM tests and lint. Its emulator jobs stopped compiling the new migration test because Room's database type could not use the Java `Closeable` helper. The test now closes the database explicitly. [First continuation run](https://github.com/okthisisitright/qalam/actions/runs/47307716695)
- Local JDK 17 and Android SDK 35 passed `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleDebugAndroidTest` and `:app:assembleRelease` for `47081bb`. All six JVM tests passed. Lint reported no errors, 30 warnings and one informational finding.
- The local debug APK is 66,551,366 bytes and verifies with an Android debug certificate. The shrunk unsigned release build is 25,117,325 bytes. Both passed the 16 KB ZIP and 64-bit ELF alignment checks. Manifest inspection confirms the release min SDK of 29, target SDK of 35 and the absence of Internet permission.
- The local API 35 Google APIs image exceeded the workspace storage available to the Android emulator. The hosted workflow supplies accelerated API 29 and API 35 emulators. [Current workflow](https://github.com/okthisisitright/qalam/actions/runs/47309069095) · [Internal test APK](https://github.com/okthisisitright/qalam/actions/runs/47309069095/artifacts/15828416225)
- In run `47309069095`, API 29 passed five entrance and vault smoke tests. API 35 passed the main suite in airplane mode, including version-5 schema migration, legacy password rotation, encrypted media and cover restoration, rollback and mixed-direction rich text. The two document-picker tests were run separately by design and both passed. [API 29 reports](https://github.com/okthisisitright/qalam/actions/runs/47309069095/artifacts/15828881494) · [API 35 and transfer reports](https://github.com/okthisisitright/qalam/actions/runs/47309069095/artifacts/15827469211)
- The real transfer used a 310-byte encrypted backup of a synthetic journal entry. The workflow exported it with the Android document picker, cleared the emulator app data, transferred the file back and restored it from the first-time setup with an independent password. The vault-level media test independently verifies the larger media, options and cover case.
- The hosted synthetic visual artifact contains the instrumented Qalam paths from decoy and setup through both environments, Calendar, Memories, settings, formatted writing, focus and concealment. [Synthetic screenshots](https://github.com/okthisisitright/qalam/actions/runs/47309069095/artifacts/15829325118)

## Reproduction

Run `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease` for local build checks. API 35 CI enables airplane mode, captures synthetic screenshots, runs the vault and journal coverage, and invokes `scripts/check_portable_transfer.sh` on its disposable emulator. That script clears Qalam's data in the emulator between the DocumentsUI export and fresh-restore phases.

Physical-device work, motion-review evidence and release signing are tracked in [Release readiness](RELEASE_READINESS.md).
