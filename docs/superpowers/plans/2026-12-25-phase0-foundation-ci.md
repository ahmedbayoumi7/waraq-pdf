# Waraq PDF Phase 0 — Foundation & CI Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Scaffold the Waraq PDF Android app (Kotlin + Jetpack Compose) with a working `UniFFI` Rust core crate (`rust/waraq-core`), original "Paper & Ink" UI theme, Mobile/Tablet adaptive layout toggle, and a GitHub Actions workflow that builds an installable `arm64-v8a` APK.

**Architecture:** A thin Rust library crate (`rust/waraq-core`) exposes typed metadata and engine-bridge functions via `UniFFI`, compiled to `libwaraq_core.so` for `aarch64-linux-android` with generated Kotlin bindings. The Android app (`android/`) consumes those bindings, implements the **Paper & Ink** Material 3 theme (Light/Dark), supports RTL Arabic UI + English strings, persists `LayoutMode` (`AUTO`/`MOBILE`/`TABLET`) via Jetpack DataStore, and renders the 4 core screen shells (Home, Reader, Tools, Organize).

**Tech Stack:** Rust 1.85+, `uniffi` 0.29, `cargo-ndk`, Kotlin 2.1, Jetpack Compose (BOM 2025.02+), Material 3, Navigation Compose, Jetpack DataStore Preferences, Android Gradle Plugin 8.8, compileSdk 35, minSdk 26, GitHub Actions (`ubuntu-latest`, JDK 21, NDK r27).

**Spec:** [`docs/superpowers/specs/2026-12-25-waraq-pdf-android-design.md`](../specs/2026-12-25-waraq-pdf-android-design.md)

## Global Constraints

- App name: **Waraq PDF** (Arabic display: **ورق**); Android package / `applicationId`: `app.waraq.pdf`.
- Original branding only: **never** copy or reference PdfCraft/ArtCraft logos or assets from `docs/brand/`.
- Theme palette ("Paper & Ink"):
  - Primary Accent: `#0E7C66` (Light) / `#2CC5A6` (Dark)
  - Secondary Accent: `#D97706` (Light) / `#F59E0B` (Dark)
  - Surfaces: `#F6F4EF` / `#FFFFFF` (Light); `#111615` / `#1A2220` (Dark)
- Layout modes: `AUTO` (default, driven by `WindowSizeClass`), `MOBILE`, `TABLET` — persisted in DataStore and toggleable manually from the Home header and Settings.
- Minimum Android SDK: `26` (Android 8.0); Target/Compile SDK: `35`; Primary ABI: `arm64-v8a`.
- No `MANAGE_EXTERNAL_STORAGE` (`All files access`) permission in `AndroidManifest.xml`.
- Offline & private by design: no analytics, no telemetry, no account SDKs.

## Review Focus

- **Corrupted or missing DataStore layout preference:** Must fall back cleanly to `LayoutMode.AUTO` without crashing.
- **Native library load failure on unsupported ABI:** `WaraqCore` loader should report a clean user-readable state instead of an unhandled `UnsatisfiedLinkError` crash at startup.
- **RTL Arabic mirroring:** Top bars, navigation icons, and back arrows must render properly in both `ar` (RTL) and `en` (LTR) locales.
- **Repo hygiene / accidental build artifacts:** `.gitignore` must exclude `rust/target/`, `android/**/build/`, `.gradle/`, `local.properties`, generated `.so` binaries, and keystores so GitHub's 100 MB file limit is never hit.
- **CI reproducibility:** GitHub Actions must install the exact Rust target (`aarch64-linux-android`), `cargo-ndk`, and NDK version, generate Kotlin bindings before Gradle compiles, and upload the APK artifact on every push to `main`.

---

### Task 1: Repository Hygiene, Attribution & README

**Files:**
- Create: `.gitignore`
- Create: `NOTICE`
- Modify: `README.md`

**Interfaces:**
- Produces: Clean root repository structure ready for Rust + Android commits without leaking build outputs or secrets.

- [ ] **Step 1: Create `.gitignore`**

Ignore Rust (`target/`, `Cargo.lock` only if desired — keep `Cargo.lock` for app binaries/cdylib reproducibility), Android/Gradle (`.gradle/`, `build/`, `local.properties`, `*.jks`, `*.keystore`, `*.apk`, `*.aab`, `android/app/src/main/jniLibs/`), generated UniFFI bindings if built in CI, IDE files (`.idea/`, `*.iml`), and OS files (`.DS_Store`).

