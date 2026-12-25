uniffi::setup_scaffolding!();

pub mod document;
pub mod ops;

pub use document::{
    BookmarkItem, DocumentMetadata, PageDimensions, RenderedBitmap, SearchHit, WaraqDocument,
    WaraqError,
};
pub use ops::{
    combine_pdfs, create_pdf_from_images, create_pdf_from_text, delete_pdf_pages,
    extract_pdf_pages, insert_blank_pdf_page, move_pdf_pages, rotate_pdf_pages, split_pdf_every,
    update_pdf_metadata, PdfSourceInput,
};

/// Pinned upstream `storytold/pdfcraft` commit revision integrated into this build.
pub const PDFCRAFT_PINNED_REV: &str = "ebbcabe3f90b9dc6a5dbd91cc90500eefda7ae72";

/// Metadata describing the Waraq PDF Rust core engine and its supported exports.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct EngineInfo {
    pub name: String,
    pub version: String,
    pub pdfcraft_pinned_rev: String,
    pub supported_exports: Vec<String>,
}

/// Preferred UI layout mode communicated across the native bridge.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum LayoutHint {
    Auto,
    Mobile,
    Tablet,
}

/// Returns core engine metadata and supported export format identifiers.
#[uniffi::export]
pub fn get_engine_info() -> EngineInfo {
    EngineInfo {
        name: "Waraq PDF Core".to_string(),
        version: env!("CARGO_PKG_VERSION").to_string(),
        pdfcraft_pinned_rev: PDFCRAFT_PINNED_REV.to_string(),
        supported_exports: vec![
            "png".to_string(),
            "jpeg".to_string(),
            "txt".to_string(),
            "docx".to_string(),
            "pptx".to_string(),
            "html".to_string(),
            "rtf".to_string(),
        ],
    }
}

/// Returns a lightweight health-check string confirming the native library is loaded.
#[uniffi::export]
pub fn engine_health_check() -> String {
    let info = get_engine_info();
    format!("ok:{} v{}", info.name, info.version)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_engine_info_metadata() {
        let info = get_engine_info();
        assert_eq!(info.name, "Waraq PDF Core");
        assert_eq!(info.pdfcraft_pinned_rev, PDFCRAFT_PINNED_REV);
        assert_eq!(info.supported_exports.len(), 7);
        assert!(info.supported_exports.contains(&"png".to_string()));
        assert!(info.supported_exports.contains(&"docx".to_string()));
    }

    #[test]
    fn test_health_check_format() {
        let info = get_engine_info();
        let status = engine_health_check();
        assert_eq!(status, format!("ok:{} v{}", info.name, info.version));
    }

    #[test]
    fn test_layout_hint_variants() {
        assert_ne!(LayoutHint::Auto, LayoutHint::Mobile);
        assert_ne!(LayoutHint::Mobile, LayoutHint::Tablet);
        assert_ne!(LayoutHint::Auto, LayoutHint::Tablet);
    }
}
