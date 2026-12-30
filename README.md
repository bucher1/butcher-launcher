# Butcher Launcher

Minimal dark OEM Android car launcher built for widescreen head units and Carlinkit AI boxes (Android 13+).

## Features

- **3D Live Map:** Smooth 60 fps MapLibre GL vector map with 3D buildings, 3 dark presets (Butcher Default, Charcoal Matte, OLED Stealth), and a crisp vector vehicle cursor.
- **Offline-First:** Downloadable GCC maps and road speed limits, offline satellite (NMEA) clock sync, and parked GPS drift suppression.
- **Clean Cockpit HUD:** Compact inline speedometer with speed-limit sign, smoked-glass music card with scrubber, customizable dock, and fast app drawer.
- **Theme-Matched Settings:** Monochrome Obsidian Steel settings with live dashboard Peek and borderless glass controls.

## Build

```bash
./gradlew :app:spotlessCheck :app:lintDebug :app:testDebugUnitTest :app:assembleDebug
```

## License

Apache License 2.0 — see [LICENSE](LICENSE) and [NOTICE](NOTICE).
