"""Render the repository's Mermaid diagrams with a pinned library in a headless browser."""
from pathlib import Path
import re
import urllib.request
from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parents[1]
TEMP = ROOT / '.run'
OUTPUT = ROOT / 'documentation' / 'diagrams'
TEMP.mkdir(exist_ok=True)
OUTPUT.mkdir(exist_ok=True)
library = TEMP / 'mermaid-10.9.3.min.js'
if not library.exists():
    with urllib.request.urlopen('https://cdn.jsdelivr.net/npm/mermaid@10.9.3/dist/mermaid.min.js', timeout=40) as response:
        library.write_bytes(response.read())

with sync_playwright() as p:
    browser = p.chromium.launch(headless=True)
    for name in ['architecture', 'class-diagram']:
        source = (ROOT / 'documentation' / (name + '.md')).read_text(encoding='utf-8')
        code = re.search(r'```mermaid\s*\n(.*?)```', source, re.S).group(1)
        page = browser.new_page(viewport={'width': 1800, 'height': 1800}, device_scale_factor=1.5)
        page.set_content('<html><body style="margin:0;background:white;padding:20px"></body></html>')
        page.add_script_tag(path=str(library))
        svg = page.evaluate('''async source => {
            mermaid.initialize({startOnLoad:false, securityLevel:'strict', theme:'base',
                themeVariables:{primaryColor:'#F4EADB',primaryBorderColor:'#7A4E2D',primaryTextColor:'#3B2A1C',lineColor:'#B09371',fontFamily:'Georgia',fontSize:'16px',clusterBkg:'#FBF7F0',clusterBorder:'#E7DAC5'},
                flowchart:{curve:'basis',htmlLabels:false},class:{htmlLabels:false}});
            const {svg} = await mermaid.render('diagram', source);
            document.body.innerHTML = svg;
            return svg;
        }''', code)
        (OUTPUT / (name + '.svg')).write_text(svg, encoding='utf-8')
        page.locator('svg').screenshot(path=str(OUTPUT / (name + '.png')))
        print('Rendered', name)
        page.close()
    browser.close()
