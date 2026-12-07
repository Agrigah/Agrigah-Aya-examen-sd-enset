"""Reproducible French report export: Markdown + actual screenshots -> a paginated PDF.

Visual identity: sand, ivory and brown, with a serif display face and a
left-hand brown spine instead of a coloured top band.
"""
from html import escape
from pathlib import Path
from markdown_it import MarkdownIt
from reportlab.lib import colors
from reportlab.lib.enums import TA_CENTER
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle, getSampleStyleSheet
from reportlab.lib.units import mm
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import HRFlowable, Image, KeepTogether, PageBreak, Paragraph, Preformatted, SimpleDocTemplate, Spacer, Table, TableStyle

ROOT = Path(__file__).resolve().parents[1]
DOCS = ROOT / 'documentation'
OUTPUT = ROOT / 'livrable' / 'pdf'
OUTPUT.mkdir(parents=True, exist_ok=True)

ESPRESSO = colors.HexColor('#3B2A1C')   # darkest brown: spine, table headers
CACAO = colors.HexColor('#7A4E2D')      # mid brown: section titles
OCRE = colors.HexColor('#B5832F')       # accent: rules, labels, links
CREAM = colors.HexColor('#F7F1E6')      # pale fills: code, alternating rows
SAND = colors.HexColor('#E7DAC5')       # hairlines and borders
IVORY = colors.HexColor('#FBF7F0')      # cover background
INK = colors.HexColor('#3A2E22')        # body text
MUTED = colors.HexColor('#9B8A74')      # captions and running head

font_candidates = [
    (Path('C:/Windows/Fonts'), {'Body': 'arial.ttf', 'Body-Bold': 'arialbd.ttf', 'Body-Italic': 'ariali.ttf',
                                'Mono': 'consola.ttf', 'Display': 'georgia.ttf', 'Display-Bold': 'georgiab.ttf'}),
    (Path('/usr/share/fonts/truetype/dejavu'), {'Body': 'DejaVuSans.ttf', 'Body-Bold': 'DejaVuSans-Bold.ttf', 'Body-Italic': 'DejaVuSans-Oblique.ttf',
                                                'Mono': 'DejaVuSansMono.ttf', 'Display': 'DejaVuSerif.ttf', 'Display-Bold': 'DejaVuSerif-Bold.ttf'}),
]
for directory, files in font_candidates:
    if all((directory / file).exists() for file in files.values()):
        for name, file in files.items():
            pdfmetrics.registerFont(TTFont(name, str(directory / file)))
        break
else:
    raise SystemExit('Install Arial+Georgia or the DejaVu family to preserve French text in the PDF.')
pdfmetrics.registerFontFamily('Body', normal='Body', bold='Body-Bold', italic='Body-Italic', boldItalic='Body-Bold')
pdfmetrics.registerFontFamily('Display', normal='Display', bold='Display-Bold', italic='Display', boldItalic='Display-Bold')

styles = getSampleStyleSheet()
styles.add(ParagraphStyle('ReportBody', fontName='Body', fontSize=9.4, leading=14.8, textColor=INK, spaceAfter=10, allowWidows=0, allowOrphans=0))
styles.add(ParagraphStyle('ReportH1', fontName='Display-Bold', fontSize=20, leading=26, textColor=ESPRESSO, spaceBefore=2, spaceAfter=6, keepWithNext=True))
styles.add(ParagraphStyle('ReportH2', fontName='Display-Bold', fontSize=12.4, leading=16.5, textColor=CACAO, spaceBefore=14, spaceAfter=8, keepWithNext=True))
styles.add(ParagraphStyle('ReportH3', parent=styles['ReportH2'], fontSize=10.6, leading=14.5, textColor=OCRE))
styles.add(ParagraphStyle('Caption', fontName='Body-Italic', fontSize=8.1, leading=11.8, textColor=MUTED, alignment=TA_CENTER, spaceAfter=15))
styles.add(ParagraphStyle('Cell', fontName='Body', fontSize=8, leading=11.5, textColor=INK))
styles.add(ParagraphStyle('HeaderCell', parent=styles['Cell'], fontName='Body-Bold', textColor=colors.HexColor('#F7F1E6')))
styles.add(ParagraphStyle('CodeBlock', fontName='Mono', fontSize=7.4, leading=10.6, textColor=ESPRESSO, backColor=CREAM, borderPadding=(9, 10, 9, 13), spaceBefore=8, spaceAfter=17))
styles.add(ParagraphStyle('BulletBody', parent=styles['ReportBody'], leftIndent=13, firstLineIndent=-11, spaceAfter=7))
WIDTH, HEIGHT = A4
LEFT, RIGHT = 26 * mm, 18 * mm
CONTENT_WIDTH = WIDTH - LEFT - RIGHT


