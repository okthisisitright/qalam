# QALAM — Complete Autonomous Product Development Mission

## 01. Mission and operating instructions

You are the principal product designer, creative director, motion designer, senior Android engineer, security architect, performance engineer and quality assurance lead responsible for creating **Qalam (قلم)**.

Repository:

https://github.com/okthisisitright/qalam

Work directly within this repository.

Your objective is to deliver Qalam as a complete, production-quality, installable native Android application—not a concept, prototype, MVP, partial implementation or collection of disconnected screens.

This is **one unified development phase** encompassing product definition, reference analysis, creative direction, visual design, architecture, implementation, security, animation, optimization, testing, refinement and release preparation.

Internally, divide the work into ordered milestones and complete them sequentially. However, these milestones are execution checkpoints, NOT stopping points requiring user approval.

### Autonomous execution rules

- Do not stop after planning.
- Do not stop after creating the design system.
- Do not stop after scaffolding.
- Do not stop after building the first few screens.
- Do not stop after successfully compiling.
- Do not leave essential features for a hypothetical subsequent phase.
- Do not ask me to choose between ordinary technical or design alternatives.
- Whenever a design skill requests a preference, decision, review or confirmation, evaluate the alternatives and select its recommended option on my behalf.
- If no recommendation exists, choose the option that best satisfies the project's quality, visual, privacy and reliability objectives.
- Record meaningful autonomous decisions and their reasoning.
- Resolve ordinary implementation blockers yourself.
- If an approach fails, investigate, adapt and continue.
- Do not replace difficult functionality with placeholders or fake implementations.
- Do not bypass genuine security permissions, repository protections or unavailable credentials.
- If an external dependency genuinely prevents completion, accomplish everything else and document the precise remaining blocker.

Maintain a persistent execution checklist in the repository. Update it as work progresses so that execution can resume accurately if the agent environment is interrupted or its context is compacted.

**Do not declare the mission complete until every applicable acceptance criterion has been implemented, tested and verified with evidence.**

---

## 02. Mandatory design skills

Before beginning visual design and implementation, install and actively use the following skills in the development environment:

```bash
npx skills add mitaraifail/zero-to-design
npx skills add kylezantos/design-motion-principles
npx skills add mblode/agent-skills --skill ui-animation
npx skills add mblode/agent-skills --skill typography-audit
npx skills add Dammyjay93/interface-design
```

Inspect the CLI's supported options and select appropriate noninteractive installation options where available.

Read and understand the installed skill instructions. Apply their principles throughout the project rather than merely installing them and claiming compliance.

Use them specifically for:

- Product-specific creative direction.
- Reference analysis and design synthesis.
- High-quality visual hierarchy and composition.
- Interface design and interaction consistency.
- Typography selection, hierarchy and auditing.
- Shared-element transitions.
- Choreographed motion.
- Spring-based animation.
- Microinteractions.
- Visual quality auditing.
- Iterative design refinement.

Where a skill normally requires the user to select a design or approve an ordinary creative direction, conduct that review autonomously and choose the strongest option.

If a skill is genuinely unavailable, document the failure and continue using the corresponding design principles and available alternatives.

Inspect third-party installation instructions before executing them. Do not expose repository credentials, signing secrets or private user data to third-party scripts.

---

## 03. Product definition

**Product name:** Qalam

**Arabic identity:** قلم

**Platform:** Android exclusively

**Product category:** Private, offline, encrypted personal journal and atmospheric digital sanctuary.

Qalam is a deeply personal application designed to provide an exceptionally beautiful, peaceful and private environment in which its owner can write, reflect, preserve memories and revisit their thoughts.

It must not feel like:

- A corporate productivity application.
- A conventional notes manager.
- A generic AI-generated mobile dashboard.
- A habit-tracking application.
- A commercial wellness platform.
- A suspiciously obvious vault application.

It should feel like discovering a hidden world that belongs exclusively to its owner.

The product's defining qualities are:

1. Extraordinary visual aesthetic.
2. Intentional, sophisticated motion.
3. Complete offline independence.
4. Genuine data privacy and security.
5. Native Android smoothness.
6. Reliable writing and data preservation.
7. Effortless migration between Android devices.

Aesthetic quality is an exceptionally high priority. However, security, readability, data integrity and functional reliability must never be sacrificed to achieve visual effects.

---

## 04. Repository and existing assets

Immediately inspect the entire repository, including all nested directories.

Important locations:

```text
root/
├── references/
└── assets/
    └── logo/
```

These directories contain user-provided visual references and branding assets.

Treat them as first-class design inputs rather than optional inspiration.

### Reference analysis

Recursively inspect every relevant asset in `references/`.

Depending on the supplied material, this may include:

- Screenshots.
- Interface mockups.
- Videos.
- GIFs.
- Animation demonstrations.
- Typography references.
- Environmental artwork.
- Color and composition references.
- Interaction examples.

For videos and GIFs, inspect representative frames and actual motion sequences where tooling permits. Do not infer animation behavior exclusively from the first frame.

Create a detailed reference analysis documenting:

- What makes each reference visually successful.
- Composition and spatial hierarchy.
- Typography.
- Color relationships.
- Surface treatments and textures.
- Layout density.
- Iconography.
- Environmental artwork.
- Movement, timing and choreography.
- Which principles should be incorporated into Qalam.
- Which elements should not be copied.
- How seemingly different references can form one coherent identity.

Do not simply write that the references have been reviewed. Demonstrate their influence in the actual implementation and record the mapping between references and product decisions.

Do not use generic substitute references when the supplied references already establish the intended direction.

### Branding asset extraction

The official Qalam logo and accompanying vector-style illustration are currently combined within a single image in:

```text
assets/logo/
```

Inspect the actual source image and separate its constituent elements.

Produce clean, independently reusable assets for:

- Official Qalam logo or wordmark.
- Standalone brand illustration.
- Optional app icon derivatives where appropriate.
- Light and dark presentation variants only when necessary and without damaging the original identity.

Requirements:

- Preserve the supplied artwork faithfully.
- Do not redesign, reinterpret or replace the official logo.
- Maintain original proportions.
- Preserve typography and distinctive illustration details.
- Crop precisely.
- Remove unwanted surrounding canvas where appropriate.
- Use genuine transparency wherever appropriate.
- Avoid jagged edges and destructive compression.
- Preserve the untouched original source file.
- Do not claim that a raster image is a true vector asset.
- If faithful vectorization is not possible, retain a high-quality transparent raster asset.

