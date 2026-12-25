use std::sync::{Arc, Mutex};

use pdfcraft_render::{
    inspect, OpenError, OutlineItem, PageRenderer, RenderConfig, RenderRequest, RequestKind,
};

/// Error types surfaced across UniFFI to Kotlin.
#[derive(Debug, Clone, PartialEq, Eq, thiserror::Error, uniffi::Error)]
pub enum WaraqError {
    #[error("The file is not a readable PDF: {message}")]
    InvalidDocument { message: String },
    #[error("This PDF is protected by a password.")]
    NeedsPassword,
    #[error("The password is incorrect.")]
    WrongPassword,
    #[error("Unsupported PDF feature: {message}")]
    Unsupported { message: String },
    #[error("Page index {index} is out of range (page count: {page_count}).")]
    PageOutOfRange { index: u32, page_count: u32 },
    #[error("Failed to render page: {message}")]
    RenderFailed { message: String },
}

impl From<OpenError> for WaraqError {
    fn from(err: OpenError) -> Self {
        match err {
            OpenError::Invalid(message) => Self::InvalidDocument { message },
            OpenError::NeedsPassword => Self::NeedsPassword,
            OpenError::WrongPassword => Self::WrongPassword,
            OpenError::Unsupported(message) => Self::Unsupported { message },
        }
    }
}

/// Dimensions and label for a single PDF page.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct PageDimensions {
    pub index: u32,
    pub width_pt: f32,
    pub height_pt: f32,
    pub label: String,
    pub rotation: u16,
}

/// Flattened bookmark entry with nesting depth for easy Compose rendering.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct BookmarkItem {
    pub title: String,
    pub page_index: Option<u32>,
    pub depth: u32,
}

/// Document-level metadata returned on open.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct DocumentMetadata {
    pub title: Option<String>,
    pub author: Option<String>,
    pub pdf_version: String,
    pub file_size: u64,
    pub encrypted: bool,
    pub page_count: u32,
    pub pages: Vec<PageDimensions>,
    pub bookmarks: Vec<BookmarkItem>,
}

/// Premultiplied RGBA8 bitmap buffer ready for Android `Bitmap.copyPixelsFromBuffer`.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct RenderedBitmap {
    pub page_index: u32,
    pub width: u32,
    pub height: u32,
    pub rgba: Vec<u8>,
}

/// A search match within a document page.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct SearchHit {
    pub page_index: u32,
    pub page_label: String,
    pub match_count: u32,
    pub snippet: String,
}

fn flatten_outline(items: &[OutlineItem], depth: u32, out: &mut Vec<BookmarkItem>) {
    for item in items {
        out.push(BookmarkItem {
            title: item.title.clone(),
            page_index: item.page.map(|p| p as u32),
            depth,
        });
        flatten_outline(&item.children, depth.saturating_add(1), out);
    }
}

/// Thread-safe handle to an opened PDF document backed by `pdfcraft-render`.
#[derive(uniffi::Object)]
pub struct WaraqDocument {
    metadata: DocumentMetadata,
    renderer: Mutex<PageRenderer>,
    tag_counter: Mutex<u64>,
}

#[uniffi::export]
impl WaraqDocument {
    /// Opens a PDF from raw bytes (provided by Android SAF) with an optional password.
    #[uniffi::constructor]
    pub fn open(bytes: Vec<u8>, password: Option<String>) -> Result<Arc<Self>, WaraqError> {
        let arc_bytes = Arc::new(bytes);
        let info = inspect(arc_bytes.clone(), password.as_deref())?;

        let pages: Vec<PageDimensions> = info
            .pages
            .iter()
            .enumerate()
            .map(|(i, p)| PageDimensions {
                index: i as u32,
                width_pt: p.width,
                height_pt: p.height,
                label: p.label.clone(),
                rotation: p.rotation,
            })
            .collect();

        let mut bookmarks = Vec::new();
        flatten_outline(&info.outline, 0, &mut bookmarks);

        let metadata = DocumentMetadata {
            title: info.title,
            author: info.author,
            pdf_version: info.pdf_version,
            file_size: info.file_size as u64,
            encrypted: info.encrypted,
            page_count: pages.len() as u32,
            pages,
            bookmarks,
        };

        let config = RenderConfig {
            password: password.map(|s| Arc::<str>::from(s.as_str())),
            ..RenderConfig::default()
        };
        let renderer = PageRenderer::new(arc_bytes, config);

        Ok(Arc::new(Self {
            metadata,
            renderer: Mutex::new(renderer),
            tag_counter: Mutex::new(1),
        }))
    }

