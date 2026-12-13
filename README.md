# ARNIX IPTV Android

ARNIX IPTV is an Android phone / Android TV client with an Ace Stream channel search catalogue and an in-app Media3 player.

## Architecture

- **Ace Stream Engine is installed separately** by the user. This repository does not bundle, compile, download, or redistribute the engine.
- ARNIX searches the Ace Stream Search API and displays channel names, availability, bitrate and category.
- Search currently uses the documented server-side endpoint `https://search.acestream.net` with the public beta key `test_api_key`. API access and quotas may change; production use should use a registered API key if required by Ace Stream.
- Playback uses the separately running local engine HTTP API at `127.0.0.1:6878`.
- The built-in Media3 ExoPlayer plays the engine's HLS output from `/ace/manifest.m3u8?infohash=...`.
- If the engine is not running, ARNIX displays an installation/startup message. The user must open Ace Stream separately and start its engine.

## Build

1. Open **Actions**.
2. Select **Build ARNIX IPTV Android**.
3. Press **Run workflow**.
4. Download the `ARNIX-IPTV-debug` artifact after a successful build.

The workflow builds only this Android application. It does not fetch or package Ace Stream Engine.

## Permissions and network

The app needs Internet access. Cleartext HTTP is enabled for the local engine endpoint on `127.0.0.1:6878`. Search requests use HTTPS.

## Licensing

Media3 is distributed under its own license. Ace Stream Engine is not included in this APK; users install it independently and are responsible for complying with its terms and applicable content rights.
