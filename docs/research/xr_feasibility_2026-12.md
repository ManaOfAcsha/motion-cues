# RideDots → XR(안경·헤드셋) 확장 타당성 조사

작성일: 2026-12-17 · 조사 방법: 웹 검색(논문 초록·공식 문서·기사). 논문 본문은 대부분 열어보지 못함.
표기: **[확인됨]** = 출처에 그렇게 적혀 있음 · **[추정]** = 근거 있는 짐작 · **[모름]** = 확인 못 함

---

## 0. 한 줄 결론

- **(a) 가상 화면 주변에 차량 움직임 점 보여주기**: 연구 근거는 "대체로 효과 있음, 다만 작은 실험이 많고 효과가 일정하지 않음". 그런데 **애플은 이미 Vision Pro에서 이 기능을 냈고(visionOS 26.2, 자동차·버스까지)**, 구글은 **휴대폰용 Motion Assist(Android 17)** 를 냈다. 안드로이드 XR 기기용 같은 기능은 아직 못 찾았다 → **빈자리는 있지만 언제든 구글이 메울 수 있는 자리**.
- **(b) 차 움직임을 빼서 화면이 안 떠내려가게 하기("여행 모드")**: 이건 **운영체제(OS) 쪽 추적 기능**이라 일반 앱이 다른 앱 화면까지 고치기는 거의 불가능 [추정]. 자기 앱 안의 화면만 안정시키는 것은 가능.
- **가장 현실적인 첫걸음**: 안드로이드 XR **에뮬레이터(가상 기기)** 에서 "몰입 공간 안에서 영상/문서 패널 + 주변 점"을 보여주는 **자체 뷰어 앱** 시제품을 만들고, 차량 움직임은 녹화한 휴대폰 센서 기록을 재생해 넣는 것.

---

## 1. 근거: 움직이는 차 안의 멀미와 "주변 움직임 신호"

### 1-1. 왜 멀미가 나나 (이론, 쉬운 말)
- **감각 충돌 이론**: 눈이 보는 움직임과 귀 속 평형기관(전정기관)이 느끼는 움직임이 다르면 뇌가 "독에 걸렸나?" 하고 메스꺼움을 일으킨다는 설명. Reason & Brand(1975)가 분류, Reason(1978)이 "예상과 실제의 차이"로 다듬음 [확인됨, 아래 논문 목록].
- **주관적 수직 충돌 이론**: 특히 "어디가 아래(중력 방향)인가"에 대한 감각끼리 어긋날 때 멀미가 난다는 더 구체적인 모델 (Bos & Bles 1998) [확인됨].
- 그래서 **차가 실제로 움직이는 대로 시야 주변에 점을 움직여 주면** 눈이 받는 정보와 몸이 느끼는 정보가 맞춰져 덜 어지럽다는 것이 RideDots·애플·구글 기능의 공통 논리.

### 1-2. 실험 결과 (숫자는 출처에 적힌 것만)
| 연구 | 무엇을 했나 | 결과 | 표기 |
|---|---|---|---|
| 차량 동기 회전 주변 신호(VSRP), Applied Ergonomics 2026 | 달리는 차 안 VR, 15명, 주변에 차 회전과 맞춘 신호 | 멀미 설문(SSQ, 표준 멀미 점수) 총점 **33% 감소**, 작업 성적 손해 없음 | [확인됨, 초록·요약만] https://trid.trb.org/View/2701501 |
| OnVehicleVR (Noh·Kim 등, IEEE Access 2024) | 차·배에서 VR 배경에 실제 차 움직임을 흐름 무늬로 섞음 | "유의미하게" 멀미 감소, 몰입감 손해 없음 (수치 미확인) | [확인됨/수치 모름] https://doi.org/10.1109/ACCESS.2024.3408834 |
| 후속 연구 (같은 그룹, IEEE Access 2024) | 차와 같이 움직이는 **입자** 덧씌우기 vs **차량 카메라 영상** 덧씌우기 | 입자는 멀미·작업시간 모두 감소, 카메라 영상은 효과 없음(흔들림·낮은 프레임 탓으로 추정) | [확인됨] https://doi.org/10.1109/ACCESS.2024.3485727 |
| Karjanto 등 (2018) | 자율주행차에서 시야 주변에 "곧 차가 어떻게 움직일지" 미리 알려주는 표시 | 상황 인지 향상, 멀미 감소 | [확인됨, 초록] https://doi.org/10.1016/j.trf.2018.06.046 |
| de Winkel 등 (2021) | 자율주행 상황, 차 내부 패널에 현재/미래 움직임 정보 추가 | **가설 지지 안 됨** — 창밖이 보이는 일반 시야만으로 이미 충분, 추가 정보는 효과 더 없음(천장 효과) | [확인됨] https://doi.org/10.1016/j.apergo.2020.103282 |
| McGill 등 "I Am The Passenger" (CHI 2017) | 실제 도로에서 VR 쓴 승객에게 여러 방식의 차 움직임 표시 | **"정답 하나는 없다"** — 멀미에 약한 사람과 강한 사람이 원하는 방식이 다름 | [확인됨] https://doi.org/10.1145/3025453.3026046 |
| 애플 Vehicle Motion Cues 자체 | — | 애플은 근거 연구를 공개하지 않음, 독립 검증 연구 못 찾음 | [확인됨: 근거 미공개] https://www.macrumors.com/2024/05/15/apple-reduce-motion-sickness-feature/ |

