# Release readiness

Status: NO-GO

Qalam has a genuine native Android implementation and successful development builds, but it is not ready for irreplaceable personal journal data or production distribution. The complete product specification remains the acceptance baseline.

## Verified checkpoints

- Build, lint and JVM tests passed in runs `47190830477`, `47191289814` and `47192707518`.
- The API 35 emulator ran two entrance/lifecycle tests in `47191289814` and three tests in `47192707518`, including encrypted SQLCipher storage, incorrect-password rejection and independent-identity vault restoration. The latter run reported all three completed with zero failures.
- The first APK artifacts are debug-signed. A debug APK generated on one ephemeral runner may not be upgrade-compatible with another runner's debug signing key. Do not uninstall an app with real journal data to work around a signing mismatch.
- Run `47194689226` failed before compiling the latest art-focused source because Maven Central returned HTTP 429 for normal build dependencies. CI cache writes and same-ref concurrency have been configured to reduce repeated dependency downloads.

## Release gates still open

- Visual and motion evidence, final typography and accessibility QA, screen-size and RTL checks.
- Complete attachments, media viewer, imported artwork/audio, graphics quality, ambient sound, biometrics, recovery hardening, and remaining settings functionality.
- Complete portable streaming backup for media and all final preferences, storage/resource limits and interrupted or malformed restore tests through Android's document picker.
- Long-document/large-archive performance, autosave lifecycle stress, persistent rate limit checks, migrations, password rotation and recovery checks, security review.
- Release versioning, stable owner-controlled signing key and physical-device compatibility including 16 KB page support.

## Signing preparation

The manually dispatched `signed_release` job is designed to use the protected `production` GitHub environment. It requires the owner to configure `QALAM_KEYSTORE_BASE64`, `QALAM_KEYSTORE_PASSWORD`, `QALAM_KEY_ALIAS` and `QALAM_KEY_PASSWORD` as secrets. No signing credentials were created or committed. Signing remains gated on an explicitly approved release-readiness record and successful verify/instrumented jobs. Change `Status` to `APPROVED` only after every outstanding production gate has verifiable evidence.
