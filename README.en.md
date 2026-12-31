[Čeština](README.md) · **English**

# GC Watch

Offline geocaching on a watch. Send a point from the phone with one tap and the watch shows the way at once: on an offline map, or on a compass with the distance in metres. The app is for Wear OS and comes with a companion app for an Android phone.

It is developed and tested on a OnePlus Watch 2 (Wear OS 5) and a OnePlus Nord 2T.

## Why it exists

I needed four things at once: to send a point from the Geocaching app with its **Navigate** button, to see the direction immediately, to have the map offline, and to switch to a compass that shows metres.

| App | Offline map on the watch | Why it is not enough for me |
|---|---|---|
| [Google Maps](https://play.google.com/store/apps/details?id=com.google.android.apps.maps) | map only, no walking navigation | at the destination the navigation ends and the point disappears, but that is where the search for a cache begins |
| [Mapy.com](https://play.google.com/store/apps/details?id=cz.seznam.mapy) | yes (new) | watch support only with a subscription |
| [Locus Map](https://play.google.com/store/apps/details?id=menion.android.locus) | not verified | it was laggy on my watch |
| [Komoot](https://play.google.com/store/apps/details?id=de.komoot.android) | yes (new) | only routes planned in advance, mainly a tracker |
| [c:geo Wear](https://github.com/cgeo/cgeo-wear) | no | compass only, discontinued |
| [WristNav](https://play.google.com/store/apps/details?id=com.wristnav.app) | yes | its description mentions no hand-off from the Geocaching app |
| [Geooh GO](https://play.google.com/store/apps/details?id=com.mobiltal.geoohGO) | not stated | a paid app plus a subscription |

As of 31 December 2026.

## What it does

- **Target from the phone:** a `geo:` link (Geocaching, c:geo) or **Share → GC Watch** from Google Maps, Mapy.com and others. Short links need the internet. For places from Mapy.com it may be only the centre of the shared map; the phone says so.
- **Offline map** from Mapsforge files (`.map`), in seven looks.
- **Air line → walking route → target only**, switched with one button. The phone computes the route, and every time you switch it on again it is recomputed from where you are.
- **Compass** with the distance, GPS accuracy and optional cardinal points.
- **Points of interest:** 56 types; tap one to see what it is and how far, and navigate there.
- **Contour lines and marked hiking trails**, if the map carries them.
- **Updates of both the phone and the watch** with one button, from GitHub Releases.
- Czech, English and German.

## Map looks

<table>
<tr><td align="center"><img src="docs/looks/classic.webp" width="180" alt="Classic"><br>Classic</td><td align="center"><img src="docs/looks/light.webp" width="180" alt="Light"><br>Light</td><td align="center"><img src="docs/looks/hiking.webp" width="180" alt="Hiking"><br>Hiking</td><td align="center"><img src="docs/looks/geocaching.webp" width="180" alt="Geocaching"><br>Geocaching</td></tr>
<tr><td align="center"><img src="docs/looks/dark.webp" width="180" alt="Dark"><br>Dark</td><td align="center"><img src="docs/looks/geocaching-dark.webp" width="180" alt="GC dark"><br>GC dark</td><td align="center"><img src="docs/looks/night.webp" width="180" alt="Night"><br>Night</td></tr>
</table>

Prague with the same settings, only the look changes. Hiking follows the colours of the Mapy.com hiking map, Geocaching follows the Trails map of geocaching.com. Dark is for dusk and saves battery, Night is red to keep your eyes adapted to the dark. Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors.

## Installation

1. Download `mobile-release.apk` and `wear-release.apk` from the [latest release](https://github.com/Askew137/gc_watch/releases/latest).
2. Install the first one on the phone and the second one on the watch: with `adb install`, or with an app such as [Wear APK Install](https://play.google.com/store/apps/details?id=com.wearos.fileexplorer).
3. Allow GC Watch to "Install unknown apps" on both devices. From then on the phone offers new versions itself and sends them to the watch.

Keep the same version on the phone and the watch. When they differ, the phone notices and offers to align them.

## Maps and routing data

| File | Purpose | Source |
|---|---|---|
| `*.map` (Mapsforge) | the map on the watch | [OpenAndroMaps](https://www.openandromaps.org) (with contour lines and trails; unpack the `.zip`) or [BBBike](https://extract.bbbike.org) |
| `*.rd5` (BRouter) | routing, phone only | downloaded by the app from [brouter.de](https://brouter.de/brouter/segments4/) |

Add the map on the phone under **Maps & Routing** and send it to the watch from there. It is fast over Wi-Fi and slow over Bluetooth; an interrupted transfer continues where it stopped.

- Routing data is downloaded in the background in tiles of 5° × 5°, about 100 MB each. On mobile data the app asks first, and it offers an update when the server has clearly newer data.
- The watch picks its maps by location, or you tick them by hand. The map of one country may reach across the border: the Czech one from OpenAndroMaps contains a part of Saxony.
- The pencil renames a map. The copy on the other device is renamed too, at the latest when the two connect.

## Watch controls

| Where | What it does |
|---|---|
| `+` and `−` at the top, the crown | zoom |
| upper left | air line → route → target only |
| lower left | compass, and back to the map |
| upper right | turns the map once to the direction you are facing |
| lower right | centres the map, north up |
| bottom | menu |

- **Tap an icon** to see what it is and to navigate there. **Long press** picks any point. **Tap the target** to cancel it.
- **Quit the app in the menu**, on its first tab. The back gesture on the map does nothing on purpose, so that it does not get in the way of dragging.
- **Points of interest** have their own menu tab. The default choice matches the map of geocaching.com; benches, shelters, parking and more can be added. The night map draws neither points of interest nor house numbers.
- **GPS accuracy marked "≈"** is the app's own estimate from the number, geometry and signal strength of the satellites, because the OnePlus Watch 2 always reports 125 m to apps.

## How it was made

The code was written by Claude (mostly Sonnet 5.5, towards the end Opus 5.6) in Claude Code, from my prompts and field notes. Twenty versions came out between 11 November and 31 December 2026. November was about making the app work at all, December about making it pleasant to use. See the [release history](https://github.com/Askew137/gc_watch/releases) for details.

## Development

You need JDK 17 and Android SDK 35 (or Android Studio, which can download them). The phone needs Android 10 (API 29) or newer, the watch Wear OS 3 (API 30) or newer.

```bash
git clone https://github.com/Askew137/gc_watch.git
cd gc_watch
./gradlew :mobile:assembleDebug :wear:assembleDebug   # build
./gradlew testDebugUnitTest                           # tests
```

```
core/model/          shared data classes
core/communication/  messages and transfers between the phone and the watch
mobile/              phone app: receiving targets, maps, routing, updates
wear/                watch app
third_party/brouter/ routing engine (BRouter)
```

Built with Kotlin, Jetpack Compose, [Mapsforge](https://github.com/mapsforge/mapsforge), [BRouter](https://github.com/abrensch/brouter) and the Wearable Data Layer.

<details>
<summary><b>Releasing a new version</b></summary>

1. Raise `gcwatch.versionName` and `gcwatch.versionCode` in `gradle.properties` (they apply to both apps).
2. Commit, push and wait for a green CI.
3. Create a GitHub Release with the tag `v<versionName>`. CI attaches the signed `mobile-release.apk` and `wear-release.apk` (secrets `GCWATCH_KEYSTORE_*`).

- Updates only work with APKs signed with the same key and are confirmed on both devices. Play Protect may offer a scan; choose "Install without scanning".
- If the watch has no "Install unknown apps" setting, use `adb shell appops set com.askew137.gcwatch REQUEST_INSTALL_PACKAGES allow`.
- The APK goes to the watch over local Wi-Fi first and over Bluetooth only then. If the watch does not get it, the phone updates itself and the watch catches up with the button that aligns the versions.
- Publish an uncertain version as a **pre-release** first: the app reads `releases/latest`, so it will not offer it. Android does not install an older version without uninstalling, so a mistake is always fixed by a higher version.
- Testing without GitHub: `-Pgcwatch.updateUrl=http://10.0.2.2:8000/latest.json` (debug build, JSON shaped like `releases/latest` of the GitHub API).

</details>

## License

[GPL-3.0](LICENSE). The bundled BRouter has its own MIT license in `third_party/brouter`. The icons in `wear/src/main/resources/assets/symbols/gcw` are adapted from [Maki](https://github.com/mapbox/maki) (CC0).
