# Acceptance matrix

The merged starting point is `6b62ae1`. The continuation is tracked in [PR #2](https://github.com/okthisisitright/qalam/pull/2). Source changes, instrumented evidence, and physical-device gates are recorded separately.

| Requirement | Implemented path | Evidence and remaining coverage |
|---|---|---|
| Decoy and eight taps within ten seconds | Monotonic `Entrance`, a public layout experiment, fresh authentication on cold launch | Unit and instrumentation checks cover timing, exact count, Back and activity recreation. |
| Password and central lock | SQLCipher, Android Keystore, optional strong biometric, Argon2id for new passwords, password rotation and persisted retry delays | Encrypted file and wrong-password checks on API 35. Added legacy-envelope and schema-5 regression tests. Physical biometric, enrollment-change, recent-app and interruption checks remain. |
| Journal, editor and drafts | Native text and selection, persisted rich ranges, autosave retry, revision previews, metadata, local dates, archive/trash | Unit and device coverage for mixed-script span persistence, restoration, dates and archive filters. Actual Urdu/Arabic IME and sustained low-memory editing require devices. |
| Photos and covers | Encrypted chunks, viewer, cover selection, cascading removal and archive thumbnails | Device round trip for media and covers is part of the instrumented suite. |
| Calendar and search | Month counts, bounded day/recent/anniversary queries, preview list and local encrypted substring search | Archive fixture includes 2,501 entries and a 150,000-character body. Leap-date and archive visibility checks are part of `JournalQualityInstrumentedTest`. |
| Two environments and visual system | Original Evergreen/Reverie art, imported wallpaper, font assets, environment palettes, AGSL fallback, audio and silence | Synthetic screen capture runs in the API 35 job. Physical-device readability and contrast gates remain. |
| Spatial and reduced motion | Shared bounds for entries, dates, photos and environment tiles. Staggered unlock, directional transitions and press spring. | Forward, reverse, interruption and reduced-motion recordings remain to be reviewed. |
| Encrypted portability | Tink streaming AEAD, legacy read support, encrypted staging for fresh setup, atomic in-place restore and cover reference validation | Merged checkpoint passed vault-level migration and malformed-input rollback. `scripts/check_portable_transfer.sh` adds real DocumentsUI export and restore into a cleared emulator app sandbox under a new password. |
| Offline and 16 KB packaging | No Internet permission or Android backup. Debug/release APK manifest, ZIP and ELF checks. | API 35 verification enables airplane mode. Physical 16 KB hardware, background power and startup/scrolling targets remain. |
| Release | Pinned wrapper, lint, unit tests, API 29 and 35 jobs, versioned internal APK and protected production signing | Owner signing material and the gates in [release readiness](RELEASE_READINESS.md) remain. |
