# Reference analysis

All five supplied images were visually inspected as a contact sheet. The repository contained only these images and the original branding PNG; no previous app or design system was present.

| Supplied image | Observed strengths | Translate into Qalam |
|---|---|---|
| `510517d2-2fee-4d71-ad62-27287330ebf4.jpg` | Pale green atmosphere, layered translucent soft forms, a friendly focal illustration, white breathing room | A calm landscape surrounding one editorial focal point; avoid the character mascot and repeated stacked cards. |
| `80108a7f-a099-473f-a2af-a015a8ef1fc9.jpg` | Flower studies using soft color transitions and blurred edges, organic forms | Restrained botanical details in environmental art; no neon glow or decorative busywork. |
| `942f0d32-917a-43b3-8110-11ae7fd0c860.jpg` | Reflect editorial composition, deliberate serif headings, misty greens, photography and disciplined scale | Informed the 0.3 writing and archive layout. |
| `another-reference.jpg` | Soft peach-to-green atmosphere, translucent calendar tiles and a compact dock | The 0.4 Calendar uses a peach-to-mint background, a rounded month grid and highlighted dates with entries. |
| `great-reference-and-inspiration.jpg` | Airy cyan, lavender and pink surfaces, large rounded sans-serif titles and compact cards | The 0.4 Journal uses a grainy pastel backdrop, a prominent gratitude card and two smaller shortcuts. |

## First implementation

- Mistbound folio: landscape-led, editorial writing and chronological margins. Chosen for the strongest link between calm nature and journal readability.
- Bloom cabinet: pastel, layered miniature personal objects. Rejected as a core layout because widgets compete with writing.
- Twilight letterroom: dark, ink-and-paper intimacy. Rejected as the default because supplied images favor light, airy surfaces; retains potential as a future environment.

## Branding assets

The original `assets/logo/logo_and_iconvector_transparent.png` is untouched (1787 × 880 RGBA). The two separated, trimmed RGBA raster elements are `app/src/main/res/drawable-nodpi/qalam_emblem.png` (834 × 831) and `qalam_calligraphy.png` (648 × 673). Neither is asserted to be a vector. The emblem is the Android launcher icon and appears on Qalam’s private screens. Crops preserve original artwork and alpha.

The first implementation's procedural scaffold has been superseded by original art-directed raster landscapes: `evergreen_art.webp` is an open spring meadow and mountain atmosphere, while `reverie_art.webp` is a pastel shoreline and sunset. Both were generated for this product, visually inspected independently, and compressed locally to 941 × 1672 WebP resources. The landscapes appear in the gratitude card, environment previews and Quiet time.


## 0.5 refinement

The green layered reference informed depth around controls and the month surface. The flower-gradient study informed restrained color variation and soft art edges. Reflect informed the flat archive rows and the editorial date typography. The peach-and-green calendar informed the month surface and marked days. The blue/pink screens remain the basis for Journal’s gradient, the greeting and the asymmetric image.

The dashboard-like card rows, repeated surface borders and oversized editor frame were prominent in the 0.4 emulator evidence. The 0.5 layouts use one natural reading order per screen and keep main actions close to the text they affect.