**정리**: "주변 움직임 신호가 도움 된다"는 방향은 여러 연구가 지지하지만, ① 실험 인원이 작고(15명 등) ② 창밖이 보이면 추가 효과가 없을 수 있고(de Winkel) ③ 사람마다 맞는 방식이 다르다(McGill). **광학 투과형 AR 안경(XREAL처럼 바깥이 비쳐 보이는 안경)을 쓰고 차 안에서 실험한 2024~2026 연구는 찾지 못했다** [모름 — 있을 수 있으나 검색에 안 잡힘]. 이게 RideDots-XR의 연구 빈칸이자 기회.

---

## 2. 경쟁자·선행 사례

| 누구 | 무엇 | 상태 | 표기·출처 |
|---|---|---|---|
| **애플 iOS Vehicle Motion Cues** | 휴대폰 화면 가장자리 점 | 2024년 출시 | [확인됨] https://www.macrumors.com/how-to/prevent-motion-sickness-vehicle-cues-ios/ |
| **애플 visionOS 여행 모드 + Vehicle Motion Cues** | Vision Pro에서 시야 가장자리 점 + 화면 안정화. visionOS 26.2(2025-12)부터 **자동차·버스**까지 공식 지원 | 출시됨 | [확인됨] https://support.apple.com/en-au/118510 , https://9to5mac.com/2025/12/15/visionos-26-2-adds-big-change-for-using-apple-vision-pro-on-the-go/ |
| **구글 Motion Assist (Android 17)** | 휴대폰 화면 위 움직이는 거품, 모양·색·투명도 조절, 자동 켜짐 | 2026-09 배포 시작(Pixel부터) | [확인됨] https://techcrunch.com/2026/09/01/googles-android-update-tackles-motion-sickness-accessibility-and-more/ — **휴대폰 RideDots의 직접 경쟁자** |
| **삼성 Galaxy XR 여행 모드** | 비행 중 사용, 6자유도(앞뒤좌우 이동 추적) 끄고 **회전만 추적(3자유도)** | 2025-12 배포. 삼성은 "비행 중에만 권장" | [확인됨] https://www.samsung.com/us/support/answer/ANS10010096/ , https://www.uploadvr.com/samsung-galaxy-xr-android-xr-likeness-beta-travel-mode/ |
| 안드로이드 XR용 "차량 움직임 점" 기능 | — | **찾지 못함** | [모름] |
| **메타 Quest 여행 모드** | 비행기·기차용, **자동차에선 쓰지 말라**고 공식 안내 | 출시됨 | [확인됨] https://www.meta.com/help/quest/1086876265726387/ |
| **메타 × BMW (Project Aria)** | 차량 센서(IMU) 데이터를 안경 추적에 실시간 투입 → 급회전·과속방지턱에서도 차에 고정된 화면 유지 | 연구 시제품 | [확인됨, 회사 블로그] https://tech.facebook.com/reality-labs/2023/5/meta-bmw-quest-pro-project-aria-news/ |
| **Holoride** (아우디 분사) | 차 데이터와 VR 내용을 맞춤, 나중엔 199달러 앞유리 부착 센서 | **파산 신청** (비싼 값·좁은 용도·자금 실패) | [확인됨] https://roadtovr.com/audi-holoride-bankruptcy-vr-entertainment/ |
| **XREAL One 시리즈** | 고정(Anchor)/따라오기(Follow) 모드. 리뷰: 차·비행기에선 고정 모드가 떠내려가 따라오기 모드 권장 | 출시됨, 전용 차량 모드는 못 찾음 | [확인됨, 리뷰] https://gamingtrend.com/editorials/xreal-one-pro-unboxed-and-flight-tested-brighter-sharper-and-easier-on-the-face/ |
| **Viture / Rokid** | 고정·부드러운 따라오기 모드 | 차량 전용 모드 못 찾음 | [모름] https://www.viture.com/academy/xr-glasses/the-beast |
| **학계 오픈소스 PassengXR** (글래스고, UIST 2022) | 차에 고정된 콘텐츠, 움직임·위치 기반 콘텐츠 | 공개 연구 도구 | [확인됨] https://danielpiressm.github.io/assets/papers/UIST22_PassengXR.pdf |
| **CarVR** (울름대, CHI 2017) | 차 회전을 빼고 차 움직임을 가상 세계에 연결 | 연구 | [확인됨] https://doi.org/10.1145/3025453.3025665 |

