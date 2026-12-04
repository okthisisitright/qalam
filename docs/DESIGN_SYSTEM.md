# Qalam design system

Journal and Memories use a softly textured blue, lavender and pink background. Calendar and the day view use a peach and mint background. The two images are bundled offline. Rounded translucent panels provide a readable surface for dates and journal text. The supplied Qalam emblem identifies the launcher and private Journal.

| Semantic role | Evergreen | Reverie |
|---|---|---|
| Paper | `#F2F6EE` | `#F7F1FC` |
| Ink | `#202F32` | `#2B2440` |
| Secondary ink | `#465853` | `#534760` |
| Action accent | `#325447` | `#5C4275` |
| Illustrated environment | Spring meadow | Pastel shoreline |

Google Sans sets the private interface and the default editor. Main headings use 34 sp bold, card titles use 17–25 sp, body text uses 15–17 sp, and labels use 12–14 sp. The variable font is included in the APK with its SIL Open Font License. The writing settings offer Literata and the Android system font. Android provides local glyph fallback where needed.

Journal places the daily prompt above the calendar and Quiet time shortcuts. The bottom dock switches between Journal, Calendar and Memories. Calendar marks entries with a dot as well as a color change, and uses an outline to mark today. The selected tile opens the day view, where the user can write or resume an entry.

The editor uses a tinted writing surface and retains Android's native selection and keyboard behavior. Layouts adapt to text scaling, and motion follows the controls described in [Motion system](MOTION_SYSTEM.md). Large-text, RTL and physical-device checks are tracked in [Release readiness](RELEASE_READINESS.md).
