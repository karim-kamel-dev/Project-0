# Core2 interaction regression repair candidate

Not a released or device-accepted fix. Feature expansion is paused.

## Device failure and reproduced cause

Karim reported that delivered Core2 did not draw live strokes, did not display timeline frames properly, and made the bucket worse. That report overrides the prior 33 passing helper/static tests. Core2 is not device-accepted.

The delivered editor rasterized a complete 960-pixel-wide scene asynchronously on every pointer update and frame tick. New updates cancelled the previous preview job. It also began storing a drag after touch slop and smoothed away the true endpoint. A closed touch rectangle beginning at x=0.20 was stored beginning at x=0.25, leaving an opening for bucket fill.

Four full-editor interaction tests fail on the unchanged Core2 production code: closed-outline bucket containment, ink before finger lift, live layer-safe erasing, and actual Play-button frame pixels. Playback tests use a controlled clock, not a hardware FPS benchmark.

## Narrow repair

- One pointer path captures the initial DOWN point immediately, every movement, and the actual UP endpoint. Finger/stylus pressure is retained; unavailable pressure uses a normal-width fallback. Locked drawing layers do not show phantom live strokes.
- Live draft and committed pixels draw in the same UI draw pass. No per-point or per-frame asynchronous preview job can be cancelled before its image is displayed.
- A bounded preview cache reuses unpositioned layer pixels and completed frames. Its retained bitmap budgets are 12 MB for layers and 12 MB for frames. Eviction leaves displayed bitmap lifetime to Android/GC instead of recycling a bitmap still in use.
- Preview is bounded to 512 pixels wide. This is a responsiveness tradeoff, not export resolution. Final rendering, transparent erasing, clipping, pressure, bucket rasterization, layer compositing and FX use the same functions as export.
- Export dimensions and file format are unchanged. No project-schema change, data migration, deletion, rollback, new permission or online dependency is introduced. The unfinished cel-timing feature copy is excluded.

## Verification

Final candidate: 40 tests, zero failures. The original 33 remain passing, with four full-editor interaction tests and three cache regression tests added. The cache checks cover exact preview/export pixel agreement, non-mutation of cached layers during live erasing, and correct frame pixels across repeated 48-frame cache eviction cycles. An internal debug APK assembles as `1.0-animation-dev-core2-repair1` in the existing separate `.animationdev` package. It has not been handed off, uploaded or installed on Karim's phone.

The interaction checks draw a rectangle through 96 actual pointer moves and tap the bucket; inspect live pixels before UP and after commit; check erasing reveals the lower red layer rather than white; and press Play, then verify green and blue image pixels match successive timeline frames. Actual phone-width UI renders for these states were inspected.

## Remaining gate

These results do not establish performance on Karim's hardware, large-shot responsiveness, stylus hardware behavior, process-death behavior or export encoding/document-provider behavior. More cache/complex-scene review and source preservation remain. No new APK handoff or claim that his device is fixed should happen without that review and a narrowly described optional device trial. Keep all existing installs and projects. Do not uninstall or clear app data. Broader timeline/audio work stays paused until these regressions are settled.