def inline(children):
    result = []
    for child in children or []:
        if child.type == 'text':
            result.append(escape(child.content))
        elif child.type == 'code_inline':
            result.append('<font name="Mono" size="8.3" color="#8A5F22">' + escape(child.content) + '</font>')
        elif child.type in ['softbreak', 'hardbreak']:
            result.append(' ' if child.type == 'softbreak' else '<br/>')
        elif child.type == 'strong_open': result.append('<b>')
        elif child.type == 'strong_close': result.append('</b>')
        elif child.type == 'em_open': result.append('<i>')
        elif child.type == 'em_close': result.append('</i>')
        elif child.type == 'link_open':
            href = child.attrGet('href') or ''
            result.append('<link color="#8A5F22" href="' + escape(href, quote=True) + '">')
        elif child.type == 'link_close': result.append('</link>')
    return ''.join(result)


def cover(canvas):
    canvas.setFillColor(IVORY); canvas.rect(0, 0, WIDTH, HEIGHT, fill=1, stroke=0)
    band = 38
    canvas.setFillColor(ESPRESSO); canvas.rect(0, 0, band, HEIGHT, fill=1, stroke=0)
    canvas.setFillColor(OCRE); canvas.rect(band, 0, 4, HEIGHT, fill=1, stroke=0)
    canvas.saveState()
    canvas.translate(band - 12, 58); canvas.rotate(90)
    canvas.setFont('Body-Bold', 8.4); canvas.setFillColor(colors.HexColor('#C4A878'))
    canvas.drawString(0, 0, 'E N S E T   /   U N I V E R S I T É   H A S S A N   I I   D E   C A S A B L A N C A')
    canvas.restoreState()

    x = band + 48
    canvas.setFont('Body-Bold', 8.6); canvas.setFillColor(OCRE)
    canvas.drawString(x, HEIGHT - 96, 'R A P P O R T   T E C H N I Q U E')
    canvas.setFillColor(ESPRESSO); canvas.setFont('Display-Bold', 30)
    for y, line in [(144, 'Examen Systèmes'), (184, 'Distribués Agentiques')]:
        canvas.drawString(x, HEIGHT - y, line)
    canvas.setFillColor(OCRE); canvas.rect(x, HEIGHT - 210, 76, 2.6, fill=1, stroke=0)
    canvas.setFont('Display', 14); canvas.setFillColor(CACAO)
    canvas.drawString(x, HEIGHT - 243, 'Application bancaire — CQRS et Event Sourcing')
    canvas.setFont('Body', 9.4); canvas.setFillColor(MUTED)
    canvas.drawString(x, HEIGHT - 266, 'Spring Boot   ·   Axon Server   ·   MCP   ·   Gemini   ·   React')

    canvas.setStrokeColor(SAND); canvas.setLineWidth(0.8)
    canvas.line(x, HEIGHT - 300, WIDTH - 52, HEIGHT - 300)
    rows = [('Auteur', 'Aya Agrigah'), ('Filière', 'Master SDIA — ENSET, UH2C'),
            ('Enseignant', 'Pr. Mohamed YOUSSFI'), ('Épreuve', 'Systèmes distribués agentiques'),
            ('Date', '7 décembre 2026')]
    y = HEIGHT - 332
    for label, value in rows:
        canvas.setFont('Body-Bold', 7.6); canvas.setFillColor(OCRE)
        canvas.drawString(x, y, label.upper())
        canvas.setFont('Display-Bold' if label == 'Auteur' else 'Body', 15 if label == 'Auteur' else 10)
        canvas.setFillColor(ESPRESSO); canvas.drawString(x + 118, y - (3 if label == 'Auteur' else 0), value)
        canvas.setStrokeColor(SAND); canvas.line(x, y - 15, WIDTH - 52, y - 15)
        y -= 40

    canvas.setFillColor(CREAM); canvas.rect(x, 86, WIDTH - 52 - x, 56, fill=1, stroke=0)
    canvas.setFillColor(OCRE); canvas.rect(x, 86, 3, 56, fill=1, stroke=0)
    canvas.setFont('Body', 8.4); canvas.setFillColor(CACAO)
    canvas.drawString(x + 16, 119, 'Les résultats présentés reposent sur les vérifications du dépôt')
    canvas.drawString(x + 16, 104, 'et de son exécution ; aucun résultat n’est supposé.')


