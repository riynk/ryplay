# RYPLAY

RYPLAY is an Android-first local music player project. Its visual direction is guided by Salt Player: immersive playback, strong album artwork, compact library browsing, and translucent frosted-glass controls.

## Current implementation

- Native Android application project using Kotlin and Jetpack Compose.
- Local audio library discovery through MediaStore.
- Songs, albums, artists, and folder groupings.
- Search across track title, artist, and album.
- One Media3 playback service and one shared player session.
- Mini Player expands into Now Playing with an animated screen transition while controlling the same playback session.
- Frosted-glass Mini Player shows live playback progress and supports swipe-up expansion.
- Album artwork is attached to Media3 session metadata for system media surfaces.
- Frosted-glass surfaces and floating bottom navigation powered by the open-source SaltUI library.
- Album artwork loaded from the user's local media library.

## Build requirements

- JDK 21
- Android SDK Platform 37.1
- Android Gradle Plugin 9.3.1
- Gradle 9.5.0 or newer within the Kotlin 2.4.20 compatibility range

Open this repository in Android Studio and sync the Gradle project. The GitHub Actions workflow also runs the assembleDebug task and publishes the debug APK as a workflow artifact.

## Project identity

- App name: RYPLAY
- Application ID: app.riynk.ryplay
- Minimum Android: API 24
- Target SDK: 37

## Status

A debug APK was successfully assembled and uploaded by GitHub Actions on December 8, 2026. The player-experience polish commit is undergoing a fresh CI build. Physical-device installation, audio focus, Bluetooth/headset controls, and playback-resume behavior still require hands-on validation.

## Third-party licenses

The Apache License 2.0 text for SaltUI and AndroidX Media3 dependencies is included at [licenses/Apache-2.0.txt](licenses/Apache-2.0.txt). The repository's root GPL-3.0 license applies to RYPLAY-authored source; third-party components retain their own licenses.

## References and notices

See [docs/REFERENCE_AND_LICENSES.md](docs/REFERENCE_AND_LICENSES.md) for the Salt Player reference boundary, third-party licenses, and attribution.