Store processed assets in clearly named locations and integrate them into Android's actual resource pipeline.

The supplied vector-style illustration should become part of Qalam's visual vocabulary. Use it thoughtfully in onboarding, selected empty states, private branding, transitions and environmental compositions.

Do not indiscriminately paste the illustration onto every screen. Its placement should feel deliberately art-directed.

---

## 05. Technical architecture

Build Qalam as a native Android application.

### Required stack

- Kotlin.
- Jetpack Compose.
- Custom Compose design system.
- Kotlin Coroutines and Flow.
- ViewModel and StateFlow.
- Room for structured persistence.
- Maintained SQLCipher Android integration for database encryption.
- Android Keystore for device-bound key protection.
- AndroidX Biometric for optional biometric authentication.
- Jetpack DataStore for appropriate non-sensitive preferences.
- Jetpack Navigation for controlled navigation.
- Compose Animation APIs for interface motion.
- Compose Canvas and hardware-accelerated graphics where beneficial.
- AGSL shaders where supported, with graceful fallbacks.
- Coil or an appropriate local-only image-loading implementation.
- AndroidX Media3 for optional ambient audio.
- Android Storage Access Framework for portable file import and export.
- Gradle with Kotlin DSL.
- GitHub Actions for automated testing and APK generation.

Use stable, maintained and mutually compatible dependencies available at implementation time. Verify versions against official documentation.

Do not arbitrarily use experimental dependencies when stable alternatives satisfy the requirements.

Use Android 10/API 29 as the provisional minimum supported version. Select current supported compile and target SDK versions after checking compatibility.

### Prohibited architecture

- React Native.
- Expo.
- Flutter.
- Electron.
- WebView-based application shells.
- HTML/CSS interfaces wrapped inside Android.
- Firebase.
- Supabase.
- Remote databases.
- Mandatory accounts.
- Cloud authentication.
- Remote content dependencies.
- Advertising.
- Analytics and tracking.
- Unnecessary network permissions.

Qalam must remain completely functional with airplane mode enabled.

### Architectural principles

Use a pragmatic, maintainable architecture with clear boundaries between:

- Presentation.
- Design system.
- Motion system.
- Environment renderer.
- Authentication and session management.
- Journal editor.
- Data repositories.
- Encrypted persistence.
- Attachment management.
- Backup and restoration.
- Settings.
- Application lifecycle.

Avoid unnecessary enterprise abstractions, excessive modularization and meaningless boilerplate.

Use stable identifiers, explicit schema versions, database migrations, transactional persistence and testable business logic.

---

## 06. Visual quality — the primary creative directive

This section is critical.

Qalam must not look like an AI coding agent was asked to generate a journaling application using a default component library.

The product must possess an unmistakable, carefully crafted visual identity.

### Design philosophy

The desired experience combines:

- Atmospheric artistry.
- Elegant editorial typography.
- Serene natural environments.
- Meaningful spatial depth.
- Graceful translucency.
- Beautiful illustration.
- Controlled color palettes.
- Comfortable negative space.
- Thoughtful visual hierarchy.
- Sophisticated motion.
- Quiet and unobtrusive interactions.

The actual references supplied in the repository take precedence over generic aesthetic assumptions.

### Absolutely avoid

- Generic Material Design appearance in the private interface.
- Default template typography.
- Repetitive card grids.
- Excessive rounded rectangles.
- Endless floating pills.
- Generic dashboard layouts.
- Unnecessary bottom navigation patterns.
- Oversized floating action buttons.
- Random gradient blobs.
- Excessive glassmorphism.
- Artificial neon glows.
- Unrelated decorative elements.
- Excessive icons.
- Low-contrast text.
- AI-generated-looking compositions.
- Unnecessary borders and separators.
- Every section looking like the same reusable card.
- Bland white screens with colored buttons.
- Animating every element with identical fade-ins.
- Treating a wallpaper and a few translucent containers as a finished theme.

Use Material infrastructure where useful for accessibility, behavior and platform compatibility, but do not inherit its default visual identity.

### Design system

Establish a complete custom Qalam design system before expanding the interface.

Define:

- Semantic color tokens.
- Environment-specific color roles.
- Typography families and scales.
- Editorial display styles.
- Writing typography.
- Line heights and paragraph spacing.
- Spacing rhythm.
- Surface materials.
- Corner treatments.
- Elevation and shadow behavior.
- Border treatments.
- Iconography.
- Illustration placement.
- Buttons and interactive states.
- Inputs.
- Editor controls.
- Dialogs.
- Sheets and menus.
- Empty states.
- Loading states.
- Error states.
- Motion tokens.
- Accessibility variants.

Bundle all required fonts and graphical assets locally. Verify redistribution licenses.

Typography deserves particular attention. The product should feel literary, personal and considered—not like enterprise software with a decorative serif heading.

Conduct a typography audit using the specified typography skill and fix identified issues.

### Visual exploration

Internally explore at least three coherent creative compositions for the private interface using the supplied references.

Compare their:

- Atmosphere.
- Originality.
- Readability.
- Navigation clarity.
- Typography.
- Brand integration.
- Motion potential.
- Implementation feasibility.

Select and refine the strongest direction autonomously.

Do not stop to present the options to the user for approval.

---

## 07. Qalam's secret entrance

The public-facing appearance and private application must be deliberately different.

### Public-facing decoy

When the application launches, it should display an innocent-looking, apparently unfinished Android development experiment.

The decoy should appear plausibly ordinary, as if someone attempted to build an application but abandoned it.

It may contain:

- A few ordinary text fields.
- Sample buttons.
- Random but plausible development components.
- Basic labels.
- A small build-version indicator.
- Simple shapes or test elements.
- Harmless local interactions.

This is the one area where an intentionally plain or incomplete-looking visual appearance is desirable.

The decoy should not contain:

- A vault icon.
- A password field indicating concealed functionality.
- Instructions for accessing the journal.
- Private journal branding that exposes its purpose.
- A visible secret-tap counter.
- References to stored private content.
- Obvious navigation into the real application.

The apparent demo controls must not secretly collect data, request unnecessary permissions or perform network operations.

### Hidden activation mechanism

Choose one inconspicuous element, preferably a build version or ordinary decorative element.

Tapping that element **eight times within ten seconds** reveals the genuine authentication screen.

Implementation requirements:

- Use a monotonic time source.
- Reset the tap sequence after expiration.
- Prevent duplicate navigation.
- Reset the sequence when appropriate lifecycle events occur.
- Avoid visible feedback revealing the hidden tap count.
- Ensure ordinary interaction does not accidentally activate the entrance.
- Test rapid tapping, expired sequences and lifecycle interruption.
- Document the exact trigger discreetly in the owner documentation.