    /// Returns document metadata, page dimensions, and flattened bookmarks.
    pub fn info(&self) -> DocumentMetadata {
        self.metadata.clone()
    }

    /// Renders a single page at the given scale (device pixels per PDF point).
    pub fn render_page(
        &self,
        page_index: u32,
        scale: f32,
        preview: bool,
    ) -> Result<RenderedBitmap, WaraqError> {
        if page_index >= self.metadata.page_count {
            return Err(WaraqError::PageOutOfRange {
                index: page_index,
                page_count: self.metadata.page_count,
            });
        }
        let safe_scale = scale.clamp(0.1, 6.0);
        let tag = {
            let mut t = self
                .tag_counter
                .lock()
                .map_err(|_| WaraqError::RenderFailed {
                    message: "tag mutex poisoned".to_string(),
                })?;
            *t = t.wrapping_add(1);
            *t
        };
        let req = RenderRequest {
            page: page_index as usize,
            kind: RequestKind::Pixels,
            tile: None,
            scale: safe_scale,
            tag,
            preview,
        };
        let mut renderer = self
            .renderer
            .lock()
            .map_err(|_| WaraqError::RenderFailed {
                message: "renderer mutex poisoned".to_string(),
            })?;
        let rendered = renderer.render(req);
        if let Some(err) = rendered.error {
            return Err(WaraqError::RenderFailed { message: err });
        }
        Ok(RenderedBitmap {
            page_index,
            width: rendered.width,
            height: rendered.height,
            rgba: rendered.rgba.as_ref().to_vec(),
        })
    }

    /// Extracts plain reading-order text for the specified page.
    pub fn extract_page_text(&self, page_index: u32) -> Result<String, WaraqError> {
        if page_index >= self.metadata.page_count {
            return Err(WaraqError::PageOutOfRange {
                index: page_index,
                page_count: self.metadata.page_count,
            });
        }
        let req = RenderRequest {
            page: page_index as usize,
            kind: RequestKind::Text,
            tile: None,
            scale: 1.0,
            tag: 0,
            preview: false,
        };
        let mut renderer = self
            .renderer
            .lock()
            .map_err(|_| WaraqError::RenderFailed {
                message: "renderer mutex poisoned".to_string(),
            })?;
        let rendered = renderer.render(req);
        if let Some(err) = rendered.error {
            return Err(WaraqError::RenderFailed { message: err });
        }
        Ok(rendered
            .text
            .map(|t| t.plain_text())
            .unwrap_or_default())
    }

    /// Case-insensitive text search across all pages (up to `max_results` pages).
    pub fn search(&self, query: String, max_results: u32) -> Vec<SearchHit> {
        let trimmed = query.trim();
        if trimmed.is_empty() || max_results == 0 {
            return Vec::new();
        }
        let mut hits = Vec::new();
        let Ok(mut renderer) = self.renderer.lock() else {
            return hits;
        };

        for page in &self.metadata.pages {
            if hits.len() >= max_results as usize {
                break;
            }
            let req = RenderRequest {
                page: page.index as usize,
                kind: RequestKind::Text,
                tile: None,
                scale: 1.0,
                tag: 0,
                preview: false,
            };
            let rendered = renderer.render(req);
            if let Some(text) = rendered.text {
                let ranges = text.find(trimmed);
                if !ranges.is_empty() {
                    let plain = text.plain_text();
                    let snippet = build_snippet(&plain, trimmed, 72);
                    hits.push(SearchHit {
                        page_index: page.index,
                        page_label: page.label.clone(),
                        match_count: ranges.len() as u32,
                        snippet,
                    });
                }
            }
        }
        hits
    }
}