### 특허 (가볍게만)
- 애플 **US 11,321,923** "움직임 동기 가상 콘텐츠의 몰입 표시" 및 후속 **US 12,347,047** — 차 움직임에 맞춰 승객 VR 내용 조정 [확인됨] https://patents.google.com/patent/US11321923 , https://patents.google.com/patent/US12347047
- 애플 출원 **US 2020/0082638** "증강 가상 디스플레이" — 승객 기기 화면을 차 앞쪽에 띄우며 멀미 완화, "차 움직임 신호 개수 줄이기·느리게 하기" 청구항 [확인됨] https://uspto.report/patent/app/20200082638
- 차량 IMU를 머리 IMU에서 빼는 방식(IMU_상대 = IMU_머리 − IMU_차)을 쓰는 특허 출원이 다수 존재 [확인됨: 존재] https://image-ppubs.uspto.gov/dirsearch-public/print/downloadPdf/12093444
- 스마트 안경으로 차 안에서 볼 때 멀미 줄이는 제어 장치 특허 https://image-ppubs.uspto.gov/dirsearch-public/print/downloadPdf/11971547
- **주의**: 특허 분쟁 위험은 변리사 검토 전엔 [모름]. "주변 점" 개념 자체는 학계에 오래 있었으므로 넓게 막혀 있을 가능성은 낮다고 보지만 [추정].

---

## 3. 안드로이드 XR 플랫폼 현황 (2026년 말)

### 3-1. 기기
- **삼성 Galaxy XR** 헤드셋: 2025년 말 출시 [확인됨] https://android-developers.googleblog.com/2026/06/what-is-new-android-xr.html
- **XREAL AURA** (구 Project Aura): 안드로이드 XR로 도는 첫 **유선 XR 안경**, 바깥이 비쳐 보이는 광학 투과형, 별도 "퍽(주머니 크기 본체)" 필요. 2026-10-28 미국·캐나다·한국 주문 시작 [확인됨, 구글 블로그 1개 출처] https://blog.google/products-and-platforms/platforms/android/xreal-aura/
- 삼성 공동개발 안드로이드 XR 스마트 안경(오디오형·디스플레이형): I/O 2026 공개 [확인됨: 공개], 출시 여부 [모름]

### 3-2. 개발 도구 (SDK = 앱 만드는 도구 묶음)
- **Jetpack XR SDK**: 개발자 프리뷰 4 (2026-05). 일부 라이브러리는 아직 "개발 중" [확인됨] https://developer.android.com/blog/posts/updates-to-the-android-xr-sdk-introducing-developer-preview-4
- **ARCore for Jetpack XR**: 1.0.0 정식, 1.1.0-alpha01(2026-10-21) [확인됨] https://developer.android.com/jetpack/androidx/releases/xr-arcore
- **Jetpack Projected**: 휴대폰 앱이 안경으로 화면을 "쏘아 보내는" API, 아직 프리뷰 [확인됨]
- Unity·OpenXR도 지원하지만 **에뮬레이터는 Unity/OpenXR 앱을 지원하지 않음** [확인됨]