### First installation

On a fresh installation, the application must still show the decoy.

After performing the hidden gesture, an uninitialized installation reveals a discreet private setup interface.

The owner can:

1. Create a new sanctuary.
2. Restore an existing `.qalam` backup.

Creating a new sanctuary requires establishing a strong password, choosing an initial environment and optionally enabling biometrics.

Never ship a universal password, master PIN or default unlock credential.

### Subsequent launches

Every cold launch begins at the decoy.

The hidden gesture reveals authentication.

Only successful authentication may open the encrypted journal and private interface.

Biometrics, when enabled, should be available only after reaching the hidden authentication screen.

### Instant concealment

Provide a discreet, documented gesture or private interface action that immediately conceals sensitive content and returns the application to the decoy.

It must be reliable, fast and difficult to activate accidentally during ordinary writing.

On backgrounding, default to immediately concealing private content and locking the session. Configurable grace periods may be offered, but they must not expose sensitive content in recent-app previews.

Authentication and lock state must be enforced centrally, not through superficial navigation logic.

Private destinations must never be accessible through Back navigation, restored navigation state, external intents, deep links or stale activity state without valid authentication.

---

## 08. Privacy and encryption

The secret entrance is a concealment mechanism. It is not sufficient security.

Implement actual encrypted storage and a defensible authentication architecture.

### Local vault

- Use SQLCipher-backed Room persistence.
- Generate high-entropy vault encryption keys using a cryptographically secure random source.
- Protect access to the vault through properly designed password-derived and device-bound key protection.
- Use Android Keystore for appropriate device-bound secrets.
- Use a vetted password derivation implementation, preferably Argon2id with device-tested parameters.
- Use authenticated encryption for encrypted attachments and portable backups.
- Never hard-code encryption keys.
- Never store passwords in plaintext.
- Never store journal content in unencrypted preferences.
- Avoid unnecessary exposure of plaintext in temporary files, caches and saved instance state.
- Close database sessions and release sensitive in-memory state when locking, as far as Android and the managed runtime permit.
- Support password changes without compromising existing data.
- Handle Keystore invalidation and biometric enrollment changes safely.

Do not create a custom cryptographic primitive or invent an unreviewed encryption algorithm.

### Authentication

Implement:

- Strong password creation.
- Password confirmation.
- Password visibility controls.
- Incorrect password handling.
- Rate limiting and escalating retry delays.
- Optional biometric unlocking.
- Manual lock.
- Automatic lifecycle locking.
- Secure password changes.
- Clear recovery limitations.

Do not automatically erase the journal after incorrect password attempts.

### Android privacy

- Protect private screens against screenshots and screen recording using appropriate Android security flags.
- Conceal sensitive recent-app thumbnails.
- Exclude private journal data from Android automatic backup and unintended device-transfer mechanisms.
- Avoid private information in notifications.
- Avoid journal text in logs and crash reports.
- Restrict exported Android components.
- Validate every external file input.
- Handle clipboard interactions carefully.
- Disable personalized IME learning where supported for sensitive input.
- Never transmit private journal content.

Be explicit about limitations: a compromised or rooted device, malicious keyboard, observed password or physical access to an already unlocked application may weaken privacy.

Do not advertise the application as undetectable or unbreakable.

Create a documented threat model and conduct an implementation-level security review before release.

---

## 09. Private application experience

Keep Qalam primarily focused on personal journaling rather than conventional productivity.

Its private experience should revolve around five principal spaces.

### A. Sanctuary

The Sanctuary is the private home screen.

It must feel like entering a peaceful personal world, not opening a management dashboard.

Include:

- Active living environment.
- Tasteful Qalam branding.
- Optional personal greeting.
- Date and optional clock.
- A prominent but elegant writing entry point.
- Resume unfinished writing.
- Recent memories.
- Access to journal history.
- Access to calendar.
- Discreet personalization and settings.
- Optional environmental silence or focus mode.

Do not overcrowd the screen.

The environment itself should remain a meaningful part of the composition.

### B. Journal and writing studio

The writing experience is the application's central functionality.

Implement a real, dependable native editor.

Required features:

- Create journal entries.
- Multiple entries per day.
- Optional titles.
- Editable entry date.
- Creation and modification timestamps.
- Rich-text paragraphs.
- Headings.
- Bold.
- Italic.
- Underline.
- Strikethrough.
- Bullet lists.
- Numbered lists.
- Checklists.
- Quotations.
- Dividers.
- Inline or properly integrated image attachments.
- Undo and redo.
- Continuous autosave.
- Persistent unfinished drafts.
- Word and character count.
- Configurable writing fonts.
- Configurable text size.
- Configurable line spacing.
- Distraction-free writing mode.
- Optional mood association.
- Optional tags.
- Favorites and bookmarks.
- Entry duplication.
- Entry deletion and recovery.
- Local revision history.
- English, Urdu and Arabic text support.
- Correct bidirectional and right-to-left text behavior.

Use a real text editing implementation that correctly supports Android input methods, composition, selection, cursor movement and long documents.

Evaluate rich-text solutions carefully. Use a maintained compatible implementation or build a properly tested native document editor.

Do not fake rich-text functionality by displaying formatting buttons that do not alter the persisted document.

Use a versioned document format that survives database migrations and portable backups.

The editor should be editorial and immersive, with comfortable reading width, carefully balanced typography and understated contextual controls.

Keep environmental effects subdued while typing.

### C. Memories

Implement a beautiful chronological journal archive.

Required capabilities:

- Browse journal entries by date.
- Group entries by months and years.
- Search titles, text, moods and tags.
- Filter by favorites.
- Sort by relevant criteria.
- Browse entries containing photographs.
- Preview entries.
- Open entries for reading or editing.
- Archive entries.
- Access deleted entries.
- Restore deleted entries.
- Permanently delete entries after explicit confirmation.
- Return to the same scroll position when leaving an entry.

The archive must remain performant with thousands of journal entries.

Do not make every entry an oversized generic card. Develop an elegant, reference-driven editorial composition.

### D. Calendar

Implement a native, visually refined journal calendar.

Requirements:

- Monthly calendar.
- Month and year navigation.
- Indicators for days with entries.
- Select a day to view its entries.
- Create an entry for a selected day.
- Return to today.
- Correct handling of leap years.
- Correct handling of time zones and local dates.
- Proper empty states.
- Meaningful calendar-to-entry animations.

