# Android port (signed APK)

Ships the godmode build as an installable Android app. The core game logic
(world generation, blocks, entities, GUIs) is untouched; only the platform
layer is replaced:

| Piece | Desktop | Android |
| --- | --- | --- |
| Window/context | LWJGL `Display` (X11/Win32) | `infdev.android.AndroidGL` — EGL window surface on a `SurfaceView` |
| Input | LWJGL Keyboard/Mouse | `infdev.android.InputBridge` — touch look/tap/long-press + on-screen Inv/Esc/Kbd keys + movement stick (bottom-left) + soft keyboard |
| Rendering | LWJGL GL11 → desktop GL | `org.lwjgl.opengl.GL11` shim → `android.opengl.GLES10` (GL 1.x): display lists are recorded/replayed, VBOs emulated with byte arrays, occlusion queries faked "always visible" |
| Audio | LWJGL OpenAL + `javax.sound.*` | `org.lwjgl.openal.AL10` shim — small PCM mixer writing to `AudioTrack`; MIDI is a silent no-op |
| Resources | `Class.getResource` from the game jar | `infdev.android.GameClassLoader` — dex'd classes + original jar served for textures/sounds |
| Launch | `infdev.Launcher` (AWT Frame) | `infdev.android.MainActivity` → reflects into `GameMain.start(w, h)` |

## Layout

```
android/shim/src/        org.lwjgl + infdev.android (compiled to classes.dex)
android/shim-jdk/src/    java.awt / javax.sound / javax.imageio shims
                         (package space owned by java.desktop on the build
                          JDK, so compiled with --patch-module)
android/game/src/        AndroidGame (extends aw) + GameMain entry point
android/app/             AndroidManifest.xml
android/tools/linkcheck.py   constant-pool link checker (also parses .java)
android/build-apk.sh     full pipeline: javac → linkcheck gate → d8 →
                         aapt2 → zipalign → apksigner
android/allowlist-*.txt  classes whose references never run on Android
                         (MinecraftApplet/Canvas paths, guarded by null
                         checks in aw.run/aw.a)
```

CI job `build-apk` (see `.github/workflows/build.yml`) downloads the
godmode jar from the `build` job and produces the artifact
`infdev-godmode-android` = `build/android/infdev-godmode.apk`
(debug-key signed, minSdk 21).

## Local iteration

```sh
# shim/link validation without the Android SDK (shims parsed from source):
python3 android/tools/linkcheck.py --game inf-20100630-1835.jar \
    --shim-src android/shim/src:android/shim-jdk/src \
    --android /path/to/android.jar \
    --allow android/allowlist-local.txt --start-from aw

# full APK build (needs Android SDK; CI installs what's missing):
bash android/build-apk.sh
```

## Controls (touch)

- Drag right side / anywhere non-stick: look
- Tap: left click · long-press or two-finger tap: right click
- Bottom-left zone: virtual WASD stick
- On-screen: **Inv** (E), **Esc**, **Kbd** (soft keyboard), **Quit**
- Back button sends ESC; hardware keyboards map through `mapAndroidKey`
