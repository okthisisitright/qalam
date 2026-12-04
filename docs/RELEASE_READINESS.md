# Release readiness

Status: NO-GO

Qalam 0.4.0-dev is the gratitude journal redesign. The verification workflow produces a debug-signed `Qalam.apk` for internal testing. The Android application ID remains `com.qalam.privatejournal`. See [PR #2](https://github.com/okthisisitright/qalam/pull/2) and [Android verification](https://github.com/okthisisitright/qalam/actions/workflows/android.yml?query=branch%3Aqalam-acceptance).

## Verified build and inherited evidence

- The merged checkpoint at `6b62ae1` passed build, unit tests, lint, API 35 instrumentation and API 29 smoke checks. Its media tests exercised encrypted chunk storage, independent-vault backup, preference preservation and rollback. [Checkpoint CI](https://github.com/okthisisitright/qalam/actions/runs/47267183144)
- The continuation has a pinned Gradle wrapper and a shrunk release build. Scripted checks inspect both APK manifests and confirm aligned ZIP entries and ELF program segments for the 64-bit native libraries. The debug APK is published in Actions. [Build verification and APK](https://github.com/okthisisitright/qalam/actions/runs/47309069095)
- The `47081bb` API 29 and API 35 emulator jobs passed, including a document-picker transfer into a clean app sandbox with a new device password. A subsequent run exposed a database shutdown race during export. The fix passed the local and hosted build checks and its emulator rerun was still in progress at handoff. The shrunk unsigned build is 25.1 MB. [Current Android verification](https://github.com/okthisisitright/qalam/actions/runs/47355399680)
- [Verification report](TEST_REPORT.md) records the executed scenarios and available visual evidence. [Owner access and recovery](OWNER_GUIDE.md) covers installation and migration.

## Open production gates

- On physical devices, verify biometric enrollment and invalidation, TalkBack and scaled text, Arabic and Urdu input, visibility in recent apps, and 16 KB runtime behavior.
- Capture and review interrupted transitions, gestures, image and environment changes, and reduced-motion behavior across screen sizes. Measure release-like startup, scrolling and power use on representative phones.
- Exercise file-picker cancellation, low device storage, sudden process termination, and backup migration across physical devices. Synthetic emulator evidence covers an independent local sandbox and controlled corruption cases.
- Provision owner-controlled signing and confirm update behavior with the release identity on an Android device.

## Production signing

The manually dispatched `signed_release` job requires successful build and emulator jobs and an approved readiness record. The owner must create and protect the `production` GitHub environment, then provision `QALAM_KEYSTORE_BASE64`, `QALAM_KEYSTORE_PASSWORD`, `QALAM_KEY_ALIAS` and `QALAM_KEY_PASSWORD` as environment secrets. Keep at least one independent copy of the signing key. Change the status above to `APPROVED` after the outstanding release gates have evidence.

CI debug signing identities can differ across runners. Keep an independent portable backup before switching builds on a device holding synthetic journal data.
