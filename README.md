# Butcher Launcher

Standalone Android car launcher designed for widescreen head units and Android AI boxes (Carlinkit, Android 13+).

## Phase 1 Foundation (`v0.1.0`)

- **Center-locked 3D live map:** Smooth 60 fps MapLibre GL vector map powered by OpenFreeMap, with airport runway horizon aliasing fixed and zero layout shift when the floating music card appears or hides.
- **Worldwide offline maps & speed limits:** Cache vector map tiles + OpenStreetMap `maxspeed` road limits for a configurable radius (`25 km`, `50 km`, or `100 km`) around your live GPS location anywhere in the world, plus a one-tap Bahrain preset.
- **Proven GPS & Speedometer:** Cold-start persisted last-known location, speed smoothing with dead-zone hysteresis, and live speed-limit sign display.
- **MediaSession music control:** Native Android media controls with album art, playback progress, and automatic hide when idle.
- **App Drawer & customizable Dock:** Fast app launcher with search and long-press pin/unpin to dock.
- **Wide-screen Settings:** Opens fully expanded on first tap with 5 focused tabs (`Appearance`, `Clock & Units`, `Music & Dock`, `Offline Map`, `System`).

## Build

```bash
./gradlew :app:spotlessCheck :app:lintDebug :app:testDebugUnitTest :app:assembleDebug
```

## License

Licensed under the [Apache License, Version 2.0](LICENSE). See [NOTICE](NOTICE) for open-source attributions.
