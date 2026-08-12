package com.kbagent.document;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.tika.Tika;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Component
public class DocumentParser {

    private static final Set<String> DOCX_MEDIA_TYPES = Set.of(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/x-tika-ooxml"
    );

    public ParsedDocument parse(Path path, String fileName) {
        try {
            String lowerName = fileName.toLowerCase(Locale.ROOT);
            String detectedType = new Tika().detect(path);
            if (lowerName.endsWith(".pdf")) {
                if (!"application/pdf".equals(detectedType)) {
                    throw new IllegalArgumentException("文件内容不是有效的 PDF");
                }
                return parsePdf(path);
            }
            if (lowerName.endsWith(".docx") && !DOCX_MEDIA_TYPES.contains(detectedType)) {
                throw new IllegalArgumentException("文件内容不是有效的 DOCX");
            }
            return parseWithTika(path, fileName);
        } catch (Exception exception) {
            throw new IllegalArgumentException("文档解析失败，请确认文件未损坏且内容可读取", exception);
        }
    }

    private ParsedDocument parsePdf(Path path) throws Exception {
        List<ParsedPage> pages = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(path.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            for (int page = 1; page <= document.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                pages.add(new ParsedPage(page, normalize(stripper.getText(document))));
            }
        }
        return new ParsedDocument(pages);
    }

    private ParsedDocument parseWithTika(Path path, String fileName) throws Exception {
        AutoDetectParser parser = new AutoDetectParser();
        BodyContentHandler handler = new BodyContentHandler(-1);
        Metadata metadata = new Metadata();
        metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, fileName);
        try (InputStream inputStream = Files.newInputStream(path)) {
            parser.parse(inputStream, handler, metadata, new ParseContext());
        }
        return new ParsedDocument(List.of(new ParsedPage(null, normalize(handler.toString()))));
    }

    private String normalize(String text) {
        if (text == null) {
            return "";
        }
        return text.replace('\u0000', ' ')
                .replaceAll("[\\t\\x0B\\f\\r ]+", " ")
                .replaceAll(" *\\n *", "\n")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }
}
