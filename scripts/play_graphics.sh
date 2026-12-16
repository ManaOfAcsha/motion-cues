#!/bin/bash
# 플레이스토어 그림 만들기(2026-12-16): play 판 화면을 Paparazzi 로 찍어 docs/play-graphics/ 에 이름 붙여 둔다.
# 사용: scripts/play_graphics.sh   (맥: sips 로 그래픽 이미지를 알파 없는 JPG 로 바꾼다)
set -euo pipefail
cd "$(dirname "$0")/.."
export ANDROID_HOME="${ANDROID_HOME:-$(sed -nE 's/^sdk\.dir=(.*)/\1/p' local.properties)}"
[ -n "${JAVA_HOME:-}" ] || export JAVA_HOME="$(/usr/libexec/java_home -v 17)"
IMG=app/build/play-graphics-raw  # StoreShots.kt 의 FullResHandler 가 원래 크기로 쓴다(Paparazzi 기본 기록은 1000px 로 줄임)
rm -rf "$IMG"
./gradlew --no-daemon -q -Pscreenshots -Pandroid.useAndroidX=true :app:recordPaparazziPlayDebug --tests '*Store*'
OUT=docs/play-graphics
rm -rf "$OUT"; mkdir -p "$OUT/en-US/phone" "$OUT/ko-KR/phone" "$OUT/en-US/tablet-7in" "$OUT/en-US/tablet-10in"
pick(){ ls "$IMG/$1_$2.png" 2>/dev/null | head -1; }
n=0
for cls in StorePhoneEn:en-US/phone StorePhoneKo:ko-KR/phone StoreTab7En:en-US/tablet-7in StoreTab10En:en-US/tablet-10in; do
  c=${cls%%:*}; d=${cls#*:}; i=1
  for t in s1_home_forecast s2_dots_overlay s3_records_ai s4_breath s5_tips_help s6_settings; do
    f=$(pick "$c" "$t"); [ -n "$f" ] || { echo "없음: $c $t"; exit 1; }
    cp "$f" "$OUT/$d/0${i}_${t#s?_}.png"; i=$((i+1)); n=$((n+1))
  done
done
cp "$(pick StoreIcon icon512)" "$OUT/icon-512.png"
for l in En:en-US Ko:ko-KR; do
  sips -s format jpeg -s formatOptions 92 "$(pick StoreFeature${l%%:*} feature)" --out "$OUT/${l#*:}/feature-graphic-1024x500.jpg" >/dev/null
done
rm -f app/src/test/snapshots/images/*Store*.png  # 혹시 기본 기록기가 남긴 줄인 사본
echo "스크린샷 $n 장 + 아이콘 + 그래픽 이미지 2장 → $OUT"
