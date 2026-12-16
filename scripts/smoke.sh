#!/bin/bash
# 배포 전 실기 흉내 검사(v0.13.1 — 회장 지적 2026-12-02 "품질 평가는 다 하고 돌리는 거야?").
# 실제 배포할 APK 를 일반 폰(rd34)·7.6in 폴더블(fold34) 에뮬레이터에 새로 깔고:
#   ① 시작 → 점 창 수(폰 2 · 펼친 폴더블 4) ② 점이 실제로 화면에 그려졌는지(켜기 전후 화면 가장자리 픽셀 차이)
#   ③ 정지 → 점 창 0 ④ 이전 공개 버전에서 업데이트한 경우도 같은 검사
# 하나라도 실패하면 1 로 끝난다(release.sh 가 업로드 전에 멈춘다).
# 사용: scripts/smoke.sh 배포.apk [이전버전.apk] [개발용.apk] [플레이판.apk]
set -u
APK="$1"; PREV="${2:-}"
SDK="${ANDROID_HOME:-$HOME/android-sdk}"
ADB="$SDK/platform-tools/adb"; EMU="$SDK/emulator/emulator"
P=io.github.manaofacsha.ridedots
fail=0
say(){ echo "[smoke] $*"; }

boot(){ # $1 avd
  "$ADB" emu kill >/dev/null 2>&1; sleep 3
  ( "$EMU" -avd "$1" -no-window -no-audio -no-boot-anim -no-snapshot -memory 2048 -gpu swiftshader_indirect >/tmp/smoke-emu.log 2>&1 & )
  "$ADB" wait-for-device
  for i in $(seq 1 120); do [ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && return 0; sleep 3; done
  return 1
}
tap(){ # 화면 글자로 누르기
  "$ADB" shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1
  local b; b=$("$ADB" shell cat /sdcard/u.xml | grep -oE "(text|content-desc)=\"$1\"[^>]*bounds=\"[^\"]+\"" | head -1 | grep -oE 'bounds="[^"]+"' | grep -oE '[0-9]+' | tr '\n' ' ')
  set -- $b; [ -z "${1:-}" ] && return 1
  "$ADB" shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 )); return 0
}
# 2026-12-16 기본 언어=영어(전 세계 출시). 점검 언어 LOC: ko=한국어 폰, ja=그 밖의 언어 폰(일본어 번역이 없으니 영어로 나와야 한다).
# 버튼을 그 언어 글자로 찾으므로, 영어 자리에 한국어(또는 반대)가 나오면 '버튼을 못 찾음'으로 실패한다 = 언어 고르기 검사도 겸한다.
LOC=ko
L(){ [ "$LOC" = ko ] && echo "$1" || echo "$2"; } # 사용: L 한국어 영어
ko(){ # 앱 언어를 LOC 로 고정(안드로이드 13+ 앱별 언어 — 기기 언어와 상관없이 같은 결과). 이름은 예전 호환.
  local tag=ko-KR; [ "$LOC" = ko ] || tag=ja-JP
  "$ADB" shell cmd locale set-app-locales $P --locales $tag >/dev/null 2>&1 || true
}
windows(){ "$ADB" shell dumpsys window windows | grep -oE "Window\{[^ ]+ u0 RideDots-[LRTB]" | sort -u | wc -l | tr -d ' '; }
edge_diff(){ # 두 화면 캡처의 왼쪽 가장자리 띠(폭 5%)에서 달라진 픽셀 수
  python3 - "$1" "$2" <<'PY'
import sys, zlib, struct
def png(path):
    d=open(path,'rb').read(); i=8; w=h=0; idat=b''; ct=0
    while i < len(d):
        n=struct.unpack('>I',d[i:i+4])[0]; t=d[i+4:i+8]; c=d[i+8:i+8+n]; i+=12+n
        if t==b'IHDR': w,h,bd,ct=struct.unpack('>IIBB',c[:10])
        elif t==b'IDAT': idat+=c
    bpp={6:4,2:3}[ct]; raw=zlib.decompress(idat); stride=w*bpp; rows=[]; prev=bytearray(stride); p=0
    for y in range(h):
        f=raw[p]; p+=1; line=bytearray(raw[p:p+stride]); p+=stride
        for x in range(stride):
            a=line[x-bpp] if x>=bpp else 0; b=prev[x]; c=prev[x-bpp] if x>=bpp else 0
            if f==1: line[x]=(line[x]+a)&255
            elif f==2: line[x]=(line[x]+b)&255
            elif f==3: line[x]=(line[x]+((a+b)>>1))&255
            elif f==4:
                pa=abs(b-c); pb=abs(a-c); pc=abs(a+b-2*c)
                pr=a if pa<=pb and pa<=pc else (b if pb<=pc else c); line[x]=(line[x]+pr)&255
        rows.append(line); prev=line
    return w,h,bpp,rows
w,h,bpp,A=png(sys.argv[1]); _,_,_,B=png(sys.argv[2])
strip=max(10,int(w*0.05)); n=0
for y in range(int(h*0.1), int(h*0.9), 2):
    ra=A[y]; rb=B[y]
    for x in range(0, strip):
        o=x*bpp
        if abs(ra[o]-rb[o])+abs(ra[o+1]-rb[o+1])+abs(ra[o+2]-rb[o+2]) > 90: n+=1
print(n)
PY
}
check(){ # $1 기대 창 수, $2 이름
  "$ADB" shell am force-stop $P; "$ADB" shell appops set $P SYSTEM_ALERT_WINDOW allow; "$ADB" shell pm grant $P android.permission.POST_NOTIFICATIONS 2>/dev/null
  ko
  "$ADB" shell am start -W -n $P/.ui.MainActivity >/dev/null; sleep 8
  tap "$(L 건너뛰기 Skip)"; sleep 3; tap "$(L 계속 Continue)" && { sleep 2; tap "Allow" || tap "허용"; sleep 2; }
  "$ADB" exec-out screencap -p > /tmp/smoke-off.png
  tap "$(L 시작 Start)" || { say "✗ $2: '시작' 버튼을 못 찾음"; fail=1; return; }
  sleep 7
  local wn; wn=$(windows)
  "$ADB" exec-out screencap -p > /tmp/smoke-on.png
  local px; px=$(edge_diff /tmp/smoke-off.png /tmp/smoke-on.png)
  if [ "$wn" -ne "$1" ]; then say "✗ $2: 점 창 $wn 개 (기대 $1)"; fail=1; else say "✓ $2: 점 창 $wn 개"; fi
  if [ "$px" -lt 200 ]; then say "✗ $2: 가장자리에 점이 그려지지 않음(달라진 픽셀 $px)"; fail=1; else say "✓ $2: 점이 그려짐(달라진 픽셀 $px)"; fi
  tap "$(L "켜져 있어요" Running)"; sleep 4
  wn=$(windows); if [ "$wn" -ne 0 ]; then say "✗ $2: 정지 뒤에도 점 창 $wn 개"; fail=1; else say "✓ $2: 정지하면 점 창 0"; fi
  cp /tmp/smoke-on.png "/tmp/smoke-$2.png"
}
run_avd(){ # $1 avd $2 기대 창 수
  boot "$1" || { say "✗ $1 에뮬레이터가 안 켜짐"; fail=1; return; }
  "$ADB" shell settings put system accelerometer_rotation 0; "$ADB" shell settings put system user_rotation 0
  "$ADB" uninstall $P >/dev/null 2>&1; "$ADB" install "$APK" >/dev/null || { say "✗ $1 설치 실패"; fail=1; return; }
  LOC=ko check "$2" "$1-새로설치"
  LOC=ja check "$2" "$1-새로설치-ja(영어)"
  if [ -n "$PREV" ]; then
    "$ADB" uninstall $P >/dev/null 2>&1; "$ADB" install "$PREV" >/dev/null && "$ADB" install -r "$APK" >/dev/null && LOC=ko check "$2" "$1-업데이트"
  fi
}
# 설정 조합(개발용 APK 로 설정 파일을 미리 넣는다 — 배포 APK 는 설정 파일을 못 건드린다). v0.15.0 검토 지적.
DEBUG_APK="${3:-}"; PLAY_APK="${4:-}"
put_prefs(){ # $1 = <map> 안에 넣을 XML 조각
  "$ADB" shell am force-stop $P
  "$ADB" shell "run-as $P mkdir -p shared_prefs"
  printf '%s' "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><boolean name=\"onboarding_done\" value=\"true\" />$1</map>" | "$ADB" shell "run-as $P sh -c 'cat > shared_prefs/ridedots.xml'"
}
start_and_check(){ # $1 이름, $2 기대 창 수, $3 켠 뒤 기다릴 초
  ko
  "$ADB" shell am start -W -n $P/.ui.MainActivity >/dev/null; sleep 6
  "$ADB" exec-out screencap -p > /tmp/smoke-off.png
  tap "$(L 시작 Start)" || { say "✗ $1: '시작' 버튼을 못 찾음"; fail=1; return; }
  sleep "${3:-7}"
  [ "${4:-}" = "screen" ] && { "$ADB" shell input keyevent KEYCODE_SLEEP; sleep 5; "$ADB" shell input keyevent KEYCODE_WAKEUP; sleep 2; "$ADB" shell wm dismiss-keyguard; sleep 4; }
  local wn; wn=$(windows); "$ADB" exec-out screencap -p > /tmp/smoke-on.png
  local px; px=$(edge_diff /tmp/smoke-off.png /tmp/smoke-on.png)
  if [ "$wn" -ne "$2" ]; then say "✗ $1: 점 창 $wn 개 (기대 $2)"; fail=1; else say "✓ $1: 점 창 $wn 개"; fi
  if [ "$px" -lt 200 ]; then say "✗ $1: 점이 그려지지 않음(달라진 픽셀 $px)"; fail=1; else say "✓ $1: 점이 그려짐(달라진 픽셀 $px)"; fi
  cp /tmp/smoke-on.png "/tmp/smoke-$1.png"
  tap "$(L "켜져 있어요" Running)"; sleep 3
}
combos(){
  [ -z "$DEBUG_APK" ] && { say "(개발용 APK 없음 — 설정 조합 검사 건너뜀)"; return; }
  boot rd34 || { say "✗ rd34 에뮬레이터가 안 켜짐"; fail=1; return; }
  "$ADB" uninstall $P >/dev/null 2>&1; "$ADB" install "$DEBUG_APK" >/dev/null || { say "✗ 개발용 설치 실패"; fail=1; return; }
  "$ADB" shell appops set $P SYSTEM_ALERT_WINDOW allow; "$ADB" shell pm grant $P android.permission.POST_NOTIFICATIONS 2>/dev/null
  # ① 예전에 '효과 확인' + 점 숨김 비교를 켜 둔 사용자(다음 탑승이 숨김 차례): 이제는 점이 떠야 한다
  put_prefs '<boolean name="research" value="true" /><boolean name="research_randomize" value="true" /><string name="research_schedule">0000</string>'
  start_and_check "옛효과확인설정" 2
  # ② '움직일 때만 보이기'를 켠 사용자: 켠 직후 30초는 보여야 한다
  put_prefs '<boolean name="auto_hide" value="true" />'
  start_and_check "자동숨김설정" 2
  # ③ 화면을 껐다 켠 뒤
  put_prefs ''
  start_and_check "화면껐다켬" 2 7 screen
  # ④ 1분 넘게 켜 둔 뒤
  put_prefs ''
  start_and_check "1분유지" 2 65
}

run_avd rd34 2
run_avd fold34 4
combos
# 플레이스토어판(2026-12-16 targetSdk 36 → 안드로이드 16 에뮬레이터 rd36. 바꾸려면 PLAY_AVD=rd35)
if [ -n "$PLAY_APK" ]; then
  APK="$PLAY_APK"; PREV=""; run_avd "${PLAY_AVD:-rd36}" 2
fi
"$ADB" emu kill >/dev/null 2>&1
[ $fail -eq 0 ] && say "통과" || say "실패 — 배포하지 않습니다(캡처: /tmp/smoke-*.png)"
exit $fail