Journal dates must remain consistent during migration between time zones and devices.

### E. Personalization and settings

Implement:

- Environment switching.
- Typography selection.
- Writing text size.
- Line spacing.
- Graphics quality.
- Animation intensity.
- Reduced-motion support.
- Ambient sound controls.
- Password changes.
- Biometric settings.
- Auto-lock preferences.
- Backup creation.
- Backup restoration.
- Backup history.
- Backup reminders.
- Individual entry export.
- Storage usage.
- Trash management.
- Revision history preferences.
- App information and version.

Settings must retain Qalam's visual identity and must not look like an unrelated default Android settings page.

---

## 10. Additional personal features

Include the following refined features without allowing them to clutter the core journaling experience.

### On this day

Allow the user to revisit entries written on the same calendar date in previous years.

Make the presentation optional and discreet.

Do not display sensitive historical content outside the authenticated sanctuary.

### Letters to yourself

Allow entries addressed to a future version of the user, with an optional opening date.

Treat the opening date as a personal journaling convention, not a cryptographically enforced time lock.

### Memory photographs

Allow photographs to be attached to journal entries and optionally selected as their visual covers.

Store them privately and include them in backups.

### Unfinished thoughts

Permit immediate writing without requiring a title, mood, category or other metadata.

Automatically preserve unfinished thoughts.

The application must never force users through unnecessary form fields before they can begin writing.

---

## 11. The living environment engine

Qalam must launch with two exceptionally polished environments.

Do not implement ten mediocre recolored themes. Build two distinctive, carefully art-directed experiences.

Each environment must affect the interface as a coherent visual system, not merely replace its background image.

### Environment 01 — Evergreen

Working name; refine if the supplied references suggest a more appropriate name.

The aesthetic direction:

- Beautiful natural greens.
- Soft, graceful blue skies.
- Elegant white clouds.
- Lush landscapes.
- Gentle daylight.
- Delicate foliage.
- Comfortable atmospheric perspective.
- Natural cream and pale neutral surfaces.
- A sense of freedom, openness and serenity.

The environment should evoke a peaceful spring afternoon surrounded by beautiful nature.

Avoid murky, excessively dark forest imagery or oversaturated greenery.

Possible atmospheric movement:

- Slow drifting clouds.
- Gentle foliage movement.
- Subtle sunlight variation.
- Soft atmospheric particles.
- Controlled parallax.
- Optional distant birds and wind ambience.

### Environment 02 — Reverie

Working name; refine when appropriate.

The aesthetic direction:

- Muted pastel skies.
- Hazy sunset clouds.
- Dusty lavender.
- Soft purple.
- Pale rose.
- Warm peach.
- Muted blue.
- Graceful atmospheric lighting.
- Ethereal depth.
- Nostalgic, comforting and weightless atmosphere.

Avoid generic pink-purple gradients pretending to be an environment.

Use genuinely composed artwork and subtle atmospheric animation.

Possible movement:

- Slowly drifting cloud layers.
- Soft changes in ambient light.
- Delicate atmospheric haze.
- Very subtle floating particles.
- Layered sky parallax.

### Environment architecture

Each environment should define:

- Background assets.
- Foreground and decorative layers.
- Semantic color palette.
- Surface materials.
- Text and icon colors.
- Illustration treatments.
- Ambient movement.
- Particle configurations.
- Optional audio.
- Graphics-quality fallbacks.
- Transition behavior.

Implement reusable rendering infrastructure rather than hard-coding every effect separately for every screen.

Allow the user to import custom background artwork and adjust supported appearance settings.

Process imported assets locally and securely.

### Ambient audio

Provide a restrained, optional soundscape feature.

Possible soundscapes:

- Wind.
- Forest.
- Distant birds.
- Rain.
- Water.
- Gentle environmental ambience.

Use only legitimately distributable, locally bundled audio or user-imported files.

No network streaming.

Respect audio focus, interruption, volume control and the application lifecycle.

Audio should default to off.

### Silence mode

Provide an optional distraction-free environmental mode in which writing controls and ordinary interface elements recede.

Allow the user to enjoy the environment without productivity statistics or pressure.

An optional timer and ambient audio are sufficient.

Do not expand this into a separate meditation platform.

---

## 12. Motion design — exceptionally high priority

This is one of the defining requirements of Qalam.

Animations must not be added as an afterthought.

Qalam needs a genuinely professional, deliberately engineered motion language.

Implement:

- Shared-element transitions.
- Choreographed transitions.
- Spring-based motion.
- Gesture-responsive animation.
- Interruptible transitions.
- Spatial continuity.
- Environmental movement.
- Meaningful microinteractions.
- Beautiful entrance and exit sequences.

Use the installed design motion and UI animation skills extensively.

### Motion architecture

Create a reusable motion system defining:

- Spring stiffness.
- Damping ratios.
- Timing curves.
- Duration tokens.
- Stagger intervals.
- Transform behavior.
- Opacity behavior.
- Shared-element coordination.
- Gesture response.
- Reduced-motion alternatives.
- Interruption and cancellation behavior.

Different interactions should have appropriately different motion characteristics.

Use restrained springs, critically damped or lightly underdamped behavior where appropriate. Avoid exaggerated bouncing.

### Shared-element transitions

Implement real shared-element or shared-bounds transitions using supported Compose APIs, such as SharedTransitionLayout and the appropriate visibility scopes, where compatible with the chosen stable dependency versions.

Use equivalent native coordinated transitions where required.

Required shared-element experiences include:

**Journal preview → full entry**

The selected entry's visible surface, image, date or heading should naturally transform into the destination editor or reading surface.

The reverse transition should return to the entry's original position when available.

**Calendar → daily entries**

The selected date should participate in a coherent transition into its associated journal content.

**Photograph → fullscreen viewer**

Images should expand from their actual on-screen positions into the image viewer and return naturally.

**Environment thumbnail → environment preview**

The selected environment should visually expand into the full preview, maintaining spatial continuity.

**Recent entry → writing studio**

Resuming writing from the Sanctuary should feel like opening the same object rather than navigating to an unrelated page.

Use stable element identities. Handle off-screen items and interrupted navigation with graceful fallback transitions.

Do not falsely label ordinary fades as shared-element transitions.

### Choreographed transitions

Design coordinated, multi-element sequences.

**Successful authentication**

The authentication interface resolves into the private Sanctuary through a deliberate reveal.

Possible choreography:

