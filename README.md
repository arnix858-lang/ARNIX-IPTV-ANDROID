# ARNIX IPTV Android

Android IPTV application project for phones and Android TV.

## Target features

- M3U / M3U8 playlist import
- Ace Stream content IDs (`acestream://...`)
- Built-in Ace Stream Engine in the same installation package
- EPG support
- Channel categories and favorites
- Remote-control friendly Android TV interface

## Engine integration approach

The build pipeline starts from the official Ace Stream Media Android source:
https://github.com/acestream/acestream-media-android

The upstream project packages Ace Stream Engine and the media application into one installation package. The engine and media library still run in separate Android processes. This separation is part of the upstream project's licensing architecture.

The upstream source is fetched during the GitHub Actions build; it is not copied into this repository yet. The first workflow is an upstream build/integration check, not a finished ARNIX-branded player. The next development stage is to bring the application source under this repository and implement the ARNIX IPTV interface and playlist/EPG features.

## Build

1. Open the **Actions** tab.
2. Select **Build ARNIX IPTV Android**.
3. Press **Run workflow**.
4. Download the APK artifact if the build succeeds.

The upstream Android project is old and uses legacy Android Gradle Plugin and repositories. A failed workflow may indicate an upstream dependency or compatibility issue; it does not mean an APK was produced.

## Licensing

Ace Stream Engine is distributed under MIT terms. The Ace Media Library is a VLC-derived component under GPLv3 or later. Other bundled libraries and proprietary engine payloads may have their own terms. Review all upstream licenses and distribution permissions before publishing or distributing a modified APK.

This repository's own build and integration scripts are provided under the MIT License. See upstream project licenses before redistributing upstream components.
