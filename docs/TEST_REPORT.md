# Verification report — in progress

## Confirmed evidence

- Run [47190830477](https://github.com/okthisisitright/qalam/actions/runs/47190830477), commit `067b8ff`, completed `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`, and `:app:assembleRelease` successfully. Gradle reported `BUILD SUCCESSFUL in 3m 7s`.
- That run produced the debug artifact `Qalam-v0.1.0-dev-debug` (artifact ID `15765879288`, 18,523,397 bytes). It is not production signed.
- Run [47191289814](https://github.com/okthisisitright/qalam/actions/runs/47191289814), commit `85f422a`, passed the verification job and the emulator instrumentation job (two entrance/lifecycle tests).
- Run [47192707518](https://github.com/okthisisitright/qalam/actions/runs/47192707518), commit `803d99c`, passed the verify job with the new rich-text and backup implementation, including the backup codec JVM tests. Its Android 15 emulator completed three tests (including the independent vault restore and encrypted database identification) with zero failures.
- Run [47194689226](https://github.com/okthisisitright/qalam/actions/runs/47194689226) hit HTTP 429 from Maven Central during classpath dependency resolution, before compiling the latest UI. Dependency cache writes are enabled in the revised workflow.
- Initial runs `47190547571` and `47190702656` failed in SDK setup before any build or tests. The supported Android package selection resolved that blocker in run `47190830477`.

## Still required

The newest art and typography, calendar and environment transitions, and visual evidence harness require another full build and emulator run. No SAF restore into a fresh install, visual screenshots, motion recordings, accessibility audit or performance measurements are claimed yet. The full mission checklist remains open.
