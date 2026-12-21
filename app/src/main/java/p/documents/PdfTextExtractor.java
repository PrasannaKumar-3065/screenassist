package p.documents;

import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import androidx.pdf.PdfDocument;
import androidx.pdf.SandboxedPdfLoader;

import java.io.IOException;
import kotlin.coroutines.EmptyCoroutineContext;

public final class PdfTextExtractor {
    public static String extractSharedText(Context context, java.io.File file) throws Exception {
        TextExtraction result = extract(context, file, DocumentLimits.MAX_TEXT_CHARS);
        if (result.status != DocumentStatus.READY) throw new IOException(result.error == null ? "No PDF text was found." : result.error);
        return result.text;
    }
    public static TextExtraction extract(Context context, java.io.File file, int maxChars) throws Exception {
        Uri uri = Uri.fromFile(file);
        try (ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)) {
            SandboxedPdfLoader loader = new SandboxedPdfLoader(context, EmptyCoroutineContext.INSTANCE);
            PdfDocument document = SuspendBridge.await(continuation ->
                    loader.openDocument(uri, descriptor, null,
                            new androidx.pdf.RenderParams(
                                    androidx.pdf.RenderParams.RENDER_MODE_FOR_DISPLAY,
                                    androidx.pdf.RenderParams.FLAG_RENDER_NONE,
                                    androidx.pdf.RenderParams.RENDER_FORM_CONTENT_ENABLED),
                            continuation));
            try {
                int pages = document.getPageCount();
                if (pages <= 0) throw new IOException("The PDF has no pages.");
                if (pages > DocumentLimits.MAX_PDF_PAGES) throw new DocumentException(
                        DocumentException.Reason.TOO_LARGE, "PDFs are limited to 300 pages.");
                StringBuilder text = new StringBuilder();
                for (int page = 0; page < pages; page++) {
                    final int pageNumber = page;
                    PdfDocument.PdfPageContent content = SuspendBridge.await(continuation ->
                            document.getPageContent(pageNumber, continuation));
                    if (content != null && content.getTextContents() != null) {
                        StringBuilder pageText = new StringBuilder();
                        for (androidx.pdf.content.PdfPageTextContent item : content.getTextContents()) {
                            String itemText = item.getText();
                            if (itemText != null && !itemText.trim().isEmpty()) {
                                pageText.append(itemText).append('\n');
                            }
                        }
                        if (pageText.length() > 0) text.append("[Page ").append(page + 1).append("]\n").append(pageText);
                        if (text.length() > maxChars) throw new DocumentException(
                                DocumentException.Reason.TOO_LARGE, "Extracted text exceeds the 1,000,000 character limit.");
                    }
                }
                if (text.toString().trim().isEmpty()) {
                    return new TextExtraction("", DocumentStatus.NEEDS_OCR, pages,
                            "No embedded text was found. Scanned PDFs need OCR, which is not supported yet.");
                }
                return new TextExtraction(text.toString(), DocumentStatus.READY, pages, null);
            } finally {
                document.close();
            }
        }
    }

    private PdfTextExtractor() {}
}
