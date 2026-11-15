# Fabric 0.2.0 (2026-11-16) verification

Run with JDK 21 and Python 3 after `gradlew.bat build integratedJar writeVerificationClasspath`:

```powershell
./verification/run-fabric-regressions.ps1 -OpenGL
python verification/check-bullet-render.py
python verification/check-integrated.py
```

The runner extracts the exact base pack, compiles and runs 14 regression suites. It checks
tracking math, hand roles, recoil, rack gestures, ammunition state, packet codecs, all 71
base gun muzzle/support anchors, scope publication and isolated Deagle Lua animation.
OpenGL uses an actual hidden GLFW window with LWJGL 3.3.3 on Windows; it verifies shader
compilation, separate eye targets and absence of separated bright projectile highlights.
The bullet renderer test executes the production renderer with recording Minecraft doubles.
The integration checker compares all original accessible binary members, verifies unchanged
base pack/nested JAR contents and required JAR directory entries, and rejects test-only code.

`gradlew.bat remapSmokeJar` builds **test-only** `build/libs/jyvr-smoke-test.jar`.
`smoke/` starts at the title screen, forces the relevant Vivecraft Mixin targets to load,
checks shader registration and custom item component persistence, then exits the game.
With JVM property `-Djyvr.test.server=true`, it creates a disposable flat world and exercises
real server gun logic using a fake player and deterministic tracking: independent offhand
fire and ammunition, cooldown, dual unsupported state, opening/closing the M700 bolt, and
mirrored M4A1 magazine transfer. Network sends for that fake player are suppressed.
Use only in an isolated game directory: never install this test mod into a real instance.

Actual smoke runs used MC 1.21.1, Fabric Loader 0.19.3, Fabric API 0.116.14+1.21.1,
FCAP 21.1.6 and Vivecraft 1.21.1-1.3.15 Fabric. The final combined run also included the
user's Sodium 0.8.12, Sodium Extra 0.9.3 and Iris 1.8.14-beta.1 (shaders disabled).
Both client and integrated server checks passed. No physical headset, hand controllers,
remote multiplayer or third-party gun/shader packs were exercised.

Other standalone Java/Python/C files and the old `run-shot-regressions.ps1`,
`run-gun-pose-regressions.ps1`, `check-mirrored-server.py` are retained historical Forge
fixtures; they are **not** claimed to be ported or included in the Fabric pass count.
Ordinary Gradle `build` does not execute these standalone regression suites.

## 0.4.1 real stereo render regression

The new `RenderRuntimeChecks` uses Vivecraft's **NULLVR** provider, without mocking the
rendering API. It compares JYVR's hand matrices with `setupRenderingAtHand` in each real
LEFT/RIGHT render pass while changing the head and controller rotations. It then invokes
the actual flash renderer for 70 loaded gun definitions (68 `renew` definitions), checks
both-eye blur execution, allocates a real blur target and calls `VRClient.logout` from a
worker thread. The target must remain alive until queued cleanup runs on the render thread.
The window is hidden after loading the title screen; a disposable singleplayer world is created.

Build `remapSmokeJar`, then place its test JAR beside the integrated mod and dependencies
in a **separate disposable game directory**. For this test only, set these string values in
`config/vivecraft-client-config.json`:

```json
{"stereoProviderPluginID":"NULLVR","vrEnabled":"true","seated":"false",
 "menuWorldSelection":"NONE","renderScaleFactor":"0.3","nullvrHaptics":"false"}
```

Launch with JVM properties `-Djyvr.test.server=true -Djyvr.test.render=true`.
Require `smoke-success.txt`, `server-success.txt`, `render-success.txt`, no failure markers,
and exit code 0. Delete old marker files before a new run. The test automatically shuts down.
Never copy this test configuration or test mod to a normal headset/game instance.
The shipped production JAR excludes all smoke code and configuration.

The successful combined Sodium/Iris run reported 528 native hand comparisons, 262 rotated-eye
checks, 132 frames per eye, 70 flash fixtures, successful blur for both eyes and safe queued
framebuffer cleanup. Results are recorded in `verification/results/`. This does not test
physical hand controllers, headset comfort, enabled shader packs or remote multiplayer.

The same hand regression fails against the old 0.4.0 JAR with “gun anchor differs from native Vivecraft hand in LEFT / MAIN_HAND”; this expected negative-control result is retained alongside the new successful run.

## 0.2.0 camera shake release (renumbered, not a rollback)

CameraShakeRegression exercises weapon-type ordering, both-hand impulses, support penalties,
zero/invalid strengths, exact recovery, reset and the rapid-fire cap (8,061 assertions).
The real stereo test also compares game projection with and without the latched shot rotation
and verifies equal LEFT/RIGHT camera rotations in each frame. Scope/third-person projections
stay unchanged. HiddenWindowMixin belongs only to the disposable smoke mod.
Current run markers and exact release JAR hash are in results/release.json and results/*.txt.
