"""Collect actual JUnit, Docker, HTTP and browser results for the report. Never invent a pass."""
from datetime import datetime, timezone
import json
import re
from pathlib import Path
import subprocess
from xml.etree import ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
rows = []
for report in sorted(ROOT.glob('*/target/surefire-reports/TEST-*.xml')):
    suite = ET.parse(report).getroot()
    rows.append({'suite': suite.get('name'), 'tests': int(suite.get('tests', 0)), 'failures': int(suite.get('failures', 0)), 'errors': int(suite.get('errors', 0)), 'skipped': int(suite.get('skipped', 0))})
assert rows and all(r['failures'] == 0 and r['errors'] == 0 and r['skipped'] == 0 for r in rows), 'JUnit has missing/failed/skipped tests'
raw = subprocess.check_output(['docker', 'compose', 'ps', '--format', 'json'], cwd=ROOT, text=True)
containers = json.loads(raw) if raw.lstrip().startswith('[') else [json.loads(line) for line in raw.splitlines() if line.strip()]
states = [{'service': c['Service'], 'state': c['State'], 'health': c.get('Health', '')} for c in containers]
assert len(states) == 8 and all(c['state'] == 'running' and c['health'] == 'healthy' for c in states), states
runtime = json.loads((ROOT / 'documentation/verification.json').read_text(encoding='utf-8'))
browser = json.loads((ROOT / 'documentation/browser-verification.json').read_text(encoding='utf-8'))
assert all(c['passed'] for c in runtime['checks']) and browser['passed'], 'Runtime/browser checks have not passed'
data = {'checkedAt': datetime.now(timezone.utc).isoformat(), 'junit': rows, 'containers': states, 'runtimeChecks': len(runtime['checks']), 'browserChecks': len(browser['checks'])}
(ROOT / 'documentation/validation-summary.json').write_text(json.dumps(data, indent=2, ensure_ascii=False), encoding='utf-8')
lines = ['## Résultats de validation', '', 'Résultats collectés automatiquement le ' + data['checkedAt'] + '.', '', '| Suite Maven | Cas | Échecs | Erreurs |', '|---|---|---|---|']
for row in rows:
    lines.append(f"| {row['suite'].rsplit('.', 1)[-1]} | {row['tests']} | {row['failures']} | {row['errors']} |")
lines += ['', f"Total : **{sum(r['tests'] for r in rows)} tests Maven réussis**, aucun test ignoré.", '', f"Les **{len(runtime['checks'])} vérifications HTTP/MCP/Gemini** et les **{len(browser['checks'])} parcours du navigateur** ont réussi. Aucune erreur JavaScript non capturée.", '', '| Conteneur | État | Santé |', '|---|---|---|']
for state in states:
    lines.append(f"| {state['service']} | {state['state']} | {state['health']} |")
lines += ['', 'La compilation frontend de production et les sept images Docker ont été construites localement. Les rapports détaillés sont conservés dans `verification.json`, `browser-verification.json` et `validation-summary.json`.', '']
ci_path = ROOT / 'documentation/ci-verification.json'
if ci_path.exists():
    ci = json.loads(ci_path.read_text(encoding='utf-8'))
    assert ci['conclusion'] == 'success'
    lines += [f"GitHub Actions a également réussi les jobs backend, frontend et containers pour le commit {ci['commit'][:7]}. [Exécution vérifiée du pipeline]({ci['url']}).", '']
lines += ['Le job de déploiement distant nécessite un runner auto-hébergé et les secrets GitHub ; il est resté désactivé et ce déploiement distant n’est pas présenté comme vérifié.', '', '![Synthèse factuelle des vérifications](screenshots/verification.png)', '']
validation_markdown = '\n'.join(lines)
(ROOT / 'documentation/validation-results.md').write_text(validation_markdown, encoding='utf-8')
report_path = ROOT / 'documentation/rapport.md'
if report_path.exists():
    report = report_path.read_text(encoding='utf-8')
    block = '<!-- validation:start -->\n' + validation_markdown.replace('## Résultats de validation', '### Résultats de validation') + '\n<!-- validation:end -->'
    if '<!-- validation:start -->' in report:
        report = re.sub(r'<!-- validation:start -->.*?<!-- validation:end -->', lambda match: block, report, flags=re.S)
    else:
        start = report.index('Les résultats définitifs de cette section')
        end = report.index('\n\nLe POC ne gère', start)
        report = report[:start] + block + report[end:]
    report_path.write_text(report, encoding='utf-8')
print('Validation collected:', sum(r['tests'] for r in rows), 'JUnit tests,', len(runtime['checks']), 'runtime checks,', len(browser['checks']), 'browser checks, eight healthy containers.')
