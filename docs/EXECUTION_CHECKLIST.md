# Qalam execution checkpoint

The original [product specification](PRODUCT_SPEC.md) is the acceptance baseline. The first implementation was merged as PR #1 at `6b62ae1`. Build, lint, JVM tests, API 35 instrumentation and API 29 smoke checks passed in [run 47267183144](https://github.com/okthisisitright/qalam/actions/runs/47267183144).

| Milestone | Source and evidence |
|---|---|
| A. Repository and tooling | Read the merged source, all five supplied references and original branding. Installed the five requested skills in an isolated workspace from the inspected source repositories. Added the Gradle 8.11.1 wrapper with a distribution checksum. |
| B. Creative direction | Kept the reference-driven editorial direction, both original landscapes and the extracted transparent brand assets. Applied the design, motion and typography audits to the current screen hierarchy and controls. |
| C. Native foundation | Kotlin, Compose, Room, SQLCipher, StateFlow, BiometricPrompt, DataStore, Jetpack Navigation, Media3, SAF and an Android API 29 minimum. |
| D. Product UI | Decoy, setup/authentication, Sanctuary, Memories, Calendar, writing studio, image viewer, private settings and backup surfaces. Expanded synthetic captures. |
| E. Secure vault | Hardened activity-intent lock, transient editor state, Argon2id for newly set passwords, legacy unlock, retry persistence and reusable biometric authorization. Physical biometric and privacy checks remain. |
| F. Journal engine | Entry lifecycle, formatting, drafts, revisions, photo covers, metadata and bounded calendar/recent/archive projections. Added regression tests. |
| G. Portable migration | Streaming encrypted v2 container, compatible older readers, validated cover references, in-place rollback and fresh restore staging. Added a real Android DocumentsUI transfer test. |
| H. Motion and environments | Shared spatial bounds across the five relationships, coordinated unlock, scene palettes, spring feedback, image gestures, focus and reduced-motion paths. Interrupted animation and device recordings remain to review. |
| I. QA | See [verification report](TEST_REPORT.md) for actual executed tests and evidence. Physical accessibility and performance remain open. |
| J. Release | Development artifacts via GitHub Actions and draft [PR #2](https://github.com/okthisisitright/qalam/pull/2). Protected owner signing is configured. The release gates stay open until verified. |
