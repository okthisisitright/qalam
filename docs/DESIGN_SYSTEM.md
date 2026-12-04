# Qalam design system — working specification

Qalam is a personal folio opened into a painted landscape. The dominant motif is ink against pale natural paper, not a dashboard of widgets. The supplied Reflect editorial screenshot and atmospheric pastel mobile references inform the asymmetric hero, typography, generous spacing, and locally painted environments. The decoy deliberately uses ordinary platform styling; the private interface does not inherit its visual language.

| Semantic role | Evergreen | Reverie |
|---|---|---|
| Paper | `#F5F6EC` | `#F7F0F6` |
| Ink | `#253C32` | `#473C52` |
| Secondary ink | `#52685A` | `#6E5D76` |
| Action accent | `#38634D` | `#775D83` |
| Atmosphere | Blue-green sky, green meadow | Lavender dusk, peach shoreline |

Typography: Literata (static regular optical-size 20 instance of the original variable font) for literary headlines and the native document editor; Manrope for controls, dates, labels and system copy. Fonts are bundled locally and the SIL Open Font License 1.1 files are included both in `docs/licenses/` and inside the APK. Arabic and Urdu rely on Android's local script fallback when glyphs are absent in the Latin fonts. Run a device-specific typography/RTL and large-text audit before release.

The private home opens with a full-bleed original art panel, calligraphy, date, and one writing action; recent thoughts are a low-chrome chronological list on opaque paper. Use larger title typography only to communicate hierarchy. Use the environment palette consistently across surfaces, labels and accents, with no uncontrolled visual variants.

Touch targets should be at least 48dp, padding in deliberate multiples of 4dp where practical, and transitions are defined in `MOTION_SYSTEM.md`. The writing plane prioritizes stable selection, IME response, text contrast and no ambient rendering. System font scaling and reduced motion remain release gates.

Status: implemented working direction, not approved final visual QA. Synthetic emulator captures and refinement must verify the actual layouts before production readiness.

## Native typography and interface audit

The continuing work applied the typography-audit and interface-design skills to the actual Compose and native editor surfaces.

- **Hierarchy and measure.** The hero title now wraps with the available width and its panel grows with system text scale. Archive headlines and excerpts have explicit line limits and ellipses. Date captions use the current locale's month name.
- **Color roles.** Material controls inherit the environment's paper, ink, accent, outline and selected-surface roles. The hero headline sits over a muted paper panel to preserve contrast above imported artwork.
- **Writing layout.** The editor retains the native caret and selection when focus mode changes. Entry details and the attachment strip yield space to the keyboard. Paragraph alignment follows the writing direction.
- **Reference mapping.** The Reflect samples inform the low-chrome list and editorial contrast. The greener samples inform the pale paper and muted foliage. The pastel references inform Reverie's dusk palette. The supplied emblem is reserved for the empty archive and the original calligraphy remains the private brand mark.

The computed contrast ratios for ink, secondary ink and action accent against opaque paper are 10.88:1, 5.53:1 and 6.30:1 in Evergreen, and 9.21:1, 5.37:1 and 5.10:1 in Reverie. These token checks do not cover text over a photograph, every disabled state or system font-scale behavior.