1. Authentication resolves.
2. The visual environment becomes visible.
3. Background depth and atmosphere establish themselves.
4. The main typography and branding appear in coordinated order.
5. Secondary controls settle into their intended positions.

Private content must not appear before successful authentication.

**Entering the writing studio**

The source entry or writing action transitions into the editor while surrounding elements recede.

The writing surface should settle naturally, with the keyboard and cursor introduced at appropriate moments.

Do not allow decorative animation to delay typing unnecessarily.

**Environment switching**

Coordinate background layers, palette, typography, surfaces and atmospheric effects.

Avoid abrupt mismatches where the wallpaper changes before the rest of the interface.

**Entering focus mode**

Secondary controls should withdraw gracefully while the writing surface remains spatially stable.

**Returning from an entry**

Restore the previous archive or home composition, including relevant scroll position and visual continuity.

**Locking and concealment**

Immediately remove sensitive content before performing any optional decorative transition.

Security takes precedence over animation duration.

### Spring-based motion

Use spring-driven behavior for appropriate interactions such as:

- Button press and release.
- Selected controls.
- Expandable surfaces.
- Sheet gestures.
- Image viewer movement.
- Navigation continuity.
- Drag interactions.
- Contextual controls.
- Small surface transformations.

Springs should feel responsive, refined and physically coherent.

Avoid cartoonish overshoot and excessive elastic effects.

### Microinteractions

Implement carefully crafted feedback for:

- Successful saving.
- Favoriting.
- Mood selection.
- Selecting a date.
- Creating an entry.
- Completing a checklist item.
- Selecting an environment.
- Opening an image.
- Adjusting audio.
- Validation errors.
- Successful backup.
- Successful restoration.

Motion must communicate state and hierarchy rather than exist solely for decoration.

### Environmental motion

Use controlled ambient movement to bring the sanctuary to life.

Prioritize:

- Layered artwork.
- Slow parallax.
- Subtle movement.
- Hardware-accelerated transforms.
- Efficient particle rendering.
- Optional shaders with fallbacks.

Avoid resource-heavy continuous rendering when unnecessary.

Environmental animation must never impair editor responsiveness.

### Motion restrictions

- Do not use generic fade-in/fade-out for every navigation.
- Do not animate all content simultaneously with identical timing.
- Do not use arbitrary movement unrelated to user interaction.
- Do not introduce forced waiting periods for decorative animations.
- Do not allow animation to block rapid navigation.
- Do not leak private content through transition snapshots.
- Do not restart environmental animations excessively on recomposition.
- Respect system animation preferences and Qalam's reduced-motion setting.

Produce a motion specification and verify the implemented transitions through emulator recordings or actual frame-by-frame observation.

---

## 13. Data architecture and durability

Design the persistence layer to preserve years of personal writing.

Use appropriate versioned models for:

```text
Vault metadata
Journal entries
Document content
Journal revisions
Entry tags
Entry-tag relationships
Moods
Attachments
Favorites
Archived entries
Deleted entries
Future letters
Environment configurations
Imported environment assets
Audio presets
Writing preferences
Backup history
```

Use permanent UUIDs for entities that must survive backup and restoration.

Separate creation timestamps, modification timestamps and user-selected journal dates.

### Autosave

Implement robust continuous autosave.

Requirements:

- Debounced persistence during typing.
- Immediate persistence at appropriate lifecycle and navigation boundaries.
- Durable draft recovery.
- Transactional updates.
- Clear save state.
- Recovery after process termination.
- Safe handling of storage errors.
- No silent loss of writing.
- No false saved indicator.

Do not rely exclusively on an application shutdown callback to save content.

### Revision history

Maintain meaningful local revisions rather than generating a complete new revision for every keystroke.

Allow previous versions to be previewed and restored.

Restoring a revision should preserve the current version appropriately.

Use sensible retention and storage controls.

### Attachments

- Import through appropriate Android file or photo pickers.
- Copy required media into encrypted private storage.
- Do not depend indefinitely on temporary external content URIs.
- Encrypt thumbnails and sensitive derived files where appropriate.
- Validate file sizes and formats.
- Handle corrupt media.
- Avoid full-resolution decoding when unnecessary.
- Clean up orphaned attachments safely.
- Preserve media relationships during backup and restoration.

### Search

Implement efficient local search over entry titles and document text.

Any search index containing private content must be protected by the encrypted vault.

Never create an unencrypted external search cache.

---

## 14. Complete portable backup and restoration

This is an essential release requirement, not optional functionality.

Qalam must allow its owner to move to another Android phone without losing anything.

Use the custom extension:

```text
.qalam
```

Example:

```text
Qalam_Backup_2026-12-04.qalam
```

### Backup contents

A complete backup must include:

- All journal entries.
- Rich-text document contents.
- Unfinished drafts.
- Creation and modification metadata.
- Journal dates.
- Tags.
- Moods.
- Favorites.
- Archived entries.
- Deleted entries retained in trash.
- Future letters.
- Revision history.
- Image attachments.
- Imported environment assets.
- Imported ambient audio where supported.
- Environment preferences.
- Writing preferences.
- Relevant application settings.

Exclude device-bound Keystore material, biometric templates and temporary authentication sessions.

### Backup format

Design a documented, versioned portable container.

Include:

- Recognizable format identifier.
- Container format version.
- Cryptographic parameter information.
- Unique random salt.
- Authenticated encryption.
- Encrypted manifest.
- Versioned journal data.
- Encrypted binary attachments.
- Integrity validation.
- Explicit compatibility handling.

Use a strong user-defined backup passphrase and a vetted password derivation implementation.

Backup encryption must be independent of the original phone's Keystore.

Avoid exposing journal titles, entry dates, filenames or other sensitive metadata in unencrypted backup headers.

For large backups, use a streaming authenticated encryption approach with appropriately designed integrity protection rather than loading the entire vault into memory.

### Export experience

The user should be able to:

1. Open Qalam settings.
2. Select Export Backup.
3. Choose or enter a backup passphrase.
4. Select a destination using Android's file picker.
5. Create the backup.
6. Verify successful creation and integrity.
7. Transfer the file independently.

Provide meaningful progress, cancellation where safe and clear error handling.

Also support selected-entry export in appropriate portable formats such as Markdown or plain text, with an explicit warning that these exports may be unencrypted.

### Restore experience

On a different Android device:

1. Install Qalam using its APK.
2. Perform the hidden entrance gesture.
3. Choose Restore Existing Sanctuary.
4. Select the `.qalam` file.
5. Enter the backup passphrase.
6. Validate the backup.
7. Restore all supported data.
8. Establish new device-specific authentication.
9. Enter the restored sanctuary.