### 3-3. 핵심 질문별 답
| 질문 | 답 | 표기 |
|---|---|---|
| 일반 2D 안드로이드 앱이 돌아가나? | 예. 3D 공간 속 2D 창(패널)으로 뜸. 전화 기능 등 필요하면 예외 | [확인됨] https://developer.android.com/develop/xr/check-mobile-app-readiness |
| 다른 앱 위에 그리기(SYSTEM_ALERT_WINDOW 오버레이)가 되나? | **공식 문서에서 언급 못 찾음.** XR 권한 목록엔 없음. 안드로이드 TV처럼 휴대폰 아닌 기기에선 이 권한 설정 화면이 아예 없는 선례가 있음 | [모름 — 에뮬레이터로 직접 시험 필요] https://developer.android.com/develop/xr/permissions |
| 설사 오버레이가 돼도 "시야 가장자리"에 고정될까? | XR에선 각 앱이 공간 속 **자기 창** 안에만 그리는 구조라, 오버레이도 공중에 뜬 창 하나가 될 가능성이 큼. 시야 전체 가장자리를 칠하려면 OS 권한 필요 | [추정] |
| 머리 위치·방향을 읽을 수 있나? | 예. ARCore for Jetpack XR로 기기 자세(pose) 조회, `DeviceTrackingMode.SPATIAL` 설정 필요, 모든 기기가 지원하진 않음 | [확인됨] https://developer.android.com/develop/xr/jetpack-xr-sdk/arcore/device-pose |
| 헤드셋의 원시 IMU(가속도·자이로) 값을 읽을 수 있나? | 일반 안드로이드 `SensorManager` 가 XR 기기에서 헤드셋 센서를 주는지 문서 확인 못 함 | [모름] |
| 휴대폰 IMU(차량 기준)를 따로 받아 합칠 수 있나? | 블루투스·와이파이로 휴대폰 → 헤드셋에 센서값 보내는 건 일반 통신이라 가능. XREAL AURA처럼 퍽이 있으면 퍽을 차에 고정해 "차량 센서"로 쓸 수 있을지도 | [추정] |
| 시스템 여행 모드와 충돌? | 삼성 여행 모드는 3자유도로 바뀜 → 앱이 받는 머리 자세도 회전만 남음 | [추정, 삼성 문서 근거] |

### 3-4. 안드로이드 XR 에뮬레이터 (하드웨어 없이 시험)
- 종류: **XR 헤드셋**, **XR 안경(유선)** AVD(가상 기기). 별도로 **AI(오디오/디스플레이) 안경 에뮬레이터**(터치패드·음성 입력 흉내) [확인됨] https://developer.android.com/develop/xr/jetpack-xr-sdk/run/create-avds/xr-headsets-glasses
- 필요: **Android Studio 최신 Canary**, XR 안경은 Preview API 시스템 이미지
- **윈도우 요건**: Windows 11+, 인텔 9세대+/라이젠 1000+, RAM 16GB+, **GPU 지포스 10 시리즈+ 또는 라데온 RX 5000+, VRAM 8GB+**, BIOS에서 VMX(가상화) 켜기, WHPX(윈도우 하이퍼바이저 플랫폼) 사용. 일부 윈도우 GPU 설정에서 멈춤·충돌 가능, 안경 에뮬레이터는 "실험적" [확인됨]
- 기존 에뮬레이터 드라이버 AEHD는 2026-12-31 종료 → WHPX로 전환 필요 [확인됨] https://developer.android.com/studio/releases/emulator
- 에뮬레이터에서 **차량 움직임(가속·회전)을 흉내 내거나 가상 센서를 넣는 기능**: 확인 못 함 [모름]. 일반 안드로이드 에뮬레이터의 "가상 센서" 패널이 XR 이미지에서도 쓸 수 있는지는 직접 확인해야 함. → 그래서 **녹화한 센서 기록을 앱이 직접 읽어 재생하는 방식**이 안전.

---

## 4. XREAL 경로

