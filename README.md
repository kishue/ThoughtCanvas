# ThoughtCanvas — Android Digital Drawing App

A smooth, easy-to-understand native Android drawing app built with **Kotlin**, **Jetpack Compose**, **Material 3**, and a double-buffered custom `DrawingCanvasView`. Designed for capturing thoughts, sketches, doodles, and diagrams effortlessly.

## Download APK

- **Direct download (Android 7.0+):** [ThoughtCanvas-v1.0.0.apk](https://github.com/kishue/ThoughtCanvas/raw/main/releases/ThoughtCanvas-v1.0.0.apk) (16 MB debug build)

## Features

- **Smooth Drawing Engine**
  - Double-buffered offscreen `ARGB_8888` bitmaps per layer for consistent 60–120 fps performance.
  - Historical `MotionEvent` sampling with midpoint quadratic Bézier smoothing and stylus pressure support.
  - **6 Expressive Brushes**: Pen, Pencil (procedural graphite texture), Marker (uniform translucent highlighter), Airbrush (soft feathered blur), Calligraphy (velocity & angle responsive thick-thin nib), and Neon (outer bloom + hot core).
- **Essential Tools**
  - **True Transparent Eraser**: Uses `PorterDuff.Mode.CLEAR` on ink layers so paper colors and grid lines stay intact underneath.
  - **Paint Bucket (Flood Fill)**: Fast non-recursive scanline flood fill with adjustable edge tolerance and background coroutine execution.
  - **Shapes & Diagrams**: Line, Arrow, Rectangle, Rounded Rectangle, Circle/Oval, and Triangle with outline or filled mode.
  - **Eyedropper Color Picker**: Floating magnifier loupe hovering above your finger while sampling.
- **Color Studio**
  - Interactive 2D Saturation/Value picker, rainbow Hue slider, Opacity control, Hex input (`#RRGGBB`), recent colors history, and 4 curated palettes (*Essentials*, *Warm Sketch*, *Pastel Notes*, *Neon Glow*).
- **Layers & Paper Templates**
  - Up to 4 layers with visibility toggles, opacity sliders, thumbnail previews, merge down, and delete/clear.
  - Paper styles: Blank, Dot Grid, Square Grid, and Ruled Lines across 6 light and dark paper colors.
- **Gestures & Memory**
  - Pinch with 2 fingers to zoom (`50%–500%`) and pan; tap the zoom pill to reset.
  - 2-finger tap to **Undo** / 3-finger tap to **Redo** (memory-bounded dirty-rectangle pixel patch stack).
  - Toolbars gently fade while stroking for distraction-free drawing.
- **Auto-Save Gallery & Export**
  - Local lossless layer PNG auto-save + thumbnails in **My Thoughts** gallery (rename, reopen, delete).
  - Save full PNG or transparent ink-only PNG directly to `Pictures/ThoughtCanvas` via `MediaStore` (scoped storage on Android 10+).
  - Share instantly via Android's native share sheet (`FileProvider`).

## Project Structure

```text
ThoughtCanvas/
├── app/src/main/java/com/thoughtcanvas/app/
│   ├── MainActivity.kt              # Edge-to-edge host, permissions, sheets, gallery overlay
│   ├── DrawingViewModel.kt          # Immutable state, async flood fill, auto-save, layer ops
│   ├── model/DrawingModels.kt       # Tool, Brush, Shape, Paper, Layer, and Sketch models
│   ├── engine/
│   │   ├── DrawingCanvasView.kt     # Hardware-accelerated view + offscreen layer buffers
│   │   ├── FloodFill.kt             # Non-recursive scanline flood fill algorithm
│   │   ├── ColorUtils.kt            # ARGB/HSV/hex math and curated palettes
│   │   ├── StrokeGeometry.kt        # Bezier smoothing, calligraphy width, arrows, transforms
│   │   └── UndoRedoManager.kt       # Bounded dirty-rectangle history stack
│   ├── data/SketchRepository.kt     # JSON index, layer PNG storage, MediaStore, FileProvider
│   └── ui/
│       ├── theme/Theme.kt           # Warm studio light & slate dark Material 3 themes
│       ├── GalleryScreen.kt         # Saved thoughts thumbnail grid
│       └── components/              # TopFloatingBar, BottomToolDock, ToolSheets
└── app/src/test/java/.../engine/    # JVM unit tests for ColorUtils, FloodFill, Geometry, UndoRedo
```

## Build & Run

- **Requirements**: Android Studio Ladybug+ (or Gradle 8.8 / JDK 17+) and Android SDK 35 (`minSdk 24`).
- **Build Debug APK**:
  ```bash
  ./gradlew assembleDebug
  ```
  Output: `app/build/outputs/apk/debug/app-debug.apk`
- **Run Unit Tests**:
  ```bash
  ./gradlew testDebugUnitTest
  ```
- **Install on a Connected Device**:
  ```bash
  adb install -r app/build/outputs/apk/debug/app-debug.apk
  ```
