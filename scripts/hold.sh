#!/bin/bash
# 자동 업데이트 비상 정지/재개·단계 배포 비율 바꾸기(v0.15.0). 공개된 최신 릴리스의 latest.json 만 고쳐 다시 올린다.
#   scripts/hold.sh on          # 모두 멈춤(앱이 받지 않음)
#   scripts/hold.sh off         # 다시 배포
#   scripts/hold.sh pct 30      # 약 30% 만 자동으로 받게
set -euo pipefail
REPO="ManaOfAcsha/motion-cues"
TAG="$(gh release view -R "$REPO" --json tagName -q .tagName)"
TMP="$(mktemp -d)"; gh release download "$TAG" -R "$REPO" -p latest.json -D "$TMP"
python3 -I - "$TMP/latest.json" "$1" "${2:-}" <<'PY'
import json, sys
p, cmd, arg = sys.argv[1:]
d = json.load(open(p, encoding="utf-8"))
if cmd == "on": d["hold"] = True
elif cmd == "off": d.pop("hold", None); d.pop("rolloutPct", None)
elif cmd == "pct": d["rolloutPct"] = max(0, min(100, int(arg)))
else: sys.exit("사용법: hold.sh on|off|pct N")
json.dump(d, open(p, "w", encoding="utf-8"), ensure_ascii=False, indent=2)
print(json.dumps({k: d.get(k) for k in ("versionName", "hold", "rolloutPct")}, ensure_ascii=False))
PY
gh release upload "$TAG" -R "$REPO" "$TMP/latest.json" --clobber
echo "완료: $TAG latest.json 갱신"
