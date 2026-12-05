# Implementation decisions

| Decision | Reason | Status |
|---|---|---|
| Dedicated `qalam-product-development` branch | Preserve the user-supplied reference-only main branch; avoid an unreviewed design overwrite | Adopted |
| Kotlin, Compose, Room, maintained SQLCipher integration | Native Android responsiveness, typed persistence and actual encrypted storage | Build verified at earlier checkpoint |
| Decoy concealment independent from cryptography | Hidden interactions are not authentication or undetectability claims | Adopted |
| Device Keystore outer wrap and password-derived AES-GCM inner wrap | Keep a random database key separate from memorized credentials | Earlier cross-vault tests passed; security review pending |
| PBKDF2-HMAC-SHA256 development KDF | Standard platform implementation; avoid inventing cryptographic algorithms | Argon2id evaluation and device benchmarks pending |
| Native EditText + versioned ranges | Preserve IME, bidirectional input and cursor behavior while supporting persisted styling | Build verified; detailed editor tests pending |
| Bounded authenticated development backup | Implement independent-device migration for existing data without unsafe archive extraction | Earlier codec and cross-vault tests passed; complete streaming/media support pending |
| Mistbound folio direction with original art | Reference-driven editorial hierarchy, beautiful atmosphere and direct access to writing | Runtime design QA pending |
| Owner-controlled production signing | No private signing keys or secret passwords in source | Configured, gated NO-GO |

## Acceptance continuation

- Start from merged commit `6b62ae1` on `qalam-acceptance`. Preserve the supplied references and the existing environmental art and editorial direction.
- Keep the state machine responsible for authentication while Jetpack Navigation supplies an in-memory route host. Locks remove that host immediately and Back flushes through the model.
- Keep portable encryption compatible with existing v1 and v2 containers. Version the encrypted content schema for cover selections and validate references transactionally.
- Use a versioned Argon2id envelope for newly set vault passwords. Leave existing password envelopes readable and upgrade them on explicit rotation. Keep portable backup KDF parameters stable for interoperability.
- Separate short-window editing debounce from the maximum continuous-typing interval. Let accepted writes drain on activity teardown and surface storage failures in the editor.
- Keep the launcher name and icon ordinary. Use the supplied calligraphy and emblem exclusively inside the authenticated experience.
