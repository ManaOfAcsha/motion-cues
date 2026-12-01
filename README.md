# RideDots — 안드로이드용 차량 멀미 완화 "가장자리 점" 연구 앱

[English summary below](#english-summary)

차 안에서 휴대폰을 보면 멀미가 나는 이유 중 하나는 **몸(귀 속 전정기관)은 차의 흔들림을 느끼는데, 눈은 가만히 있는 화면만 보기 때문**이라고 설명됩니다(감각 충돌 이론).
RideDots 는 화면 좌우 가장자리에 작은 점들을 띄우고, 차가 출발·정지·회전할 때 그 점들이 **관성처럼 반대 방향으로** 움직이게 해서 눈에도 움직임 정보를 주려는 **실험용 오픈소스 앱**입니다.
iOS 18 의 Vehicle Motion Cues 와 비슷한 아이디어이며, 효과를 함께 검증해 보자는 **오픈 연구**가 목적입니다.

> ⚠️ **의학적 효과를 보장하지 않습니다.** 의료기기가 아니며, 연구 근거도 아직 소규모 실험 수준입니다([docs/RESEARCH.md](docs/RESEARCH.md)).
> 운전자는 사용하지 마세요. 증상이 심하면 화면을 끄고 멀리 바깥을 보거나 쉬세요.

## 다운로드

- **[최신 APK 받기 (GitHub Releases)](https://github.com/ManaOfAcsha/motion-cues/releases/latest)**
- 안드로이드 8.0(API 26) 이상. 인터넷 권한 없음.

## 설치법

1. 휴대폰에서 위 링크를 열어 `RideDots-*.apk` 를 내려받습니다.
2. 파일을 누르면 "출처를 알 수 없는 앱" 경고가 나옵니다 → **설정 → 이 출처 허용** 을 켜고 설치합니다.
   (Play 프로텍트 경고가 뜨면 "무시하고 설치". 서명 인증서 SHA-256 은 릴리스 노트에 적혀 있습니다.)
3. 앱을 열고 **권한 설정 열기** → 목록에서 **RideDots** → **다른 앱 위에 표시** 를 켭니다.
4. 알림 권한을 물으면 허용해 주세요(켜져 있는 동안 알림에서 바로 끌 수 있도록).

## 사용법

- 큰 **시작 / 정지** 버튼 하나면 됩니다. 켠 뒤에는 유튜브·웹툰 등 어떤 앱을 써도 가장자리에 점이 보이고, **터치는 그대로 아래 앱으로 전달**됩니다.
- 빠른 설정(화면 위에서 아래로 쓸기) → 연필(편집) → **멀미 점** 타일을 추가하면 앱을 열지 않고 켜고 끌 수 있습니다.
- 알림의 **정지** 버튼으로도 끌 수 있습니다.
- **상황별 설정(원터치)**: 기본(추천) · 영상·게임 보기 · 책·글 읽기 · 시내버스 · 고속도로 · 멀미가 심한 편 · 기차·배. 근거는 [docs/RESEARCH.md](docs/RESEARCH.md) 5B·5C.
- **직접 설정**: 점 크기 · 개수 · 진하기 · 민감도, **움직일 때만 보이기**(30초 넘게 멈춰 있으면 점을 숨김). '기본값(추천)으로 되돌리기' 버튼.

## 원리 (간단히)

1. 센서: `TYPE_LINEAR_ACCELERATION`(중력이 빠진 가속도) + `TYPE_GRAVITY`(어느 쪽이 위인지). 없는 기기는 가속도계 + 저역 필터로 대신합니다.
2. **방향 보정**: 휴대폰을 세워 들든 눕혀 들든, 가로로 돌리든 "사용자가 바라보는 쪽 = 앞" 이 되도록 수평면 기준 (좌우, 앞뒤) 가속도로 바꿉니다. 위아래 덜컹거림은 버립니다.
3. **필터**: 2 Hz 저역 통과(노면 진동 제거, 지연 약 80 ms) + 아주 느린(0.01 Hz) 영점 오차 제거(차가 조용할 때만 학습 — 긴 커브 뒤 반대 쏠림 방지). 자이로가 빠른 회전을 보이면(손으로 폰을 움직임) 잠시 점 이동을 줄입니다.
4. **관성 이동**: 가속하면 점은 화면 아래로, 왼쪽으로 돌면 점은 오른쪽으로 — 차 안 물체가 쏠리는 방향과 같습니다.
5. 오버레이는 화면 전체가 아니라 **좌우 가장자리의 좁은 띠 창 2개**(`FLAG_NOT_TOUCHABLE`)라 화면 가운데의 버튼을 가리지 않습니다. 안드로이드 12+ 터치 통과 규칙에 맞춰 창 불투명도는 80% 이하입니다.

핵심 계산은 [`MotionMath.kt`](app/src/main/java/io/github/manaofacsha/ridedots/motion/MotionMath.kt), 단위 테스트는 [`MotionMathTest.kt`](app/src/test/java/io/github/manaofacsha/ridedots/motion/MotionMathTest.kt) 에 있습니다.

## 연구 참여 방법

1. 앱의 **연구 참여 → 연구 기록 켜기** (켤 때만 기록합니다).
2. 앱이 탑승마다 **점 보이기 / 점 숨기기(비교용)** 를 무작위로 정해 줍니다(4번마다 2:2). 내린 뒤 10초짜리 설문(멀미 정도 MISC 0~10, 탈것 종류)을 남깁니다.
3. **기록 내보내기 (CSV)** 로 공유 시트에서 원하는 곳에 보냅니다.
4. 자세한 방법: [docs/STUDY_PROTOCOL.md](docs/STUDY_PROTOCOL.md)

**개인정보**: 위치·이름·연락처·기기 ID 를 수집하지 않습니다. 원시 센서값도 저장하지 않고 탑승별 요약(평균·최대 흔들림)만 휴대폰 안에 남깁니다. 앱에 인터넷 권한이 없습니다.

## 직접 빌드

```bash
# JDK 17, Android SDK (platforms;android-34, build-tools;34.0.0)
./gradlew :app:testDebugUnitTest :app:assembleDebug
# 릴리스 서명: 저장소 밖 ~/.config/motion-cues/keystore.properties (storeFile, storePassword, keyAlias, keyPassword)
./gradlew :app:assembleRelease
```

외부 라이브러리 없이(androidx 도 없음) Kotlin 표준 라이브러리와 안드로이드 프레임워크만 씁니다.

## 검증 상태 (v0.2.0)

- ✅ 레드팀 점검(5개 관점) 결과와 조치: [docs/REDTEAM.md](docs/REDTEAM.md) — v0.1.0 의 **가로 화면 방향 반대** 결함 등 수정
- ✅ JVM 단위 테스트 35개(방향 보정 — 세로/가로 90·270/세움/특이 자세 굴림, 긴 커브 뒤 쏠림 없음, 손 움직임 억제, 시간 기준 페이드, 프리셋, 무작위 블록 배정, CSV 열 이전) 통과
- ✅ 릴리스 APK 빌드·서명 검증(v0.1.0 과 같은 인증서 — 덮어 설치 가능), 권한 목록 확인(인터넷 없음), Android lint 오류 0
- ❌ **실제 휴대폰·차량에서의 동작 검증은 아직 못 했습니다.** 기기별 센서 품질, 제조사 배터리 최적화에 따른 서비스 종료, 빠른 설정 타일의 백그라운드 시작 제한(안드로이드 14~15) 등은 확인이 필요합니다. 이슈로 제보해 주세요.

## 관련 프로젝트·참고

- Apple iOS 18 Vehicle Motion Cues, Google "Motion Assist"(Android 17, 조사 시점 보도 기준)
- 안드로이드 앱: KineStop, MotionEase, F-Droid "Vehicle Motion Cues"(GPL-3.0, 별도 프로젝트 — 이 저장소는 그 코드를 쓰지 않았습니다)
- 연구: Reason & Brand(1975) 감각 충돌 이론, Meschtscherjakov 등(2019) Bubble Margin, Karjanto 등(2018) 주변시 예측 단서, Emond 등(2023) 리뷰, Bos 등(2005) MISC, Golding(2006) MSSQ-Short — 자세한 출처·근거 강도는 [docs/RESEARCH.md](docs/RESEARCH.md)

"MotionEase", "Vehicle Motion Cues" 등은 각 소유자의 상표이며 이 프로젝트와 관계없습니다.

## 라이선스

Apache License 2.0 — [LICENSE](LICENSE)

---

## English summary

**RideDots** is an open-source, research-oriented Android app that draws small dots along the left/right screen edges over any app. The dots shift **opposite to the vehicle's horizontal acceleration** (like inertia), aiming to reduce the visual–vestibular mismatch thought to cause carsickness when reading a phone in a moving vehicle (sensory conflict theory). It is similar in spirit to iOS 18 Vehicle Motion Cues.

- **Install**: download the APK from [Releases](https://github.com/ManaOfAcsha/motion-cues/releases/latest), allow "install unknown apps", then grant **Display over other apps**. Android 8.0+.
- **Use**: one big Start/Stop button, a Quick Settings tile, and a Stop action in the notification. Touches pass through the overlay.
- **How**: linear-acceleration + gravity sensors → projection onto the horizontal plane relative to where the user is looking (works in any holding angle / screen rotation) → 2 Hz low-pass + gated slow bias removal + gyro-based hand-motion suppression → dots displaced opposite to acceleration, drawn in two narrow edge windows.
- **Presets** (v0.2.0): default (recommended), video/games, reading, city bus, highway, highly susceptible, train/boat, plus custom. Rationale and evidence table: [docs/RESEARCH.md](docs/RESEARCH.md) §5B–5C. Red-team findings and fixes: [docs/REDTEAM.md](docs/REDTEAM.md).
- **Research mode (opt-in)**: per-ride summary (duration, acceleration stats, settings, preset) + post-ride survey (MISC 0–10, vehicle type), stored on-device only, exported as CSV via the share sheet. ON/OFF condition is assigned by the app in balanced random blocks. No location, no identifiers, **no INTERNET permission**. Self-experiment protocol: [docs/STUDY_PROTOCOL.md](docs/STUDY_PROTOCOL.md).
- **Evidence**: small-sample studies only; see [docs/RESEARCH.md](docs/RESEARCH.md) (Korean, with sources and evidence ratings).
- **Disclaimer**: not a medical device; no guaranteed effect. Not tested on real devices yet (v0.2.0) — only JVM unit tests, lint and build verification.
- License: Apache-2.0.

## CI (예시)

GitHub Actions 예시는 [docs/ci/build.yml.example](docs/ci/build.yml.example) 에 있습니다. 사용하려면 `.github/workflows/build.yml` 로 복사하세요.
(저장소를 만든 토큰에 workflow 권한이 없어 예시로만 두었습니다.)
