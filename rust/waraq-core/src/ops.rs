use std::sync::Arc;

use pdfcraft_cos::{write_full, Document, SaveOptions};
use pdfcraft_create::{from_images, from_text, LETTER};
use pdfcraft_organize::{
    combine, delete_pages, extract_pages, insert_blank_page, move_pages, rotate_pages, set_info,
    split, SplitBy,
};

use crate::WaraqError;

/// Input file passed across UniFFI for multi-file operations (combine PDFs, images to PDF).
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct PdfSourceInput {
    pub name: String,
    pub bytes: Vec<u8>,
}

fn open_cos_doc(bytes: Vec<u8>) -> Result<Document, WaraqError> {
    Document::open(Arc::new(bytes)).map_err(|e| WaraqError::InvalidDocument {
        reason: e.to_string(),
    })
}

fn save_cos_doc(doc: &Document) -> Result<Vec<u8>, WaraqError> {
    write_full(doc, &SaveOptions::default()).map_err(|e| WaraqError::RenderFailed {
        reason: format!("Failed to save PDF: {e}"),
    })
}

fn to_usize_indices(indices: &[u32]) -> Vec<usize> {
    indices.iter().map(|&i| i as usize).collect()
}

/// Rotates the selected 0-based pages by `degrees` (must be a multiple of 90).
#[uniffi::export]
pub fn rotate_pdf_pages(
    bytes: Vec<u8>,
    page_indices: Vec<u32>,
    degrees: i32,
) -> Result<Vec<u8>, WaraqError> {
    let mut doc = open_cos_doc(bytes)?;
    let idx = to_usize_indices(&page_indices);
    rotate_pages(&mut doc, &idx, degrees as i64).map_err(|e| WaraqError::Unsupported {
        reason: e.to_string(),
    })?;
    save_cos_doc(&doc)
}

/// Deletes the selected 0-based pages from the PDF.
#[uniffi::export]
pub fn delete_pdf_pages(bytes: Vec<u8>, page_indices: Vec<u32>) -> Result<Vec<u8>, WaraqError> {
    let mut doc = open_cos_doc(bytes)?;
    let idx = to_usize_indices(&page_indices);
    delete_pages(&mut doc, &idx).map_err(|e| WaraqError::Unsupported {
        reason: e.to_string(),
    })?;
    save_cos_doc(&doc)
}

/// Moves the selected 0-based pages to `to_index`.
#[uniffi::export]
pub fn move_pdf_pages(
    bytes: Vec<u8>,
    page_indices: Vec<u32>,
    to_index: u32,
) -> Result<Vec<u8>, WaraqError> {
    let mut doc = open_cos_doc(bytes)?;
    let idx = to_usize_indices(&page_indices);
    move_pages(&mut doc, &idx, to_index as usize).map_err(|e| WaraqError::Unsupported {
        reason: e.to_string(),
    })?;
    save_cos_doc(&doc)
}

/// Inserts a blank page at `at_index` (defaults to US Letter if dimensions are non-positive).
#[uniffi::export]
pub fn insert_blank_pdf_page(
    bytes: Vec<u8>,
    at_index: u32,
    width_pt: f64,
    height_pt: f64,
) -> Result<Vec<u8>, WaraqError> {
    let mut doc = open_cos_doc(bytes)?;
    let w = if width_pt > 0.0 { width_pt } else { LETTER.0 };
    let h = if height_pt > 0.0 { height_pt } else { LETTER.1 };
    insert_blank_page(&mut doc, at_index as usize, w, h).map_err(|e| WaraqError::Unsupported {
        reason: e.to_string(),
    })?;
    save_cos_doc(&doc)
}

/// Extracts the selected 0-based pages into a new standalone PDF.
#[uniffi::export]
pub fn extract_pdf_pages(bytes: Vec<u8>, page_indices: Vec<u32>) -> Result<Vec<u8>, WaraqError> {
    let doc = open_cos_doc(bytes)?;
    let idx = to_usize_indices(&page_indices);
    let extracted = extract_pages(&doc, &idx).map_err(|e| WaraqError::Unsupported {
        reason: e.to_string(),
    })?;
    save_cos_doc(&extracted)
}

/// Combines multiple PDFs in order into a single PDF while preserving bookmarks and structure.
#[uniffi::export]
pub fn combine_pdfs(sources: Vec<PdfSourceInput>) -> Result<Vec<u8>, WaraqError> {
    if sources.is_empty() {
        return Err(WaraqError::InvalidDocument {
            reason: "No PDF files provided to combine.".to_string(),
        });
    }
    let mut opened: Vec<(String, Document)> = Vec::with_capacity(sources.len());
    for src in sources {
        let doc = open_cos_doc(src.bytes)?;
        opened.push((src.name, doc));
    }
    let refs: Vec<(&str, &Document)> = opened.iter().map(|(n, d)| (n.as_str(), d)).collect();
    let combined = combine(&refs).map_err(|e| WaraqError::Unsupported {
        reason: e.to_string(),
    })?;
    save_cos_doc(&combined)
}