- [ ] **Step 2: Create `NOTICE` with upstream attribution**

State that Waraq PDF is an independent Android app with original branding and UI, built to integrate with the open-source `storytold/pdfcraft` engine (MIT OR Apache-2.0) and excluding all ArtCraft/PdfCraft trademarks.

- [ ] **Step 3: Update `README.md`**

Include the Arabic/English description, architecture overview (`android/` + `rust/waraq-core` + `UniFFI`), Mobile/Tablet layout toggle overview, Phase 0–4 roadmap, and link to the design spec.

- [ ] **Step 4: Verify no unwanted files are tracked**

Run: `git status`
Expected: Only `.gitignore`, `NOTICE`, `README.md` (and docs) listed.

- [ ] **Step 5: Commit**

```bash
git add .gitignore NOTICE README.md
git commit -m "chore: add gitignore, NOTICE attribution, and README"
```

---

### Task 2: `rust/waraq-core` UniFFI Bridge Crate

**Files:**
- Create: `rust/Cargo.toml`
- Create: `rust/waraq-core/Cargo.toml`
- Create: `rust/waraq-core/src/lib.rs`
- Create: `rust/waraq-core/src/bin/uniffi-bindgen.rs`

**Interfaces:**
- Produces (exported via `UniFFI` to Kotlin package `uniffi.waraq_core`):
  - `data class EngineInfo(val name: String, val version: String, val pdfcraftPinnedRev: String, val supportedExports: List<String>)`
  - `enum class LayoutHint { AUTO, MOBILE, TABLET }`
  - `fun getEngineInfo(): EngineInfo`
  - `fun engineHealthCheck(): String`

- [ ] **Step 1: Write `rust/Cargo.toml` and `rust/waraq-core/Cargo.toml`**

Configure `crate-type = ["cdylib", "rlib"]`, dependency `uniffi = { version = "0.29", features = ["cli"] }`, and a `[[bin]]` target `uniffi-bindgen`.

- [ ] **Step 2: Implement `rust/waraq-core/src/lib.rs` and unit tests**

Call `uniffi::setup_scaffolding!();`, define `EngineInfo` (`#[derive(uniffi::Record)]`), `get_engine_info() -> EngineInfo`, and `engine_health_check() -> String`. Include `supported_exports`: `["png", "jpeg", "txt", "docx", "pptx", "html", "rtf"]`.
Add `#[cfg(test)] mod tests` verifying:
- `get_engine_info().name == "Waraq PDF Core"`
- `supported_exports` contains `"png"` and `"docx"`
- `engine_health_check()` returns a non-empty `"ok:..."` status.

- [ ] **Step 3: Implement `rust/waraq-core/src/bin/uniffi-bindgen.rs`**

Single-line `fn main() { uniffi::uniffi_bindgen_main(); }`.

- [ ] **Step 4: Run Rust tests to verify**

Run: `cargo test --manifest-path rust/Cargo.toml`
Expected: PASS (all tests green).

- [ ] **Step 5: Commit**

```bash
git add rust/
git commit -m "feat(rust): scaffold waraq-core UniFFI crate with tests"
```

---

### Task 3: Android Gradle + Jetpack Compose App Shell (`android/`)

**Files:**
- Create: `android/settings.gradle.kts`
- Create: `android/build.gradle.kts`
- Create: `android/gradle.properties`
- Create: `android/app/build.gradle.kts`
- Create: `android/app/src/main/AndroidManifest.xml`
- Create: `android/app/src/main/res/values/strings.xml`
- Create: `android/app/src/main/res/values-ar/strings.xml`
- Create: `android/app/src/main/res/drawable/ic_waraq_logo.xml`
- Create: `android/app/src/main/kotlin/app/waraq/pdf/MainActivity.kt`
- Create: `android/app/src/main/kotlin/app/waraq/pdf/data/LayoutPreferences.kt`
- Create: `android/app/src/main/kotlin/app/waraq/pdf/ui/theme/Theme.kt`
- Create: `android/app/src/main/kotlin/app/waraq/pdf/ui/layout/AdaptiveScaffold.kt`
- Create: `android/app/src/main/kotlin/app/waraq/pdf/ui/screens/Screens.kt`
- Create: `android/app/src/main/kotlin/app/waraq/pdf/platform/EngineBridge.kt`
- Test: `android/app/src/test/kotlin/app/waraq/pdf/LayoutModeResolverTest.kt`

