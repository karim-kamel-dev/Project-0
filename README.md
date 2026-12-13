# Project-0 (AnimaStudio Pro)

An Android 2D animation studio: frame-by-frame drawing, rotoscoping over video, colour grading and
export. Kotlin and Jetpack Compose, with Firebase for sign-in and storage.

**Status: abandoned prototype, incomplete.** This was the first attempt at the animation studio,
generated in Google AI Studio. It was left behind when the work moved on, and it is not
maintained. Some screens work, some do not, and the Firebase backend it expects is not set up in
this repository.

## What it can do

- Frame-by-frame 2D drawing with a canvas, colour swatches and a tool panel.
- A rotoscoping path: load video and draw over it.
- Colour grading controls.
- Export of the animation.
- Firebase sign-in and Firestore, wired through the AI Studio service classes.

## What it cannot do

- It will not run as a usable studio out of the box: it needs a Firebase project with its own
  `google-services.json` and matching Firestore rules, and none of that is here.
- No timeline editing beyond the frame list, no audio, no onion skin worth the name.
- The AI capabilities it was generated with depend on a Gemini key injected at build time; without
  it those parts fail.
- No tests beyond the generated example, and no documentation of the code.
- The package name is still the placeholder `com.aistudio.animastudio.ytjkos`.

## How to run

It builds, with the Android SDK 36 and JDK 21:

```
./gradlew assembleDebug
```

`.github/workflows/build-apk.yml` builds a debug APK in GitHub Actions and attaches it to a
pre-release. Expect most screens to open and several features to fail without a Firebase project.

## Licence

MIT, see [LICENSE](LICENSE).
