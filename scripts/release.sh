#!/usr/bin/env bash
# RideDots 릴리스: 버전 올리기 → 테스트·빌드·서명 확인 → sha256 → latest.json → 커밋·태그·푸시 → gh release 업로드 → 고정 주소 확인
#
# 사용법:  scripts/release.sh <versionName> <changes.txt> [notes.md]
#   versionName  예) 0.2.1   (versionCode 는 지금 값 + 1 로 자동)
#   changes.txt  앱 안 '바뀐 점'에 보일 쉬운 한국어, 한 줄에 하나 (최대 20줄)
#   notes.md     (선택) GitHub 릴리스 본문. 없으면 changes.txt 로 만든다.
# 환경변수:
#   DRY_RUN=1          빌드·latest.json 생성까지만 (커밋·푸시·업로드 안 함)
#   COMMIT_TRAILER     버전 커밋 메시지 끝에 붙일 줄 (예: Co-Authored-By: ...)
#   RIDEDOTS_SIGNING_PROPS  서명 설정 파일 (기본 ~/.config/motion-cues/keystore.properties)
# 자세한 설명: docs/RELEASE.md
set -euo pipefail

REPO="ManaOfAcsha/motion-cues"
# 배포 서명 인증서 SHA-256 (공개값). 다른 키로 서명되면 기존 사용자가 업데이트할 수 없으므로 중단한다.
EXPECTED_CERT="7933b385f957f6d14fc132eff5f15c1b53e77f3d0292ca2a44e577952c2dd5f6"

die() { echo "오류: $*" >&2; exit 1; }

