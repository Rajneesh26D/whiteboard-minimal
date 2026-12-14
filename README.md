# Whiteboard Minimal

A zero-lag, minimalist Android whiteboard: one smooth pen, a huge colour studio, two erasers, undo/redo and an endless vertical page. Built with 100% Kotlin, Jetpack Compose (minimal floating UI) and a custom hardware-accelerated `View` for drawing.

## Why it feels instant

- **Unbuffered touch**: `requestUnbufferedDispatch()` on every `ACTION_DOWN`.
- **Historical points** from `MotionEvent` are folded into the stroke, so fast flicks stay smooth.
- **Quadratic Bézier smoothing** through segment midpoints.
- **Two-layer rendering**: finished strokes live on one viewport-sized transparent bitmap; the active finger draws a single path on top. Per-frame cost stays flat even with thousands of strokes.
- Only visible actions (bounding-box culling) are replayed when the viewport moves.

## Features

- **Handwriting first** — one smooth pen (no highlighter or shapes) plus a separate glowing-text stamp. Round cap/join, anti-aliased, dithering, a genuinely thin 1–24 dp range with Fine (1.5) / Medium (3) / Bold (6) / Marker (12) presets.
- **Two pens** — pen slot 1 and pen slot 2 keep independent colours and widths, so switching ink is one tap instead of reopening the colour studio.
- **Glow text** — tap with the Glow tool, type, pick red, yellow or green, and place neon text that keeps its own soft halo. Line and Free erasers both remove stamps.
- **Colour studio** — 62 curated swatches in six categories, an interactive HSV saturation/value square, a 360° hue bar, validated `#RRGGBB` input and the last 10 used colours.
- **Dual eraser** — pixel-accurate Free Eraser (`CLEAR` on the transparent stroke bitmap, adjustable 8–48 dp) and whole-stroke Line Eraser with fast segment-vs-polyline hit testing. Tapping the eraser button always shows both modes.
- **Undo / redo** — 50 snapshots covering pen strokes, eraser strokes, line-erase deletions and Clear.
- **Infinite vertical canvas** — one finger always draws instantly; two fingers drag with inertial fling; a 36 dp finger guard turns accidental double-taps into scrolling; a thin right-edge thumb scrolls one-handed.
- **Adaptive black & white** — pure black ink on the white page and pure white ink on the black page follow the theme; chromatic colours keep their exact ARGB values. System bar icons switch with the theme.
- **Maximised drawing space** — compact pill toolbar, one-tap collapse to a 36 dp translucent handle, and the toolbar fades to 15% and stops intercepting touches while you draw.
- **Screen stays awake** — the window keeps the display on while the board is open and releases it in the background.
- **Top quick bar** — two pens, eraser (with a free/line mode menu), the glow-text tool, undo and redo stay pinned to the top edge, so the tool you need is always one tap away. The eraser remembers whether you last used the Free or Line eraser.

## Architecture

```
app/src/main/java/com/whiteboard/minimal/
├── MainActivity.kt                 edge-to-edge, system bar contrast
├── data/
│   ├── CanvasModels.kt             @Serializable models + colour logic
│   └── CanvasRepository.kt         atomic JSON save (temp + rename, backup)
├── viewmodel/
│   └── WhiteboardViewModel.kt      StateFlow, undo/redo, debounced autosave
├── ui/
│   ├── WhiteboardScreen.kt         AndroidView + floating overlays
│   ├── theme/Theme.kt              pure black / pure white M3 schemes
│   ├── canvas/
│   │   ├── StrokeHitTester.kt      pure Kotlin line-erase maths
│   │   └── WhiteboardCanvasView.kt rendering + touch + scrolling
│   └── components/
│       ├── TopToolBar.kt
│       ├── FloatingToolbar.kt
│       ├── ColorPickerSheet.kt
│       ├── ThicknessPopover.kt
│       ├── EraserModePopover.kt
│       ├── GlowTextDialog.kt
│       └── EdgeScrollBar.kt
```

State lives in `WhiteboardUiState` (`StateFlow`) and flows one way: the view reports completed actions, the ViewModel owns the immutable action list, Compose re-renders the canvas from it. Autosave debounces 1500 ms and also saves immediately in `onPause()`.

## Build

The project targets `minSdk 26`, `targetSdk 35`, `compileSdk 35`.

```sh
adev ./gradlew assembleDebug --console=plain
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or open `app/build/outputs/apk/debug/app-debug.apk` with Android's installer.

## Tests

```sh
# JVM unit tests: hit testing, colour adaptation, JSON round trip
adev ./gradlew testDebugUnitTest --console=plain

# Compile the instrumented Compose UI tests (run with a connected device)
adev ./gradlew assembleDebugAndroidTest --console=plain
adev ./gradlew connectedDebugAndroidTest --console=plain
```
