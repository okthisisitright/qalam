# Motion system — draft

Motion exists for continuity, orientation, or feedback; typing remains immediate. Prefer a 0.975 press scale and a restrained damped spring. Routine transitions should settle in 180–300 ms, with a faster exit. Preserve the originating entry identity with `entry-<UUID>` for shared bounds. Reduced motion disables route travel, shared bounds and drifting clouds.

Authentication reveal should sequence landscape, brand, headline and controls without revealing private content early. Lock removes the private composables immediately. Separate the editor from ambient rendering to preserve typing performance. Plan shared bounds for calendar-to-day, image-to-viewer and environment thumbnail-to-preview; these additional shared transitions have not been implemented or recorded yet.

The code currently contains spring press feedback, private route transitions, entry shared-bounds modifiers, and slow cloud drift. Runtime validation, reverse transition restoration and interruption tests are pending; do not call this completed motion design.
