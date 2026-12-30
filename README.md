# CITYLINE 3D

**CITYLINE 3D** is a vertical, native Android world-tour 3D hover-runner built with **C++20 (Android NDK + OpenGL ES 3.0)**, **Kotlin**, and **Jetpack Compose**.

## Features

- **Native C++20 OpenGL ES 3.0 Engine (`libcityline_native.so`)**
  - Multi-pass **HDR Bloom** (offscreen FBO extraction + ping-pong separable Gaussian blur)
  - **ACES Filmic Tone Mapping**, kinetic speed-warp chromatic aberration, and dynamic vignette
  - Zero-GC **600-particle C++ physics pool** (plasma thruster trails, bouncing asphalt debris, coin fountains, rain streaks)
  - Procedural skyscraper window grids, wet-asphalt rain reflections, streetlight pools, and dynamic hover-craft headlight cones
- **4 Sculpted 3D Aerospace Hover-Crafts (Hangar)**
  - **Vortex** (Aero Coupe), **Valkyrie** (Forward-Swept Interceptor), **Phantom** (Stealth Delta), and **Solaris** (Twin-Boom Prototype)
  - Smooth continuous **free-drag steering**, hover-jump, **aero-skim** under overhead gantries, and mid-air fast-drop
- **5 World-Tour Cities (Non-Looping Dynamic Routes)**
  - **Istanbul** (Galata Tower & Bosphorus Bridge)
  - **Tokyo** (Tokyo Tower & animated 3D Shinkansen bullet train)
  - **Paris** (Eiffel Tower)
  - **New York** (Empire State Art Deco skyline)
  - **Cairo** (Great Pyramids of Giza)
- **6 Dynamic Random Street Events**
  - Rain Storm (+50% score, wet reflections, crosswind), Cargo Drone (coin shower), Night Blackout (2× coins, glowing skyline & headlights), Rush Convoy, Tailwind Tunnel (low-gravity leaps), and Roadwork Gauntlet (shield reward)
- **Integrated Transit & City Border Puzzles**
  - In-motion 3-lane highway/metro split signs + bullet-time city border checkpoints (Route Switches, Fare Balance, Signal Code)
- **Core Runner Systems & Settings**
  - Coin economy, 5 collectible/upgradeable power-ups (Magnet, Thruster Boost, 2× Score, Shield, Turbo), 3-mission sets leveling permanent score multiplier, Revive, Daily Bonus
  - **Settings:** 3D Graphics Quality (Low/Med/High), Camera View (Dynamic/Close/Wide), Steering Sensitivity slider, Speed & FPS Telemetry, Sound FX, Haptics
  - **4 Languages:** Turkish (`TR`), English (`EN`), German (`DE`), Spanish (`ES`)

## Building

Requires Android SDK 35, Android NDK `28.2.13676358`, and CMake `3.22.1`.

```bash
./gradlew testDebugUnitTest assembleDebug
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`
