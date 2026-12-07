#!/usr/bin/env python3
"""Build the FocusMap user-guide book from the markdown parts in this folder.

Usage:  <venv python> build_book.py [output.pdf]

Layout: B5 portrait, chapter headings on fresh pages, contents page generated
from heading flowables, running footer with page numbers.
"""
import os
import re
import sys

from reportlab.lib.enums import TA_CENTER, TA_JUSTIFY
from reportlab.lib.pagesizes import B5
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib.units import mm
from reportlab.platypus import (BaseDocTemplate, Frame, NextPageTemplate,
                                PageBreak, PageTemplate, Paragraph, Spacer)
from reportlab.platypus.tableofcontents import TableOfContents

HERE = os.path.dirname(os.path.abspath(__file__))
ORDER = [
    "00_front.md", "01_getting_started.md",
    "10_focus_a.md", "11_focus_b.md", "12_focus_c.md", "13_focus_d.md", "14_focus_e.md",
    "20_mindmap_a.md", "21_mindmap_b.md", "22_mindmap_c.md", "23_mindmap_d.md",
    "24_mindmap_e.md", "25_mindmap_f.md", "25_mindmap_g.md",
    "30_detox_a.md", "31_detox_b.md", "32_detox_c.md", "33_detox_d.md",
    "34_detox_e.md", "35_detox_f.md",
    "40_planner_a.md", "41_planner_b.md", "42_planner_c.md", "43_planner_d.md",
    "44_planner_e.md", "45_planner_f.md",
    "50_rest_a.md", "51_rest_b.md", "55_market_a.md",
    "90_appendix.md", "91_appendix2.md", "93_prompt_log.md", "92_index.md",
]
OUT_DEFAULT = os.path.join(HERE, "FocusMap_Book.pdf")
INK = "#12305a"


def styles():
    body = ParagraphStyle("body", fontName="Times-Roman", fontSize=12,
                          leading=14.5, spaceAfter=1.5, alignment=TA_JUSTIFY)
    h1 = ParagraphStyle("h1", fontName="Helvetica-Bold", fontSize=15,
                        leading=18.5, spaceBefore=2, spaceAfter=8,
                        textColor=INK)
    h2 = ParagraphStyle("h2", fontName="Helvetica-Bold", fontSize=12.5,
                        leading=15.5, spaceBefore=8, spaceAfter=3,
                        textColor=INK)
    h3 = ParagraphStyle("h3", fontName="Helvetica-BoldOblique", fontSize=11,
                        leading=14, spaceBefore=6, spaceAfter=2,
                        textColor="#33507a")
    small = ParagraphStyle("small", parent=body, fontSize=10, leading=13,
                           textColor="#333333")
    center = ParagraphStyle("center", parent=h1, alignment=TA_CENTER)
    subtitle = ParagraphStyle("subtitle", fontName="Times-Italic", fontSize=12,
                              leading=16, alignment=TA_CENTER)
    meta = ParagraphStyle("meta", fontName="Times-Roman", fontSize=8.2,
                          leading=10.6, alignment=TA_CENTER,
                          textColor="#666666")
    return dict(body=body, h1=h1, h2=h2, h3=h3, small=small, center=center,
                subtitle=subtitle, meta=meta)


def esc(t):
    return t.replace("&", "&").replace("<", "<").replace(">", ">")


def read_meta():
    meta = {}
    path = os.path.join(HERE, "00_front.md")
    for line in open(path, encoding="utf-8"):
        m = re.match(r"^(TITLE|SUBTITLE|EDITION):\s*(.*)$", line.strip())
        if m:
            meta[m.group(1)] = m.group(2)
    return meta