두 갈래로 나뉜다.
1. **구형/일반 XREAL (One, 1S 등) = 휴대폰·PC의 외부 모니터처럼 동작**
   - 휴대폰이 안경으로 화면을 내보내면 안경은 그 화면을 띄움. 고정/따라오기는 안경 칩이 처리.
   - 휴대폰 RideDots의 오버레이가 휴대폰 화면 미러링에 같이 찍혀 나가면 **안경에서도 점이 보일 가능성** 있음 [추정 — 미러링 vs 확장 화면 모드에 따라 다름, 시험 필요]. 확장(별도 화면) 모드면 오버레이를 그 보조 화면에 띄우는 건 안드로이드 다중 디스플레이 API로 가능할 수도 [추정].
   - **한계**: 안경 쪽 "가상 화면"이 떠내려가는 문제(b)는 안경 펌웨어 일이라 앱이 못 고침 [추정]. 고정 모드에선 점이 화면과 같이 떠내려가 오히려 헷갈릴 수 있음.
   - XREAL SDK(NRSDK 계열)는 **자기 AR 앱**을 안경에 띄우는 도구. 이중 화면 모드에서 안경엔 AR 앱, 휴대폰엔 다른 2D 앱 — 즉 "다른 앱 위 덧그리기"가 아니라 **분리 화면** 구조. 테스트 보장 폰은 삼성 플래그십뿐 [확인됨] https://xreal.gitbook.io/nrsdk/development/tools/dual-screen-display , https://docs.xreal.com/
2. **XREAL AURA = 안드로이드 XR 기기** → 3장의 안드로이드 XR 경로와 같음.

---

## 5. 기술 타당성 분석

### 5-1. 차 움직임과 머리 움직임 나누기
- 헤드셋 IMU 하나는 "차가 돈 것 + 고개를 돌린 것"을 **합친 값**만 잰다. 그래서 차가 커브를 돌면 OS는 고개를 돌린 줄 알고 가상 화면을 반대로 돌려 → 화면이 떠내려감(여행 모드 문제) [확인됨: 메타 CTO 설명 인용] https://uploadvr.com/meta-quest-travel-mode-airplanes
- **두 IMU 방식**: 휴대폰을 차에 고정(거치대) → 차 움직임 측정. 머리 IMU − 차 IMU = 차 안에서의 순수 머리 움직임. 특허·메타×BMW 시제품이 이 방식 [확인됨].
- 어려운 점 [추정, 일반 공학 지식]:
  - 두 기기의 **축 방향 맞추기**(휴대폰이 어느 쪽을 보고 놓였는지) — 몇 초간 직진 가속·커브로 자동 보정 가능
  - **시계 맞추기**(두 기기 시간 차). 블루투스 지연은 수~수십 ms로 들쭉날쭉 → 시간표(timestamp) 붙여 보내고 맞춰야 함
  - 자이로 오차 누적(드리프트) — 두 개를 빼면 오차도 더해짐
- 근거: 두 IMU를 빼려면 각 IMU의 오차를 보정해야 한다는 항공 특허 서술 [확인됨] https://image-ppubs.uspto.gov/dirsearch-public/print/downloadPdf/10216265

### 5-2. 지연(latency) 예산
- **화면 안정화(b)** 는 고개 돌림에 바로 반응해야 해서 매우 빡빡함. 지연 자체보다 "가상 머리 자세와 실제 머리 자세의 차이"가 멀미를 만든다는 연구 [확인됨] https://doi.org/10.3389/frvir.2020.587698 . "몇 ms 이하면 안전"이라는 합의된 숫자는 못 찾음 [모름]. 블루투스로 받은 휴대폰 값으로 매 프레임 머리 자세를 고치는 건 **위험** [추정].
- **주변 점(a)** 은 차의 가속·회전(초 단위로 천천히 변함)을 보여주는 것이라 **수십~100ms 지연도 견딜 만할 가능성** [추정 — 휴대폰 RideDots가 이미 이런 조건에서 동작]. → (a)가 (b)보다 훨씬 쉽다.

### 5-3. 헤드셋 IMU 하나만으로 할 수 있는 것
- 차의 **느린 성분**(긴 커브, 가속·감속)은 머리의 **빠른 성분**(고개 돌리기)과 주파수가 다르다는 점을 이용해 필터로 대충 분리 가능 [추정]. 단, 고개를 천천히 돌리는 것과 차가 천천히 도는 것은 구분 불가.
- 안드로이드 XR에서는 앱이 원시 IMU가 아니라 **카메라+IMU로 계산된 자세**를 받을 가능성이 높음 → 이미 OS 처리를 거친 값이라 차 움직임 성분이 어떻게 섞여 있는지 알기 어려움 [추정].
- **결론**: 정확하게 하려면 차에 고정된 두 번째 센서(휴대폰·퍽)가 거의 필수 [추정].

