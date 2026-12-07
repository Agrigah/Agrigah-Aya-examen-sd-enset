"""Small stdlib HTTP helpers for repeatable demo setup and real runtime checks."""
import json
import time
import urllib.error
import urllib.request


def request(base, path, method='GET', body=None):
    headers = {'Accept': 'application/json'}
    data = None
    if body is not None:
        headers['Content-Type'] = 'application/json'
        data = json.dumps(body).encode('utf-8')
    req = urllib.request.Request(base.rstrip('/') + path, data=data, method=method, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=100) as response:
            raw = response.read()
            return response.status, json.loads(raw) if raw else None
    except urllib.error.HTTPError as error:
        raw = error.read()
        try:
            result = json.loads(raw)
        except json.JSONDecodeError:
            result = {'detail': raw.decode('utf-8', errors='replace')[:200]}
        return error.code, result


def projected(base, path, expected_status=None):
    for _ in range(50):
        status, body = request(base, path)
        if status == 200 and (expected_status is None or body.get('status') == expected_status):
            return body
        time.sleep(.2)
    raise AssertionError(f'Projection did not become ready: {path}')


def wait_for_gateway(base):
    """Eureka and the load-balancer cache may take a moment after container readiness."""
    for _ in range(60):
        try:
            if request(base, '/api/beneficiaries')[0] == 200 and request(base, '/api/transfers')[0] == 200:
                return
        except (OSError, TimeoutError):
            pass
        time.sleep(1)
    raise AssertionError('Gateway business routes did not become available')


def rib(account, bank='011', branch='780'):
    account = str(account).zfill(16)
    key = 97 - (89 * int(bank) + 15 * int(branch) + 3 * int(account)) % 97
    return bank + branch + account + f'{key:02d}'