def running_page(canvas, page):
    canvas.setFillColor(OCRE); canvas.rect(LEFT - 20, 60, 2.4, HEIGHT - 128, fill=1, stroke=0)
    canvas.setFont('Body-Bold', 7.2); canvas.setFillColor(MUTED)
    canvas.drawString(LEFT, HEIGHT - 42, 'S A H R A   B A N K   /   E X A M E N   S D   A G E N T I Q U E S')
    canvas.setStrokeColor(SAND); canvas.setLineWidth(0.7)
    canvas.line(LEFT, HEIGHT - 52, WIDTH - RIGHT, HEIGHT - 52)
    canvas.setFillColor(CREAM); canvas.rect(0, 0, WIDTH, 40, fill=1, stroke=0)
    canvas.setFont('Body', 7.4); canvas.setFillColor(MUTED)
    canvas.drawString(LEFT, 17, 'Aya Agrigah  —  Master SDIA  —  ENSET')
    canvas.setFillColor(ESPRESSO); canvas.circle(WIDTH - RIGHT - 9, 20, 10, fill=1, stroke=0)
    canvas.setFont('Body-Bold', 8); canvas.setFillColor(CREAM)
    canvas.drawCentredString(WIDTH - RIGHT - 9, 17, str(page))


def decorate(canvas, doc):
    canvas.saveState()
    cover(canvas) if doc.page == 1 else running_page(canvas, doc.page)
    canvas.restoreState()


class ReportDoc(SimpleDocTemplate):
    def afterFlowable(self, flowable):
        if isinstance(flowable, Paragraph) and flowable.style.name == 'ReportH1':
            title = flowable.getPlainText()
            bookmark = 'section-' + str(self.page) + '-' + str(len(title))
            self.canv.bookmarkPage(bookmark)
            self.canv.addOutlineEntry(title, bookmark, 0, False)


