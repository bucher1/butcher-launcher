# Butcher Launcher

Minimal dark OEM Android car launcher built for widescreen head units and Carlinkit AI boxes (Android 13+).

## Features

- **3D Live Map:** Smooth 60 fps MapLibre GL vector map with directional 3D buildings, atmospheric horizon fog, anti-breathing speed-adaptive zoom & highway pitch, 3 dark presets (Butcher Default, Charcoal Matte, OLED Stealth), and a speed-reactive vector Slender Chevron cursor.
- **Offline-First & Smart Sync:** Downloadable GCC maps and road speed limits, offline satellite (NMEA) clock sync, parked GPS drift suppression, automatic sync on unmetered Wi-Fi connect, and under-500 MB auto-updates on mobile hotspots.
- **Clean Cockpit HUD:** Classic stacked speedometer with speed-limit sign, auto-trip detection with parked trip summary pill, smoked-glass music card with whisper-subtle album art glow, customizable dock, and fast app drawer.
- **Theme-Matched Settings:** Monochrome Obsidian Steel settings with live dashboard Peek and borderless glass controls.

## Build

```bash
./gradlew :app:spotlessCheck :app:lintDebug :app:testDebugUnitTest :app:assembleDebug
```

## License

Apache License 2.0 — see [LICENSE](LICENSE) and [NOTICE](NOTICE).