---

## 6. 관련 논문 (존재 확인한 것만)

| # | 논문 | 저자·연도·게재처 | DOI/URL | 요점 (2줄) | RideDots-XR에 주는 뜻 |
|---|---|---|---|---|---|
| 1 | Motion Sickness (단행본) | Reason & Brand, 1975 | 출판사 [모름] — 인용으로만 확인 | 감각 충돌 상황을 분류한 고전. 운전자보다 승객이 더 잘 멀미한다는 관찰 | 승객 전용 앱이라는 RideDots의 표적이 이론적으로 맞음 |
| 2 | Motion sickness adaptation: a neural mismatch model | Reason, 1978, J. Royal Society of Medicine | 10.1177/014107687807101109 | 핵심은 "예상한 감각과 실제 감각의 차이". 반복 노출로 적응 | 점이 "미리 예상하게" 해주면 효과↑ 가능 → 예보 기능과 연결 |
| 3 | Motion sickness: a synthesis and evaluation of the sensory conflict theory | Oman, 1990, Can. J. Physiol. Pharmacol. 68(2) | https://pubmed.ncbi.nlm.nih.gov/2178753/ | 감각 충돌을 제어공학 "관측기" 수식으로 정리. 충돌 신호를 내는 뉴런은 아직 미발견 | 점의 움직임을 이 수식 모델로 설계·평가할 수 있음 |
| 4 | Modelling motion sickness and subjective vertical mismatch detailed for vertical motions | Bos & Bles, 1998, Brain Research Bulletin 47 | https://research.vu.nl/en/publications/modelling-motion-sickness-and-subjective-vertical-mismatch-detail/ | "어디가 아래인가" 감각 충돌로 멀미 크기를 예측하는 모델 | 점이 **중력 방향(기울기)** 을 알려주는 게 핵심일 수 있음 |
| 5 | Motion sickness: only one provocative conflict? | Bles 외, 1998, Brain Research Bulletin 47:481–487 | 인용으로만 확인 [초록 미확인] | 여러 충돌이 아니라 "주관적 수직" 하나가 핵심이라는 주장 | 위와 같음 |
| 6 | An ecological theory of motion sickness and postural instability | Riccio & Stoffregen, 1991, Ecological Psychology 3(3) | 10.1207/s15326969eco0303_2 | 감각 충돌이 아니라 **자세가 불안정해서** 멀미가 난다는 대안 이론. 반박 실험도 있음 | 앉은 승객의 머리 흔들림(헤드셋 IMU)을 멀미 예보 지표로 쓸 수 있다는 힌트 |
| 7 | Role of eye movements in motion sickness | Ebenholtz, Cohen & Linder, 1994, Aviat. Space Environ. Med. [게재처는 인용 기준, 원문 미확인] | [모름] | 눈동자의 반사적 움직임(안진)이 멀미를 일으킨다는 가설 | 점이 눈을 쫓게 만들면 역효과 가능 → **시선을 끌지 않는 주변부** 배치 근거 |
| 8 | Self-driving carsickness | Diels & Bos, 2016, Applied Ergonomics 53 | 10.1016/j.apergo.2015.09.009 | 자율주행차는 멀미를 늘린다. 차를 "움직이는 거실/사무실"로 설계하면 안 됨 | 시장 크기 근거 + 화면 위치(앞쪽, 높게) 가이드 |
| 9 | The effect of peripheral visual feedforward system… in fully automated driving | Karjanto 외, 2018, Transportation Research Part F 58 | 10.1016/j.trf.2018.06.046 | 주변 시야에 "곧 올 움직임" 예고 → 멀미↓, 상황 인지↑ | **"현재" 대신 "곧" 신호** — 지도·경로 기반 예고 점 아이디어 |
| 10 | Efficacy of augmented visual environments for reducing sickness in autonomous vehicles | de Winkel 외, 2021, Applied Ergonomics 90 | 10.1016/j.apergo.2020.103282 | 창밖 시야가 있으면 추가 움직임 정보는 효과 없음(천장 효과) | **투과형 AR 안경은 바깥이 보이므로 효과가 작을 수도** — 꼭 검증해야 할 위험 |
| 11 | I Am The Passenger: How Visual Motion Cues Can Influence Sickness For In-Car VR | McGill, Ng, Brewster, 2017, CHI | 10.1145/3025453.3026046 | 실제 도로 VR 승객 실험. 정답 하나 없음, 멀미 민감도별로 다른 방식 필요 | 개인별 점 설정·자동 맞춤 필요 → 예보 모델과 결합 |
| 12 | CarVR: Enabling In-Car Virtual Reality Entertainment | Hock 외, 2017, CHI | 10.1145/3025453.3025665 | 차 회전을 빼고 차 움직임을 가상 세계에 연결 → 정지 VR보다 멀미↓ 재미↑ | 두-IMU 빼기(b)의 초기 증거 |
| 13 | PassengXR | McGill, Wilson, Medeiros, Brewster, 2022, UIST | https://danielpiressm.github.io/assets/papers/UIST22_PassengXR.pdf | 저렴한 오픈소스 승객 XR 시스템, 차량 고정 콘텐츠 지원 | 참고 구현으로 바로 쓸 수 있음 |
| 14 | OnVehicleVR | Noh 외, 2024, IEEE Access 12 | 10.1109/ACCESS.2024.3408834 | 차·배에서 VR 배경에 차 움직임 흐름 섞기 → 멀미↓ 몰입 유지 | (a) 방식의 최신 근거 |
| 15 | Effect of Synchronized Vehicle Motion… during Active Task Performance | Noh 외, 2024, IEEE Access 12 | 10.1109/ACCESS.2024.3485727 | 입자는 효과, 차량 카메라 영상은 효과 없음 | 점·입자처럼 **단순하고 매끈한** 신호가 낫다 |
| 16 | Vehicle-synchronized rotational peripheral cues reduce motion sickness in in-car VR | 저자 [모름], 2026, Applied Ergonomics | 10.1016/j.apergo.2026.104800 (요약 기준) | 15명, 회전 동기 주변 신호로 SSQ 33%↓ | 회전(좌우 커브) 성분이 특히 중요할 수 있음 |
| 17 | Cybersickness in HMDs Is Caused by Differences in the User's Virtual and Physical Head Pose | Palmisano 외, 2020, Frontiers in VR | 10.3389/frvir.2020.587698 | 지연 자체보다 "가상-실제 머리 자세 차이"가 멀미 원인 | (b) 화면 안정화가 틀리면 오히려 멀미를 만든다 |
| 18 | Optical see-through augmented reality can induce severe motion sickness | Kaufeld, Mundt, Forst, Hecht, 2022, Displays | https://bibliographie.ub.uni-mainz.de/en/catalog/publication-151232 | 바깥이 보이는 AR 안경도 심한 시각 멀미 가능 (차 안 실험 아님) | 투과형 안경에서도 멀미 문제 실재 → 시장 근거 |
| 19 | Queasy Rider: How Head Movements Influence Motion Sickness in Passenger Use of HMDs | Li 외, 2021 (LMU), 게재처 [추정: AutomotiveUI] | https://www.medien.ifi.lmu.de/pubdb/publications/pub/li2021headmotion/li2021headmotion.pdf | 뒷좌석 21명, 고개 움직임 범위 ±50°가 멀미-몰입 균형 최적 | 화면 배치·따라오기 강도 설계 근거 |
| 20 | Knowing what's coming: anticipatory audio cues can mitigate motion sickness | Kuiper 외, 2019 | https://researchonline.rca.ac.uk/4350/ | 소리로 미리 알려줘도 멀미 완화 | 안경 화면 없이도 소리 예고 병행 가능 |