**Interfaces:**
- Consumes: `uniffi.waraq_core.getEngineInfo()` & `engineHealthCheck()` via safe wrapper `EngineBridge`.
- Produces:
  - `enum class LayoutMode { AUTO, MOBILE, TABLET }`
  - `fun resolveIsTablet(mode: LayoutMode, widthDp: Int): Boolean`
  - Complete **Paper & Ink** Material 3 theme (`WaraqTheme`).
  - Adaptive shell switching between bottom navigation (Mobile) and side `NavigationRail` (Tablet).
  - 4 clean screen shells: `HomeScreen`, `ReaderScreen`, `ToolsScreen`, `OrganizeScreen`.

- [ ] **Step 1: Create Gradle configuration & AndroidManifest**

Set `applicationId = "app.waraq.pdf"`, `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`, `ndk { abiFilters += listOf("arm64-v8a") }`, Compose enabled, DataStore Preferences, `net.java.dev.jna:jna:5.17.0@aar` (required by UniFFI Kotlin bindings), and **no** `MANAGE_EXTERNAL_STORAGE` permission.

- [ ] **Step 2: Create original Waraq vector logo & localized strings (`en` + `ar`)**

Design `ic_waraq_logo.xml` matching the Paper & Ink identity (folded page + ink emerald check + amber stroke).

- [ ] **Step 3: Implement `Theme.kt`, `LayoutPreferences.kt`, `EngineBridge.kt`, and `resolveIsTablet`**

Use exact hex tokens from the spec (`#0E7C66`, `#2CC5A6`, `#D97706`, `#F59E0B`, `#F6F4EF`, `#111615`, `#1A2220`).
In `LayoutPreferences.kt`, safely default unknown/corrupted DataStore values to `LayoutMode.AUTO`.
In `EngineBridge.kt`, wrap `System.loadLibrary("waraq_core")` / UniFFI calls in `runCatching` so missing native libs degrade gracefully with a readable status banner.

- [ ] **Step 4: Implement `AdaptiveScaffold.kt`, `Screens.kt`, and `MainActivity.kt`**

Wire the 4 screens (Home, Reader, Tools, Organize), include the live Mobile/Tablet/Auto mode toggle in the Home header, show the engine bridge status chip (loaded from Rust core), and support Android SAF `OpenDocument` launcher stub for picking a PDF URI.

- [ ] **Step 5: Write unit test `LayoutModeResolverTest.kt`**

Verify:
- `AUTO` at `390dp` → `false` (Mobile)
- `AUTO` at `720dp` → `true` (Tablet)
- `MOBILE` at `900dp` → `false` (forced Mobile)
- `TABLET` at `360dp` → `true` (forced Tablet)

- [ ] **Step 6: Commit**

```bash
git add android/
git commit -m "feat(android): scaffold Waraq PDF Compose app with Paper & Ink theme and adaptive layout"
```

---

### Task 4: GitHub Actions Cloud APK Build Workflow

**Files:**
- Create: `.github/workflows/android-build.yml`

**Interfaces:**
- Produces: Automated CI job that runs Rust unit tests, cross-compiles `libwaraq_core.so` for `arm64-v8a`, generates UniFFI Kotlin bindings into `android/app/src/main/kotlin/`, runs Android unit tests & `./gradlew assembleDebug`, and uploads `waraq-pdf-debug-arm64.apk` as a downloadable artifact.

- [ ] **Step 1: Write `.github/workflows/android-build.yml`**

Triggers on `push` to `main`, `pull_request`, and `workflow_dispatch`. Uses `ubuntu-latest`, JDK 21 (Temurin), Android SDK/NDK r27, Rust stable with `aarch64-linux-android` target, `cargo-ndk`, and `gradle/actions/setup-gradle`.

- [ ] **Step 2: Validate YAML syntax**

Run: `python3 -c "import yaml; yaml.safe_load(open('.github/workflows/android-build.yml'))"`
Expected: Exit code 0 (no errors).

- [ ] **Step 3: Commit & push**

```bash
git add .github/workflows/android-build.yml
git commit -m "ci: add GitHub Actions workflow to build Waraq PDF arm64 APK"
git push origin main
```
