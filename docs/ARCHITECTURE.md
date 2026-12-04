# Native architecture

Qalam is a Kotlin Android app with Compose screens, an Android `EditText` for IME-aware rich editing, and no network permission. It supports Android 10 and newer.

| Component | Responsibility |
|---|---|
| `MainActivity` | System insets, window privacy, lifecycle lock, document pickers and biometric prompt |
| `Entrance` and `JournalModel` | Monotonic concealed entrance, central authenticated session, StateFlow, autosave coordination and backup orchestration |
| `PrivateNavigation` | Session-scoped Compose AnimatedContent host with shared-bounds transitions. The model authorizes every destination and handles Back. |
| `AuthAttempts` | Preference DataStore storing only bounded retry metadata, migrated from the original preferences |
| `Vault` | Password envelope, Android Keystore, SQLCipher database opening, password rotation and biometric key authorization |
| `Entries` | Typed encrypted Room persistence, bounded previews, date projections, revisions and transactional updates |
| `VaultMedia` | Encrypted chunked media and sampled previews cached for the authenticated session |
| `RichEditor` | Native selection and IME, versioned spans, undo/redo and writing preferences |
| `StreamingBackup` | Authenticated portable snapshots, versioned record codec and transactionally staged restore |

Every cold launch starts at the decoy. Only the model can establish a database session. Lock drops all private Compose state immediately and cancels authentication and rendering work. Database closure waits for accepted writes and cancelled Room readers, including media observers and archive queries. No private navigation stack is restored from Android activity state. File-picker handoffs require a fresh unlock for operations that read or write private data.

Journal dates are ISO local calendar dates and remain independent of timestamp offsets. Entries and attachments use UUIDs. The editor writes on a short debounce with a maximum interval during continuous typing, and flushes accepted edits on navigation and lock. Writes and closure can finish if activity destruction clears the ViewModel. When storage rejects a write, the editor retains it for retry while unlocked.

Room migrations are additive from schema 1 through 7, including the optional cover-photo reference and entry kind. Backups preserve UUID relationships. Recent and anniversary lists are bounded in SQL, calendar month markers are grouped counts, and day and archive views request bounded previews. Search matches encrypted SQL records using substring predicates. The archive expands its result limit on demand, and a full-text index remains a possible optimization if measurement warrants it.

Native editor input remains in the EditText until its encrypted checkpoint. A small dirty signal schedules a 520 ms trailing save with a 1.6 s maximum interval. Navigation and lock capture pending edits immediately. The immutable text and ranges are encoded off the UI thread under the ordered writer, and the existing revision transaction commits them to SQLCipher. Editor status uses its own observable state. Writing data is never stored in Android saved state.

Room schema 7 adds an optional entry kind. Old entries stay untyped and visible through their dates. New personal notes and gratitude entries are distinguished without moving any existing rows or changing their contents. Portable backups retain the kind and can still read earlier schemas.
