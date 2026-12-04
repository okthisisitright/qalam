# Release readiness

Status: NO-GO

Qalam has installable development builds. Keep irreplaceable journal data out of test builds until the device and recovery checks below pass. The original product specification remains the acceptance baseline.

## Verified checkpoints

- Build, lint and JVM tests passed in runs `47190830477`, `47191289814` and `47192707518`.
- The API 35 emulator ran two entrance/lifecycle tests in `47191289814` and three tests in `47192707518`, including encrypted SQLCipher storage, incorrect-password rejection and independent-identity vault restoration. The latter run reported all three completed with zero failures.
- The first APK artifacts are debug-signed. A debug APK generated on one ephemeral runner may not be upgrade-compatible with another runner's debug signing key. Do not uninstall an app with real journal data to work around a signing mismatch.
- Run `47194689226` failed before compiling the latest art-focused source because Maven Central returned HTTP 429 for normal build dependencies. CI cache writes and same-ref concurrency have been configured to reduce repeated dependency downloads.
- Run [47262546144](https://github.com/okthisisitright/qalam/actions/runs/47262546144) passed Gradle verification and Android 15 instrumentation for encrypted image storage, cross-vault streaming restoration of media/preferences, damaged-archive rollback, and cascading removal of private image chunks.

## Release gates still open

- Inspect the collected runtime screenshots and record forward/reverse/interrupted motion on a physical device. Verify TalkBack, font scaling, Urdu/Arabic keyboard behavior and contrast at multiple screen widths.
- Test biometric enrollment, cancellation, key invalidation after enrollment changes, and password fallback on physical devices. Emulator compilation is not biometric verification.
- Run a real two-installation Android document-picker backup/restore, cancellation and low-storage tests. Automated vault-level streaming/rollback tests do not substitute for cross-device provider testing.
- Measure startup, long-document editing, archive smoothness, and power use on representative hardware. Review interrupted autosave, process death, migrations and the threat model, including Keystore recovery.
- Verify on a 16 KB physical device. CI checks native ELF and ZIP alignment, but does not certify all device behavior. The owner must supply stable production signing material.

## Signing preparation

The manually dispatched `signed_release` job is designed to use the protected `production` GitHub environment. It requires the owner to configure `QALAM_KEYSTORE_BASE64`, `QALAM_KEYSTORE_PASSWORD`, `QALAM_KEY_ALIAS` and `QALAM_KEY_PASSWORD` as secrets. No signing credentials were created or committed. Signing remains gated on an explicitly approved release-readiness record and successful verify/instrumented jobs. Change `Status` to `APPROVED` only after every outstanding production gate has verifiable evidence.
