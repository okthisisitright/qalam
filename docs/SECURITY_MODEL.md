# Security model — draft, unverified

Qalam's decoy is concealment, not an authentication factor. The launcher activity is the only exported application component; it opens the public demo by default. Android screenshot protection is enabled on the activity and ordinary cloud and device-transfer backups are excluded in the manifest/resources.

The draft vault uses SQLCipher-backed Room and a cryptographically random 256-bit database key. A salted PBKDF2-HMAC-SHA256-derived key (600,000 iterations, to be device-benchmarked) wraps the database key using platform AES-GCM. An Android Keystore AES-GCM key seals that envelope again. No plaintext password or database key is written by the application. The password is transient; managed-runtime copies cannot be guaranteed erased. The app clears UI state immediately on lock and serializes database closure behind queued writes. These are intended properties, not a verified security assertion.

Open issues before release:

- Evaluate vetted Argon2id implementation and versioned KDF parameters.
- Measure password derivation latency, lifecycle race conditions, process death, interruption and data loss paths on devices. The newest persistent retry delay stores the failure count and bounded wall-clock deadline; a manipulated device clock is a limitation.
- Make initialization transactional and create a recovery path for orphaned database or Keystore invalidation.
- Verify actual database bytes, exported component boundaries, recent-app previews, logs and Android backup exclusions using instrumentation.
- Implement biometric unlock with appropriate key authorization and encrypted attachment handling. The password rotation source rewraps the existing database key; verify it against real devices and interrupted metadata writes. Expand and verify the bounded, device-independent development backup format; see `BACKUP_FORMAT.md`.
- Support sensitive input IME settings and clear clipboard behavior; inspect memory and log exposure.
- No claims of protection from a compromised device, malicious keyboard or already-unlocked session.

Do not store personal journal data in this build. No security audit, penetration testing or portability test has been completed.
