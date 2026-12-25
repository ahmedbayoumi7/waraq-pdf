# Waraq PDF — Android Design Document

- **Date:** 2026-12-25
- **Repository:** `ahmedbayoumi7/waraq-pdf` (Public)
- **Upstream Engine:** [`storytold/pdfcraft`](https://github.com/storytold/pdfcraft) (MIT OR Apache-2.0)
- **Brand & Visual Identity:** **Waraq PDF (ورق)** — original UI, icons, and graphics

---

## 1. Intent & Why

Bring the full capabilities of **PdfCraft** — a pure-Rust PDF reader, editor, organizer, security engine, forms/annotations toolkit, and OCR engine — to Android as a **first-class native mobile app** instead of a cramped desktop UI port. Every desktop-only obstacle is replaced with its idiomatic Android equivalent, wrapped in a fresh, calm, touch-first design with seamless switching between **Mobile** and **Tablet** layouts.

---

## 2. Goals, Non-Goals & Anti-Goals

### Goals
- **Full engine parity over time:** Expose PdfCraft's Rust core crates (rendering, search, reading layouts, organize, combine/split/extract, encryption/permissions, bookmarks, page labels, comments/annotations, interactive forms, layers, attachments, metadata, undo/redo, incremental atomic save, and built-in OCR).
- **Native Android UX:** Build the UI in **Kotlin + Jetpack Compose** (Material 3) with touch gestures (pinch-to-zoom, pan, swipe, long-press selection, bottom sheets).
- **Native Android replacements** for every desktop dependency (no `All files access` requirement, no missing clipboard, no desktop-only dialogs).
- **Mobile + Tablet dual layout with manual toggle:** Support `LayoutMode` = `AUTO` (via `WindowSizeClass`), `MOBILE`, and `TABLET`, persisted in DataStore and switchable on demand from inside the app.
- **Fresh visual identity:** Original "Paper & Ink" (**Waraq / ورق**) palette, typography, icons, and custom graphics — zero reuse of PdfCraft/ArtCraft trademarks or logos.
- **Automated cloud builds:** GitHub Actions builds signed/debug `arm64-v8a` APKs automatically (leveraging unlimited free minutes on a public GitHub repo).
- **Offline & private by design:** Documents stay on device. No account, no telemetry, no cloud upload.

### Non-Goals
- Running PdfCraft's desktop `egui` interface inside a `NativeActivity` APK.
- Shipping desktop-only tooling inside the Android app (`pdfcraft-cli`, MCP stdio server, `--control` loopback automation, or system `tesseract` CLI invocation).
- Supporting iOS or desktop in this repository (keep architecture clean enough for future reuse, but target Android only).

### Anti-Goals (Failure Conditions)
- A desktop-scaled UI with tiny mouse targets on phones.
- Losing or silently dropping PDF links, bookmarks, forms, layers, attachments, or encryption during combine/split/save.
- Reusing PdfCraft/ArtCraft trademarked brand assets (`docs/brand/`), which violates their brand license.
- Requiring broad `MANAGE_EXTERNAL_STORAGE` just to open or save PDFs.

---

## 3. Constraints

1. **Upstream Licensing:** PdfCraft's code is dual-licensed `MIT OR Apache-2.0`; its trademarks and logos in `docs/brand/` are *not* open source and must be excluded. Keep proper attribution (`NOTICE` / `ATTRIBUTION.md`).
2. **Android Storage Model:** Android 10+ enforces Scoped Storage; all file access goes through **Storage Access Framework (SAF)** URIs with local app-cache working copies and atomic write-back.
3. **Native Toolchain:** Cross-compiling Rust to `aarch64-linux-android` requires Android SDK, NDK r27+, JDK 21, and NDK C toolchain flags for crates such as `aws-lc-sys`.
4. **Memory & Performance:** Mobile devices have tighter RAM limits than desktops. PDF page rendering must stay tile-based/on-demand, isolated per page, and pass buffers cleanly with minimal copying.
5. **RTL & Multilingual Support:** Full support for Arabic RTL UI and world scripts in rendered PDFs (already a strength of PdfCraft's engine).

---

## 4. Approaches Considered

| Approach | Description | Trade-offs | Decision |
| :--- | :--- | :--- | :--- |
| **A. `NativeActivity` + `egui` UI** | Reuse PdfCraft's desktop `egui` UI directly (like `kanaaka/pdfcraft-android`). | Fastest initial port, exact desktop tools immediately; poor phone touch UX, awkward mobile ergonomics, still looks like desktop. | Rejected (user wants fresh native Android UI). |
| **B. Jetpack Compose + `UniFFI` thin Rust crate** | Create `rust/waraq-core` wrapping PdfCraft's engine & automation APIs, generate type-safe Kotlin bindings via `UniFFI`, and build native Compose UI on top. | Clean separation, memory-safe generated bindings, much easier to maintain across dozens of PDF tools; slight overhead to design clean DTOs/buffer passing for tiles. | **Selected** |
| **C. Jetpack Compose + Manual JNI (`jni-rs`)** | Hand-write C/JNI glue functions between Kotlin and Rust. | Fine-grained control over raw pointers/buffers; high boilerplate and error risk across a large API surface. | Rejected (unnecessary complexity vs `UniFFI`). |

---

## 5. Desktop Obstacles → Native Android Replacements

| Desktop Obstacle (PdfCraft) | Android Replacement (Waraq PDF) |
| :--- | :--- |
| `rfd` / direct filesystem paths | **Storage Access Framework (SAF)** (`OpenDocument`, `CreateDocument`, `OpenDocumentTree`) + cached working copy + atomic incremental write-back |
| `arboard` clipboard | Android **`ClipboardManager`** |
| "Reveal in Finder / Explorer" | **Share Sheet** (`Intent.ACTION_SEND`) + **Android Print Framework** (`PrintManager`) |
| External `tesseract` binary | Built-in **PdfCraft Rust OCR** (default) + optional **ML Kit Text Recognition** (or bundled `tessdata` later) |
| Desktop tabs, menus, right-click, `⌘K`/`⌘G` | Bottom navigation / Navigation rail, floating pill toolbars, **Bottom Sheets**, pinch-to-zoom, and touch-friendly command/tool search |
| `All files access` permission | Avoided by default via SAF persistent URI permissions |
| CLI / MCP / `--control` | Excluded from app; future optional automation via **Android Intents / App Shortcuts** |

---

## 6. Architecture Overview

```text
waraq-pdf/
├── android/                         # Kotlin + Jetpack Compose app (Gradle)
│   └── app/src/main/
│       ├── kotlin/app/waraq/pdf/
│       │   ├── ui/theme/            # Paper & Ink design tokens (Light/Dark)
│       │   ├── ui/layout/           # Adaptive LayoutMode (AUTO / MOBILE / TABLET)
│       │   ├── ui/screens/          # Home, Reader, Tools, Organize, OCR, Protect
│       │   ├── platform/            # SAF, ClipboardManager, PrintManager, Share
│       │   └── data/                # DataStore prefs, recent docs, cache manager
│       └── res/                     # Original icons, strings (ar/en)
├── rust/
│   └── waraq-core/                  # Thin UniFFI wrapper crate over PdfCraft crates
│       ├── Cargo.toml
│       └── src/
│           ├── lib.rs               # UniFFI exports & error mapping
│           ├── document.rs          # Open, save, incremental write, undo/redo
│           ├── render.rs            # Tile/page rendering & search hit boxes
│           ├── organize.rs          # Rotate, delete, insert, reorder, combine, split, extract
│           ├── security.rs          # Passwords, AES-256/RC4, permissions, metadata
│           ├── markup.rs            # Annotations, comments, forms, layers, attachments
│           └── ocr.rs               # Built-in OCR pipeline & confidence output
├── .github/workflows/
│   └── android-build.yml            # Builds libwaraq_core.so (arm64-v8a) + APK
└── docs/
    └── superpowers/specs/
```

### Upstream Sync Strategy
Pin `storytold/pdfcraft` to a known commit/tag (via git dependency or submodule in `vendor/pdfcraft` — never copy brand assets). Updating the engine means bumping the pinned revision and re-running CI verification.

---

## 7. Visual Design & Adaptive Layout

- **Theme ("Paper & Ink" — ورق وحبر):**
  - Primary Accent: **Ink Emerald** `#0E7C66` (Light) / `#2CC5A6` (Dark)
  - Secondary Accent: **Amber Highlight** `#D97706` (Light) / `#F59E0B` (Dark)
  - Surfaces: Warm Paper `#F6F4EF` / White `#FFFFFF` (Light); Deep Slate-Green `#111615` / `#1A2220` (Dark)
  - Custom vector logo & iconography (distinct from PdfCraft).
- **Interactive Mockup Reference:** Created as `pdf_android_mockup.html` during design exploration.
- **Layout Mode Toggle:**
  - `AUTO` *(default)*: Uses `WindowSizeClass` (Compact → Mobile, Medium/Expanded → Tablet).
  - `MOBILE`: Bottom navigation bar, full-width PDF canvas, floating tool pill, modal bottom sheets, 2-column Organize grid.
  - `TABLET`: Side `NavigationRail`, persistent page thumbnail sidebar next to the reader, 2-column Tools dashboard, 3+ column Organize grid.
  - Manual override toggle accessible directly from the Home header and Settings, persisted via Jetpack DataStore.

---

## 8. Phased Implementation Plan

1. **Phase 0 — Foundation & CI:** Android Gradle + Compose scaffold, `rust/waraq-core` UniFFI hello-world bridge, and GitHub Actions workflow producing a working installable `arm64-v8a` APK.
2. **Phase 1 — Reader & Core Engine:** Pin PdfCraft engine crates, SAF open/save pipeline, tile-based page renderer, pinch-to-zoom, layouts (continuous/single/two-up), dark/light themes, bookmarks, page labels, text search & copy (`ClipboardManager`), `PrintManager`, Share Sheet, and `AUTO`/`MOBILE`/`TABLET` toggle.
3. **Phase 2 — Organize, Combine/Split, Convert & Security:** Organize pages grid (select, rotate, delete, reorder, insert blank/from PDF), undo/redo history, Combine, Split, Extract, **Export & Convert** (PDF → PNG/JPEG/TXT, Images/TXT → PDF), Document Properties editor, encrypted PDF opening & saving (RC4–AES-256).
4. **Phase 3 — Markup, Forms, Layers & Office Export:** Annotations/highlights/shapes/ink/stamps, threaded comments, interactive form filling, optional content layers toggle, attachments viewer/saver, and **PDF → DOCX/PPTX/HTML/RTF export** (with clear fidelity warnings for complex/RTL documents, noting Office → PDF is not supported natively in upstream PdfCraft).
5. **Phase 4 — OCR & Polish:** Built-in Rust OCR + confidence review screen, optional ML Kit second engine, Arabic/English localization polish, performance & memory profiling on real devices.

---

## 9. Left to the Builder

- Exact `uniffi` version, `cargo-ndk` version, and Gradle/Kotlin/Compose BOM versions compatible with the current upstream `storytold/pdfcraft` MSRV.
- Tile cache eviction policy & bitmap pooling strategy (e.g., `LruCache<TileKey, Bitmap>` sized to a fraction of available app heap).
- Whether to pass rendered tiles as compressed PNG bytes or uncompressed RGBA `ByteBuffer` (benchmark first on Phase 1; RGBA `ByteBuffer` avoids PNG decode overhead).
- Exact upstream crate selection from `storytold/pdfcraft` (inspect its `Cargo.toml` workspace members during Phase 1).