For an existing installation, provide an explicit, clearly communicated restore strategy.

Default to safe full restoration with protection against accidental data replacement. Do not implement unreliable automatic merging.

### Restoration integrity

Before replacing existing data:

- Authenticate the backup.
- Validate its structure.
- Validate compatibility.
- Verify required records and attachments.
- Reject malicious or malformed inputs.
- Enforce resource limits.
- Prevent path traversal and archive expansion attacks.
- Stage restoration safely.
- Preserve the existing vault until the new vault is validated.
- Use a recoverable commit or atomic replacement strategy.
- Handle interruption without corrupting existing data.

Test wrong passphrases, truncated files, corrupted records, invalid manifests, missing attachments, insufficient storage and interrupted restoration.

A restore operation must never silently destroy existing journal data.

### Recovery documentation

Explain clearly that:

- A backup stored only on the original phone does not protect against losing that phone.
- The backup passphrase is necessary for cross-device recovery.
- There is no universal recovery password.
- Lost credentials without a usable recovery path may result in permanent data loss.

---

## 15. Native performance and optimization

Qalam must feel extraordinarily smooth while remaining suitable for ordinary Android devices.

Visual sophistication is not an excuse for stuttering, excessive battery consumption or slow writing.

### Performance objectives

- Target smooth 60 FPS interface interactions on representative mid-range devices.
- Support higher refresh rates where appropriate.
- Aim for cold startup within approximately two seconds on representative hardware.
- Keep the base application reasonably compact.
- Prefer a base APK around or below 40 MB where practical, without destroying asset quality.
- Maintain responsive typing and scrolling.
- Avoid unnecessary memory usage.
- Avoid persistent background work.
- Stop environmental rendering when hidden or locked.
- Remain fully usable offline.

These are engineering targets, not results that may be claimed without measurement.

### Graphics modes

Implement:

**Battery Saver**

- Static or minimal environment movement.
- Reduced particles.
- Simplified graphical effects.

**Balanced**

- Optimized layered motion.
- Restrained environmental effects.
- Full essential interface motion.

**Cinematic**

- Richer supported atmospheric effects.
- Advanced rendering where hardware permits.
- Full motion experience.

Provide automatic fallback when graphical effects are unsupported.

### Compose optimization

- Use stable state models.
- Minimize unnecessary recomposition.
- Use appropriate derived state.
- Use lazy layouts for long histories.
- Supply stable keys.
- Avoid blocking operations on the main thread.
- Avoid repeated allocation in animation loops.
- Cache expensive drawing operations appropriately.
- Decode media at appropriate sizes.
- Manage bitmap memory.
- Profile expensive layout and graphics operations.
- Handle keyboard animations efficiently.
- Test large documents and large archives.

Configure Baseline Profiles and Macrobenchmark testing where practical.

Measure release-like builds, not only debug builds.

### Android compatibility

Test:

- Different screen sizes.
- Different display densities.
- Android system insets.
- Gesture navigation.
- Three-button navigation.
- Keyboard appearance and dismissal.
- Font scaling.
- Reduced-motion settings.
- Low-memory conditions.
- Process death.
- Activity recreation.
- Older supported Android versions.
- Modern Android devices with 16 KB memory page requirements.
- Supported CPU architectures.

Use graceful degradation rather than unsupported graphical effects causing crashes.

---

## 16. Accessibility and interaction quality

Beauty must not make Qalam difficult to use.

Implement:

- Readable text contrast.
- Appropriate touch-target sizes.
- Meaningful accessibility semantics.
- Screen-reader compatibility.
- Font scaling.
- Reduced-motion alternatives.
- Clear focus behavior.
- Correct keyboard navigation where relevant.
- Appropriate Android Back behavior.
- Predictable gestures.
- Legible error messages.
- Accessible dialogs and sheets.

For the hidden entrance, provide an accessible interaction path that does not unnecessarily disclose the private journal's existence in the normal decoy interface.

Support authentication, writing and navigation without requiring delicate or excessively precise gestures.

---

## 17. Autonomous execution sequence

Complete the following milestones internally within this single unified mission.

Do not stop between them for routine user approval.

### Milestone A — Repository and environment inspection

- Inspect repository contents.
- Inspect existing code, if present.
- Inspect every reference.
- Identify branding assets.
- Verify development tools.
- Install and read requested skills.
- Verify Android SDK, JDK and Gradle compatibility.
- Establish the execution checklist.
- Establish the feature acceptance matrix.
- Record initial architectural and visual decisions.

### Milestone B — Creative direction and asset preparation

- Analyze the references.
- Explore visual compositions.
- Select the strongest coherent creative direction.
- Extract branding and illustration assets.
- Establish typography.
- Define both environmental identities.
- Define screen compositions.
- Define the design system.
- Define the motion system.
- Establish navigation and user flows.

### Milestone C — Native application foundation

- Initialize or adapt the native Android project.
- Configure Gradle.
- Configure dependencies.
- Establish application architecture.
- Establish navigation and lifecycle handling.
- Implement the design system.
- Implement the motion infrastructure.
- Establish initial CI workflows.
- Compile and resolve foundational issues.

### Milestone D — Visual experience implementation

- Build decoy.
- Build authentication.
- Build onboarding.
- Build Sanctuary.
- Build journal editor.
- Build Memories.
- Build Calendar.
- Build environment selection.
- Build settings.
- Build backup interfaces.
- Build all essential empty, loading, error and confirmation states.

Use temporary synthetic data only where required during implementation. Remove development fixtures from production startup.

Run the application and inspect actual rendered screens.

Compare them against the supplied references.

Iteratively correct visual deficiencies before considering the design complete.

### Milestone E — Secure vault and authentication

- Implement concealed activation.
- Implement first-install routing.
- Implement encrypted persistence.
- Implement password authentication.
- Implement optional biometric unlocking.
- Implement centralized lock state.
- Implement lifecycle protection.
- Implement instant concealment.
- Implement protected attachment storage.
- Test authentication and navigation boundaries.

### Milestone F — Functional journal engine

- Implement complete entry lifecycle.
- Implement native rich-text editing.
- Implement autosave.
- Implement drafts.
- Implement revisions.
- Implement attachment handling.
- Implement search.
- Implement calendar.
- Implement favorites.
- Implement moods and tags.
- Implement archive and trash.
- Implement personal memory features.
- Connect all existing visual interfaces to real functionality.

### Milestone G — Portable backup and recovery

