# Security model — draft, unverified

Qalam's decoy is concealment, not an authentication factor. The launcher activity is the only exported application component; it opens the public demo by default. Android screenshot protection is enabled on the activity and ordinary cloud and device-transfer backups are excluded in the manifest/resources.

The draft vault uses SQLCipher-backed Room and a cryptographically random 256-bit database key. A salted PBKDF2-HMAC-SHA256-derived key (600,000 iterations, to be device-benchmarked) wraps the database key using platform AES-GCM. An Android Keystore AES-GCM key seals that envelope again. No plaintext password or database key is written by the application. The password is transient; managed-runtime copies cannot be guaranteed erased. The app clears UI state immediately on lock and serializes database closure behind queued writes. These are intended properties, not a verified security assertion.

Open issues before release:

- Evaluate vetted Argon2id implementation and versioned KDF parameters.
- Measure password derivation latency, lifecycle race conditions, process death, interruption and data loss paths on devices. The newest persistent retry delay stores the failure count and bounded wall-clock deadline; a manipulated device clock is a limitation.
- Verify interrupted initialization: new setup persists its recoverable encrypted key envelope before opening the database. Pre-existing orphaned files are not reset automatically. Keystore loss requires an independent verified portable backup; there is no universal bypass or recovery password.
- Verify actual database bytes, exported component boundaries, recent-app previews, logs and Android backup exclusions using instrumentation.
- Biometric enrollment verifies the current password, then uses an AndroidX BiometricPrompt CryptoObject with an auth-per-use, strong-biometric Keystore AES-GCM key. Enrollment changes can invalidate that key without changing password access. Password rotation or explicit disable revokes biometric access. Physical-device validation remains required.
- Photos, artwork and imported sound live in SQLCipher pages; chunking bounds each media read and avoids plaintext files and thumbnail caches. Purging entries cascades through attachment records and chunks. Portable backups use Tink's segmented AEAD; see `BACKUP_FORMAT.md`.
- The native writing editor requests no personalized IME learning and declines clipboard copy/cut/share actions. Explicit plain-text entry export warns before selecting a destination and requires re-unlock after the picker. Inspect remaining IME and in-memory exposure on devices.
- No claims of protection from a compromised device, malicious keyboard or already-unlocked session.

Do not store irreplaceable journal data in the test build. Cross-vault portability with synthetic media has been tested; no independent security audit or physical-device certification is claimed.