[[ $# -ge 2 ]] || die "사용법: scripts/release.sh <versionName> <changes.txt> [notes.md]"
NAME="$1"; CHANGES="$2"; NOTES="${3:-}"
[[ "$NAME" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || die "versionName 은 0.2.1 같은 형식이어야 합니다"
[[ -s "$CHANGES" ]] || die "변경 내역 파일이 비어 있거나 없습니다: $CHANGES"
[[ -z "$NOTES" || -s "$NOTES" ]] || die "릴리스 본문 파일이 없습니다: $NOTES"

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
GRADLE_FILE="app/build.gradle.kts"
TAG="v$NAME"
APK_NAME="RideDots-$NAME.apk"
OUT="$ROOT/build/release-$NAME"

SIGN_PROPS="${RIDEDOTS_SIGNING_PROPS:-$HOME/.config/motion-cues/keystore.properties}"
[[ -f "$SIGN_PROPS" ]] || die "서명 설정이 없습니다: $SIGN_PROPS"

if [[ -z "${DRY_RUN:-}" ]]; then
  command -v gh >/dev/null || die "gh 가 필요합니다"
  gh auth status >/dev/null 2>&1 || die "gh 로그인이 필요합니다"
  [[ "$(git rev-parse --abbrev-ref HEAD)" == "main" ]] || die "main 브랜치에서 실행하세요"
  [[ -z "$(git status --porcelain)" ]] || die "커밋 안 된 변경이 있습니다. 먼저 정리하세요"
  git fetch -q origin main
  [[ "$(git rev-parse HEAD)" == "$(git rev-parse origin/main)" ]] || die "origin/main 과 다릅니다. git pull 하세요"
  git rev-parse -q --verify "refs/tags/$TAG" >/dev/null && die "태그 $TAG 가 이미 있습니다"
  gh release view "$TAG" -R "$REPO" >/dev/null 2>&1 && die "릴리스 $TAG 가 이미 있습니다"
fi

# 1) 버전 올리기
OLD_CODE="$(sed -nE 's/^ *versionCode = ([0-9]+).*/\1/p' "$GRADLE_FILE")"
OLD_NAME="$(sed -nE 's/^ *versionName = "([^"]+)".*/\1/p' "$GRADLE_FILE")"
[[ -n "$OLD_CODE" && -n "$OLD_NAME" ]] || die "build.gradle.kts 에서 버전을 찾지 못했습니다"
CODE=$((OLD_CODE + 1))
echo "버전: $OLD_NAME($OLD_CODE) → $NAME($CODE)"
sed -i.bak -E "s/^( *versionCode = )[0-9]+/\1$CODE/; s/^( *versionName = )\"[^\"]+\"/\1\"$NAME\"/" "$GRADLE_FILE"
rm -f "$GRADLE_FILE.bak"

restore() { [[ -n "${DONE:-}" ]] || git checkout -- "$GRADLE_FILE" 2>/dev/null || true; }
trap restore EXIT

# 2) 테스트·빌드
# v0.15.0: GitHub 배포판(github)을 올리고, 플레이스토어판(play)은 빌드가 깨지지 않았는지만 확인한다.
./gradlew --no-daemon -q :app:testGithubReleaseUnitTest :app:assembleGithubRelease :app:assemblePlayRelease :app:assembleGithubDebug
APK_SRC="app/build/outputs/apk/github/release/app-github-release.apk"
[[ -f "$APK_SRC" ]] || die "서명된 release APK 가 없습니다(서명 설정 확인)"

# 3) 서명 확인
SDK_DIR="${ANDROID_HOME:-$(sed -nE 's/^sdk\.dir=(.*)/\1/p' local.properties 2>/dev/null)}"
APKSIGNER="$(ls -d "$SDK_DIR"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -1)"
[[ -x "$APKSIGNER" ]] || die "apksigner 를 찾지 못했습니다"
"$APKSIGNER" verify "$APK_SRC" >/dev/null || die "서명 검증 실패"
CERT="$("$APKSIGNER" verify --print-certs "$APK_SRC" | sed -nE 's/^Signer #1 certificate SHA-256 digest: ([0-9a-f]+)$/\1/p')"
[[ "$CERT" == "$EXPECTED_CERT" ]] || die "서명 인증서가 기존과 다릅니다 ($CERT). 기존 사용자가 업데이트할 수 없습니다"

# 3.5) 배포 전 실기 흉내 검사(v0.13.1): 이 APK 를 폰·폴더블 에뮬레이터에 새로 깔고, 지금 공개된 버전에서 업데이트도 해 보고,
#      점 창 수·실제로 그려졌는지·정지까지 확인한다. 실패하면 업로드하지 않는다. (건너뛰기: SKIP_SMOKE=1 — 쓰면 기록에 남김)
if [[ -z "${SKIP_SMOKE:-}" ]]; then
  PREV_APK="$(mktemp -d)/prev.apk"
  PREV_URL="$(curl -fsSL "https://github.com/$REPO/releases/latest/download/latest.json" | python3 -I -c 'import json,sys; print(json.load(sys.stdin)["apkUrl"])' 2>/dev/null || true)"
  [[ -n "$PREV_URL" ]] && curl -fsSL -o "$PREV_APK" "$PREV_URL" || PREV_APK=""
  ANDROID_HOME="$SDK_DIR" "$(dirname "$0")/smoke.sh" "$APK_SRC" "$PREV_APK" \
    app/build/outputs/apk/github/debug/app-github-debug.apk app/build/outputs/apk/play/release/app-play-release.apk || die "배포 전 검사 실패 — 업로드하지 않습니다(/tmp/smoke-*.png 확인)"
else
  echo "경고: SKIP_SMOKE=1 — 배포 전 실기 흉내 검사를 건너뜀"
fi

# 4) sha256 · latest.json
rm -rf "$OUT"; mkdir -p "$OUT"
cp "$APK_SRC" "$OUT/$APK_NAME"
SHA="$(shasum -a 256 "$OUT/$APK_NAME" | awk '{print $1}')"
SIZE="$(stat -f %z "$OUT/$APK_NAME" 2>/dev/null || stat -c %s "$OUT/$APK_NAME")"
MIN_SDK="$(sed -nE 's/^ *minSdk = ([0-9]+).*/\1/p' "$GRADLE_FILE")"
python3 -I - "$OUT/latest.json" "$CODE" "$NAME" "https://github.com/$REPO/releases/download/$TAG/$APK_NAME" "$SHA" "$SIZE" "$MIN_SDK" "$CHANGES" <<'PY'
import json, sys
out, code, name, url, sha, size, min_sdk, changes = sys.argv[1:]
lines = [l.strip().lstrip("-•* ").strip() for l in open(changes, encoding="utf-8")]
lines = [l for l in lines if l][:20]
data = {"versionCode": int(code), "versionName": name, "apkUrl": url, "sha256": sha,
        "size": int(size), "minSdk": int(min_sdk), "changes": lines}
import os
pct = int(os.environ.get("ROLLOUT_PCT", "100"))  # v0.15.0 단계 배포(예: ROLLOUT_PCT=20 이면 약 20%만 자동으로 받음)
if pct < 100: data["rolloutPct"] = max(0, pct)
with open(out, "w", encoding="utf-8") as f:
    json.dump(data, f, ensure_ascii=False, indent=2); f.write("\n")
PY
echo "APK  : $OUT/$APK_NAME"
echo "sha256: $SHA"
cat "$OUT/latest.json"

if [[ -n "${DRY_RUN:-}" ]]; then
  echo "DRY_RUN: 여기서 멈춥니다(버전 변경은 되돌림)."
  ./gradlew --stop >/dev/null 2>&1 || true
  exit 0
fi

# 5) 릴리스 본문
BODY="$OUT/notes.md"
if [[ -n "$NOTES" ]]; then cp "$NOTES" "$BODY"; else
  { echo "## RideDots $NAME — 무엇이 바뀌었나요"; echo; sed -E '/^[[:space:]]*$/d; s/^[-•* ]*/- /' "$CHANGES"; } > "$BODY"
fi
{ echo; echo "### 설치·검증"
  echo "- APK SHA-256: \`$SHA\`"
  echo "- 서명 인증서 SHA-256: \`$CERT\`"
  echo "- 자동 업데이트용 정보: \`latest.json\` (고정 주소: https://github.com/$REPO/releases/latest/download/latest.json)"
} >> "$BODY"

# 6) 커밋·태그·푸시 (버전 파일만)
MSG="RideDots $TAG 릴리스 (versionCode $CODE)"
[[ -n "${COMMIT_TRAILER:-}" ]] && MSG="$MSG"$'\n\n'"$COMMIT_TRAILER"
git commit -q -m "$MSG" -- "$GRADLE_FILE"
DONE=1
git tag -a "$TAG" -m "RideDots $NAME"
git push -q origin main "$TAG"

# 7) 업로드: 초안으로 먼저 올리고(고정 주소는 아직 옛 버전), 올라간 APK 지문을 확인한 뒤에 공개·latest 지정.
#    중간에 실패하면 docs/RELEASE.md '중간에 실패했을 때' 참고(태그는 이미 푸시됨).
gh release create "$TAG" -R "$REPO" --title "RideDots $NAME" --notes-file "$BODY" --draft \
  "$OUT/$APK_NAME" "$OUT/latest.json" || die "초안 업로드 실패 — docs/RELEASE.md '중간에 실패했을 때'"
DRAFT_SHA="$(gh release download "$TAG" -R "$REPO" -p "$APK_NAME" -O - | shasum -a 256 | awk '{print $1}')" || die "초안 APK 를 다시 받지 못했습니다"
[[ "$DRAFT_SHA" == "$SHA" ]] || die "초안에 올라간 APK sha256 이 다릅니다(공개하지 않음)"
gh release edit "$TAG" -R "$REPO" --draft=false --latest || die "공개 전환 실패 — gh release edit $TAG --draft=false --latest"

# 8) 고정 주소 확인
FIXED="https://github.com/$REPO/releases/latest/download/latest.json"
for i in 1 2 3 4 5 6; do
  GOT="$(curl -fsSL "$FIXED" 2>/dev/null || true)"
  if python3 -I -c 'import json,sys; d=json.loads(sys.argv[1]); assert d["versionCode"]==int(sys.argv[2]) and d["sha256"]==sys.argv[3]' "$GOT" "$CODE" "$SHA" 2>/dev/null; then
    echo "확인: 고정 주소가 새 버전을 가리킵니다 ($FIXED)"; break
  fi
  [[ $i == 6 ]] && die "고정 주소가 아직 새 버전을 주지 않습니다. 잠시 뒤 직접 확인하세요: $FIXED"
  sleep 10
done
DL_SHA="$(curl -fsSL "https://github.com/$REPO/releases/download/$TAG/$APK_NAME" | shasum -a 256 | awk '{print $1}')" || die "올라간 APK 를 다시 받지 못했습니다"
[[ "$DL_SHA" == "$SHA" ]] || die "올라간 APK 의 sha256 이 다릅니다"
echo "확인: 올라간 APK sha256 일치"
./gradlew --stop >/dev/null 2>&1 || true
echo "완료: https://github.com/$REPO/releases/tag/$TAG"
