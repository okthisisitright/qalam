# Qalam implementation instructions

Read `docs/PRODUCT_SPEC.md`, `docs/EXECUTION_CHECKLIST.md`, `docs/ACCEPTANCE_MATRIX.md`, `docs/REFERENCE_ANALYSIS.md`, `docs/DESIGN_SYSTEM.md`, `docs/MOTION_SYSTEM.md`, `docs/ARCHITECTURE.md`, `docs/SECURITY_MODEL.md` and `docs/RELEASE_READINESS.md` before changing the application.

This is one unified production mission. Do not treat the development checkpoint as a finished product. Continue from evidence, verify each acceptance condition, and keep the execution records current. Do not store real journal data, signing credentials, or secrets in this repository.

Design decisions should be grounded in the supplied `references/` images and immutable original `assets/logo/` artwork. The requested design packages were installed in the initial development checkout from inspected local clones. In a fresh environment, install them from the original sources using the appropriate noninteractive options after reviewing the package instructions:

- `mitaraifail/zero-to-design`
- `kylezantos/design-motion-principles`
- `mblode/agent-skills`: `ui-animation`, `typography-audit`
- `Dammyjay93/interface-design`

Keep third-party installed skill copies and machine-local skill locks out of git. Use the actual native Android Compose implementation as the source of truth for rendering and motion; inspect screenshots and runtime recordings when available.
