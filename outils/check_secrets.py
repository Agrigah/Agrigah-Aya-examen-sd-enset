"""Fail without printing secret values if a local secret was accidentally tracked."""
from pathlib import Path
import subprocess

root = Path(__file__).resolve().parents[1]
secrets = []
env = root / '.env'
if env.exists():
    for line in env.read_text(encoding='utf-8').splitlines():
        if line.startswith(('GEMINI_API_KEY=', 'AXON_ACCESS_TOKEN=')):
            value = line.partition('=')[2].strip()
            if len(value) >= 12 and not value.startswith('replace-'):
                secrets.append(value.encode('utf-8'))
paths = subprocess.check_output(['git', 'ls-files', '-z'], cwd=root).decode('utf-8').split('\0')
bad = []
for name in filter(None, paths):
    if name == '.env' or '/node_modules/' in name or '/target/' in name:
        bad.append(name)
    file = root / name
    if file.is_file() and any(secret in file.read_bytes() for secret in secrets):
        bad.append(name)
history = subprocess.check_output(['git', 'log', '-p', '--all'], cwd=root)
if any(secret in history for secret in secrets):
    bad.append('(git history contains a local secret)')
if bad:
    raise SystemExit('Secret/artifact scan FAILED in: ' + ', '.join(sorted(set(bad))))
print(f'Secret/artifact scan passed for {len(list(filter(None, paths)))} tracked files and git history.')
