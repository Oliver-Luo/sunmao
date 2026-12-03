# 榫卯 (SunMao)

A spatial magnetic-joinery micro-workflow studio built natively with **PICO Spatial SDK 6.3.4** and **SpatialUI**.

Snap translucent smoked-glass functional cards edge-to-edge in your real room via sculpted 3D interlocking mortise-and-tenon joints (Gold Square = Table, Purple Diamond = Visual, Cyan Circle = Number). Watch live data particles flow across seams, pull any middle card forward along `+Z` to see downstream cards dim immediately, fold multi-card chains into reusable custom modules, and pin finished generative artwork directly onto your real wall or print out filtered receipts.

## Highlights
- **Physical Edge-Snapping Joinery**: No spaghetti node wires — typed 3D male tenons physically seat 6 mm into matching female mortises with wood-clack synthesis, while mismatched types bounce back with magnetic repulsion feedback.
- **3 Guided Spatial Recipes**:
  - **Poster Studio (Default)**: 4-card live 64×64 procedural kaleidoscope pipeline with 1-tap folding into a reusable *Jade Filter* module and 1-tap wall-mounted gallery poster output.
  - **Receipt Pipeline**: Embedded cream thermal receipt (`¥493`) → live `>50` strikethrough filter → total KPI (`¥443`) with extruded serrated thermal receipt printout.
  - **Budget Flow**: Live currency/discount chain with instant parameter cycling.
- **Pure-Kotlin Reactive DAG Engine**: Cycle-safe topological evaluator (`com.oliverluo.sunmao.graph`) backed by `51` JVM tests including a 500-step randomized graph mutation stress test.

## Build & Test
```bash
./gradlew testDebugUnitTest assembleDebug
```
Requires JDK 21 and Android SDK (compileSdk/targetSdk 35).

## License
Released under the [MIT License](LICENSE).
