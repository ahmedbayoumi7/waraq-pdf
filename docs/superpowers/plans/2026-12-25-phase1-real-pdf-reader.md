# Waraq PDF Phase 1 — Real PDF Reader & `pdfcraft-render` Integration

> **Goal:** Connect the real `storytold/pdfcraft` rendering and inspection engine (`pdfcraft-render`, pinned at `ebbcabe3f90b9dc6a5dbd91cc90500eefda7ae72`) into `rust/waraq-core` via `UniFFI`, and upgrade the Android Compose app to open, render, zoom, search, bookmark, copy text, share, and print real PDF files via Android SAF.

**Spec:** [`docs/superpowers/specs/2026-12-25-waraq-pdf-android-design.md`](../specs/2026-12-25-waraq-pdf-android-design.md)

## Tasks

### Task 1: Integrate `pdfcraft-render` into `rust/waraq-core`
- Pin `storytold/pdfcraft` as a git submodule at `vendor/pdfcraft` (rev `ebbcabe3f90b9dc6a5dbd91cc90500eefda7ae72`).
- Mirror only the required `[patch.crates-io]` entries (`hayro*`, `krilla`, `linesweeper`, `lopdf`, `vello_common`, `vello_cpu`) inside `rust/Cargo.toml` (avoid pulling in `egui`, `eframe`, `winit`, Boa JS, or `aws-lc-sys`).
- Export `WaraqDocument` (`#[derive(uniffi::Object)]`), `WaraqError`, `DocumentMetadata`, `PageDimensions`, `BookmarkItem`, `RenderedBitmap`, and `SearchHit` via `UniFFI`.
- Add Rust unit tests using a minimal valid in-memory PDF to verify: open, metadata, page count, RGBA render buffer size, text extraction, search, and invalid-file error handling.

### Task 2: Android SAF Loader, Bitmap Cache & Real `ReaderScreen`
- Wire `contentResolver.takePersistableUriPermission` + streaming bytes reader on `Dispatchers.IO`.
- Upgrade `EngineBridge.kt` to load and call the real `WaraqDocument` APIs safely (converting premultiplied RGBA8 bytes directly to `Bitmap.Config.ARGB_8888` via `ByteBuffer.wrap` with zero PNG decode overhead).
- Implement `LruCache`-backed page rendering with pinch-to-zoom, pan, continuous/single page scrolling, search bar with jump-to-page, bookmarks drawer/sheet, password prompt dialog for encrypted PDFs, copy text (`ClipboardManager`), Print (`PrintManager`), and Share (`ACTION_SEND`).
- Keep Tablet mode's persistent page-thumbnail sidebar + Mobile mode's compact bottom bar and floating pill.

### Task 3: CI Submodule Support & End-to-End APK Verification
- Update `.github/workflows/android-build.yml` with `submodules: recursive` and `-p waraq-core --lib` for slim Android `.so` builds.
- Push to `main`, verify Rust tests + Android unit tests + APK build succeed on GitHub Actions, and share the downloadable `waraq-pdf-debug-arm64` artifact.
