# Motion system

The dock stays in the authenticated composition while destinations change. A single drawn capsule follows three spring-driven values for position, width and radius. Another tap retargets the current spring. Icon tint and lift follow the moving capsule, and the destination enters in the direction of travel. The dock leaves the editor and viewer by translating below the viewport.

| Interaction | Implementation |
|---|---|
| Journal preview | The preview's entry ID connects its bounds to the editor. The saved scroll position supplies a return destination. |
| Gratitude | A date connects to the dated header. Month changes slide in the browsing direction and a horizontal drag gives immediate resistance. |
| Photograph | The thumbnail and viewer use the photo ID as a shared transition key. The viewer uses the cached thumbnail while loading its full preview. Pinch and pan stay native, and a downward drag at original size closes the viewer. |
| Menus | Compose popups are anchored to the entry, format, sort and photo controls. |
| Environments | The preview and its thumbnail share bounds. Artwork crossfades while the theme's paper and ink colors interpolate. Only the visible environment preview runs ambient motion. |
| Press | Surfaces compress by a few percent and spring back. Keyboard input has no decorative animation. |
| Lock | The private composition is removed immediately. No private destination or scroll position is restored from Android state. |

The app follows Android's animator setting and Qalam's reduced-motion control. The reduced setting uses immediate positions and still provides navigation, date selection and gestures. The profiling workflow records synthetic Android interactions and publishes the video separately from the frame samples.

The requested motion skills informed interruptible springs, paired shared transitions, trigger-relative popups, and compositor-only position changes for routine interaction. The dates and entries use size transitions to convey their connection.
