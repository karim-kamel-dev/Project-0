# kk studio animation development checkpoint

Private development work. Not a production release, and not the full animation roadmap.

## Isolation

The development APK has a separate package, `com.aistudio.animastudio.ytjkos.animationdev`, and a DEV status strip. It installs beside both the original app and the earlier offline preview. It does not migrate, replace or delete their data. Keep those apps installed. The release package/signing configuration is unchanged.

The app still requires no account and has no network permission. All projects, media and recovery files stay on the device unless you explicitly export/share a file. Uninstalling the development app or clearing its data removes its local projects and recoveries. Use Backup project and Save As to keep a portable `.kkstudio` backup somewhere outside the app first.

## Core2 media-limit correction

The earlier core checkpoint was withheld after review found that some edits could exceed the loader's media limit. Core2 replaces that artifact and uses version name `1.0-animation-dev-core2`.

- One shared 32-megapixel scene budget and 4K-per-image limit now guard document edits, imports, duplication, save, recovery, backup and reload.
- Over-budget edits are refused without changing the previous scene. Invalid saves cannot replace a prior valid project. Cumulative decode budget is checked before allocating each embedded bitmap.
- Accepted boundary scenes are tested through save/reopen, recovery/reopen and portable backup/import. Older over-budget archives are rejected without overwriting other projects.
- A portable backup that would exceed the importer's 64 MB uncompressed limit is rejected before a backup file is returned.
- Video-reference sampling is capped at 24 frames. An asynchronous import is cancelled if its original scene changed; images also retain the originally selected target layer.

## Implemented in this checkpoint

- Shared software renderer for scene preview and exported frames, with per-point pressure, layer-isolated transparent erasing, connected-region seed fill, clipping masks and alpha-locked brush strokes. Alpha-locked erasing/fill are deliberately blocked, rather than silently damaging the silhouette.
- Full-scene undo/redo for main-editor document operations, bounded to 32 checkpoints. Consecutive layer drags are coalesced. History is session-only.
- Frame insert at playhead, duplicate and delete remap strokes, video-reference frames, tracking pins and frame markers together. The marker diamonds are not yet interpolating transform keyframes.
- Local recovery snapshot after 1.2 seconds without a document edit, with a separate Recoveries chooser. A scene switch first protects the current scene. A failed recovery write leaves that scene open. The last edits before sudden process loss may not have reached recovery yet.
- Portable `.kkstudio` ZIP backup/import, including drawing/media data and saved local notes. Imports receive new IDs instead of overwriting another project. Import limits are 64 MB uncompressed, 32 megapixels of embedded media, 100 layers and 600 frames. This is not a large-scene storage engine yet.
- Complete PNG-sequence ZIP instead of sharing only the first PNG. Export dialog offers Save As as well as explicit Share. MP4 is H.264 up to 1080p, without audio at this checkpoint. GIF is opaque, up to 720 pixels wide. Unsupported ProRes, EXR/TIFF, desktop project and 8K output are unavailable.
- Compact editor opens with the layer side panel closed and without duplicate floating brush palettes covering the canvas. Grid, onion skins, pins and safe-margin guides are editor aids, not exported artwork.

## Verification and limits

All 33 tests passed on the final checkpoint: the original 19, eight new core tests two full-editor phone UI tests and four media-safety regression tests. One UI test swipes/scrolls the clipped bars, reaches the backup/import/projects/export actions and frame readout, changes the brush curve, and opens the export dialog. Horizontally clipped bars are deliberately scrollable; these checks do not replace real touch-device testing. The new tests exercise actual native/software-rendered pixels for erasing, fill, clipping, alpha lock and pressure; scene history and frame data; complete PNG ZIP equality with the shared renderer; and recovery/backup round-trip. The main editor phone-size capture was visually checked and a layout problem was fixed. An Android debug APK assembled successfully, with its signature and separate package verified and no network permissions in the packaged manifest.

These checks are not an installed-phone trial. MP4/GIF encoding, Save As/document-provider behavior, process-death recovery, pen hardware and performance still need Android-device verification. No frame-rate, layer-capacity or stylus-support promise is made for a particular device. The next acceptance step is a small offline shot with save/reopen, undo, fill/erase and PNG/MP4 export comparison. Do not treat a build or download alone as acceptance.

## Still in the broader roadmap

Cel exposure/holds and selected-cel retiming, range playback, lasso and partial-drawing transforms, real local audio import/waveform/scrubbing and MP4 audio, reusable drawing symbols, camera motion, and value-based transform keyframes with easing. Rigs/bones remain a style-dependent later choice, not an assumed requirement. Long-media caching and larger-scene storage need more work. No online AI or collaboration is added.
