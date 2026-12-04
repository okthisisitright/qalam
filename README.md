# Qalam · قلم

An offline daily gratitude journal for Android with an encrypted vault, a calendar and two illustrated environments. The current APK is for internal testing. Production readiness is tracked in [Release readiness](docs/RELEASE_READINESS.md).

## Develop

Install JDK 17, Android SDK 35, build-tools 35.0.0 and platform-tools. The checked-in wrapper pins Gradle 8.11.1 and verifies its distribution checksum.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
./gradlew :app:connectedDebugAndroidTest
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions uploads a versioned internal APK, test reports and synthetic screenshots. Debug signing identities can differ across builds. Preserve an independent encrypted backup before changing builds on a test device.

- [Owner access and recovery](docs/OWNER_GUIDE.md)
- [Acceptance matrix](docs/ACCEPTANCE_MATRIX.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Backup format](docs/BACKUP_FORMAT.md)
- [Security model](docs/SECURITY_MODEL.md)
