# Verification report

## Visual, motion and editor overhaul

Qalam 0.5.2-dev builds with the original Android package and launcher emblem. The hosted debug APK passed signature inspection, offline manifest inspection and 16 KB ZIP alignment. [Installable APK ZIP](https://github.com/okthisisitright/qalam/actions/runs/47466248683/artifacts/15910175886)

A non-debuggable Android 15 emulator run profiled 125 native input commits in a 133,500-character document with 750 spans. Compared with the 0.4.0-dev baseline, median input commit time fell from 2.28 ms to 0.97 ms. The p95 typing window frame went from 16.84 ms to 100.15 ms, navigation from 26.02 ms to 91.82 ms, and calendar browsing from 16.85 ms to 183.48 ms. The calendar measurement captured nine frames. Median cold launch to the entrance rose from 926 ms to 1,309 ms over five launches per build. Sustained 60 FPS on physical Android devices remains unverified. [Baseline emulator profile](https://github.com/okthisisitright/qalam/actions/runs/47401125337/artifacts/15878812650) · [Current timings and video](https://github.com/okthisisitright/qalam/actions/runs/47466248591/artifacts/15909836544)

The real-time video captures rapid tab retargeting, calendar month paging, date and entry expansion, and photo expansion and return. Frame review confirmed that destination content stays visible in the sampled rapid sequence. Some incoming and outgoing text briefly overlap.

Android 10 smoke checks and the Android 15 device suite passed. The API 35 suite had zero failures, and its separate document-picker export and fresh-install restoration tests both passed. The archived dataset had 2,502 synthetic entries. Fetching its first 120 results and running a text search took 45 ms combined. [Device and transfer reports](https://github.com/okthisisitright/qalam/actions/runs/47466248683/artifacts/15910296338) · [Rendered screenshots](https://github.com/okthisisitright/qalam/actions/runs/47466248683/artifacts/15909422747)


## Merged checkpoint

Commit `6b62ae1` built successfully and passed unit tests, lint, API 35 instrumentation and API 29 smoke tests. The earlier encrypted media tests verified cross-vault backup and restore, image and artwork chunks, preference preservation, damaged backup rollback and cascading removal. [Merged checkpoint](https://github.com/okthisisitright/qalam/actions/runs/47267183144) · [Media backup run](https://github.com/okthisisitright/qalam/actions/runs/47262546144)

## Acceptance continuation

- The first run built both APK variants and passed JVM tests and lint. Its emulator jobs stopped compiling the new migration test because Room's database type could not use the Java `Closeable` helper. The test now closes the database explicitly. [First continuation run](https://github.com/okthisisitright/qalam/actions/runs/47307716695)
- Local JDK 17 and Android SDK 35 passed `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleDebugAndroidTest` and `:app:assembleRelease` for `47081bb`. All six JVM tests passed. Lint reported no errors, 30 warnings and one informational finding.
- The local debug APK is 66,551,366 bytes and verifies with an Android debug certificate. The shrunk unsigned release build is 25,117,325 bytes. Both passed the 16 KB ZIP and 64-bit ELF alignment checks. Manifest inspection confirms the release min SDK of 29, target SDK of 35 and the absence of Internet permission.
- The local API 35 Google APIs image exceeded the workspace storage available to the Android emulator. A separately booted API 31 software emulator installed the APK and started the visual suite, but returned black frames and timed out during the path to the Sanctuary. A vault-only retry also timed out. The hosted workflow supplies accelerated API 29 and API 35 emulators.
- In run `47309069095`, API 29 passed five entrance and vault smoke tests. API 35 passed the main suite in airplane mode, including version-5 schema migration, legacy password rotation, encrypted media and cover restoration, rollback and mixed-direction rich text. The two document-picker tests were run separately by design and both passed. [API 29 reports](https://github.com/okthisisitright/qalam/actions/runs/47309069095/artifacts/15828881494) · [API 35 and transfer reports](https://github.com/okthisisitright/qalam/actions/runs/47309069095/artifacts/15827469211)
- The real transfer used a 310-byte encrypted backup of a synthetic journal entry. The workflow exported it with the Android document picker, cleared the emulator app data, transferred the file back and restored it from the first-time setup with an independent password. The vault-level media test independently verifies the larger media, options and cover case.
- The hosted synthetic visual artifact contains the instrumented Qalam paths from decoy and setup through both environments, Calendar, Memories, settings, formatted writing, focus and concealment. [Synthetic screenshots](https://github.com/okthisisitright/qalam/actions/runs/47309069095/artifacts/15829325118)
- Direct review found black frames and several previous-screen captures in that first set. The screenshots from that run have incomplete visual coverage. The follow-up test verifies the expected screen, waits for a committed Android frame and rejects blank captures. The Sanctuary scroll area now respects the system navigation inset.
- Run `47353151610` produced 13 usable screens. The secure backup dialog belonged to a separate window and remained obscured. The same run exposed a SQLCipher shutdown race during document-picker export. The follow-up waits for cancelled Room readers before closing the vault and temporarily clears screenshot protection on the dialog window in the synthetic test only. [Visual and transfer regression run](https://github.com/okthisisitright/qalam/actions/runs/47353151610)
- In the first API 35 emulator run, retrieving the first 120 rows and searching an encrypted synthetic archive of 2,501 entries took 14 ms combined. This is an emulator result for that fixture. Representative phone startup, animation and battery measurements remain open.
- On `43c0b5a`, the local debug and test APK builds, six JVM tests, lint, APK signature and 16 KB alignment checks passed. The hosted build job also passed and uploaded the updated debug APK. The API 29 and API 35 reruns were still in progress at handoff. [Current verification](https://github.com/okthisisitright/qalam/actions/runs/47355399680) · [Updated APK](https://github.com/okthisisitright/qalam/actions/runs/47355399680/artifacts/15851817558)

## Reproduction

Run `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease` for local build checks. API 35 CI enables airplane mode, captures synthetic screenshots, runs the vault and journal coverage, and invokes `scripts/check_portable_transfer.sh` on its disposable emulator. That script clears Qalam's data in the emulator between the DocumentsUI export and fresh-restore phases.

Physical-device work, motion-review evidence and release signing are tracked in [Release readiness](RELEASE_READINESS.md).
