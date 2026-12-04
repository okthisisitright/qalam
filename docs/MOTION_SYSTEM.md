# Motion system — draft

Motion exists for continuity, orientation, or feedback; typing remains immediate. Prefer a 0.975 press scale and a restrained damped spring. Routine transitions should settle in 180–300 ms, with a faster exit. Preserve the originating entry identity with `entry-<UUID>` for shared bounds. Reduced motion disables route travel, shared bounds and drifting clouds.

Authentication reveal should sequence landscape, brand, headline and controls without revealing private content early. Lock removes the private composables immediately. Separate the editor from ambient rendering to preserve typing performance. Plan shared bounds for calendar-to-day, image-to-viewer and environment thumbnail-to-preview; these additional shared transitions have not been implemented or recorded yet.

The code now contains spring press feedback, private route transitions, shared bounds for entry previews, calendar days and environment thumbnails, gentle atmospheric drift and a 540 ms coordinated brand/headline/action authentication reveal. System animator settings and the app's motion toggle disable ambient animation. Image attachment transitions, thorough runtime interruption checks, reverse-transition QA and recordings remain open; do not call this completed motion design.
