# Salt Player UI implementation reference

This document is the visual and interaction contract for the RYPLAY UI rework. It is intentionally written before the UI implementation so that screen structure is not invented during coding.

## Product boundary

- RYPLAY remains the app name and package: `app.riynk.ryplay`.
- Keep the existing MediaStore library and the single Media3 `MusicPlaybackService` / `MediaController` playback path unless a measured defect requires a change.
- Do not copy Salt Player's APK, decompile it, copy proprietary app source, use its logo/branding, or bundle its store screenshots and artwork as app assets.
- Use the user's own local music artwork. Do not fabricate audio-quality, codec, bitrate, artist, or album metadata when MediaStore does not provide it.
- Salt Player is the reference for the visible product experience; it is not the RYPLAY identity.

## Sources and reference strength

1. **Current official app listing** — [Salt Player on Google Play](https://play.google.com/store/apps/details?id=com.salt.music). The listing was checked on 2026-12-09 and reports an update on 2026-12-02. Its current screenshots are the primary public visual references for the playback screen, settings surface, and landscape presentation.
2. **Official release notes** — [SaltPlayerSource releases](https://github.com/Moriafly/SaltPlayerSource/releases). The 12.8.0 release was published 2026-12-03. Its notes describe the default/circular player styles, dedicated player wallpaper settings, classic/capsule mini-player styles, SaltUI material choices, and smoother mini-player/player artwork transitions.
3. **Official open-source UI toolkit** — [Moriafly/SaltUI](https://github.com/Moriafly/SaltUI), Apache-2.0. RYPLAY may use published SaltUI components under their license, but SaltUI is a component library, not the complete Salt Player application.
4. **Secondary older library screenshots** — used only to confirm the library's information architecture (navigation drawer, song list, collection tabs, and compact bottom player). They are not treated as pixel-accurate references for the current release.

### Official screenshot URLs

These URLs are references only; they are not copied into the APK or bundled into the application.

- Current playback screen: https://play-lh.googleusercontent.com/xok5XTF7FbX-cDW6zUKIYdGZsKhAaH_e6McssXhljESRboH2OqVqlK4x5xqwwhyDsgl84hiptnKNav3oKxpP4Q=w526-h296
- Audio output / device screen: https://play-lh.googleusercontent.com/589v1v03KhqTYPYDexFZxruhHGg4VfiG_bekll3792rG99tMVdKVJxkUG2i7_XifKdizLehN9YfRHraUkrO7AF4=w526-h296
- Settings screen: https://play-lh.googleusercontent.com/mRRPDpLHK-VvndcUfKMFuKKDkMr-61WN-2q0KD1XH-CHIMsDRPTHaQYQg4sIcC6JvsGSwuBUlYYUiWpsxUjZ1A=w526-h296
- Landscape playback / lyrics: https://play-lh.googleusercontent.com/LMhmv-fx4n5-7lDpojWMi3BgkqFbtK4-Uu625qniR_nxurdpoaryQO_P1rRppuaGqHr_G5v__Dm6_-kdltw3FiI=w526-h296

## Required RYPLAY screen behavior

### Library

- Use a compact mobile-native header with navigation access and search.
- Provide the Salt Player-style library destinations: Songs, Albums, Artists, Folders, and Playlists; expose scan/library tools and Settings as secondary navigation destinations.
- Songs are presented as a dense, readable list with local artwork, title, artist/album metadata, and a contextual item menu. Add a fast alphabetical index only when the list is long enough to need it.
- Album, artist, and folder entries open their own detail/list context. Selecting a collection must queue that collection's tracks, not merely play its first song and then continue through unrelated library items.
- Collection counts, empty states, sort order, and search results must derive from real library data.

### Mini Player

- Keep one active playback source shared with Now Playing.
- Use a compact capsule/sheet with the current local artwork, title, artist, play/pause, and queue access.
- The surface must use an actual SaltUI frosted/blur glass material, not just a translucent flat color.
- Tapping or swiping up expands into Now Playing. Preserve the same artwork and playback state through the transition.

### Now Playing

- Follow the current official playback screenshot's hierarchy: track title/artist at the top, a prominent centered square artwork, optional audio details only when real metadata exists, a thin seek/progress line with elapsed/total time, primary previous/play-pause/next controls, and a lower row of playback tools.
- Use artwork-led/dynamic background treatment rather than a fixed RYPLAY blue gradient.
- Support landscape layout without clipping controls or artwork.
- Seek must support dragging, not just tapping.
- Mini Player and Now Playing must not create separate players or duplicate progress indicators.

### Settings and secondary destinations

- Settings should be a real destination, not a decorative button. Expose only controls that have working behavior.
- A control without an implemented backend must not be displayed as if it works.
- Do not claim Salt Player parity for advanced audio output, equalizer, lyrics, statistics, or system integrations until those capabilities are implemented and tested.



## Current branch implementation status

Implemented in the work branch:
- Side navigation for Songs, Albums, Artists, Folders, and Playlists.
- Search and sort modes for title, artist, album, and duration.
- MediaStore rescan action.
- Collection-scoped playback queues and full-path folder grouping.
- Local persistent playlists with create, add-song, and play actions.
- Compact SaltUI blur Mini Player and updated Now Playing structure.

Still requires visual/device verification:
- Inspect emulator screenshots against the current official Salt Player reference.
- Verify artwork continuity, landscape layout, insets, and playback controls on a device.
- Add no nonfunctional destinations or pretend controls.

## Acceptance checks before publishing an APK

- Capture the RYPLAY library, mini-player, Now Playing, and landscape screens from an Android emulator or device.
- Compare the captures side-by-side with the official references above; record any deliberate differences caused by RYPLAY branding or unavailable proprietary features.
- Verify every visible control has a working action; do not leave sample/decorative buttons.
- Verify the single Media3 session remains active while the Mini Player expands and collapses.
- Verify the collection queue contains only the selected album, artist, or folder tracks.
- Verify portrait and landscape layouts, system bars/insets, and a clean install.
- A successful Gradle build alone is not UI acceptance.

## Licensing notes

SaltPlayerSource is the official release/feedback repository, not the complete Salt Player source tree. Its MIT license does not grant rights to Salt Player's proprietary application source, logo, or artwork. SaltUI is separately Apache-2.0 licensed. Keep RYPLAY's own license and retain the copyright/license notices of every third-party dependency or copied component.
