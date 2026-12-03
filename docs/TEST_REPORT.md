# Verification report — in progress

## Confirmed evidence

- Run [47190830477](https://github.com/okthisisitright/qalam/actions/runs/47190830477), commit `067b8ff`, completed `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`, and `:app:assembleRelease` successfully. Gradle reported `BUILD SUCCESSFUL in 3m 7s`.
- That run produced the debug artifact `Qalam-v0.1.0-dev-debug` (artifact ID `15765879288`, 18,523,397 bytes). It is not production signed.
- Run [47191289814](https://github.com/okthisisitright/qalam/actions/runs/47191289814), commit `85f422a`, passed the same verification job. Its emulator instrumentation job was still running when this record was written.
- Initial runs `47190547571` and `47190702656` failed in SDK setup before any build or tests. The supported Android package selection resolved that blocker in run `47190830477`.

## Still required

The newer native rich editor and backup codec/integration need a fresh complete build, JVM and emulator tests. No successful restore into a fresh install, visual screenshots, motion recordings, accessibility audit, actual encrypted-data inspection or performance measurements are claimed. The full mission checklist remains open.
