"""Check Play store listing files: ### TITLE (<=30) / ### SHORT (<=80) / ### FULL (<=4000). Usage: py check_listing.py <dir>"""
import pathlib
import sys

LIMITS = {"TITLE": 30, "SHORT": 80, "FULL": 4000}
ok = True
for f in sorted(pathlib.Path(sys.argv[1]).glob("*.txt")):
    parts, cur = {}, None
    for line in f.read_text(encoding="utf-8").splitlines():
        if line.startswith("### "):
            cur = line[4:].strip()
            parts[cur] = []
        elif cur:
            parts[cur].append(line)
    msg = []
    for k, lim in LIMITS.items():
        if k not in parts:
            msg.append(f"{k}=MISSING"); ok = False; continue
        t = "\n".join(parts[k]).strip()
        n = len(t)
        bad = n > lim or n == 0 or (k != "FULL" and "\n" in t)
        if bad:
            ok = False
        msg.append(f"{k}={n}/{lim}{' !!' if bad else ''}")
    print(f.name, " ".join(msg))
print("ALL OK" if ok else "FAIL")
sys.exit(0 if ok else 1)
