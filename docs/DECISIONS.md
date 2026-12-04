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
