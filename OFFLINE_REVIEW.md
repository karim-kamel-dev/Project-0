# kk studio: offline review branch

This branch converts the Android app to device-local use. It is private review work, not a public release.

## Changes

- Opens directly into the studio without Google sign-in.
- Removes Firebase SDK dependencies, initialization, authentication, online AI calls and service configuration.
- Saves projects and frame notes in app-private files using atomic writes.
- Saves complete drawing data rather than limiting strokes and points. Layer settings, color grading, FX, tracking pins, imported images and extracted video frames are included.
- Removes network permissions from the merged app manifest and disables cloud backup.
- Replaces cloud project/review controls with local projects and notes. Online AI and shared collaboration are unavailable.
- Uses the exact app name `kk studio`, with an original white lowercase `k` on a glossy blue launcher icon.

## Data safety

The debug build uses the separate application ID `com.aistudio.animastudio.ytjkos.offlinepreview`. It is intended to install beside the existing app. The release application ID and release signing configuration have not been changed.

Do not uninstall the existing app or clear its data to test this work. Existing cloud projects and existing-app cache/local data have not been migrated. Removing the Firebase client does not delete anything in the remote service. An eventual production update needs the original signing key plus a confirmed backup/migration plan.

Local projects and notes belong to the app's private storage. Uninstalling that app or clearing its data removes them. Project save files include imported media, which can make large projects memory- and storage-intensive. Save before switching scenes. A save records a snapshot; edits made while a save is running require another save.

## Verification so far

Six repository persistence tests passed in an isolated Robolectric test harness using the actual local repository, project models and workspace data structure:

1. Complete round-trip with 221 strokes, 80 points per stroke, imported image/video bitmaps, layer settings, grading, FX and tracking pins.
2. Overwriting a saved project without duplicating it.
3. Frame-note persistence and project/note deletion.
4. Invalid project IDs and invalid notes rejected.
5. Recovery of a previous atomic save after an interrupted write.
6. Unsupported schema versions rejected without overwriting saved data.

The full Android Kotlin source compiled during local checks, and the merged manifest has no network permissions. A subsequent assembleDebug completed successfully with the original binary fonts recovered from the authenticated repository. APK verification confirms the separate .offlinepreview ID, kk studio label, valid v2 debug signature and no network permission. The full Android unit-test task subsequently passed under JDK 21. The earlier three SDK-initialization failures under JDK 17 were resolved. This does not replace installed-device testing. No Android device was connected and no device/emulator UI test has passed. The original binary fonts and unrelated artwork on GitHub remain unchanged. Temporary local build assets are not part of this patch.

The icon/name design was visually inspected as a rendered preview. The running app's revised screens, launcher behavior, startup in airplane mode, save/reopen after process death, video import, playback and exports still need device/emulator testing before this branch is considered ready.

## Build and test

Use the project's configured JDK/Android SDK and Gradle version. From the repository root, run:

```sh
gradle testDebugUnitTest
gradle assembleDebug
```

The existing repository workflow can also build a selected branch manually. No public release or main-branch merge is included in this work.
