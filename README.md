# DEV Emulator

DEV Emulator is an Android application project for running supported Windows PC games on Android.

## Engine status

The current repository contains the DEV Emulator Android interface and supporting import/mod-management code. **It does not yet contain a working Wine + Box64 execution environment.** The Winlator source pinned under `vendor/winlator` is upstream source code, not an integrated runtime. Do not treat its presence as proof that Windows games can launch.

The app must not report universal compatibility. Windows game support depends on the CPU architecture, Wine build, Box64 build, graphics driver/backend, required Windows components, memory, and the individual game.

## Device compatibility diagnostics

`EngineDeviceProfile` reports Android-visible device facts (ABIs, SoC identifier, and whether Android advertises Vulkan). These are diagnostic hints only. They do not certify a graphics backend or game compatibility. GPU vendor/renderer detection requires a real graphics-context probe and must be validated on physical devices.

## Required engine integration milestones

1. Port and license-audit the upstream Android runtime components without replacing DEV Emulator branding.
2. Build and package the required ARM64 native libraries and a compatible Linux userspace/root filesystem.
3. Implement the JNI/process-supervision bridge for Wine and Box64, with safe process cleanup and logs.
4. Connect a real display, audio, touch, keyboard, and game-controller input pipeline.
5. Implement graphics backend discovery and selection; test Mali and Adreno devices independently.
6. Connect game installation, per-game profiles, and manifest-based mod deployment to actual game directories.
7. Run smoke tests and representative game tests on physical devices, beginning with the Vivo V27e / Mali-G57 target.

A successful Gradle build verifies compilation only. It does not prove that Wine starts, a Windows executable runs, or a game is playable.
