# Fuelo Map (Android)

A modern, Material You Android client for browsing live fuel prices from Fuelo.net on a free GPU-rendered vector map.

## Features
- **Free Vector Maps:** Powered by [MapLibre Native](https://maplibre.org/) + [OpenFreeMap](https://openfreemap.org/) (no API keys required), with custom Google Maps–inspired colored dark terrain (forest-green parks, navy water, amber motorways) and a Light/Dark theme toggle.
- **Material You Dynamic Color:** Automatically adapts to your Android 12+ wallpaper palette.
- **Google Maps–Style Responsive & Foldable UI:**
  - **Compact / Folded:** Draggable bottom sheet over full-screen map with floating city search bar, fuel chips, and My Location FAB.
  - **Unfolded / Tablet:** Two-pane side-by-side layout respecting foldable hinge bounds (`androidx.window` `FoldingFeature`).
  - **Tabletop Posture:** Top map + bottom station panel.
- **Smart Fuel Modes:** Nearby, Cheapest Nearby (5 km), Cheapest in Radius (`2 / 5 / 10 / 25 / 50 km`), and City (Bulgarian presets + live OpenStreetMap Nominatim search).
- **Complete Station Price Board:** Fuel chips control the map price pills and ranking, while tapping any station displays **all** fuel types & prices offered at that station plus one-tap **Directions** and **Fuelo.net** links.

## Building Locally

```bash
./gradlew assembleDebug
# or
./gradlew assembleRelease
```

## Releases

Pushing a tag matching `v*` (e.g., `git tag v1.0.0 && git push origin v1.0.0`) automatically triggers the GitHub Actions workflow in `.github/workflows/release.yml`, builds the APK, generates SHA-256 checksums, and publishes a GitHub Release.

Optional repository secrets for custom release signing:
- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

If omitted, CI signs the release APK with the standard debug keystore so it remains directly sideloadable.