fn build_snippet(text: &str, needle: &str, max_chars: usize) -> String {
    let lower_text = text.to_lowercase();
    let lower_needle = needle.to_lowercase();
    let compact = if let Some(byte_pos) = lower_text.find(&lower_needle) {
        let start = text[..byte_pos]
            .char_indices()
            .rev()
            .nth(20)
            .map(|(i, _)| i)
            .unwrap_or(0);
        text[start..].chars().take(max_chars).collect::<String>()
    } else {
        text.chars().take(max_chars).collect::<String>()
    };
    compact.split_whitespace().collect::<Vec<_>>().join(" ")
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample_pdf(text: &str) -> Vec<u8> {
        let stream = format!("BT /F1 18 Tf 72 720 Td ({text}) Tj ET");
        let objects = [
            "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n".to_string(),
            "2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n".to_string(),
            "3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >> endobj\n".to_string(),
            "4 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n".to_string(),
            format!("5 0 obj << /Length {} >> stream\n{stream}\nendstream endobj\n", stream.len()),
        ];

        let mut buf = Vec::new();
        buf.extend_from_slice(b"%PDF-1.4\n");
        let mut offsets = Vec::with_capacity(objects.len());
        for obj in &objects {
            offsets.push(buf.len());
            buf.extend_from_slice(obj.as_bytes());
        }
        let xref_offset = buf.len();
        buf.extend_from_slice(format!("xref\n0 {}\n0000000000 65535 f \n", objects.len() + 1).as_bytes());
        for off in offsets {
            buf.extend_from_slice(format!("{off:010} 00000 n \n").as_bytes());
        }
        buf.extend_from_slice(
            format!("trailer << /Size {} /Root 1 0 R >>\nstartxref\n{xref_offset}\n%%EOF\n", objects.len() + 1).as_bytes(),
        );
        buf
    }

    #[test]
    fn opens_renders_extracts_and_searches_sample_pdf() {
        let doc = WaraqDocument::open(sample_pdf("Hello Waraq PDF Engine"), None)
            .expect("sample PDF should open");
        let info = doc.info();
        assert_eq!(info.page_count, 1);
        assert_eq!(info.pages[0].width_pt, 612.0);
        assert_eq!(info.pages[0].height_pt, 792.0);

        let bmp = doc.render_page(0, 0.5, false).expect("page 0 should render");
        assert!(bmp.width > 0 && bmp.height > 0);
        assert_eq!(bmp.rgba.len(), (bmp.width * bmp.height * 4) as usize);

        let text = doc.extract_page_text(0).expect("text extraction should succeed");
        assert!(text.contains("Waraq"), "expected text to contain 'Waraq', got: {text:?}");

        let hits = doc.search("waraq".to_string(), 10);
        assert_eq!(hits.len(), 1);
        assert_eq!(hits[0].page_index, 0);
        assert!(hits[0].match_count >= 1);
    }

    #[test]
    fn rejects_invalid_pdf_bytes() {
        let err = match WaraqDocument::open(b"not a pdf".to_vec(), None) {
            Ok(_) => panic!("invalid bytes must fail"),
            Err(e) => e,
        };
        assert!(matches!(err, WaraqError::InvalidDocument { .. }));
    }

    #[test]
    fn rejects_out_of_range_page() {
        let doc = WaraqDocument::open(sample_pdf("Page one"), None).unwrap();
        let err = doc.render_page(5, 1.0, false).unwrap_err();
        assert!(matches!(err, WaraqError::PageOutOfRange { index: 5, page_count: 1 }));
    }
}
