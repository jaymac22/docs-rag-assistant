package rag.ingest;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Component
public class TextExtractor {

    public record Extracted(String text, String contentType) {
    }

    public Extracted extract(String filename, byte[] bytes) {
        String name = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (name.endsWith(".pdf")) {
            return new Extracted(pdf(bytes), "application/pdf");
        }
        if (name.endsWith(".md") || name.endsWith(".markdown")) {
            return new Extracted(new String(bytes, StandardCharsets.UTF_8), "text/markdown");
        }
        if (name.endsWith(".txt") || name.endsWith(".csv") || name.endsWith(".log")) {
            return new Extracted(new String(bytes, StandardCharsets.UTF_8), "text/plain");
        }
        throw new UnsupportedDocumentException("Unsupported file type: " + filename + " (use .pdf, .md or .txt)");
    }

    private static String pdf(byte[] bytes) {
        try (PDDocument doc = Loader.loadPDF(bytes)) {
            return new PDFTextStripper().getText(doc);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read PDF", e);
        }
    }

    public static class UnsupportedDocumentException extends RuntimeException {
        public UnsupportedDocumentException(String message) {
            super(message);
        }
    }
}
