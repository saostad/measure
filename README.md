<img src="assets/icon.svg" width="64" height="64" alt="">

# Measure — Native AR Ruler for Android

A fast, native Android 17 AR measuring app built with **Kotlin 2.5**, **Jetpack Compose**, **ARCore 1.58 (Depth API + Plane Detection + Anchors)**, and **OpenGL ES 3.0**.

## Features

- **7 AR Measurement Modes**
  - **Line**: 3D point-to-point length with live preview and magnetic point snapping (3.5 cm).
  - **Height**: Gravity-aligned vertical height measurement (supports measuring people, cabinets, and doors into open air).
  - **Angle**: 3-point 3D angle measurement using numerically stable `atan2` math with rendered vertex arc.
  - **Distance**: Live laser-distance meter from camera optical center to target surface with dashed line and pin-to-save.
  - **Area & Perimeter (Polygon)**: Multi-corner planar 3D polygon measurement using Newell best-fit plane projection, 2D Shoelace area, and 2D ear-clipping triangulation (supports concave L-shaped rooms, vertical walls, and tilted roofs).
  - **Cube (3D Box)**: Width, depth, height, base area ($S$), total surface area, perimeter ($P$), and volume ($V$) with closest-edge zero-parallax height projection.
  - **Cylinder**: Radius, height, base area ($S$), circumference ($P$), and volume ($V$) rendered with a 12-rib wireframe overlay.
- **Accuracy Engine**
  - 5-point cross-kernel spatial median depth denoising (`DepthHitFilter`).
  - Foreground-aware Plane + Depth fusion so aiming at foreground furniture never shoots through to the wall/floor behind.
  - Adaptive outlier-rejecting temporal smoothing and live ARCore SLAM anchor drift synchronization.
- **Archive, Folders & Sharing**
  - Annotated snapshot capture via `PixelCopy` with measurement badges rendered into saved photos.
  - Frosted glass Archive with project cards, folders, rename/move/delete, unit switching (`m`, `cm`, `mm`, `ft`, `in`), and Android Share Sheet export.
- **Emulator Reality-Scene Fallback**
  - On ARCore devices (e.g. Pixel 11 Pro), uses live ARCore + Depth API.
  - On emulators without ARCore, automatically switches to calibrated OpenGL ES 3.0 textured reality scenes for testing all 7 tools.

## Tech Stack

- **Android 17** (`compileSdk 37.1`, `targetSdk 37`, `minSdk 26`)
- **Gradle `9.9.2`**, **AGP `9.5.3`**, **Kotlin `2.5.0`**
- **Jetpack Compose BOM `2026.12.00`**
- **ARCore SDK `1.58.0`** + **OpenGL ES 3.0**
- **Kotlinx Serialization `1.13.0`**

## Build & Test

```bash
# Run unit tests (including Redwood, TUM, and SUN RGB-D accuracy tests)
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Install on connected Android device
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