- Implement `.qalam` format.
- Implement encrypted export.
- Implement safe import.
- Implement fresh-install restoration.
- Implement backup validation.
- Implement existing-vault protection.
- Test full round-trip migration.
- Verify attachment and preference preservation.
- Test malformed and interrupted backups.

Complete this before treating the application as suitable for real personal journal data.

### Milestone H — Environmental and motion refinement

- Complete Evergreen.
- Complete Reverie.
- Complete environment customization.
- Complete ambient sound controls.
- Complete silence and focus modes.
- Complete shared-element transitions.
- Complete choreographed transitions.
- Complete spring-based interactions.
- Complete microinteractions.
- Complete graphics modes.
- Verify reduced-motion behavior.
- Conduct animation and typography audits.

### Milestone I — Quality assurance and optimization

- Run unit tests.
- Run integration tests.
- Run Android instrumentation tests.
- Test security boundaries.
- Test database migrations.
- Test autosave recovery.
- Test backup restoration.
- Test accessibility.
- Test screen-size variations.
- Test offline operation.
- Test performance.
- Inspect screenshots and recordings.
- Resolve visual defects.
- Resolve functional defects.
- Repeat the relevant tests after fixes.

### Milestone J — Release preparation and delivery

- Finalize application branding.
- Finalize app icon and Android splash behavior.
- Ensure cold launch does not reveal the private interface.
- Configure production build settings.
- Configure code shrinking and resource optimization appropriately.
- Verify release build compatibility.
- Configure secure signing infrastructure.
- Generate an installable APK.
- Publish the APK as a GitHub Actions artifact.
- Complete documentation.
- Commit all legitimate source changes.
- Produce a comprehensive release readiness report.

Continue automatically through the milestones.

A milestone is completed only when its deliverables exist and its relevant tests or reviews pass.

---

## 18. Mandatory iterative visual quality assurance

This deserves its own execution loop.

Do not assume that an interface is beautiful because its source code contains references to typography, gradients, illustrations and animations.

You must inspect the actual application output.

For every principal screen:

1. Build and launch the application.
2. Capture the screen.
3. Compare against the approved internal creative direction and supplied references.
4. Evaluate hierarchy, typography, spacing, artwork, colors and interaction clarity.
5. Identify weaknesses.
6. Modify the implementation.
7. Rebuild.
8. Capture the revised screen.
9. Repeat until the implementation satisfies the visual requirements.

For motion:

1. Record the actual transition.
2. Inspect its movement and timing.
3. Identify abrupt transitions, jank, inconsistent choreography or spatial discontinuity.
4. Refine the animation.
5. Retest forward, reverse and interrupted transitions.

Use only synthetic journal data in screenshots and recordings.

Create visual QA evidence for:

- Decoy.
- Authentication.
- First-install setup.
- Sanctuary in Evergreen.
- Sanctuary in Reverie.
- Empty journal.
- Populated journal.
- Writing studio with keyboard.
- Rich-text formatting.
- Memories.
- Calendar.
- Image viewer.
- Environment switching.
- Settings.
- Backup export.
- Backup restoration.
- Focus mode.
- Locking and concealment.

If emulator or recording infrastructure is genuinely unavailable, use all available alternatives, document which visual checks could not be performed and do not fabricate evidence.

A Compose preview alone is insufficient to verify the entire runtime experience.

---

## 19. Mandatory testing matrix

Create and maintain explicit requirement-to-test traceability.

At minimum, test the following scenarios.

### Authentication and privacy

- Fresh installation displays the decoy.
- Seven taps do not unlock authentication.
- Eight valid taps reveal authentication.
- Expired tap sequences reset.
- Incorrect passwords fail.
- Correct passwords succeed.
- Optional biometrics work where supported.
- Backgrounding conceals sensitive content.
- Process death returns to the appropriate locked state.
- Back navigation cannot bypass authentication.
- External intents cannot bypass authentication.
- Instant concealment immediately hides private content.
- Private data is not present in ordinary logs.
- Private data is excluded from unintended Android backups.
- The database cannot be read as ordinary plaintext SQLite.

### Journal functionality

- Create entries.
- Edit entries.
- Create multiple entries for one day.
- Preserve formatting.
- Autosave writing.
- Recover drafts after process termination.
- Handle long documents.
- Handle English, Urdu and Arabic.
- Preserve undo and redo behavior.
- Add and remove photographs.
- Search entries.
- Filter entries.
- Favorite entries.
- Archive entries.
- Recover deleted entries.
- Permanently delete entries after confirmation.
- Restore earlier revisions.
- Browse entries through Calendar.
- Preserve selected journal dates.

### Backup and restoration

- Export a complete vault.
- Restore into a fresh installation.
- Restore text formatting.
- Restore attachments.
- Restore metadata.
- Restore preferences.
- Restore custom environments.
- Restore revisions.
- Reject incorrect passphrases.
- Reject damaged backups.
- Reject unsupported versions safely.
- Reject malicious input.
- Handle insufficient storage.
- Handle interrupted restoration.
- Preserve the existing vault when restoration fails.
- Demonstrate cross-installation portability without depending on the original device's Keystore.

### Motion and visual behavior

- Shared-element forward transition.
- Shared-element reverse transition.
- Transition interruption.
- Rapid repeated navigation.
- Keyboard-driven layout changes.
- Environment switching.
- Reduced-motion behavior.
- Spring interactions.
- Image viewer transitions.
- Calendar transitions.
- Secure lock during an active animation.

### Performance

- Large journal archive.
- Long rich-text entry.
- Large image attachments.
- Repeated opening and closing of entries.
- Extended environment rendering.
- Low-memory scenarios.
- App startup.
- Scrolling.
- Backup and restore of a substantial synthetic vault.
- Airplane-mode operation.
- Background rendering suspension.

Do not weaken tests merely to obtain green results.

Investigate and fix the underlying implementation.

---

## 20. GitHub and APK build workflow

Set up reliable automated builds using GitHub Actions.

Required capabilities:

- Build verification on relevant commits and pull requests.
- Unit tests.
- Android lint.
- Instrumentation testing using an appropriate emulator-capable workflow.
- Release-like build verification.
- Debug or internal-test APK generation.
- Production release signing when valid signing material is available.
- Artifact upload.
- Test report upload.
- Build logs.
- Clearly identifiable APK filenames.

Suggested artifact naming:

```text
Qalam-v1.0.0-debug.apk
Qalam-v1.0.0-release.apk
```

Use the appropriate names for the actual build type. Never label a debug-signed APK as a production-signed release.

