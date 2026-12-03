# Native architecture

Qalam is a Kotlin Android application with a Compose presentation layer and a native Android `EditText` for IME-aware rich-document editing. The app declares no internet permission and has no account, backend or remote content dependency at runtime.

## Boundaries

| Component | Responsibility |
|---|---|
| `MainActivity` | Android lifecycle, screenshot protection, document pickers, Compose route presentation |
| `Entrance` | Clock-injected eight-tap activation state machine |
| `JournalModel` | Central session, StateFlow, routing, persistence coordination, lifecycle concealment, backup orchestration |
| `Vault` | Android Keystore, password envelope, database creation and unlocking, password rewrapping |
| `JournalDatabase` and `Entries` | SQLCipher-backed Room entries, automatic migrations, revisions and atomic restoration |
| `RichEditor` | Native selection/IME handling, versioned text-style ranges, local undo/redo |
| `BackupCodec` | Password-independent authenticated portable snapshot format with strict resource bounds |
| Compose palette, artwork, and transition helpers | Environment-specific visual design, spring feedback, choreographed private reveal, shared bounds |

The activity always enters the public demo after cold start. Only `JournalModel` can establish an authenticated database and private session. Locking immediately replaces private UI state and schedules encrypted database closure behind pending saves. File-picker operations deliberately return through the authentication boundary where needed. Private route identity does not constitute authorization on its own.

The journal stores Unicode body text separately from formatting metadata, preserving search and editable text. User-selected calendar dates remain local dates rather than conversion-sensitive timestamps. Entities have stable UUIDs. Database migrations are additive; no destructive migration fallback is enabled. Revision snapshots use content-change and time thresholds rather than one revision per keystroke. Portable export includes current entry records, formatting, metadata, revisions, and supported appearance settings in a versioned encrypted payload.

## Known architecture work

The current implementation is intentionally bounded and requires further hardening. It uses shared preferences for non-sensitive appearance and rate metadata, but the production plan calls for DataStore. It does not yet include media storage, imported environment assets, streaming backup, ambient audio, biometric key authorization, scalable database paging or a complete recovery strategy. Compose navigation is a centralized state-driven implementation rather than the requested full Jetpack Navigation integration. These remain release acceptance items.
