"""Create clearly identified demo records through the gateway (safe to rerun)."""
import argparse
from banking_http import request, projected, rib, wait_for_gateway


def seed(base):
    wait_for_gateway(base)
    people = [
        ('Bennani', 'Salma', 'PHYSICAL', 11),
        ('El Amrani', 'Youssef', 'PHYSICAL', 12),
        ('Alami', 'Sara', 'PHYSICAL', 13),
        ('Argan Technologies', 'Société', 'LEGAL', 14),
        ('Riad Digital', 'Société', 'LEGAL', 15),
        ('Tazi', 'Amine', 'PHYSICAL', 16),
    ]
    beneficiaries = []
    for last, first, kind, account in people:
        body = dict(lastName=last, firstName=first, personType=kind, rib=rib(account))
        status, result = request(base, '/api/beneficiaries', 'POST', body)
        if status == 202:
            beneficiary = projected(base, '/api/beneficiaries/' + result['id'])
        elif status == 409:
            status, items = request(base, '/api/beneficiaries')
            assert status == 200
            beneficiary = next(item for item in items if item['rib'] == body['rib'])
        else:
            raise AssertionError(f'Cannot create demo beneficiary: {status} {result}')
        beneficiaries.append(beneficiary)
    status, existing = request(base, '/api/transfers')
    assert status == 200
    descriptions = {t['description'] for t in existing}
    payments = [
        (0, '2850.00', 'DEMO · Loyer décembre', 'NORMAL', 'EXECUTED'),
        (3, '6800.00', 'DEMO · Facture équipement', 'NORMAL', 'EXECUTED'),
        (1, '1250.00', 'DEMO · Remboursement', 'INSTANT', 'EXECUTED'),
        (2, '450.00', 'DEMO · Dépenses partagées', 'INSTANT', 'CANCELED'),
        (4, '3200.00', 'DEMO · Prestation web', 'NORMAL', 'EXECUTED'),
        (5, '900.00', 'DEMO · Voyage', 'NORMAL', 'REJECTED'),
        (0, '650.00', 'DEMO · Participation', 'INSTANT', 'EXECUTED'),
        (2, '1500.00', 'DEMO · Acompte', 'NORMAL', 'EXECUTED'),
        (1, '2400.00', 'DEMO · Règlement', 'NORMAL', 'CANCELED'),
        (4, '1290.00', 'DEMO · Abonnement annuel', 'NORMAL', 'REJECTED'),
        (3, '4250.00', 'DEMO · Facture de décembre', 'NORMAL', 'PENDING'),
        (5, '750.00', 'DEMO · Frais de déplacement', 'INSTANT', 'PENDING'),
    ]
    for person, amount, description, kind, final in payments:
        if description in descriptions:
            continue
        body = dict(beneficiaryId=beneficiaries[person]['id'], sourceRib=rib(1), amount=amount, description=description, type=kind)
        status, receipt = request(base, '/api/transfers', 'POST', body)
        assert status == 202, (status, receipt)
        transfer = projected(base, '/api/transfers/' + receipt['id'], 'PENDING')
        if final != 'PENDING':
            action = {'EXECUTED': 'execute', 'REJECTED': 'reject', 'CANCELED': 'cancel'}[final]
            status, _ = request(base, f"/api/transfers/{transfer['id']}/{action}", 'POST')
            assert status == 202
            projected(base, '/api/transfers/' + transfer['id'], final)
    print('Demo ready: 6 beneficiaries and 12 identified demo transfers (existing records retained).')


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--base', default='http://localhost:8888')
    seed(parser.parse_args().base)
