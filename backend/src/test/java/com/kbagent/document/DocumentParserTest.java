package com.kbagent.document;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DocumentParserTest {

    private final DocumentParser parser = new DocumentParser();

    @TempDir
    Path tempDirectory;

    @Test
    void extractsChineseDocx() throws Exception {
        Path file = tempDirectory.resolve("地灾预案.docx");
        try (XWPFDocument document = new XWPFDocument()) {
            document.createParagraph().createRun().setText("滑坡监测预警与应急处置流程");
            try (var output = Files.newOutputStream(file)) {
                document.write(output);
            }
        }

        ParsedDocument result = parser.parse(file, file.getFileName().toString());

        assertThat(result.pages()).hasSize(1);
        assertThat(result.pages().getFirst().pageNumber()).isNull();
        assertThat(result.pages().getFirst().text()).contains("滑坡监测预警");
    }

    @Test
    void preservesPdfPageNumbers() throws Exception {
        Path file = tempDirectory.resolve("inspection.pdf");
        try (PDDocument document = new PDDocument()) {
            for (int pageNumber = 1; pageNumber <= 2; pageNumber++) {
                PDPage page = new PDPage();
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.beginText();
                    content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    content.newLineAtOffset(72, 720);
                    content.showText("Inspection page " + pageNumber);
                    content.endText();
                }
            }
            document.save(file.toFile());
        }

        ParsedDocument result = parser.parse(file, file.getFileName().toString());

        assertThat(result.pages()).extracting(ParsedPage::pageNumber).containsExactly(1, 2);
        assertThat(result.pages()).extracting(ParsedPage::text)
                .containsExactly("Inspection page 1", "Inspection page 2");
    }

    @Test
    void rejectsCorruptedDocument() throws Exception {
        Path file = tempDirectory.resolve("broken.docx");
        Files.writeString(file, "this is not a docx archive");

        assertThatThrownBy(() -> parser.parse(file, file.getFileName().toString()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("文档解析失败");
    }
}
