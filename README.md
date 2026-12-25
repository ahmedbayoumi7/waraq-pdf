# Waraq PDF — ورق

**Waraq PDF (ورق)** is a native Android PDF reader, editor, and document toolkit built with **Kotlin & Jetpack Compose** and designed to run on the pure-Rust [`storytold/pdfcraft`](https://github.com/storytold/pdfcraft) engine.

**ورق (Waraq PDF)** هو تطبيق أندرويد أصلي لقراءة وتحرير وتنظيم ملفات PDF، مبني بـ **Kotlin و Jetpack Compose**، ويعمل فوق محرك **PdfCraft** المكتوب بلغة Rust مع واجهة لمسية عربية/إنجليزية خفيفة وتحكم كامل في الخصوصية على الجهاز.

---

## Architecture Overview

Waraq PDF separates the native Android UI from the Rust PDF engine via **UniFFI**:

```text
waraq-pdf/
├── android/               # Native Android app (Kotlin + Jetpack Compose + Material 3)
├── rust/waraq-core/       # Thin Rust crate exposing UniFFI bindings over PdfCraft crates
└── docs/                  # Design specifications and project documentation
```

- **`android/`** — Touch-first Compose UI, Storage Access Framework (SAF) document pipeline, `ClipboardManager`, `PrintManager`, Share Sheet, and DataStore preferences.
- **`rust/waraq-core/`** — Memory-safe Rust wrapper library compiled to `arm64-v8a` (`libwaraq_core.so`) for rendering, search, organize, security, markup, and OCR.
- **UniFFI** — Generates type-safe Kotlin bindings between `rust/waraq-core` and the Android app.

## Adaptive Layout Toggle (`AUTO` / `MOBILE` / `TABLET`)

Waraq PDF includes a persistent layout mode selector (`LayoutMode`) accessible from the app header and Settings:

- **`AUTO`** *(default)* — Adapts automatically using `WindowSizeClass` (Compact → Mobile, Medium/Expanded → Tablet).
- **`MOBILE`** — Bottom navigation bar, full-width PDF canvas, floating tool pill, modal bottom sheets, and 2-column Organize grid.
- **`TABLET`** — Side `NavigationRail`, persistent page thumbnail sidebar beside the reader, 2-column Tools dashboard, and 3+ column Organize grid.

## Roadmap

1. **Phase 0 — Foundation & CI:** Android Gradle + Compose scaffold, `rust/waraq-core` UniFFI bridge, and GitHub Actions workflow building an installable `arm64-v8a` APK.
2. **Phase 1 — Reader & Core Engine:** Pin PdfCraft engine crates, SAF open/save pipeline, tile-based rendering, pinch-to-zoom, reading layouts, Light/Dark themes, bookmarks, page labels, text search & copy, Print/Share, and `AUTO`/`MOBILE`/`TABLET` toggle.
3. **Phase 2 — Organize, Combine/Split, Convert & Security:** Organize pages grid (select, rotate, delete, reorder, insert), undo/redo history, Combine/Split/Extract, **Export & Convert** (PDF → PNG/JPEG/TXT, Images/TXT → PDF), document properties, and encryption/permissions (RC4–AES-256).
4. **Phase 3 — Markup, Forms, Layers & Office Export:** Annotations, highlights, shapes, ink, stamps, threaded comments, interactive forms, layers toggle, attachments, and **PDF → DOCX/PPTX/HTML/RTF export** (with fidelity warnings for complex/RTL documents).
5. **Phase 4 — OCR & Polish:** Built-in Rust OCR with confidence review, optional ML Kit second engine, Arabic/English localization polish, and performance/memory profiling.

## Documentation

- Design specification: [`docs/superpowers/specs/2026-12-25-waraq-pdf-android-design.md`](docs/superpowers/specs/2026-12-25-waraq-pdf-android-design.md)
- Upstream attribution & trademark exclusion: [`NOTICE`](NOTICE)
