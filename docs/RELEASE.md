# 릴리스 절차 (배포자용)

RideDots 는 앱 안 자동 업데이트가 `https://github.com/ManaOfAcsha/motion-cues/releases/latest/download/latest.json`
(**가장 최근 'Latest' 릴리스**의 `latest.json`)을 읽습니다. 그래서 릴리스마다 **APK 와 latest.json 을 함께** 올려야 합니다.
아래 스크립트가 전부 해 줍니다.

## 준비 (한 번만)

- JDK 17, Android SDK (platforms;android-34, build-tools 34+), `gh` 로그인(`gh auth status`)
- 서명 설정: 저장소 밖 `~/.config/motion-cues/keystore.properties` (storeFile, storePassword, keyAlias, keyPassword)
  - **키를 잃어버리거나 바꾸면 기존 사용자는 자동 업데이트를 못 받습니다**(서명이 다르면 앱이 설치를 거부). 키 파일은 따로 안전하게 백업하세요.
  - 스크립트는 서명 인증서 SHA-256 이 `7933b385…2dd5f6` 과 다르면 멈춥니다.

## 매번 하는 일

1. 변경 내역을 쉬운 한국어로 한 줄에 하나씩 적습니다(앱의 '바뀐 점'과 업데이트 알림에 그대로 보입니다. 최대 20줄).
   ```
   echo "점이 더 부드럽게 움직여요" >  /tmp/changes.txt
   echo "알림 문구를 고쳤어요"       >> /tmp/changes.txt
   ```
2. (선택) GitHub 릴리스 본문을 `notes.md` 로 따로 씁니다. 없으면 변경 내역으로 만듭니다.
3. 먼저 연습 실행(커밋·업로드 안 함):
   ```
   DRY_RUN=1 scripts/release.sh 0.2.2 /tmp/changes.txt
   ```
4. 실제 실행:
   ```
   scripts/release.sh 0.2.2 /tmp/changes.txt [notes.md]
   ```

스크립트가 하는 일:

| 단계 | 내용 |
|---|---|
| 점검 | main 브랜치, 커밋 안 된 변경 없음, origin 과 같음, 태그·릴리스 중복 없음, 서명 설정 있음 |
| 버전 | `app/build.gradle.kts` 의 versionCode +1, versionName = 인자 |
| 빌드 | 단위 테스트 + 서명된 release APK |
| 서명 확인 | `apksigner verify`, 인증서 SHA-256 이 기존과 같은지 |
| latest.json | versionCode, versionName, apkUrl, sha256, size, minSdk, changes |
| 커밋·푸시 | `app/build.gradle.kts` 만 커밋 → 태그 `vX.Y.Z` → push |
| 업로드 | `gh release create --latest` 로 `RideDots-X.Y.Z.apk` + `latest.json` |
| 사후 확인 | 고정 주소의 latest.json 이 새 versionCode·sha256 을 주는지 curl 로 확인, 올라간 APK sha256 재확인 |

## latest.json 예시

```json
{
  "versionCode": 3,
  "versionName": "0.2.1",
  "apkUrl": "https://github.com/ManaOfAcsha/motion-cues/releases/download/v0.2.1/RideDots-0.2.1.apk",
  "sha256": "…64자…",
  "size": 90000,
  "minSdk": 26,
  "changes": ["앱 안 자동 업데이트가 생겼어요"]
}
```

앱은 `apkUrl` 이 `https://github.com/ManaOfAcsha/motion-cues/releases/download/` 로 시작하지 않으면 무시합니다.

## 주의

- **사전 출시(pre-release)나 초안으로 올리면 고정 주소가 바뀌지 않아** 아무도 업데이트를 받지 않습니다. 시험판은 latest.json 을 빼고 올리세요.
- 잘못된 버전을 올렸다면 **되돌리지 말고 더 높은 버전으로 고쳐서** 다시 올리세요. 앱은 다운그레이드를 하지 않습니다.
- 같은 버전 번호로 파일만 바꿔 올리면, 이미 받은 사람은 sha256 이 달라 다시 받습니다. 혼란을 피하려면 버전을 올리세요.
- 빌드 후 `./gradlew --stop` 으로 데몬을 끕니다(스크립트가 자동으로 함).