### 문헌의 빈칸·안 풀린 질문 (새 이론 브레인스토밍 재료)
1. **광학 투과형 AR 안경 + 실제 차량** 실험이 사실상 없음 [모름 — 검색에서 못 찾음]. 바깥이 비쳐 보이는데 가상 화면은 머리를 따라올 때, 뇌가 어느 쪽을 "기준"으로 삼는지 모름.
2. de Winkel(효과 없음) vs VSRP·OnVehicleVR(효과 있음)의 **충돌**: 창밖이 보이느냐, 과제가 무엇이냐에 따라 다른지 정리 안 됨.
3. **현재 움직임 vs 미래 움직임 예고** 중 무엇이 더 나은지 결론 없음 (Karjanto는 예고가 효과, de Winkel은 차이 없음).
4. **개인차**: 누구에게 어떤 신호가 맞는지 예측하는 모델 없음 (McGill). → RideDots의 기기 내 멀미 예보와 결합할 여지.
5. 주관적 수직 이론대로라면 **좌우 기울기(중력 방향) 신호**가 가장 중요할 텐데, 상용 기능(애플·구글)은 주로 평면 점 이동 — 검증된 비교 없음 [추정].
6. 감각 충돌 이론 vs 자세 불안정 이론 중 무엇이 차량 XR에 맞는지 미해결. 헤드셋 IMU로 머리 흔들림을 재면 **자세 이론 기반 조기 경보**를 시험할 수 있음.
7. 장기간 반복 사용 시 **적응(익숙해짐)** 이 신호 효과를 줄이는지/늘리는지 데이터 없음.
8. 애플·구글 기능의 **효과에 대한 독립 검증 연구** 없음.

