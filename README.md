# RideDots — 나만의 멀미 예보 · 맞춤 완화 (안드로이드 연구 앱)

[English summary below](#english-summary)

차 안에서 휴대폰을 보면 멀미가 나는 이유 중 하나는 **몸(귀 속 전정기관)은 차의 흔들림을 느끼는데, 눈은 가만히 있는 화면만 보기 때문**이라고 설명됩니다(감각 충돌 이론).
RideDots 는 화면 좌우 가장자리에 작은 점들을 띄우고, 차가 출발·정지·회전할 때 그 점들이 **관성처럼 반대 방향으로** 움직이게 해서 눈에도 움직임 정보를 주려는 **실험용 오픈소스 앱**입니다.
iOS 18 의 Vehicle Motion Cues 와 비슷한 아이디어이며, 효과를 함께 검증해 보자는 **오픈 연구**가 목적입니다.

> ⚠️ **의학적 효과를 보장하지 않습니다.** 의료기기가 아니며, 연구 근거도 아직 소규모 실험 수준입니다([docs/RESEARCH.md](docs/RESEARCH.md)).
> 운전자는 사용하지 마세요. 증상이 심하면 화면을 끄고 멀리 바깥을 보거나 쉬세요.

## 다운로드

- **[최신 APK 받기 (GitHub Releases)](https://github.com/ManaOfAcsha/motion-cues/releases/latest)**
- 안드로이드 8.0(API 26) 이상.
- **v0.2.1 부터 앱 안 자동 업데이트**가 있습니다. **v0.1.0 · v0.2.0 을 쓰는 분은 이번 한 번만** 위 링크에서 손으로 받아 덮어 설치해 주세요(그 버전들엔 업데이트 기능이 없습니다).

## v0.14.0 — 점은 항상 뜬다 · 연구 참여는 체크 하나

- **점은 항상 뜹니다.** 효과를 비교하려고 일부 탑승에서 점을 숨기던 기능('점이 효과 있나?')을 없앴습니다. 점이 안 뜨는 건 사용자가 직접 고른 '예보만 쓰기' 하나뿐입니다.
- **연구 참여는 시작 안내 마지막 단계의 체크 하나**(또는 내 기록 → 연구 참여 → 확인 창 한 번)입니다. 탑승 요약 숫자만 익명으로 보내고, 언제든 그만두면 지웁니다.
  - 멀미 점수(건강 정보)와 내 정보는 법상 따로 동의가 필요해서 이 방식으로는 보내지 않습니다.
- '맞는 완화법 찾기'가 비교 기록 때문에 쉬던 조건도 없앴습니다.

## v0.13.0 — 큰 화면은 네 변에 점

펼친 폴드·태블릿에서는 좌우뿐 아니라 **위·아래 테두리에도 점**이 생기고, 점이 1.25배 커집니다. 자극하는 면적이 넓을수록 효과가 크다는 연구(Post 1988)를 따랐습니다. 글 사이(접히는 선·창 경계)에는 두지 않습니다(Hanau 2017). 근거·한계: **[docs/EFFICACY.md §8](docs/EFFICACY.md)** · 설정 → 표시 방식에서 끌 수 있어요.

| 펼친 세로 | 가로 |
|---|---|
| <img src="docs/screenshots/fold_dots_frame.png" width="200"> | <img src="docs/screenshots/fold_dots_frame_landscape.png" width="250"> |

## v0.12.0 — 폴더블·큰 화면

펼치면 메뉴가 왼쪽 세로 탭으로 옮겨 가고, 접히는 선이 있으면 그 자리에서 **홈 | 내 기록** 두 칸으로 나뉩니다. 가로로 반쯤 접어 세우면 위는 예보, 아래는 큰 시작/정지 버튼이 됩니다. 설계·근거·한계: **[docs/FOLDABLE.md](docs/FOLDABLE.md)**

| 펼친 세로 | 책 모양(접히는 선에서 두 칸) | 가로 두 칸 | 테이블톱 |
|---|---|---|---|
| <img src="docs/screenshots/fold_unfolded_rail.png" width="160"> | <img src="docs/screenshots/fold_book_split.png" width="160"> | <img src="docs/screenshots/fold_landscape_two_pane.png" width="200"> | <img src="docs/screenshots/fold_tabletop.png" width="200"> |

## v0.8.0 — 나만의 멀미 예보 · 맞춤 완화 (기기 안 AI)

점 표시는 안드로이드 'Motion Assist'·KineStop 같은 다른 앱·기능에도 있습니다. RideDots 의 차별점은 **나를 배워 멀미 오기 전에 알려 주는 것**입니다. 배우는 건 모두 **이 폰 안에서만**(클라우드·LLM 없음, 외부 라이브러리 0) — 설계·근거·한계: [docs/AI.md](docs/AI.md).

| <img src="docs/screenshots/home_forecast.png" width="200" alt="멀미 예보 주의"> | <img src="docs/screenshots/records_ai.png" width="200" alt="내 기록: 예보·맞춤"> | <img src="docs/screenshots/home_forecast_only.png" width="200" alt="예보만 모드"> | <img src="docs/screenshots/overlay_depth.png" width="200" alt="깊이 점"> |
|:-:|:-:|:-:|:-:|
| 멀미 예보(참고용) | 내 기록 | 점은 시스템 것 + 예보만 | 깊이 점(실험) |

1. **나만의 멀미 예보** — 1분마다 '앞으로 10분 안에 불편해질 가능성'(맑음·주의·곧 불편) + 남은 시간 + 이유. 베이즈 로지스틱 회귀(8개 특징: 흔들림 노출량·최근 5분 속도·느린 출렁임·경과·화면 사용·시간대·탈것). 문헌을 참고한 대략적 기준(검증 전)에서 시작해 '속 불편해요'로 배움. 미리 알림도 이 예보로.
2. **나에게 맞는 완화법 찾기** — 균일 점·깊이 점·수평선·이른 알림을 톰슨 샘플링으로 바꿔 보며 비교(켜는 사람만). 효과 비교(무작위) 중엔 쉼. 숫자 근거와 "아직 배우는 중" 표시.
3. **탈것 인식 개선** — 회전 중 자기장 빼기 + 홈 '탈것 고치기'로 기기 안 개인 보정(최근접 이웃). 공개 데이터셋은 라이선스·다운로드 문제로 넣지 않음.
4. **설문 최소화** — 탑승 후 설문 기본 꺼짐. '속 불편해요' 한 번 + 가끔(5번에 1번) 이모지 한 번 + 사용 패턴(약한 단서).
5. **깊이 점(실험)** — 가장자리 줄은 크고 많이, 안쪽 줄은 작고 적게(운동 시차). 근거 없음 → 기본은 균일. [EFFICACY 7절](docs/EFFICACY.md)
6. **업데이트 배너·탭 정리** — 새 버전은 홈 맨 위 배너 + 설정 탭 배지, 탭은 홈 · 내 기록 · 도움말 · 설정.

> **검증 상태:** 정확도·보정은 **모의(합성) 데이터 테스트**로만 확인했습니다(예보 브라이어 점수 19% 개선, 탈것 합성 홀드아웃 등 — 모형과 같은 가정에서 만든 데이터라 '설계대로 동작'의 확인일 뿐). **실제 탑승 검증은 아직 없습니다.** 예보는 참고용이며 의료적 판단이 아닙니다.

## v0.7.0 — 멀미 연구 참여 (선택 · 기본 꺼짐)

내 기록 탭의 **'연구 참여'** 에서 동의한 분만, 탑승이 끝날 때 **요약 숫자와 설문 답**을 연구 서버(Google Firebase, **서울**)로 보냅니다. 참여하지 않으면 지금까지처럼 아무것도 보내지 않고, 참여해도 점 표시는 똑같습니다.

- **보내는 것**: 무작위 참여 번호, 주(연도-주차)·요일·시간대(5구간)·탑승 시간(5분 단위), 점 설정, 흔들림 요약(0.1~0.5 Hz 좌우·앞뒤 MSDV, 아주 느린 흔들림, 폰 기울기), 탈것·화면으로 한 일·앉은 방향. **따로 동의하면** 멀미 점수(MISC)·'속 불편해요' 시점·편두통 여부, 나이대·성별·MSSQ.
- **안 보내는 것**: 이름·연락처·이메일·위치·정확한 날짜와 시각·기기 번호·광고 ID·폰 모델·원래 센서 기록·자유 글.
- **동의**: 무엇을 보내는지 먼저 보여 준 뒤 → 만 19세 이상 → 한국 거주 → 항목별 체크(필수 2 · 선택 2, 미리 체크 없음). '보낸 데이터 보기'로 보낸 내용을 그대로 볼 수 있습니다.
- **그만두기**: 한 번 누르면 즉시 보내기를 멈추고, 서버의 내 기록·익명 계정·안 보낸 대기열을 지웁니다(인터넷이 없으면 연결될 때).
- 처리방침: **https://ridedots.web.app/privacy** · 서버 구조: [docs/RESEARCH_SERVER.md](docs/RESEARCH_SERVER.md) · 플레이 신고: [docs/PLAY_DATA_SAFETY.md](docs/PLAY_DATA_SAFETY.md)
- 아직 윤리 심의(IRB)를 받지 않아, 모은 자료는 앱 개선용 통계·연구 준비에만 씁니다.

| 연구 참여 카드 | 첫 안내 | 항목별 동의 | 보낸 데이터 보기 |
|---|---|---|---|
| <img src="docs/screenshots/study_none.png" width="200" alt="연구 참여 카드"> | <img src="docs/screenshots/consent_intro.png" width="200" alt="동의 첫 화면"> | <img src="docs/screenshots/consent_items.png" width="200" alt="항목별 동의"> | <img src="docs/screenshots/sent_data.png" width="200" alt="보낸 데이터 보기"> |

- 그 밖의 캡처: [참여 중](docs/screenshots/study_active.png) · [나이 확인](docs/screenshots/consent_age.png) · [국외 보관 동의](docs/screenshots/consent_overseas.png) · [건강 정보 별도 동의](docs/screenshots/consent_health.png) · [맡기는 곳·그만두기](docs/screenshots/consent_where.png) · [그만두기 확인](docs/screenshots/dialog_withdraw.png) · [참여자 설문](docs/screenshots/survey_participant.png)

## v0.6.0 — 지금 어디인지 스스로 알아채기 (탈것 자동 인식)

폰은 차에서만 쓰지 않으니, **폰 센서만으로**(위치·인터넷 없이) 걷기·멈춤·차·기차·배를 구분합니다. 자세히: **[docs/CONTEXT.md](docs/CONTEXT.md)**

| 차·버스 | 걷는 중(게이지 멈춤) | 기차(자동 맞춤) | 설정 |
|---|---|---|---|
| <img src="docs/screenshots/home_gauge.png" width="200" alt="차"> | <img src="docs/screenshots/home_walking.png" width="200" alt="걷기"> | <img src="docs/screenshots/home_rail_auto.png" width="200" alt="기차"> | <img src="docs/screenshots/settings_auto_context.png" width="200" alt="설정"> |

- **걷거나 멈춰 있으면 멀미 게이지를 멈춥니다** — 집·카페에서 폰을 봐도 게이지가 차지 않게.
- **기차·배로 보이면 점을 그에 맞게 잠시 바꿉니다**(더 민감하고 부드럽게 + 수평선). 저장된 설정은 그대로이고, 설정 탭에서 끌 수 있어요.
- **내린 것 같으면 끌지 물어봅니다**(탈것 3분 이상 → 걷기·멈춤 2분).
- ⚠️ 기준값은 실차 검증 전 [추정]입니다. 서울 지하철(직류)은 '차·버스'로 보일 수 있어요. 진단 화면의 '상황 특징'을 모아 맞춰 갈 예정입니다.

## v0.5.0 — 멀미가 **오기 전에** 알려 주기 (다른 앱과 다른 점)

점만 보여 주는 앱(애플·구글·KineStop)과 달리, RideDots 는 **탑승 중 흔들림이 얼마나 쌓였는지 재고, 내가 보통 어디서 불편해지는지 배워서, 그 전에 알려 줍니다.**
근거·계산·한계: **[docs/EFFICACY.md §6](docs/EFFICACY.md#6-멀미-게이지--나의-멀미-시작점--미리-알림-v050)**

| 홈: 멀미 게이지 | '속 불편해요' 누른 뒤 | 나의 멀미 패턴 (배운 뒤) | 배우는 중 |
|---|---|---|---|
| <img src="docs/screenshots/home_gauge.png" width="200" alt="멀미 게이지"> | <img src="docs/screenshots/breath_onset.png" width="200" alt="불편 기록 후 안내"> | <img src="docs/screenshots/pattern_ready.png" width="200" alt="멀미 패턴"> | <img src="docs/screenshots/pattern_learning.png" width="200" alt="학습 중"> |

- **멀미 게이지**: 멀미를 잘 일으키는 느린 좌우·앞뒤 흔들림(0.03~0.25 Hz)을 국제 표준(ISO 2631-1) 방식으로 쌓습니다. 그래서 같은 30분이라도 산길이면 빨리, 고속도로면 천천히 찹니다.
- **'속 불편해요'** (실행 중 알림 버튼): 그 순간을 나의 멀미 시작점으로 기록하고, 바로 할 일(눈 감기·앞 보기·느린 호흡)을 보여 줍니다.
- **미리 알림**: 시작점 기록이 3번 모이면, 평소 불편해지던 지점보다 앞에서 "2~3분 앞을 보거나 눈 감고 숨 쉬세요"라고 알려 줍니다.
  - 기준을 사람마다 따로 배우는 이유: 개인 기준이 집단 기준보다 다음 탑승 예측 오차가 절반이었습니다(Irmak 등 2021).
- 연구 기록을 켜지 않아도 동작합니다. 흔들림 노출량과 시각만 휴대폰 안에 저장합니다(효과 탭에서 지우기).
- ⚠️ 실제 차량 검증 전입니다. 미리 알림이 멀미를 줄이는지는 아직 아무도 검증하지 않았습니다 — 효과 탭에 '알림 뒤 불편해진 탑승' 수가 쌓입니다.

## v0.4.0 — '보이는 것'보다 '멀미가 줄어드는 것'

근거 정리: **[docs/EFFICACY.md](docs/EFFICACY.md)** (무엇이 실제로 멀미를 줄이나 · 근거 강도 · 넣지 않은 것과 이유).

| 나에게 효과가 있나? (효과 탭) | 멀미 줄이는 요령 (정보 탭) | 호흡 도우미 (분당 6번) | 수평선 (배·기차 프리셋) |
|---|---|---|---|
| <img src="docs/screenshots/effect_result.png" width="200" alt="효과 보고서"> | <img src="docs/screenshots/info.png" width="200" alt="근거 있는 팁"> | <img src="docs/screenshots/breath.png" width="200" alt="호흡 도우미"> | <img src="docs/screenshots/overlay_horizon.png" width="200" alt="수평선"> |

- **점이 사라지지 않습니다.** 모든 프리셋이 '항상 보임'이고, 멈춰 있을 때도 옅어지지 않습니다.
  - '움직일 때만 보이기'는 설정에서 켤 수 있습니다. 켠 경우에도 폰을 집어 들면 다시 보입니다.
  - 점이 사라지는 모든 경로를 점검한 결과: [EFFICACY.md §4](docs/EFFICACY.md#4-점이-사라지는-경로-전수-점검-v040-회장-제보-2026-12-01-1830).
- **효과 탭 '나에게 효과가 있나?'**: 탑승마다 점 켬/끔을 앱이 무작위로 정하고, 내릴 때 멀미 정도를 묻습니다. 그 결과를 한 문장으로 알려 줍니다.
  - 무작위로 정한 탑승이 켬·끔 각 5회 이상 모이기 전에는 "아직 이르다"라고만 합니다.
  - '효과 있어 보임'은 엄격한 기준을 모두 통과해야 나옵니다(매번 결과를 보는 것까지 감안).
  - 화면 캡처: [아직 이름](docs/screenshots/effect_early.png) · [기록 없음](docs/screenshots/effect_none.png)
- **넣지 않은 것**:
  - 센서만으로 만드는 '미리 보여 주기'(예측형): 시뮬레이션에서 이득이 작고 손떨림에 묻힙니다.
  - 지연을 당기는 보정: 떨림이 2.9배가 됩니다.
  - 휴식 팁: 근거를 못 찾았습니다. (얼굴에 바람은 화면 멀미 무작위 실험 N=82 가 있어 2026-12 팁에 넣었습니다.)
- 실제 차량에서는 아직 검증하지 못했습니다. 효과 근거는 대부분 작은 실험입니다.

## 화면 (v0.3.0 · 네오 브루탈리즘)

v0.3.0 부터 한 화면에 몰려 있던 기능을 **첫 실행 안내 + 하단 탭 4개(홈·설정·연구(v0.4.0 부터 '효과')·정보)** 로 나눴습니다.
설계 근거와 레드팀 지적 반영: [docs/UX.md](docs/UX.md) · 색·글자·간격 규칙과 대비 실측: [docs/DESIGN.md](docs/DESIGN.md).
아래 그림은 에뮬레이터 없이 실제 레이아웃을 렌더링한 캡처입니다(Paparazzi, [만드는 법](#화면-캡처-다시-만들기)).

| 홈 (꺼짐) | 홈 (켜짐) | 홈 (권한 없음) | 홈 (업데이트 준비) |
|---|---|---|---|
| <img src="docs/screenshots/home_off.png" width="200" alt="홈 꺼짐"> | <img src="docs/screenshots/home_running.png" width="200" alt="홈 켜짐"> | <img src="docs/screenshots/home_no_permission.png" width="200" alt="홈 권한 없음"> | <img src="docs/screenshots/home_update_ready.png" width="200" alt="홈 업데이트 준비"> |
| **설정** | **연구** | **정보** | **탑승 후 설문** |
| <img src="docs/screenshots/settings.png" width="200" alt="설정 탭"> | <img src="docs/screenshots/research_on.png" width="200" alt="연구 탭"> | <img src="docs/screenshots/info.png" width="200" alt="정보 탭"> | <img src="docs/screenshots/survey.png" width="200" alt="설문"> |
| **첫 실행 안내 1/5** | **권한 거절 시 복구 안내** | **다크 모드** | **글자 200%** |
| <img src="docs/screenshots/onboarding_intro.png" width="200" alt="온보딩 1"> | <img src="docs/screenshots/onboarding_overlay_denied.png" width="200" alt="온보딩 권한 거절"> | <img src="docs/screenshots/home_running_dark.png" width="200" alt="다크 모드 홈"> | <img src="docs/screenshots/home_font200.png" width="200" alt="글자 200% 홈"> |

- **홈**: 지금 상태(꺼짐 / 켜짐·움직임 따라가는 중 / 쉬는 중 / 숨김 / 센서 문제 / 권한 필요)를 색·아이콘·글로, 상황 칩 한 번 누르기, 엄지 닿는 아래쪽에 거대한 **시작/정지**. 알림 카드는 필요할 때 하나만.
- **설정**: 점 모양·민감도·자동 숨김·기본값, 앱 업데이트. **연구**: 기록 켜기·내 기록 요약·설문·내보내기·자가 실험 안내. **정보**: 진단, 타일 추가, 배터리, 문서 링크, 버전.
- 그 밖의 캡처: [센서 문제](docs/screenshots/home_sensor_problem.png) · [설문 대기·직접 설정](docs/screenshots/home_survey_custom.png) · [연구 꺼짐](docs/screenshots/research_off.png) · [진단](docs/screenshots/diagnostics.png) · [타일 손 안내](docs/screenshots/onboarding_tile_manual.png) · [다크 설정](docs/screenshots/settings_dark.png) · [다크 안내](docs/screenshots/onboarding_dark.png) · [200% 설정](docs/screenshots/settings_font200.png) · [200% 안내](docs/screenshots/onboarding_font200.png)
- 아이콘(앱 아이콘 48px 포함, 테마 아이콘, 알림·타일): [docs/screenshots/icons.png](docs/screenshots/icons.png)

### v0.3.1 바뀐 화면 (실사용 지적 3가지)

| 백그라운드 실행 (설정 탭 맨 위) | 홈 경고 (허용 안 됐을 때) | 안내: 이전 버튼 · 실제 상태로 판정 | 확인 창 (전 → 후) |
|---|---|---|---|
| <img src="docs/screenshots/settings_battery_off.png" width="200" alt="설정 탭 백그라운드 실행 카드"> | <img src="docs/screenshots/home_battery_off.png" width="200" alt="홈 백그라운드 실행 경고"> | <img src="docs/screenshots/onboarding_battery_not_yet.png" width="200" alt="안내 배터리 단계"> | <img src="docs/screenshots/dialog_before_v030.png" width="95" alt="이전 확인 창"> <img src="docs/screenshots/dialog_clear.png" width="95" alt="새 확인 창"> |

- **백그라운드 실행**: '설정하기'를 누르면 시스템 **'허용' 창**이 바로 뜹니다(한 번 누르면 끝). 창이 안 뜨는 기기는 배터리 최적화 목록 → 앱 정보 화면 순서로 엽니다. 상태(✓ 허용됨 / ✕ 안 됨)는 실제 값으로 보여 주고, 안 됐으면 홈에도 분홍 경고 카드가 뜹니다. 삼성 폰은 '절전 예외 앱' 안내와 '삼성 배터리 설정 열기' 버튼이 추가로 보입니다(기기마다 화면 경로가 달라 못 열면 앱 정보 화면).
- **시작 안내**: 아래에 **‹ 이전** 버튼(1단계 제외), 뒤로 가기(제스처 포함)도 이전 단계, 위의 지나온 단계 점을 눌러도 돌아갑니다. 끝난 뒤에는 **정보 탭 → '시작 안내 다시 보기 (처음부터)'**.
- **확인 창**: 시스템 창 대신 앱이 그리는 창 하나로 통일 — 취소 왼쪽·확인 오른쪽, 버튼 높이 56dp, 글자는 버튼 가운데, 글자 크게(130% 넘게)면 버튼을 위아래로 쌓음. 캡처: [연구 동의](docs/screenshots/dialog_research.png) · [설치 허용](docs/screenshots/dialog_unknown_sources.png) · [끄고 설치](docs/screenshots/dialog_stop_install.png) · [타일 안내](docs/screenshots/dialog_tile.png) · [기록 없음](docs/screenshots/dialog_no_records.png) · [다크](docs/screenshots/dialog_dark.png) · [글자 200%](docs/screenshots/dialog_font200.png)
- 안내 단계별: [1 원리](docs/screenshots/onboarding_intro.png) · [2 권한](docs/screenshots/onboarding_overlay_denied.png) · [3 알림](docs/screenshots/onboarding_notif.png) · [4 백그라운드](docs/screenshots/onboarding_battery.png) · [4 허용됨](docs/screenshots/onboarding_battery_ok.png) · [5 타일](docs/screenshots/onboarding_tile.png) · [4 글자 200%](docs/screenshots/onboarding_battery_font200.png)

## 설치법

1. 휴대폰에서 위 링크를 열어 `RideDots-*.apk` 를 내려받습니다.
2. 파일을 누르면 "출처를 알 수 없는 앱" 경고가 나옵니다 → **설정 → 이 출처 허용** 을 켜고 설치합니다.
   (Play 프로텍트 경고가 뜨면 "무시하고 설치". 서명 인증서 SHA-256 은 릴리스 노트에 적혀 있습니다.)
3. 앱을 처음 열면 **시작 안내(5단계)** 가 나옵니다: 원리 → **다른 앱 위에 표시** 켜기(목록에서 RideDots → 스위치) → 알림 허용 → **백그라운드 실행 허용**(뜨는 창에서 '허용') → 빠른 설정 타일 추가. 언제든 건너뛰거나 **‹ 이전**으로 돌아갈 수 있고, 정보 탭에서 다시 볼 수 있습니다.
4. 백그라운드 실행을 건너뛰었다면 나중에 **설정 탭 맨 위 '백그라운드 실행' → 설정하기**에서 켭니다(홈에도 경고 카드가 보입니다).

### 백그라운드 실행 권한(REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)을 쓰는 이유 (v0.3.1+)

휴대폰이 배터리를 아끼려고 RideDots 를 재우면, 다른 앱을 보는 중에도 센서가 멈춰 점이 굳습니다. 예전에는 사용자가 앱 정보 > 배터리 > '제한 없음'을 직접 찾아야 했는데 찾기 어렵다는 지적이 있어, 이 권한으로 **시스템 '허용' 창을 바로 띄웁니다**. 허용 여부는 사용자가 고르며, 거부해도 앱은 그대로 쓸 수 있습니다. 이 앱은 Play 스토어가 아니라 GitHub 에서 배포하므로 Play 의 이 권한 제한 정책 대상이 아닙니다. 허용해도 하는 일은 같습니다 — 켜 둔 동안만 센서를 읽고, 끄면 아무것도 돌지 않습니다.

## 자동 업데이트 (v0.2.1+)

- **언제 확인?** 앱을 열 때(30분에 한 번까지) + 하루 1번(배터리가 부족하지 않을 때). 기본으로 켜져 있고 **와이파이에서만 받기**(정확히는 '요금이 나가지 않는 네트워크', 보통 와이파이)도 기본으로 켜져 있습니다. 앱의 **앱 업데이트** 칸에서 끌 수 있습니다.
- **어떻게 설치?** 처음 한 번 RideDots 에 **'이 출처 허용'** 을 켜 두어야 합니다(앱의 '설치 허용 설정 열기' 버튼).
  - 안드로이드 12~16: 대부분 **확인 창 없이** 백그라운드에서 설치됩니다(앱이 '자기 자신을 업데이트'하는 경우라 처음에 파일 앱·브라우저로 설치했어도 해당).
  - 안드로이드 8~11, 17 이상, 또는 제조사가 막는 경우: **설치 확인 창**이 한 번 뜹니다(앱이 열려 있으면 바로, 아니면 "업데이트 설치 확인 필요" 알림).
  - 앱 화면을 보고 있을 때는 갑자기 꺼지지 않도록 자동 설치하지 않고 **'지금 설치'** 버튼만 보여 줍니다.
  - **점이 켜져 있는 동안에는 설치하지 않습니다.** "업데이트 준비됨 — 누르면 설치" 알림을 띄우고, 누르면 점을 끄고(기록 저장) 설치합니다.
- **안전장치**: 받은 APK 는 ① 지문(sha256)이 latest.json 과 같고 ② 패키지 이름·버전 번호가 맞고 ③ **서명 인증서가 지금 앱과 같을 때만** 설치합니다. 예전 버전으로 되돌리는(다운그레이드) 설치는 하지 않고, 검증에 실패한 파일은 다시 받지 않습니다. 어떤 실패에도 앱은 꺼지지 않고 다음에 다시 시도합니다.
- 배포자용 절차: [docs/RELEASE.md](docs/RELEASE.md)

## 사용법

- **홈** 탭 아래쪽의 큰 **시작 / 정지** 버튼 하나면 됩니다. 켠 뒤에는 유튜브·웹툰 등 어떤 앱을 써도 가장자리에 점이 보이고, **터치는 그대로 아래 앱으로 전달**됩니다.
- 빠른 설정(화면 위에서 아래로 쓸기) → 연필(편집) → **멀미 점** 타일을 추가하면 앱을 열지 않고 켜고 끌 수 있습니다.
- 알림의 **정지** 버튼으로도 끌 수 있습니다.
- **상황별 설정(홈의 '지금 상황' 칩, 원터치)**: 기본(추천) · 영상·게임 보기 · 책·글 읽기 · 시내버스 · 고속도로 · 멀미가 심한 편 · 기차·배. 근거는 [docs/RESEARCH.md](docs/RESEARCH.md) 5B·5C.
- **직접 설정(설정 탭)**: 점 크기 · 개수 · 진하기 · 민감도, **움직일 때만 보이기**(30초 넘게 멈춰 있으면 점을 숨김). '기본값(추천)으로 되돌리기' 버튼.

## 원리 (간단히)

1. 센서: `TYPE_LINEAR_ACCELERATION`(중력이 빠진 가속도) + `TYPE_GRAVITY`(어느 쪽이 위인지). 없는 기기는 가속도계 + 저역 필터로 대신합니다.
2. **방향 보정**: 휴대폰을 세워 들든 눕혀 들든, 가로로 돌리든 "사용자가 바라보는 쪽 = 앞" 이 되도록 수평면 기준 (좌우, 앞뒤) 가속도로 바꿉니다. 위아래 덜컹거림은 버립니다.
3. **필터**: 2 Hz 저역 통과(노면 진동 제거, 지연 약 80 ms) + 아주 느린(0.01 Hz) 영점 오차 제거(차가 조용할 때만 학습 — 긴 커브 뒤 반대 쏠림 방지). 자이로가 빠른 회전을 보이면(손으로 폰을 움직임) 그동안 가속을 무시하고 점을 제자리에 둡니다 — 점을 숨기지는 않습니다(v0.3.2).
4. **관성 이동**: 가속하면 점은 화면 아래로, 왼쪽으로 돌면 점은 오른쪽으로 — 차 안 물체가 쏠리는 방향과 같습니다.
5. 오버레이는 화면 전체가 아니라 **좌우 가장자리의 좁은 띠 창 2개**(`FLAG_NOT_TOUCHABLE`)라 화면 가운데의 버튼을 가리지 않습니다. 안드로이드 12+ 터치 통과 규칙에 맞춰 창 불투명도는 80% 이하입니다.

핵심 계산은 [`MotionMath.kt`](app/src/main/java/io/github/manaofacsha/ridedots/motion/MotionMath.kt), 단위 테스트는 [`MotionMathTest.kt`](app/src/test/java/io/github/manaofacsha/ridedots/motion/MotionMathTest.kt) 에 있습니다.

## 연구 참여 방법

1. 앱의 **연구 탭 → 연구 기록 켜기** (켤 때만 기록합니다).
2. 앱이 탑승마다 **점 보이기 / 점 숨기기(비교용)** 를 무작위로 정해 줍니다(4번 또는 6번마다 반반 — 블록 크기도 무작위). 내린 뒤 10초짜리 설문(멀미 정도 MISC 0~10, 탈것 종류, 화면으로 한 일)을 남깁니다.
3. **기록 내보내기 (CSV)** 로 공유 시트에서 원하는 곳에 보냅니다.
4. 자세한 방법: [docs/STUDY_PROTOCOL.md](docs/STUDY_PROTOCOL.md)

**개인정보**: 위치·이름·연락처·기기 ID 를 수집하지 않습니다. 원시 센서값도 저장하지 않고 탑승별 요약(평균·최대 흔들림)만 휴대폰 안에 남깁니다. 이 기기 안 기록(CSV)은 직접 '기록 내보내기'를 누를 때만 밖으로 나갑니다.
**인터넷**(v0.7.0 기준): 인터넷 권한은 **두 곳**에만 씁니다.
1. **자동 업데이트 확인**: 이 저장소의 GitHub 릴리스 주소(`releases/latest/download/latest.json` 과 그 안의 APK, GitHub 다운로드 서버로의 연결 전환 포함)뿐. 설정에서 끄면 직접 '지금 새 버전 확인'을 누를 때 말고는 접속하지 않습니다(GitHub 은 다른 웹사이트처럼 접속 IP 를 볼 수 있습니다).
2. **연구 서버(선택, 기본 꺼짐)**: '연구 참여'에 동의한 경우에만 Google Firebase 3곳(`identitytoolkit`·`securetoken`·`firestore.googleapis.com`)에 동의한 탑승 요약을 보내고, 그만둘 때 지웁니다. 참여하지 않으면 기록·센서 값은 어디로도 보내지 않습니다.

두 경우 모두 코드에서 접속 주소를 고정·검사하고 http(암호화 안 된 통신)는 막았습니다. 분석 SDK·광고 SDK 는 없습니다.
처음엔 인터넷 권한 없이 시스템 다운로드 관리자(DownloadManager)로 받는 방법을 검토했지만, 그 기능도 앱에 INTERNET 권한을 요구해서([공식 문서](https://developer.android.com/reference/android/app/DownloadManager), AOSP `DownloadProvider.insert`의 권한 검사) 쓸 수 없었습니다.

## 직접 빌드

```bash
# JDK 17, Android SDK (platforms;android-34, build-tools;34.0.0)
./gradlew :app:testGithubDebugUnitTest :app:assembleGithubDebug   # 플레이스토어판: :app:assemblePlayDebug
# 릴리스 서명: 저장소 밖 ~/.config/motion-cues/keystore.properties (storeFile, storePassword, keyAlias, keyPassword)
./gradlew :app:assembleGithubRelease   # 플레이스토어판: :app:bundlePlayRelease
```

외부 라이브러리 없이(androidx 도 없음) Kotlin 표준 라이브러리와 안드로이드 프레임워크만 씁니다.

### 화면 캡처 다시 만들기

캡처 도구 [Paparazzi](https://github.com/cashapp/paparazzi)(Apache-2.0)는 **테스트 전용**이고 `-Pscreenshots` 를 줄 때만 붙습니다(앱 APK·평소 테스트에는 들어가지 않음).

```bash
ANDROID_HOME=~/android-sdk ./gradlew -Pscreenshots -Pandroid.useAndroidX=true :app:recordPaparazziGithubDebug
# 결과: app/src/test/snapshots/images/*.png → docs/screenshots/ 로 복사
```
캡처 코드: [`app/src/screenshotTest`](app/src/screenshotTest/kotlin/io/github/manaofacsha/ridedots/shots/Screens.kt) — 홈 상태 8가지, 탭 4개, 온보딩 단계별, 확인 창 6종, 설문, 진단, 다크 모드, 글자 200%, 아이콘.
(`-Pscreenshots` 연결은 `app/build.gradle.kts` 맨 아래. v0.3.0 커밋에서 빠져 있던 것을 v0.3.1 에서 채웠습니다.)

## 점이 멈춘 것 같을 때 (v0.2.2)

- **정차·일정한 속도에서는 점이 거의 안 움직이는 게 정상**입니다(아이폰의 같은 기능도 마찬가지). v0.4.0 부터 이때도 **점은 옅어지지 않고 그대로 보이며**, 홈 화면에 '쉬는 중'으로만 표시합니다.
  '움직일 때만 보이기'가 켜져 있으면 30초 뒤 사라집니다.
- **점이 멈췄다면** 바로 앱의 **정보 탭 → 진단 → '진단 기록 공유'**를 눌러 보내 주세요(v0.6.2: 최근 30분의 화면 꺼짐/켜짐 시각, 센서·그리기 초당 횟수, 회복 동작이 텍스트로 들어 있습니다). 진단 화면에는 센서 수신 횟수/초, 마지막 수신 시각, 가속 크기, 점 이동량, 손 움직임 감지·숨김 상태, 붙어 있는 점 창 수가 나옵니다.
  **움직임 확인** 버튼을 누르고 폰을 흔들면 10초 동안 손 움직임 감지 없이 점이 따라 움직이는지 볼 수 있습니다.
- 센서 신호가 2.5초 넘게 끊기면 앱이 센서를 다시 켜고, 그동안 멈춘 점은 숨깁니다. 다시 켜도 안 되면 알림으로 알려 줍니다(연구 기록에 `sensor_stalls` 등으로 남음).

## 검증 상태 (v0.3.1)

- ✅ v0.3.1: 실사용 지적 3가지 수정(백그라운드 실행 설정, 안내 '이전', 확인 창 버튼 처짐). 홈 알림 카드 순서 테스트 추가, **전체 62개 통과**. 확인 창 6종·안내 5단계(이전 버튼 포함)·설정 탭 새 카드·배터리 상태별 홈을 렌더링 캡처로 확인(다크·글자 200% 포함). 이전 확인 창도 같은 도구로 렌더링해 버튼이 카드 아래 테두리에 붙는 것을 재현했습니다.
- ❌ v0.3.1 도 **실제 휴대폰에서는 확인하지 못했습니다**: 시스템 '허용' 창이 실제로 뜨는지(제조사별), 삼성 배터리 화면 바로가기, 제스처·예측형 뒤로 가기 동작은 기기에서 확인이 필요합니다.

- ✅ v0.3.2: '점이 좀만 움직여도 사라진다' 제보 대응 — 손 움직임 때 점을 숨기지 않고 제자리 유지, 판정은 1.0 rad/s 120 ms 연속, 자동 숨김·쉼은 손 움직임에 영향 안 받게. 손 기울이기·크게 흔들기·오래 만지작거리기 JVM 시뮬레이션 추가, **전체 68개 통과**(2시간 주행 포함). 근거: [docs/RESEARCH.md](docs/RESEARCH.md) 5D. **실제 폰에서는 아직 확인하지 못했습니다.**
- ✅ v0.3.0: 화면 구조·디자인 전면 개편(기능 로직은 그대로). 홈 상태·알림 카드 판단 로직 JVM 테스트 4개 추가, 기존 테스트 포함 전부 통과. 22장 렌더링 캡처로 브루탈리즘 일관성·글자 잘림(200%)·다크 모드 확인, 대비 16쌍 실측(최저 7.4:1).
- ❌ v0.3.0 화면도 **실제 휴대폰에서는 아직 확인하지 못했습니다**(TalkBack 낭독·권한 설정에서 돌아오기·타일 추가 창 등). 캡처는 layoutlib 렌더링입니다.

- ✅ v0.2.2: '시간이 지나면 점이 고정됨' 제보 대응 — 2시간 주행 JVM 시뮬레이션(정차·출발·커브·고속도로 진동·과속방지턱·화면 꺼짐/켜짐·센서 공백·타임스탬프 점프)과 센서 감시견 테스트 추가, **전체 57개 통과**. 2차 레드팀 결과: [docs/REDTEAM.md](docs/REDTEAM.md) 2차.

- ✅ 레드팀 점검(5개 관점) 결과와 조치: [docs/REDTEAM.md](docs/REDTEAM.md) — v0.1.0 의 **가로 화면 방향 반대** 결함 등 수정
- ✅ v0.2.1: 자동 업데이트 단위 테스트 13개(버전 비교·다운그레이드 금지·같은 버전 반복 방지, latest.json 파싱·잘못된 주소 거부, sha256 검증, 서명 비교) 추가 — 전체 48개 통과. 릴리스 후 고정 주소의 latest.json 을 curl 로 확인. **실기기에서 업데이트 설치 흐름은 아직 확인하지 못했습니다** (v0.2.2 가 나올 때 처음 실제로 동작합니다).
- ✅ JVM 단위 테스트 35개(방향 보정 — 세로/가로 90·270/세움/특이 자세 굴림, 긴 커브 뒤 쏠림 없음, 손 움직임 억제, 시간 기준 페이드, 프리셋, 무작위 블록 배정, CSV 열 이전) 통과
- ✅ 릴리스 APK 빌드·서명 검증(v0.1.0 과 같은 인증서 — 덮어 설치 가능), 권한 목록 확인, Android lint 오류 0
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
- **UI (v0.3.0)**: first-run onboarding (principle → overlay permission → notifications → background-run permission → QS tile, each skippable with recovery hints; v0.3.1 adds a visible Back button and gesture back = previous step) and 4 bottom tabs (Home / Settings / Research / Info), in a neo-brutalist style (3dp black borders, hard 5dp offset shadows, flat yellow/pink/sky/lime, dark mode with light borders). Plain Views, no new runtime dependencies. Screenshots above are layoutlib renders (Paparazzi, test-only). Design: [docs/UX.md](docs/UX.md), [docs/DESIGN.md](docs/DESIGN.md).
- **How**: linear-acceleration + gravity sensors → projection onto the horizontal plane relative to where the user is looking (works in any holding angle / screen rotation) → 2 Hz low-pass + gated slow bias removal + gyro-based hand-motion hold (dots stay visible; acceleration input is ignored while the phone is rotated by hand, v0.3.2) → dots displaced opposite to acceleration, drawn in two narrow edge windows.
- **Presets** (v0.2.0): default (recommended), video/games, reading, city bus, highway, highly susceptible, train/boat, plus custom. Rationale and evidence table: [docs/RESEARCH.md](docs/RESEARCH.md) §5B–5C. Red-team findings and fixes: [docs/REDTEAM.md](docs/REDTEAM.md).
- **Research mode (opt-in)**: per-ride summary (duration, acceleration stats, settings, preset) + post-ride survey (MISC 0–10, vehicle type), stored on-device only, exported as CSV via the share sheet. ON/OFF condition is assigned by the app in balanced random blocks. No location, no identifiers; nothing is uploaded. Self-experiment protocol: [docs/STUDY_PROTOCOL.md](docs/STUDY_PROTOCOL.md).
- **Background run** (v0.3.1): uses `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` to show the system "allow" dialog in one tap (falls back to the battery-optimization list, then App info). Sideloaded from GitHub, so Play's policy on this permission does not apply. Status card at the top of Settings, warning card on Home when not allowed, extra hint/deep link on Samsung. All dialogs are now one custom neo-brutalist dialog (Cancel left, OK right, 56dp buttons, stacked at large font scales).
- **In-app auto-update** (v0.2.1+): checks `releases/latest/download/latest.json` on app open and once a day (JobScheduler, unmetered network only by default, can be turned off; downloads via HttpURLConnection). The APK is installed via a PackageInstaller session only if its SHA-256 matches and its signing certificate equals the installed app's; no downgrades. On Android 12–16 self-updates are usually silent (`USER_ACTION_NOT_REQUIRED`) once "install unknown apps" is allowed for RideDots; otherwise a confirmation dialog appears. Installation is deferred while the dots are running. INTERNET permission is used for this only (DownloadManager also requires it). Users of v0.1.0/v0.2.0 must install v0.2.1 manually once.
- **Evidence**: small-sample studies only; see [docs/RESEARCH.md](docs/RESEARCH.md) (Korean, with sources and evidence ratings).
- **Diagnostics** (v0.2.2): a sensor watchdog re-registers sensors after 2.5 s without samples (and hides stale dots); a diagnostics screen shows live sensor rates, dot offset, hand-guard/auto-hide state and attached overlay windows; dots dim to ~50% ("resting") when the vehicle is calm.
- **Disclaimer**: not a medical device; no guaranteed effect. Not tested on real devices yet (as of v0.3.0) — only JVM unit tests/simulations, lint and build verification.
- License: Apache-2.0.

## CI (예시)

GitHub Actions 예시는 [docs/ci/build.yml.example](docs/ci/build.yml.example) 에 있습니다. 사용하려면 `.github/workflows/build.yml` 로 복사하세요.
(저장소를 만든 토큰에 workflow 권한이 없어 예시로만 두었습니다.)