def parse_file(path, S, story):
    for raw in open(path, encoding="utf-8"):
        line = raw.rstrip()
        if not line.strip():
            continue
        if re.match(r"^(TITLE|SUBTITLE|EDITION):", line):
            continue
        if re.match(r"^STEP [A-Z]", line) or (
                line == line.upper() and len(line) > 3
                and re.match(r"^[A-Z0-9 ,:.()&/'+-]+$", line)
                and any(c.isalpha() for c in line)):
            story.append(Paragraph(esc(line), S["h3"]))
            continue
        if re.match(r"^CHAPTER \d+ - ", line):
            story.append(Paragraph(esc(line), S["h1"]))
            continue
        if re.match(r"^(PART|APPENDIX)\b", line):
            story.append(Paragraph(esc(line), S["h2"]))
            continue
        story.append(Paragraph(esc(line), S["body"]))


class BookDoc(BaseDocTemplate):
    def __init__(self, *a, **kw):
        BaseDocTemplate.__init__(self, *a, **kw)
        self._toc_seen = {}

    def afterFlowable(self, flowable):
        if isinstance(flowable, Paragraph):
            name = flowable.style.name
            if name in ("h1", "h2"):
                text = flowable.getPlainText()
                key = "toc-%s-%d-%d" % (name, self.page, len(self._toc_seen))
                if text not in self._toc_seen:
                    self._toc_seen[text] = key
                    self.canv.bookmarkPage(key)
                    self.notify("TOCEntry",
                                (1 if name == "h2" else 0, text, self.page, key))


def footer(canvas, doc):
    canvas.saveState()
    canvas.setFont("Times-Roman", 7.6)
    canvas.setFillColor("#666666")
    canvas.drawCentredString(B5[0] / 2.0, 8 * mm,
                              "FocusMap - The Complete User's Guide   |   %d"
                              % doc.page)
    canvas.restoreState()


def cover_page(canvas, doc):
    canvas.saveState()
    canvas.setFillColor(INK)
    canvas.rect(0, B5[1] - 26 * mm, B5[0], 26 * mm, stroke=0, fill=1)
    canvas.setFillColor("#f2b134")
    canvas.rect(0, B5[1] - 28 * mm, B5[0], 2 * mm, stroke=0, fill=1)
    canvas.setFillColor("#f2b134")
    canvas.rect(0, 0, B5[0], 4 * mm, stroke=0, fill=1)
    canvas.restoreState()


def build(out):
    S = styles()
    M = read_meta()

    doc = BookDoc(out, pagesize=B5,
                  leftMargin=10 * mm, rightMargin=10 * mm,
                  topMargin=12 * mm, bottomMargin=12 * mm,
                  title=M.get("TITLE", "FocusMap"),
                  author="FocusMap")

    frame = Frame(doc.leftMargin, doc.bottomMargin, doc.width, doc.height,
                  id="f")
    doc.addPageTemplates([
        PageTemplate(id="cover", frames=[frame], onPage=cover_page),
        PageTemplate(id="body", frames=[frame], onPage=footer),
    ])

    toc = TableOfContents()
    toc.levelStyles = [
        ParagraphStyle("toc1", fontName="Times-Bold", fontSize=10.4,
                       leading=16, spaceBefore=3),
        ParagraphStyle("toc2", fontName="Times-Roman", fontSize=9.2,
                       leading=13.2, leftIndent=10),
    ]

    story = []
    story.append(Spacer(1, 40 * mm))
    story.append(Paragraph(esc(M.get("TITLE", "FocusMap")), S["center"]))
    story.append(Spacer(1, 5 * mm))
    story.append(Paragraph(esc(M.get("SUBTITLE", "")), S["subtitle"]))
    story.append(Spacer(1, 30 * mm))
    story.append(Paragraph(esc(M.get("EDITION", "")), S["h3"]))
    story.append(Spacer(1, 14 * mm))
    story.append(Paragraph("A manual written from the running app, for students, "
                           "deep workers, and productivity enthusiasts.",
                           S["meta"]))
    story.append(NextPageTemplate("body"))
    story.append(PageBreak())

    story.append(Paragraph("Contents", S["h1"]))
    story.append(toc)
    story.append(PageBreak())

    for name in ORDER:
        path = os.path.join(HERE, name)
        if os.path.exists(path):
            parse_file(path, S, story)

    doc.multiBuild(story)
    return out


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else OUT_DEFAULT
    build(out)
    print("built", out)