# Motion system

Use movement to show where content came from and where it returns. Routine forward navigation enters in 270 ms with short vertical travel. Reverse departures move out in 210 ms while the destination returns with a quicker fade. Press feedback scales to 0.975 with a lightly damped spring. The keyboard remains usable during navigation.

| Event | Implementation |
|---|---|
| Unlock | The Journal greeting, gratitude card and shortcut cards rise into view during a 420 ms entrance. |
| Journal preview / studio | `entry-<UUID>` shared bounds connect the Sanctuary, Memories and the daily list to the editor. Memories retains its scroll state for the return. |
| Calendar tiles and dock | Focused calendar tiles and destination highlights interpolate over 160 ms and 200 ms respectively. |
| Calendar / day | `day-<ISO date>` connects the visible day cell and day header. Month and selection survive the transition. |
| Photo / viewer | `photo-<UUID>` connects the thumbnail and image surface. Pinch and pan track input directly and clamp to the photo bounds. |
| Environment | `environment-<name>` connects the thumbnail and preview. Palette roles and built-in artwork interpolate over 320 ms when motion is active. |
| Writing focus | Secondary entry controls withdraw while the same Android editor instance keeps its selection. The keyboard takes precedence on compact vertical layouts. |
| Lock | Private content leaves composition immediately. The decoy has no outgoing transition from private content. |

Private navigation uses an authenticated session-only graph. Match keys are stable; missing or off-screen source elements use ordinary route motion. Painter drift uses a 36-second cycle and stops when the landscape is absent. The Cinematic setting uses a hardware-accelerated AGSL mist where supported and a bounded gradient fallback. Battery Saver disables drift, and the system and in-app reduced-motion controls disable spatial transitions and independent animated effects.

The design-motion and UI-animation skills informed paired navigation, restrained springs, direct tracking under a gesture, and accessibility fallbacks. Timing values are implementation parameters. Physical-device recordings and interruption checks remain separate release evidence.
