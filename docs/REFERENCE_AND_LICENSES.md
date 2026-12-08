# Visual reference and third-party notices

## Salt Player as the product reference

RYPLAY uses public Salt Player screenshots as visual references for information hierarchy and interaction patterns:

- Song library and alphabetical browsing.
- Album and artist collections.
- Strong, centered album artwork on the playback screen.
- Compact playback controls and a persistent mini player.
- A floating, translucent navigation surface.
- A restrained dark palette with artwork-led accents.

The screenshots and artwork shown in Salt Player listings or third-party articles are reference material only. They are not bundled as RYPLAY assets. RYPLAY displays album covers supplied by the user's own local music files.

Reference links:
- [Salt Player on Google Play](https://play.google.com/store/apps/details?id=com.salt.music)
- [Salt Player public repository and project notices](https://github.com/Moriafly/SaltPlayerSource)
- [SaltUI source repository](https://github.com/Moriafly/SaltUI)

## What is and is not open source

Moriafly/SaltPlayerSource describes itself as the release, feedback, and announcement repository for Salt Player. It is not the source tree for the complete Salt Player application. Its MIT-licensed repository contents therefore do not grant permission to copy the proprietary app, screenshots, branding, or artwork wholesale.

SaltUI is a separate open-source Compose UI component library that the Salt Player project points to. RYPLAY consumes the published io.github.moriafly:salt-ui:3.1.0 library for glass materials and the floating bottom bar. SaltUI is licensed under Apache License 2.0. The RYPLAY source does not copy Salt Player's proprietary application implementation.

## Third-party components

A full copy of the Apache License, Version 2.0, is included in `licenses/Apache-2.0.txt` for redistributed dependencies covered by that license.

### SaltUI

- Component: io.github.moriafly:salt-ui:3.1.0
- Project: https://github.com/Moriafly/SaltUI
- License: Apache License 2.0
- Copyright notice in upstream project: Copyright 2023-2026 Moriafly

### AndroidX Media3

- Components: androidx.media3:media3-exoplayer:1.11.1, androidx.media3:media3-session:1.11.1
- Project: https://developer.android.com/jetpack/androidx/releases/media3
- License: Apache License 2.0

### RYPLAY

The RYPLAY repository's existing GNU GPL v3 license remains in place for RYPLAY-authored code. Third-party dependencies remain under their respective licenses. This notice is a summary; consult the upstream license texts for the complete terms.
