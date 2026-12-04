# Qalam · قلم

An offline Android journal and private sanctuary. **Development checkpoint, not a release candidate.** The existing implementation is not suitable for storing irreplaceable data: complete media-capable backup, rich text, and runtime security checks remain open.

## Develop

Install JDK 17, Gradle 8.11.1, Android SDK 35 and its build tools. From the repository root:

```sh
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk` if the build succeeds. No production signing material belongs in this repository. See [execution checklist](docs/EXECUTION_CHECKLIST.md), [security model](docs/SECURITY_MODEL.md), and [reference analysis](docs/REFERENCE_ANALYSIS.md).

Debug APKs generated on different runners may not share a signing identity. Do not uninstall an installed journal to work around an upgrade-signature mismatch. Do not store personal data until `docs/RELEASE_READINESS.md` has an approved status.
