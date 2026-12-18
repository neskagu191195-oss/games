# TV Arcade 2.0 — Phase 1

## What changed
- Replaced the old three-button `MenuActivity` with a native Android TV launcher shell.
- Added a left vertical navigation rail: Home, All Games, Favorites, Achievements, Profile, Settings.
- Added a featured Space game panel and game cards for the three existing native games.
- Added TV-friendly focus states, D-pad navigation targets, selected-state styling and a Back-to-Home behavior.
- Existing game activities and engines were intentionally left unchanged:
  - `MainActivity` — Космос
  - `SeaActivity` — Глубина
  - `ArenaActivity` — Неон-арена

## Technology choice
The new shell uses native Android Views in Kotlin, not Compose. The current project does not include Compose dependencies and targets API 21. For this first safe UI replacement, native Views avoid a broad Gradle/toolchain migration and keep compatibility with the existing project. Compose can be considered later if the minimum supported Android TV version and build environment are updated.

## Build / verification
The source archive did not include a Gradle wrapper, and Gradle is not installed in the execution environment, so an APK build could not be run here. Open the project in Android Studio and run `:app:assembleDebug` to compile and verify on an Android TV emulator/device.

## Next implementation steps
1. Replace placeholder glyph artwork with actual local 16:9 game key art and a TV launcher banner.
2. Move the current `games` list into a dedicated `GameCatalog`/registry so new games can be added without editing the menu.
3. Add a real Settings screen and persist options.
4. Implement new game #1 (recommended: Tank Battle) as a separate game Activity using the shared TV input conventions.
5. Add Room/DataStore only when the profile, achievements and shared progression are implemented.
