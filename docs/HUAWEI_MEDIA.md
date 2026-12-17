# Official device artwork and optional media cache

The initial catalog uses 16 known Huawei model IDs. When a paired device connects or its details open, the application requests the single model/color pack. Detection uses the advertised submodel; persistent identity is written only when the beacon address matches the current paired address. Rotating BLE addresses cannot reliably identify a classic Bluetooth pair; unknown colors use the vendor manifest default (black for the bundled 6i fallback).

The 6i animations remain bundled. Other assets are cached per model/color in the app cache, bounded to 96 MiB, no network on the UI thread. The optional media prerelease contains converted animation archives; Huawei's own source ZIP remains a static fallback if conversion or release delivery is unavailable. Alpha masks are validated; missing or incompatible clips retain static artwork. No firmware flashing or new Bluetooth commands are included. Tutorial audio is opt-in playback only.

Testing: airplane mode/offline fallback, three 6i colors, rotating Bluetooth addresses, opening gestures/find/fit, widget and notification update, cache disabled, unlisted model, missing clip, Light/Dark/AMOLED. Other model packs require visual review before claiming full support.
