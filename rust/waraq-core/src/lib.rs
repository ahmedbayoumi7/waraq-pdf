uniffi::setup_scaffolding!();

/// Metadata describing the Waraq PDF Rust core engine and its capabilities.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct EngineInfo {
    pub name: String,
    pub version: String,
    pub pdfcraft_pinned_rev: String,
    pub supported_exports: Vec<String>,
}

/// Hint for selecting an appropriate document viewing layout.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum LayoutHint {
    Auto,
    Mobile,
    Tablet,
}

/// Returns metadata about the Waraq PDF core engine.
#[uniffi::export]
pub fn get_engine_info() -> EngineInfo {
    EngineInfo {
        name: "Waraq PDF Core".to_string(),
        version: env!("CARGO_PKG_VERSION").to_string(),
        pdfcraft_pinned_rev: "pending-phase1".to_string(),
        supported_exports: vec![
            "png", "jpeg", "txt", "docx", "pptx", "html", "rtf",
        ]
        .into_iter()
        .map(String::from)
        .collect(),
    }
}

/// Performs a lightweight health check confirming the UniFFI bridge is operational.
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
        assert!(info.supported_exports.contains(&"png".to_string()));
        assert!(info.supported_exports.contains(&"docx".to_string()));
        assert_eq!(info.supported_exports.len(), 7);
    }

    #[test]
    fn test_health_check_format() {
        let info = get_engine_info();
        let status = engine_health_check();
        assert!(status.starts_with("ok:"));
        assert!(status.contains(&info.version));
    }

    #[test]
    fn test_layout_hint_variants() {
        let variants = [LayoutHint::Auto, LayoutHint::Mobile, LayoutHint::Tablet];
        assert_ne!(variants[0], variants[1]);
        assert_ne!(variants[1], variants[2]);
        assert_ne!(variants[0], variants[2]);
    }
}
