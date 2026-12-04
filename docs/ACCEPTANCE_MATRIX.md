# Acceptance matrix

This matrix is a snapshot of the early development branch, not a release certification. Source presence is not equivalent to passing a test.

| Requirement family | Source state | Required verification |
|---|---|---|
| Decoy / eight taps / ten seconds / reset | Implemented | `EntranceTest`; `EntranceInstrumentedTest`; expiry, rapid interaction, backgrounding |
| Password / setup / central lock | Drafted | Correct or invalid password, interruption, process death, navigation and intents |
| Encryption / device key / SQLCipher | Drafted | Inspect database bytes; authenticated unlock; failure and recovery tests |
| Biometrics / password rotation / persistent retry limits | Partial | Password rewrapping and persistent retry delays drafted; biometric unlock, instrumentation and key-invalidation cases remain |
| Plain journal CRUD / calendar / favorites / archive and trash | Drafted | Actual emulator interaction and persistence tests |
| Rich text / drafts / revision restore / attachments / metadata / multilingual editing | Partial | Native rich text, draft persistence, revision restore and metadata drafted; attachment and multilingual IME tests remain |
| Search and archive performance | Drafted basic implementation | Benchmark thousands of entries; improve indexing and paging |
| Full portable encrypted backup and restoration | Partial, release-blocking | Text snapshot codec and SAF integration drafted; fresh-device round trip, integrity, corruption, interruption, resource limits, streaming media and revision support |
| Two living environments | Early procedural implementation | Visual refinement, asset licensing, screenshot and performance review |
| Shared-element transitions | Drafted for entry previews | Forward/reverse/interruption recordings; other transitions remain open |
| Choreography and springs | Drafted press spring, basic route motion | Authentication sequence, motion design, reference review, reduced motion |
| Accessibility | Partial | Screen reader, font scale, touch targets, contrast, RTL, keyboard insets |
| Offline operation | No network permission in manifest | Airplane-mode runtime test |
| APK / signing / release | CI configured | Passing build, lint, instrumentation, artifact, signing setup and security review |

The complete detailed criteria are in `PRODUCT_SPEC.md`, sections 19 and 23. All unchecked items remain mandatory within the same product mission.