## 중간에 실패했을 때 (v0.2.2)

`release.sh` 는 ① 버전 커밋·태그 푸시 → ② **초안(draft)** 으로 APK·latest.json 업로드 → ③ 초안 APK 지문 확인 → ④ 공개·latest 지정 → ⑤ 고정 주소 확인 순서로 진행합니다.
초안 상태에서는 고정 주소가 옛 버전을 그대로 가리키므로, 중간에 멈춰도 사용자에게 잘못된 파일이 가지 않습니다.

- ②에서 실패: `build/release/` 에 파일이 남아 있습니다. `gh release create vX.Y.Z -R ManaOfAcsha/motion-cues --draft --notes-file build/release/notes.md build/release/RideDots-X.Y.Z.apk build/release/latest.json`
- ③·④에서 실패: `gh release view vX.Y.Z` 로 초안을 확인한 뒤 `gh release edit vX.Y.Z -R ManaOfAcsha/motion-cues --draft=false --latest`
- 빌드가 잘못됐다면 초안을 지우고(`gh release delete vX.Y.Z`) **버전을 하나 더 올려** 다시 실행하세요(이미 푸시한 태그·versionCode 는 다시 쓰지 않습니다).

## 자동 업데이트 동작 요약 (앱 쪽)

- 확인: 앱을 열 때(30분 간격 제한) + 하루 1회 JobScheduler(배터리 부족 아닐 때, '와이파이에서만'이면 비데이터 요금 네트워크에서만).
- 받기·검증: sha256 → 패키지 이름 → versionCode(현재보다 커야 함, latest.json 과 같아야 함) → 서명 인증서(현재 앱과 같아야 함). 실패한 파일은 `versionCode:sha256` 으로 기억해 자동으로는 다시 받지 않음(v0.2.2: '지금 새 버전 확인'을 직접 누르면 한 번 더 시도). 다운로드는 `HttpURLConnection`(DownloadManager 아님).
- 설치: PackageInstaller 세션. 안드로이드 12+ 는 `USER_ACTION_NOT_REQUIRED` 요청. 공식 조건: '이 출처 허용' 켜짐 + APK targetSdk 가 기기별 하한 이상(12:29, 13:30, 14:31, 15:33, 16:34, 17:35) + 설치자가 기존 설치자이거나 **자기 자신을 업데이트** + `UPDATE_PACKAGES_WITHOUT_USER_ACTION` 선언.
  RideDots 는 targetSdk 34 라 **안드로이드 17 에서는 확인 창**이 뜹니다(targetSdk 35 상향은 docs/REDTEAM.md H9 참고).
- 미루기: 점 표시 중이면 설치하지 않고 알림. 앱 화면·설문 화면이 열려 있으면 '지금 설치' 버튼만. 백그라운드 확인에서만 바로 설치. 자동 설치가 3번 실패하면 알림으로만 안내.
  설치 확인 창이 필요한 폰(안드로이드 8~11·17)의 확인 알림도 '지금 설치' 경로를 거쳐, 점 표시 중이면 먼저 끄고 설치합니다(v0.2.2).
- 서명 키는 **절대 바꾸지 마세요.** 앱은 지금 앱과 서명 인증서가 똑같을 때만 설치합니다(키 교체·로테이션 미지원).

## v0.15.0부터 바뀐 점

