"""Generate the public v0.3 DOCX fixtures from corpus/corpus.json.

The JSON source is authoritative. Running this script must produce deterministic
content, although ZIP container metadata can make DOCX file hashes vary between
runs. Refresh manifest.json after intentionally regenerating the fixtures.
"""

from __future__ import annotations

import json
from pathlib import Path

from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Inches, Pt, RGBColor


ROOT = Path(__file__).resolve().parent
SOURCE = ROOT / "corpus" / "corpus.json"
OUTPUT = ROOT / "corpus" / "documents"

FONT = "Microsoft YaHei"
BLUE = RGBColor(46, 116, 181)
DARK_BLUE = RGBColor(31, 77, 120)
MUTED = RGBColor(90, 98, 108)


def set_font(run, size: float, color: RGBColor, bold: bool = False) -> None:
    run.font.name = FONT
    run._element.get_or_add_rPr().rFonts.set(qn("w:eastAsia"), FONT)
    run._element.get_or_add_rPr().rFonts.set(qn("w:ascii"), FONT)
    run._element.get_or_add_rPr().rFonts.set(qn("w:hAnsi"), FONT)
    run.font.size = Pt(size)
    run.font.color.rgb = color
    run.bold = bold


def configure_styles(document: Document) -> None:
    normal = document.styles["Normal"]
    normal.font.name = FONT
    normal._element.rPr.rFonts.set(qn("w:eastAsia"), FONT)
    normal.font.size = Pt(11)
    normal.paragraph_format.space_after = Pt(6)
    normal.paragraph_format.line_spacing = 1.25

    tokens = {
        "Title": (24, DARK_BLUE, 0, 8),
        "Subtitle": (11, MUTED, 0, 18),
        "Heading 1": (16, BLUE, 18, 10),
        "Heading 2": (13, BLUE, 14, 7),
        "Heading 3": (12, DARK_BLUE, 10, 5),
    }
    for name, (size, color, before, after) in tokens.items():
        style = document.styles[name]
        style.font.name = FONT
        style._element.rPr.rFonts.set(qn("w:eastAsia"), FONT)
        style.font.size = Pt(size)
        style.font.color.rgb = color
        style.paragraph_format.space_before = Pt(before)
        style.paragraph_format.space_after = Pt(after)
        style.paragraph_format.keep_with_next = True


def add_page_number(paragraph) -> None:
    paragraph.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    run = paragraph.add_run()
    set_font(run, 9, MUTED)
    begin = OxmlElement("w:fldChar")
    begin.set(qn("w:fldCharType"), "begin")
    instruction = OxmlElement("w:instrText")
    instruction.set(qn("xml:space"), "preserve")
    instruction.text = " PAGE "
    end = OxmlElement("w:fldChar")
    end.set(qn("w:fldCharType"), "end")
    run._r.extend([begin, instruction, end])


def build(item: dict) -> None:
    document = Document()
    section = document.sections[0]
    section.page_width = Inches(8.5)
    section.page_height = Inches(11)
    section.top_margin = Inches(1)
    section.right_margin = Inches(1)
    section.bottom_margin = Inches(1)
    section.left_margin = Inches(1)
    section.header_distance = Inches(0.492)
    section.footer_distance = Inches(0.492)
    configure_styles(document)

    header = section.header.paragraphs[0]
    header.text = "kbAgent v0.3 | 公开合成评测语料"
    for run in header.runs:
        set_font(run, 9, MUTED)
    add_page_number(section.footer.paragraphs[0])

    title = document.add_paragraph(style="Title")
    title.alignment = WD_ALIGN_PARAGRAPH.LEFT
    title.add_run(item["title"])
    subtitle = document.add_paragraph(style="Subtitle")
    subtitle.add_run(item["subtitle"])

    notice = document.add_paragraph()
    notice.paragraph_format.space_after = Pt(14)
    run = notice.add_run("重要说明：本文件中的地点、数值、编号与流程均为人工虚构，仅用于软件评测，不构成现实监测、预警或应急处置依据。")
    set_font(run, 10, RGBColor(155, 28, 28), True)

    for section_item in item["sections"]:
        document.add_heading(section_item["heading"], level=1)
        for text in section_item["paragraphs"]:
            paragraph = document.add_paragraph(text)
            paragraph.paragraph_format.widow_control = True

    core = document.core_properties
    core.title = item["title"]
    core.subject = "kbAgent v0.3 公开合成评测语料"
    core.author = "kbAgent project"
    core.last_modified_by = "kbAgent project"
    core.comments = "Synthetic software evaluation fixture; not operational guidance."

    document.save(OUTPUT / item["fileName"])


def main() -> None:
    OUTPUT.mkdir(parents=True, exist_ok=True)
    corpus = json.loads(SOURCE.read_text(encoding="utf-8"))
    for item in corpus["documents"]:
        build(item)
    print(f"generated {len(corpus['documents'])} documents in {OUTPUT}")


if __name__ == "__main__":
    main()