/// Splits a PDF into chunks of `pages_per_file` pages each.
#[uniffi::export]
pub fn split_pdf_every(bytes: Vec<u8>, pages_per_file: u32) -> Result<Vec<Vec<u8>>, WaraqError> {
    let n = pages_per_file.max(1) as usize;
    let doc = open_cos_doc(bytes)?;
    let parts = split(&doc, &SplitBy::PageCount(n)).map_err(|e| WaraqError::Unsupported {
        reason: e.to_string(),
    })?;
    parts.iter().map(save_cos_doc).collect()
}

/// Updates standard PDF metadata fields (`/Info` dictionary).
#[uniffi::export]
pub fn update_pdf_metadata(
    bytes: Vec<u8>,
    title: Option<String>,
    author: Option<String>,
    subject: Option<String>,
    keywords: Option<String>,
) -> Result<Vec<u8>, WaraqError> {
    let mut doc = open_cos_doc(bytes)?;
    for (key, val) in [
        ("Title", title),
        ("Author", author),
        ("Subject", subject),
        ("Keywords", keywords),
    ] {
        if let Some(text) = val {
            set_info(&mut doc, key, &text).map_err(|e| WaraqError::Unsupported {
                reason: e.to_string(),
            })?;
        }
    }
    save_cos_doc(&doc)
}

/// Creates a PDF from one or more image files (PNG, JPEG, etc.).
#[uniffi::export]
pub fn create_pdf_from_images(images: Vec<PdfSourceInput>) -> Result<Vec<u8>, WaraqError> {
    if images.is_empty() {
        return Err(WaraqError::InvalidDocument {
            reason: "No images provided.".to_string(),
        });
    }
    let pairs: Vec<(String, Vec<u8>)> = images.into_iter().map(|i| (i.name, i.bytes)).collect();
    let doc = from_images(&pairs).map_err(|e| WaraqError::Unsupported {
        reason: e.to_string(),
    })?;
    save_cos_doc(&doc)
}

/// Creates a clean PDF document from plain text.
#[uniffi::export]
pub fn create_pdf_from_text(title: String, text: String) -> Result<Vec<u8>, WaraqError> {
    let doc = from_text(&title, &text, LETTER, 12.0).map_err(|e| WaraqError::Unsupported {
        reason: e.to_string(),
    })?;
    save_cos_doc(&doc)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::WaraqDocument;

    fn sample_2page_pdf() -> Vec<u8> {
        create_pdf_from_text("Test Doc".to_string(), "Page one text\x0cPage two text".to_string())
            .expect("from_text should succeed")
    }

    #[test]
    fn organize_insert_rotate_move_delete_roundtrip() {
        let base = sample_2page_pdf();
        let opened = WaraqDocument::open(base.clone(), None).unwrap();
        assert_eq!(opened.info().page_count, 2);

        let with_blank = insert_blank_pdf_page(base, 1, 595.0, 842.0).unwrap();
        assert_eq!(WaraqDocument::open(with_blank.clone(), None).unwrap().info().page_count, 3);

        let rotated = rotate_pdf_pages(with_blank, vec![1], 90).unwrap();
        assert_eq!(WaraqDocument::open(rotated.clone(), None).unwrap().info().pages[1].rotation, 90);

        let moved = move_pdf_pages(rotated, vec![2], 0).unwrap();
        assert_eq!(WaraqDocument::open(moved.clone(), None).unwrap().info().page_count, 3);

        let deleted = delete_pdf_pages(moved, vec![0]).unwrap();
        assert_eq!(WaraqDocument::open(deleted, None).unwrap().info().page_count, 2);
    }

    #[test]
    fn combine_split_extract_and_metadata_work() {
        let a = create_pdf_from_text("Doc A".to_string(), "Alpha".to_string()).unwrap();
        let b = create_pdf_from_text("Doc B".to_string(), "Beta".to_string()).unwrap();

        let combined = combine_pdfs(vec![
            PdfSourceInput { name: "a.pdf".into(), bytes: a },
            PdfSourceInput { name: "b.pdf".into(), bytes: b },
        ])
        .unwrap();
        assert_eq!(WaraqDocument::open(combined.clone(), None).unwrap().info().page_count, 2);

        let extracted = extract_pdf_pages(combined.clone(), vec![1]).unwrap();
        assert_eq!(WaraqDocument::open(extracted, None).unwrap().info().page_count, 1);

        let parts = split_pdf_every(combined.clone(), 1).unwrap();
        assert_eq!(parts.len(), 2);

        let tagged = update_pdf_metadata(
            combined,
            Some("Updated Title".into()),
            Some("Waraq User".into()),
            None,
            None,
        )
        .unwrap();
        let info = WaraqDocument::open(tagged, None).unwrap().info();
        assert_eq!(info.title.as_deref(), Some("Updated Title"));
        assert_eq!(info.author.as_deref(), Some("Waraq User"));
    }

    #[test]
    fn rejects_empty_combine_and_images() {
        assert!(matches!(
            combine_pdfs(vec![]),
            Err(WaraqError::InvalidDocument { .. })
        ));
        assert!(matches!(
            create_pdf_from_images(vec![]),
            Err(WaraqError::InvalidDocument { .. })
        ));
    }
}