### 두 가지 빌드
- `github`: 지금처럼 GitHub 릴리스로 배포하고 앱 안 자동 업데이트를 씁니다(targetSdk 34).
- `play`: 플레이스토어용입니다. 자동 업데이트와 설치 권한, 배터리 예외 직접 요청 권한이 빠지고 targetSdk 35입니다. 버전 이름 끝에 `-play`가 붙습니다.
- `release.sh`는 `github` 판을 올리고, `play` 판은 빌드와 검사만 합니다. 스토어 제출용 파일은 `./gradlew :app:bundlePlayRelease`로 만듭니다.
- (2026-12-16) `play` 판 첫 출시는 **연구 참여가 없습니다**: 첫 안내의 연구 단계·내 기록의 연구 카드(개인정보처리방침 링크만 남김)·동의/보낸 데이터/내 정보 화면·보내기 예약을 뺐고(`BuildConfig.PLAY`, `src/play/AndroidManifest.xml`), 그래서 **인터넷·네트워크 상태·부팅 후 실행 권한도 없습니다.** `play` 판 versionCode 는 따로 27·targetSdk 36(github 은 25·34) — 다음 공통 릴리스는 두 판 모두 28 이상. compileSdk 는 36(화면 캡처 `-Pscreenshots` 때만 35: Paparazzi 1.3.4 가 36 을 못 읽음). AGP 8.5.2 경고는 `android.suppressUnsupportedCompileSdk=36` 으로 끔. 플레이 콘솔 순서는 `docs/PLAY_RELEASE.md`.
- (2026-12-16) 화면 틀 기본 언어를 **영어**로 바꿨습니다: `res/values`=영어, `res/values-ko`=한국어. 키가 하나라도 빠지면 `TranslationKeysTest` 가 실패합니다. 언어 폴더를 더하면 `res/xml/locales_config.xml` 도 같이 고쳐야 합니다(같은 테스트가 검사).

### 배포 전 검사(scripts/smoke.sh, 필수)
업로드 전에 자동으로 돕니다. 실패하면 업로드하지 않습니다. 검사 항목은 아래와 같습니다.
1. 일반 폰(rd34)과 7.6인치 폴더블(fold34): 새로 설치, 직전 공개 버전에서 업데이트. 점 창 수, 화면 가장자리에 점이 실제로 그려졌는지, 정지하면 사라지는지.
2. 설정 조합(개발용 빌드로 설정 파일을 미리 넣음): 예전에 효과 확인과 점 숨김 비교를 켠 사용자, '움직일 때만 보이기', 화면을 껐다 켠 뒤, 1분 넘게 켜 둔 뒤.
3. 플레이스토어판: 안드로이드 16(rd36, 2026-12-16 targetSdk 36 부터. `PLAY_AVD=rd35` 로 바꿀 수 있음).
4. (2026-12-16) 새로 설치 검사는 **한국어(ko-KR)와 그 밖의 언어(ja-JP → 영어로 나와야 함) 두 번** 합니다. 버튼을 그 언어 글자로 찾으므로 언어가 잘못 나오면 실패합니다.
에뮬레이터 이름(rd34, fold34, rd35)이 없으면 `avdmanager`로 만듭니다(README '직접 빌드').
급할 때만 `SKIP_SMOKE=1`로 건너뜁니다. 건너뛰면 경고가 남습니다.

### 단계 배포와 비상 정지
- 일부에게만 먼저: `ROLLOUT_PCT=20 scripts/release.sh 0.15.0 changes.txt` (설치마다 정해진 번호 0~99가 20보다 작은 폰만 자동으로 받습니다. 직접 '새 버전 확인'을 누른 사람은 바로 받습니다.)
- 문제가 생기면: `scripts/hold.sh on` (아무도 자동으로 받지 않음). 다시 풀기: `scripts/hold.sh off`. 비율만 바꾸기: `scripts/hold.sh pct 50`.
- 이미 설치된 폰은 되돌릴 수 없으니, 고친 버전을 새로 올려야 합니다.

### 고장 기록
실제 폰에서 생긴 문제는 진단 화면의 '기록 보내기'로 받습니다. 최근 30분 진단 기록에 더해 오류로 꺼진 기록, 1분마다 저장된 진단 기록, 안드로이드 11 이상이면 시스템이 기억하는 '앱이 꺼진 이유'(메모리 부족, 강제 종료 등)가 들어 있습니다.
