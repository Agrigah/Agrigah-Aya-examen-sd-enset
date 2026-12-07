"""Run real browser workflows and capture the UI used in the report."""
import argparse
from datetime import datetime, timezone
import json
from pathlib import Path
import re
import uuid
from playwright.sync_api import sync_playwright, expect
from banking_http import rib

ROOT = Path(__file__).resolve().parents[1]
SHOTS = ROOT / 'documentation' / 'screenshots'


def run(base, chat):
    SHOTS.mkdir(parents=True, exist_ok=True)
    checks, errors = [], []
    with sync_playwright() as p:
        browser = p.chromium.launch(headless=True)
        page = browser.new_page(viewport={'width': 1440, 'height': 1020}, device_scale_factor=1)
        page.on('pageerror', lambda error: errors.append(str(error)))
        page.goto(base, wait_until='networkidle')
        expect(page.get_by_text('Services connectés', exact=True)).to_be_visible(timeout=30000)
        page.screenshot(path=str(SHOTS / 'dashboard.png'), full_page=True)
        checks.append('Live dashboard reads data through the gateway')

        nav = page.get_by_role('navigation')
        nav.get_by_role('button', name='Bénéficiaires', exact=True).click()
        page.get_by_role('button', name='Personnes morales', exact=True).click()
        expect(page.get_by_text('Société Argan Technologies', exact=True)).to_be_visible()
        expect(page.get_by_text('Salma Bennani', exact=True)).to_have_count(0)
        page.get_by_role('button', name=re.compile('^Tous')).click()
        checks.append('Beneficiary person-type filtering')
        page.screenshot(path=str(SHOTS / 'beneficiaries.png'), full_page=True)

        page.get_by_role('button', name='Ajouter un bénéficiaire', exact=True).click()
        dialog = page.get_by_role('dialog')
        dialog.get_by_label('Prénom', exact=True).fill('Nora')
        dialog.get_by_label('Nom', exact=True).fill('Démo UI')
        account = int(uuid.uuid4().hex[:11], 16)
        valid = rib(account)
        dialog.get_by_label('RIB marocain', exact=False).fill(valid[:-2] + '00')
        dialog.get_by_role('button', name='Ajouter le bénéficiaire', exact=True).click()
        expect(dialog.get_by_role('alert')).to_contain_text('Le RIB est invalide', timeout=15000)
        page.screenshot(path=str(SHOTS / 'validation-rib.png'), full_page=True)
        checks.append('Invalid RIB surfaces a real backend validation error')
        dialog.get_by_label('RIB marocain', exact=False).fill(valid)
        dialog.get_by_role('button', name='Ajouter le bénéficiaire', exact=True).click()
        expect(dialog).not_to_be_visible(timeout=20000)
        search = page.get_by_role('textbox', name='Rechercher un bénéficiaire…')
        search.fill(valid)
        row = page.get_by_role('row').filter(has_text='Nora Démo UI')
        expect(row).to_have_count(1)
        checks.append('Create and search a beneficiary in the browser')

        row.get_by_role('button', name='Faire un virement', exact=False).click()
        dialog = page.get_by_role('dialog')
        dialog.get_by_label('Compte à débiter', exact=False).select_option(rib(2))
        dialog.get_by_label('Montant (DH)', exact=True).fill('600')
        description = 'DEMO · Interface ' + uuid.uuid4().hex[:6]
        dialog.get_by_label('Description', exact=False).fill(description)
        dialog.get_by_role('button', name='Créer le virement', exact=True).click()
        expect(dialog.get_by_role('alert')).to_contain_text('Le solde du compte source est insuffisant', timeout=15000)
        checks.append('Insufficient balance displayed without closing the form')
        dialog.get_by_label('Compte à débiter', exact=False).select_option(rib(1))
        dialog.get_by_label('Montant (DH)', exact=True).fill('3850')
        dialog.locator('select[name="type"]').select_option('INSTANT')
        dialog.get_by_role('button', name='Créer le virement', exact=True).click()
        expect(dialog).not_to_be_visible(timeout=20000)
        transfer = page.get_by_role('row').filter(has_text=description)
        expect(transfer.get_by_text('En attente', exact=True)).to_be_visible()
        transfer.get_by_role('button', name=re.compile('^Exécuter le virement')).click()
        page.get_by_role('dialog').get_by_role('button', name='Confirmer', exact=True).click()
        expect(page.get_by_role('dialog')).not_to_be_visible(timeout=20000)
        expect(transfer.get_by_text('Exécuté', exact=True)).to_be_visible()
        expect(transfer.get_by_role('button')).to_have_count(0)
        checks.append('Create, execute and display a terminal transfer through the gateway')
        page.screenshot(path=str(SHOTS / 'transfers.png'), full_page=True)

        nav.get_by_role('button', name='Assistant', exact=False).click()
        if chat:
            page.get_by_role('button', name='Quels sont mes virements en attente ?', exact=False).click()
            expect(page.locator('.chat-message.assistant .message-bubble')).to_have_count(1, timeout=90000)
            expect(page.locator('.message-sources')).to_be_visible(timeout=10000)
            checks.append('Chat UI receives a Gemini answer grounded in live MCP data')
        page.screenshot(path=str(SHOTS / 'assistant.png'), full_page=True)

        page.set_viewport_size({'width': 390, 'height': 844})
        page.goto(base, wait_until='networkidle')
        expect(page.get_by_role('button', name='Actualiser les données', exact=True)).to_be_enabled(timeout=30000)
        expect(page.locator('.error-banner')).to_have_count(0)
        assert page.evaluate('document.documentElement.scrollWidth <= innerWidth'), 'Mobile document overflows horizontally'
        page.screenshot(path=str(SHOTS / 'mobile.png'), full_page=True)
        page.get_by_role('button', name='Ouvrir le menu', exact=True).click()
        page.get_by_role('navigation').get_by_role('button', name='Bénéficiaires', exact=True).click()
        expect(page.locator('.sidebar')).not_to_have_class(re.compile('is-open'))
        checks.append('390px responsive layout and mobile navigation')
        assert not errors, errors
        checks.append('No uncaught browser JavaScript errors')

        for name, url in [('eureka', 'http://localhost:8761'), ('axon', 'http://localhost:8024')]:
            infrastructure = browser.new_page(viewport={'width': 1440, 'height': 1000})
            infrastructure.goto(url, wait_until='networkidle', timeout=30000)
            infrastructure.screenshot(path=str(SHOTS / (name + '.png')), full_page=True)
            infrastructure.close()
        browser.close()
    output = {'checkedAt': datetime.now(timezone.utc).isoformat(), 'baseUrl': base, 'passed': True, 'checks': checks, 'javascriptErrors': errors}
    (ROOT / 'documentation' / 'browser-verification.json').write_text(json.dumps(output, ensure_ascii=False, indent=2), encoding='utf-8')
    print(f'{len(checks)} browser checks passed; screenshots saved in documentation/screenshots/.')


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--base', default='http://localhost:5173')
    parser.add_argument('--chat', action='store_true')
    args = parser.parse_args()
    run(args.base, args.chat)