source = (DOCS / 'rapport.md').read_text(encoding='utf-8')
source = source[source.index('## Présentation'):]
tokens = MarkdownIt('commonmark', {'linkify': False}).enable('table').parse(source)
story = [Spacer(1, 1), PageBreak()]
i, sections, in_list = 0, 0, 0
while i < len(tokens):
    token = tokens[i]
    if token.type == 'heading_open':
        level = int(token.tag[1])
        if level == 2:
            if sections: story.append(PageBreak())
            sections += 1
        style = styles['ReportH1' if level == 2 else 'ReportH2' if level == 3 else 'ReportH3']
        story.append(Paragraph(inline(tokens[i + 1].children), style))
        if level == 2:
            story.append(HRFlowable(width=64, thickness=2.6, color=OCRE, spaceBefore=2, spaceAfter=17, hAlign='LEFT'))
        i += 3; continue
    if token.type == 'fence':
        story.append(Preformatted(token.content.rstrip(), styles['CodeBlock'], maxLineLength=94))
    elif token.type in ['bullet_list_open', 'ordered_list_open']:
        in_list += 1
    elif token.type in ['bullet_list_close', 'ordered_list_close']:
        in_list -= 1
    elif token.type == 'paragraph_open':
        content = tokens[i + 1]
        pictures = [c for c in content.children or [] if c.type == 'image']
        if pictures:
            for picture in pictures:
                path = DOCS / picture.attrGet('src')
                if not path.exists(): raise FileNotFoundError('Missing factual report screenshot: ' + str(path))
                img = Image(str(path))
                max_height = 355 if path.name == 'mobile.png' else 330 if path.parent.name == 'diagrams' else 300
                scale = min(CONTENT_WIDTH / img.imageWidth, max_height / img.imageHeight)
                img.drawWidth, img.drawHeight = img.imageWidth * scale, img.imageHeight * scale
                img.hAlign = 'CENTER'
                story.append(KeepTogether([Spacer(1, 7), img, Spacer(1, 9),
                                           Paragraph('<font color="#B5832F">—</font>  ' + escape(picture.content), styles['Caption'])]))
        else:
            prefix = '<font color="#B5832F">—</font>  ' if in_list else ''
            story.append(Paragraph(prefix + inline(content.children), styles['BulletBody' if in_list else 'ReportBody']))
        i += 3; continue
    elif token.type == 'table_open':
        rows, row, cell = [], [], None
        i += 1
        while tokens[i].type != 'table_close':
            part = tokens[i]
            if part.type == 'tr_open': row = []
            elif part.type in ['th_open', 'td_open']: cell = part.type
            elif part.type == 'inline' and cell:
                row.append(Paragraph(inline(part.children), styles['HeaderCell' if cell == 'th_open' else 'Cell']))
            elif part.type == 'tr_close': rows.append(row)
            elif part.type in ['th_close', 'td_close']: cell = None
            i += 1
        table = Table(rows, colWidths=[CONTENT_WIDTH / len(rows[0])] * len(rows[0]), repeatRows=1, hAlign='LEFT')
        table.setStyle(TableStyle([('BACKGROUND', (0, 0), (-1, 0), ESPRESSO), ('ROWBACKGROUNDS', (0, 1), (-1, -1), [CREAM, colors.white]),
                                   ('VALIGN', (0, 0), (-1, -1), 'TOP'), ('LEFTPADDING', (0, 0), (-1, -1), 10), ('RIGHTPADDING', (0, 0), (-1, -1), 10),
                                   ('TOPPADDING', (0, 0), (-1, -1), 8), ('BOTTOMPADDING', (0, 0), (-1, -1), 8),
                                   ('LINEBELOW', (0, 0), (-1, 0), 1.4, OCRE), ('LINEBELOW', (0, 1), (-1, -1), .3, SAND),
                                   ('LINEBEFORE', (0, 0), (0, -1), 1.6, OCRE)]))
        story += [table, Spacer(1, 16)]
    i += 1

doc = ReportDoc(str(OUTPUT / 'rapport.pdf'), pagesize=A4, rightMargin=RIGHT, leftMargin=LEFT, topMargin=22 * mm, bottomMargin=20 * mm,
                title='Examen Systèmes Distribués Agentiques - Aya Agrigah', author='Aya Agrigah',
                subject='ENSET Master SDIA - CQRS, Event Sourcing, MCP et Gemini')
doc.build(story, onFirstPage=decorate, onLaterPages=decorate)
print('PDF exported:', OUTPUT / 'rapport.pdf')