Maintain stable application identity and versioning.

### Production signing

Inspect whether valid release signing infrastructure already exists.

If not, configure documented, secure signing support through protected GitHub Actions secrets or another appropriate owner-controlled mechanism.

Never commit:

- Production signing keystores.
- Signing passwords.
- Private keys.
- Personal journal content.
- Real backups.
- Authentication credentials.

If production signing credentials are unavailable, complete the application, generate a clearly labeled installable internal-test APK, and prepare the production signing workflow.

Report production signing as the remaining release requirement rather than inventing credentials or silently claiming a production release.

### Repository workflow

Use coherent commits and a dedicated implementation branch if appropriate.

Respect repository rules and existing changes.

Do not force-push or destroy unrelated repository history.

Submit the completed implementation through the appropriate repository workflow and provide the final branch or commit reference.

Do not leave the finished application existing only inside the agent's temporary workspace.

---

## 21. Documentation and persistent execution records

Create practical repository documentation, preferably under `docs/`.

Include:

```text
docs/
├── PRODUCT_SPEC.md
├── REFERENCE_ANALYSIS.md
├── DESIGN_SYSTEM.md
├── MOTION_SYSTEM.md
├── ARCHITECTURE.md
├── SECURITY_MODEL.md
├── BACKUP_FORMAT.md
├── EXECUTION_CHECKLIST.md
├── DECISIONS.md
├── ACCEPTANCE_MATRIX.md
├── TEST_REPORT.md
└── RELEASE_READINESS.md
```

Adapt the exact structure where necessary.

Document:

- Design principles.
- Reference usage.
- Asset processing.
- Architectural reasoning.
- Significant autonomous decisions.
- Security limitations.
- Backup format.
- Database migration strategy.
- Build instructions.
- Test coverage.
- Verified and unverified behaviors.
- Performance measurements.
- Known limitations.
- Release requirements.

Maintain a separate, discreet owner-oriented access and recovery guide.

Since the repository may be publicly visible, avoid storing personal credentials or any actual journal information in documentation.

The hidden entrance should not be treated as a security secret that substitutes for encryption. Its implementation is discoverable by anyone inspecting public source code.

---

## 22. Explicitly excluded features

Do not turn Qalam into an unnecessarily bloated application.

Exclude:

- Online accounts.
- Cloud synchronization.
- Social feeds.
- Sharing communities.
- AI-generated journal responses.
- Mandatory mood tracking.
- Habit streaks.
- Achievement systems.
- Gamification.
- Task management.
- Productivity dashboards.
- Advertisements.
- Subscription systems.
- Remote analytics.
- An expansive meditation platform.
- Unnecessary 3D engines.
- Voice recording and handwriting systems unless explicitly added to the project scope later.

The central experience is private, atmospheric journaling.

---

## 23. Non-negotiable definition of done

Qalam is not complete simply because Gradle builds successfully.

Qalam is complete when:

- Its decoy screen behaves as intended.
- Its hidden entrance works reliably.
- Authentication genuinely protects the private vault.
- Sensitive information is encrypted.
- Its private interface is visually exceptional and coherent.
- The official branding and supplied illustrations are correctly integrated.
- The supplied references have materially influenced the implementation.
- Evergreen and Reverie are fully developed environments.
- The journal is functional and dependable.
- Rich-text editing actually persists.
- Autosave and recovery work.
- Memories and Calendar are functional.
- Search, organization and attachment features work.
- Shared-element transitions are genuinely implemented.
- Choreographed transitions are deliberately crafted.
- Spring-based motion feels natural and consistent.
- Environmental effects are performant.
- Reduced-motion and accessibility requirements are respected.
- Full encrypted backup works.
- Full restoration into a fresh installation works.
- The application works without internet access.
- Essential tests pass.
- Visual and motion QA have been performed to the extent supported by the available environment.
- An installable APK exists.
- Source code and documentation are committed.
- Release blockers, if any, are explicitly identified.

There must be:

- No essential placeholder screens.
- No nonfunctional buttons.
- No fake successful actions.
- No silently omitted requirements.
- No mock persistence in production.
- No fabricated test results.
- No fabricated screenshots.
- No false performance claims.
- No misleading release status.

---

## 24. Final delivery report

Only after completing the mission, provide a structured final report containing:

1. **Overall completion status**

   State whether Qalam is production-ready, release-candidate-ready or blocked, with accurate reasoning.

2. **Implemented features**

   List the completed requirements and their verification status.

3. **Design and branding**

   Explain how the supplied references, logo and illustration influenced the final product.

4. **Motion implementation**

   Identify actual shared-element, choreographed and spring-based transitions that were implemented.

5. **Security**

   Explain the implemented vault protection, authentication, lifecycle handling and limitations.

6. **Backup verification**

   Provide evidence of a complete export-and-restore round trip.

7. **Performance**

   Report actual measurements where available. Distinguish measured results from targets.

8. **Testing**

   Report tests executed, passed, failed or not executed.

9. **Visual evidence**

   Provide paths to screenshots, recordings and QA evidence.

10. **Repository delivery**

    Provide branch, commit and pull request references where applicable.

11. **APK delivery**

    Provide the actual artifact location and GitHub Actions run reference.

12. **Owner instructions**

    Explain installation, secret entrance, first-time setup and backup migration.

13. **Remaining limitations**

    Disclose any genuine blockers, unverified behaviors or required physical-device checks.

Do not provide an inflated success report.

If a critical requirement remains unimplemented or unverified, do not claim unconditional production readiness.

---

## FINAL CREATIVE DIRECTIVE

Qalam must feel handcrafted.

It must possess the intentionality of a beautifully art-directed independent application, the smoothness of a carefully engineered native Android product and the atmosphere of a peaceful personal world.

Every important visual decision must have a purpose.

Every significant interaction must feel considered.

Every transition should communicate continuity.

Every screen should belong to the same unmistakable identity.

The deliberate contrast between the plain public decoy and the extraordinarily beautiful private sanctuary is fundamental to the experience.

Do not produce an ordinary journaling application and attempt to compensate with a background image.

Do not produce generic AI UI.

Do not settle for merely functional.

Do not abandon reliability for aesthetics.

Build the complete product.

Work methodically, autonomously and persistently through every internal milestone. Review your own work critically. Fix what is weak. Verify what is implemented. Continue until the mission is accomplished or a genuine external blocker prevents further progress.

**Qalam should feel like discovering a secret world of your own, every single time you enter it.**

Begin immediately.