---

## 7. 판정표

| 선택지 | 가능성 | 노력 | 가장 큰 위험 | 하드웨어 없이 해볼 첫걸음 |
|---|---|---|---|---|
| **A. 안드로이드 XR 앱 — 몰입 공간 안 자체 뷰어** (영상·문서·웹 패널 + 주변 점 + 휴대폰 센서 연동) | **중~상** | 중 (Jetpack XR·Compose 학습, 2~6주 [추정]) | 사용자가 **우리 앱 안에서만** 효과를 봄 (유튜브·넷플릭스 앱 위엔 안 됨). 구글이 시스템 기능으로 내면 의미 감소 | 에뮬레이터(XR 헤드셋/안경 AVD)에서 패널 + 시야 고정 점 띄우기, 휴대폰 RideDots로 **녹화한 센서 CSV를 재생**해 점 구동 |
| **B. 안드로이드 XR 시스템급 오버레이** (모든 앱 위 시야 가장자리 점) | **하** | 상 | 오버레이 권한 지원 여부 [모름], 지원돼도 공중의 창 하나로 뜰 가능성 [추정]. OS 권한 영역 | 에뮬레이터에 기존 RideDots APK 설치 → `ACTION_MANAGE_OVERLAY_PERMISSION` 화면이 열리는지, 오버레이가 어디에 어떻게 뜨는지 **30분 시험** |
| **C. XREAL 휴대폰 연결형** (외부 모니터 모드) | **중** (점 보이기) / **하** (화면 안정화) | 하~중 | 미러링 vs 확장 모드, 안경의 고정 모드 떠내려감과 점이 섞여 혼란 | 하드웨어 없이는 어려움. 대신 휴대폰 에뮬레이터 "보조 디스플레이" 기능으로 확장 화면에 오버레이 띄우기 시험 [추정 가능] |
| **D. 휴대폰 RideDots 그대로 + 안경 사용자 모드** (휴대폰 화면 미러링 시 점이 같이 나감, 또는 휴대폰을 "차량 센서"로) | **상** | 하 | 구글 Motion Assist(Android 17)가 같은 자리를 공짜로 차지 | 현재 앱에 "안경용 프리셋(점 크기·위치·대비 조정)"과 **센서 스트리밍 송신 기능** 추가 → A의 차량 센서 역할 |

### 추천 순서
1. **B를 30분 시험** (기존 APK를 XR 에뮬레이터에 깔아보기) — 되면 판이 바뀌고, 안 되면 명확히 접는다.
2. **A 시제품** — 에뮬레이터 + 녹화 센서 재생. 휴대폰 RideDots를 "차량 센서 송신기"로 쓰는 구조(D)와 짝지음.
3. 하드웨어(Galaxy XR 또는 XREAL AURA) 확보 후 실제 차에서 소규모 비교(점 없음/있음, SSQ 설문).
4. 차별화 포인트: ① 투과형 안경 + 차량 실측 데이터(학계 빈칸) ② 기기 내 **멀미 예보와 신호 강도 자동 맞춤**(개인차 빈칸) ③ 기울기(중력 방향) 신호.

### 정직한 위험 고지
- 애플은 이미 Vision Pro에서 (a)+(b)를 OS 기능으로 함. 구글이 안드로이드 XR에 같은 걸 넣으면 B·C는 쓸모가 크게 줄어듦 [추정].
- 투과형 안경에서는 바깥이 보여 점의 효과가 작을 수 있음 (de Winkel 천장 효과) [추정].
- 이 보고서의 효과 수치는 대부분 초록·요약 기준이며 논문 본문으로 검증하지 않았음.
