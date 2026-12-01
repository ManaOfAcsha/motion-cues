# 멀미 연구들은 무엇을 수집했나 — 문헌 데이터 지도

> 매드캣 전략팀(연구) 정리 · 2026-12-01. 회장 질문: "시중에 나온 논문들이 주로 어떤 데이터를 수집하고 활용했는지".
> 웹 검색으로 서지(저자·연도·저널·DOI 또는 공식 페이지)를 확인했습니다. 대부분 **초록·저장소 페이지 기준**이며 전문 PDF를 끝까지 확인하지 못한 세부(표본 수, 문항, 주기)는 **[미확인]** 으로 남겼습니다. 숫자를 지어내지 않았습니다.
> 효과 근거는 [RESEARCH.md](RESEARCH.md)·[EFFICACY.md](EFFICACY.md), 수집 설계는 [DATA_PLAN.md](DATA_PLAN.md), 법 검토는 [LEGAL_CHECK.md](LEGAL_CHECK.md).

**표 읽는 법** — 폰 수집: ◎ 앱만으로 쉽게(인터넷 외 권한 불필요) · ○ 가능하나 사용자 입력·부담 있음 · △ 외부 장비나 위치 권한 필요/정확도 낮음 · ✕ 불가. 연구 가치: 상·중·하(우리 앱 연구 질문 "점이 언제 누구에게 도움이 되나" 기준).

## 한눈에 — 논문들이 가장 많이 모은 데이터 상위 7
1. **증상 점수**(MISC·FMS 같은 단일 점수를 1분·30초마다, 또는 SSQ·MSAQ 전후) — 거의 모든 실험
2. **평소 멀미 민감도**(MSSQ-short) — 개인차 보정의 표준
3. **나이·성별** — 대규모 조사 모두
4. **시야·과제**(앞을 볼 수 있나, 읽기·영상, 화면 위치) — 차량 연구의 핵심 변수
5. **좌석·진행 방향**(앞/뒤 좌석, 앞/뒤 보기)
6. **차량 운동**(가속도, 0.1~0.5 Hz 저주파, MSDV) — 실차·시뮬레이터
7. **편두통·전정질환 병력** — 민감도의 강한 예측 인자

생리 신호(심박·피부전도)는 실험실 연구에서 많이 쓰지만 **개인 예측에는 신뢰도가 낮다**는 결과가 있고(#24), 폰으로는 어렵습니다.

---

## 1. 개인 특성

| # | 논문 | 표본·환경 | 수집 항목 | 주요 발견 |
|---|---|---|---|---|
| 1 | Schmidt, Kuiper, Wolter, Diels, Bos (2020) *An international survey on the incidence and modulating factors of carsickness.* Transportation Research Part F 71:76–87. DOI [10.1016/j.trf.2020.03.012](https://doi.org/10.1016/j.trf.2020.03.012) | N=4,479, 5개국(브라질·중국·독일·영국·미국) 온라인 설문 | 성별, 나이, 국가, 동승자로서 멀미(최근 5년·어릴 때), 유발 요인(운전 방식·시각 활동·공기). 정확한 문항 [미확인] | 동승 중 멀미 경험 46%(어릴 때 포함 59%). 중국 최고·독일 최저. 남성·고령일수록 낮음. 운전 방식·화면 보기·나쁜 공기가 주 요인 |
| 2 | Golding (2006) *Predicting individual differences in motion sickness susceptibility by questionnaire.* Personality and Individual Differences 41(2):237–248. DOI [10.1016/j.paid.2006.01.012](https://doi.org/10.1016/j.paid.2006.01.012) | 규준 n=257 | MSSQ-short (9가지 탈것 × 어릴 때·최근 10년) | α=0.87, 재검사 r≈0.9, 규준 평균 12.9(SD 9.9) |
| 3 | Lamb & Kwok (2015) *MSSQ-Short norms may underestimate highly susceptible individuals.* Human Factors 57(4):622–633. DOI [미확인] · [WSU](https://researchers.westernsydney.edu.au/en/publications/mssq-short-norms-may-underestimate-highly-susceptible-individuals/) | N=1,711, 뉴질랜드·호주 일반인(나이·성별 대략 인구 맞춤) | MSSQ-short, 나이, 성별 | 원 규준은 민감한 사람을 과소 대표(0.52 SD). 자기선택 편향 가능성 인정 |
| 4 | Paillard, Quarck, Paolino 외 (2013) *Motion sickness susceptibility in healthy subjects and vestibular patients: effects of gender, age and trait-anxiety.* J Vestibular Research 23(4–5):203–209. DOI [10.3233/VES-130501](https://doi.org/10.3233/VES-130501) | 건강인 167, 만성 전정 환자 94 (20~92세) | MSSQ, 특성불안(STAI), 성별, 나이, 전정 진단 | 전정 기능 상실 18.8 < 건강인 36.4 < 상실 없는 환자 59.0. 여성↑, 나이↓ |
| 5 | Murdin, Chamberlain, Cheema 외 (2015) *Motion sickness in migraine and vestibular disorders.* JNNP 86(5):585–587. PMID 25118205 · [PMC4413807](https://pmc.ncbi.nlm.nih.gov/articles/PMC4413807) | 전정편두통·편두통·양측 전정 상실·전정신경염·대조군 (군별 N [미확인]) | MSSQ(발병 전후), 진단 | 편두통·전정편두통은 민감도↑(비슷한 정도), 양측 전정 상실은↓ |
| 6 | Hromatka 외 (2015) *Genetic variants associated with motion sickness…* Human Molecular Genetics. DOI [10.1093/hmg/ddv028](https://doi.org/10.1093/hmg/ddv028) | 23andMe 고객 8만 명 이상, 온라인 자가 보고 + 유전형 | 차멀미 빈도(자가 보고), 성별, 나이, 동반 증상(편두통·현기증·입덧·수술 후 구역) | 35개 유전 위치. 여성에서 더 강한 효과 다수 |
| 7 | Golding, Rafiq, Keshavarz (2021) *Predicting individual susceptibility to visually induced motion sickness by questionnaire.* Frontiers in Virtual Reality. DOI [10.3389/frvir.2021.576871](https://doi.org/10.3389/frvir.2021.576871) | N=30, 실험실 360° 회전 영상 최대 10분 | 사전: VIMSSQ(6문항)·MSSQ-short·편두통·실신 경험 / 중: **1분마다** 1~6점 / 회복: 1·2·3·4·5·10·15·30분 / 후: SSQ | VIMSSQ 단독 설명력 34%, MSSQ·편두통 등 더하면 56% |
| 8 | Stanney, Fidopiastis, Foster (2020) *Virtual reality is sexist: but it does not have to be.* Frontiers in Robotics and AI 7:4. DOI [10.3389/frobt.2020.00004](https://doi.org/10.3389/frobt.2020.00004) | VR 롤러코스터 20분, 남녀 (N [미확인]) | 성별, 동공간 거리(IPD) 적합, 멀미 이력, 노출 후 1시간 회복 | 성차의 주 원인은 헤드셋 IPD 부적합 |

**항목별 평가**

| 항목 | 폰 수집 | 연구 가치 | 메모 |
|---|---|---|---|
| MSSQ-short (18칸, 1~2분) | ○ 한 번 입력 | **상** | 개인차 보정의 국제 표준. 규준과 비교 가능 |
| 나이(10년 단위)·성별 | ◎ | 상 | 모든 대규모 조사에 있음. 정확한 생년은 불필요 |
| 편두통·전정질환 진단 여부 | ○ (민감정보) | 상 | 강한 예측 인자. **별도 동의** |
| 평소 멀미 빈도(차 탈 때) | ◎ 1문항 | 중 | MSSQ 대신 쓸 수 있는 간이 지표 |
| 불안 성향, 유전 | ✕/불필요 | 하 | 부담 대비 가치 낮음, 민감 |

## 2. 증상 척도

| # | 논문 | 무엇 | 메모 |
|---|---|---|---|
| 9 | Kennedy, Lane, Berbaum, Lilienthal (1993) *Simulator Sickness Questionnaire.* Int J Aviation Psychology 3(3):203–220. DOI [10.1207/s15327108ijap0303_3](https://doi.org/10.1207/s15327108ijap0303_3) | **SSQ**: 16증상 0~3점, 노출 **전후** 1회씩. 하위척도 구역(N)·눈(O)·방향감각(D) [가중치 원문 미확인] | VR·시뮬레이터 표준. 16문항이라 탑승 후 30초 안에는 불가 |
| 10 | Gianaros, Muth, Mordkoff, Levine, Stern (2001) *A questionnaire for the assessment of the multiple dimensions of motion sickness.* Aviat Space Environ Med 72(2):115–119. PMID 11211039 · [PMC2910410](https://pmc.ncbi.nlm.nih.gov/articles/PMC2910410) | **MSAQ**: 16문항 1~9점, 위장·중추·말초·졸림(sopite) 4차원, 사후 1회. 검증 n=21(회전 드럼), 개발 n=67·747·310. 3시간 금식·카페인 금지 통제 | 졸림(sopite)까지 잡음. 길다 |
| 11 | Keshavarz & Hecht (2011) *Validating an efficient method to quantify motion sickness.* Human Factors 53(4):415–426. DOI [10.1177/0018720811403736](https://doi.org/10.1177/0018720811403736) | **FMS**: 0~20 단일 점수를 **1분마다** 말로 | SSQ 총점과 r=.785. 증상 종류 구분 못함 |
| 12 | Bos, MacKinnon, Patterson (2005) *Motion sickness symptoms in a ship motion simulator: effects of inside, outside, and no view.* Aviat Space Environ Med 76:1111–1118 · [VU](https://research.vu.nl/en/publications/motion-sickness-symptoms-in-a-ship-motion-simulator-effects-of-in/) | **MISC** 0~10 (주기 [미확인]), N=24, 30분 | 안쪽 보기 > 바깥 보기 > 눈가림 순으로 멀미. 처음 5~10분은 눈가림도 안쪽 보기만큼 |
| 13 | Reuten, Nooij, Bos, Smeets (2021) *How feelings of unpleasantness develop during the progression of motion sickness symptoms.* Exp Brain Res 239:3615–3624. DOI [10.1007/s00221-021-06226-1](https://doi.org/10.1007/s00221-021-06226-1) | 실험 7개 재분석(FMS 3, MISC 4) | 증상은 정해진 순서로 진행. '불쾌감'보다 '증상'을 묻는 MISC가 덜 모호 |
| 14 | de Winkel, Irmak, Kotian, Pool, Happee (2022) *Relating individual motion sickness levels to subjective discomfort ratings.* Exp Brain Res 240(4):1231–1240. DOI [10.1007/s00221-022-06334-6](https://doi.org/10.1007/s00221-022-06334-6) | MISC **30초마다**, 0.3 Hz 앞뒤 운동 1~2.5 m/s², MISC 6에서 중단. n=15·17 | 불쾌감이 MISC와 단조 증가(거듭제곱 1.206) → MISC 사용 지지 |

**척도 비교 (우리 앱 관점)**

| 척도 | 문항·시점 | 장점 | 단점 | 폰 | 가치 |
|---|---|---|---|---|---|
| **MISC 0~10** | 1문항, 중간 30초~1분마다 또는 사후 | 빠름, 증상 단계로 정의(6=메스꺼움 시작), 차량 연구에서 흔함 | 순서 척도, 사후 회상은 부정확 | ◎ (이미 앱에 있음) | **상** |
| FMS 0~20 | 1문항, 1분마다 | 아주 빠름, SSQ와 상관 | 증상 종류 정보 없음 | ◎ | 중 |
| SSQ | 16문항, 전후 | VR·시뮬레이터 비교 가능 | 길다, 사전 측정 필요 | ○ (부담 큼) | 중(가끔만) |
| MSAQ | 16문항, 사후 | 졸림·말초 증상까지 | 길다 | ○ (부담 큼) | 하~중 |
| MSSQ-short | 18칸, 평생 1회 | 개인차 | 성향 척도(증상 아님) | ○ | 상 |

탑승 **중** 1분 단위 측정은 실험의 정석이지만, 앱 사용자에게 매분 묻는 것은 화면 보기를 방해합니다. → 사후 MISC(최고·현재) + **선택형 '지금 멀미' 한 번 탭**(알림 버튼)이 현실적입니다([DATA_PLAN.md](DATA_PLAN.md)).

## 3. 상황 (좌석·방향·과제·시선·창밖·환기·식사·수면)

| # | 논문 | 표본·환경 | 수집 항목 | 주요 발견 |
|---|---|---|---|---|
| 15 | Turner & Griffin (1999) *Motion sickness in public road transport: passenger behaviour and susceptibility.* Ergonomics 42(3):444–461. DOI [10.1080/001401399185586](https://doi.org/10.1080/001401399185586) | 장거리 버스 승객 **N=3,256** 현장 설문 | 나이, 여행 경험, 앞길 시야, 불편·메스꺼움·구토 (좌석·활동 문항 [미확인]) | 불편 28.4%, 메스꺼움 12.8%, 구토 1.7%. 앞이 안 보이면 34.6% vs 잘 보이면 12.7% |
| 16 | Griffin & Newman (2004) *Visual field effects on motion sickness in cars.* Aviat Space Environ Med 75(9):739–748. PMID 15460624 | 승용차, 시야 조건(눈가림·앞 보기·옆 보기) (N [미확인]) | 멀미 점수, 수평 가속도 | 앞을 보면 멀미↓, 앞이 안 보이면 눈가림과 비슷 |
| 17 | Kuiper, Bos, Diels (2018) *Looking forward: In-vehicle auxiliary display positioning affects carsickness.* Applied Ergonomics 68:169–175. DOI [10.1016/j.apergo.2017.11.002](https://doi.org/10.1016/j.apergo.2017.11.002) | N=18, 조수석, 15분 슬라롬 × 2 | **MISC 1분마다**, 화면 위치, 시각 탐색 과제 | 앞유리 높이 화면 < 글로브박스 높이 화면 |
| 18 | Salter, Diels, Herriotts, Kanarachos, Thake (2019) *Motion sickness in automated vehicles with forward and rearward facing seating orientations.* Applied Ergonomics 78:54–61. PMID 31046959 | 무작위 교차, 앞 보기 vs 뒤 보기 (N [미확인]) | 좌석 방향, 멀미 | 뒤 보기에서 유의하게 높음 |
| 19 | Isu, Hasegawa, Takeuchi, Morimoto (2014) *Quantitative analysis of time-course development of motion sickness caused by in-vehicle video watching.* Displays 35(2):90–97 · [dblp](https://dblp1.uni-trier.de/rec/journals/displays/IsuHTM14.html) | [미확인] | 차 안 영상 시청, 시간 경과 (세부 [미확인]) | [미확인] |
| 20 | Sivak & Schoettle (2015) *Motion sickness in self-driving vehicles.* UMTRI-2015-12 · [초록](https://public.websites.umich.edu/~umtriswt/PDF/UMTRI-2015-12_Abstract_English.pdf) | 6개국 성인 3,200명+ 온라인 | 자율주행차에서 할 활동, 멀미 빈도 | 미국 성인 1/3 이상이 읽기·문자·영상 의향. 6~10%가 자주·심하게 멀미할 것으로 추정 |
| — | Lawther & Griffin (1988) Ergonomics 31(10) · [Southampton](https://eprints.soton.ac.uk/410882/) (배) | 승객 **20,029명**, 항해 114회, 운동 기록 370시간 | 불편·구토, 멀미약, 음주, 배 여행 빈도, 나이, 성별 (자매 논문 ASEM 59(5):399–406) | 대규모 현장 연구의 원형 |

**항목별 평가**

| 항목 | 폰 수집 | 연구 가치 | 메모 |
|---|---|---|---|
| 탈것 종류 | ◎ (이미 있음) | 상 | |
| 앞/뒤 좌석, 진행 방향(앞·뒤·옆 보기) | ◎ 1문항 | **상** | #15·#18 강한 효과 |
| 화면으로 한 일(읽기·영상·게임) | ◎ (이미 있음, 게임 추가 권장) | 상 | #20·#1 |
| 창밖·앞길을 봤나 | ◎ 1문항 | **상** | 가장 일관된 효과(#12·#15·#16) |
| 폰을 든 높이(무릎/가슴/눈높이) | ○ 1문항 (또는 기울기 센서로 추정 ◎) | 중~상 | #17. 중력 센서로 폰 각도 요약 가능(권한 불필요) |
| 환기·공기 | ○ 1문항 | 중 | #1에서 주요 요인 |
| 식사 후 시간·공복 | ○ 1문항 | 하~중 | 실험 통제 변수로만 쓰임(#10) |
| 지난밤 수면 | ○ 1문항 | 하~중 | 직접 근거 [미확인] |
| 멀미약 복용 | ○ 1문항 | 중 | 배 연구(Lawther & Griffin)에서 수집. 효과 혼입 변수 |
| 탑승 시간대·길이 | ◎ 자동 | 중 | 시간 단위로 뭉개 수집 |

## 4. 차량 운동

| # | 논문 | 무엇 | 발견 |
|---|---|---|---|
| 21 | Doi, Fujisawa, Wada (2018) *Analysis of driver's head tilt using a mathematical model of motion sickness.* Int J Industrial Ergonomics 63:89–97. DOI [10.1016/j.ergon.2016.11.003](https://doi.org/10.1016/j.ergon.2016.11.003) · 자매 논문 Wada 외 (2016) Ergonomics 59(8):1050–1059, PMID 26481809 | 머리 움직임 → 6자유도 주관적 수직 충돌 모델. 슬라롬 주행 (N [미확인]) | 커브 안쪽으로 머리를 기울이면 멀미↓, 눈 뜨면 감은 것보다↓ |
| — | Griffin & Newman (2004) Proc IMechE D 218:1231. DOI [10.1243/0954407042580093](https://doi.org/10.1243/0954407042580093) | 승용차 운동 측정 | 차 멀미 노출은 0.1~0.5 Hz 좌우·앞뒤에서 가장 큼. 운전자 차이 > 차량 차이 ([EFFICACY.md](EFFICACY.md) 인용) |
| — | Turner & Griffin (1999) Ergonomics 42(12). DOI [10.1080/001401399184730](https://doi.org/10.1080/001401399184730) | 버스 운전자·노선·차량별 운동 | 0.5 Hz 미만 좌우 노출↑ → 메스꺼움↑ |
| — | Irmak, Pool, Happee (2021) Exp Brain Res 239:515. DOI [10.1007/s00221-020-05986-6](https://doi.org/10.1007/s00221-020-05986-6) | 개인별 모델 파라미터 | 이전 세션 개인 파라미터로 예측하면 오차 23% vs 집단 모델 47% |
| — | **ISO 2631-1:1997** | 멀미 대역 **0.1~0.5 Hz**, MSDV = √∫a_w²dt (m/s^1.5), 구토율 ≈ MSDV/3 % (수직축·혼합 집단 기준) | 수직축만 지침. 차는 수평이 중요. TNO는 가중 최대점이 0.17이 아닌 0.23 Hz라고 보고 ([TNO](https://publications.tno.nl/publication/34645611/uTQT32eq/bos-2024-advancing.pdf)) |

| 항목 | 폰 수집 | 연구 가치 | 메모 |
|---|---|---|---|
| 수평 가속도 요약(평균·p95, 이미 있음) | ◎ | 중 | |
| **0.1~0.5 Hz 대역 수평 MSDV**(앞뒤·좌우 분리) | ◎ 기기 안 계산, 숫자 몇 개만 전송 | **상** | 노출량 보정 없이 점 효과 비교는 왜곡됨 |
| 0.1 Hz 미만 에너지 | ◎ | 중 | #16·Griffin & Newman 2004 |
| 경로 유형(도심·고속·산길) | GPS 없이: ○ 사용자 선택 / 가속 패턴으로 추정 △ | 중 | 위치 권한은 쓰지 않음 |
| 원시 가속도 시계열 | ◎ 기술적으로 가능 | 중 | **보내지 않음**(용량·재식별 위험·출퇴근 경로 추정 가능) |

## 5. 생리 신호

| # | 논문 | 표본 | 수집 | 발견 |
|---|---|---|---|---|
| 22 | Gavgani, Nesbitt, Blackmore, Nalivaiko (2017) *Profiling subjective symptoms and autonomic changes associated with cybersickness.* Autonomic Neuroscience 203:41–50. DOI [10.1016/j.autneu.2016.12.004](https://doi.org/10.1016/j.autneu.2016.12.004) | N=14, VR 롤러코스터 15분 × 3일 | 심박, 호흡, 피부전도(손가락·이마), 중간 메스꺼움 점수, MSAQ 전후 | 이마 피부전도 변화가 메스꺼움과 가장 잘 맞음 |
| 23 | Dennison, Wisti, D'Zmura (2016) *Use of physiological signals to predict cybersickness.* Displays 44:42–52. DOI [10.1016/j.displa.2016.07.002](https://doi.org/10.1016/j.displa.2016.07.002) | N [미확인] | 심전도, 위전도, 눈 움직임·깜빡임, 호흡, 피부전도 | 위 서파·깜빡임·호흡 변화가 심한 정도와 관련 |
| 24 | Smyth, Birrell, Woodman, Jennings (2021) *Exploring the utility of EDA and skin temperature as individual physiological correlates of motion sickness.* Applied Ergonomics 92:103315. DOI [10.1016/j.apergo.2020.103315](https://doi.org/10.1016/j.apergo.2020.103315) | 40명, 61세션, 1,603분, 시뮬레이터 + 실도로 | 실시간 주관 점수, 피부전도, 피부 온도 | 집단 수준에선 관련 있지만 **개인 예측에는 전혀 믿을 수 없음** |

| 항목 | 폰 수집 | 연구 가치 | 메모 |
|---|---|---|---|
| 심박(카메라 PPG) | △ 손가락을 카메라에 대야 함, **카메라 권한** 필요 | 하 | 정지 상태 성인에선 r≥.90 ([JMIR Cardio 2018](https://pmc.ncbi.nlm.nih.gov/articles/PMC6834218)) 이지만 **달리는 차 안 검증 없음** |
| HRV | △ 위와 같음, 움직임에 더 취약 | 하 | |
| 피부전도 | ✕ 외부 전극 필요 | 하 | #24 개인 예측 불가 |
| 스마트워치 심박(Health Connect) | △ 별도 권한·기기 | 중 | 2단계 이후 검토 대상, 민감정보 |

→ **생리 신호는 수집하지 않는 것을 권장**합니다.

## 6. 개입 효과·사용성·지속 사용

| # | 논문 | 무엇 | 발견 |
|---|---|---|---|
| 25 | Karjanto, Yusof, Wang, Terken, Delbressine, Rauterberg (2018) *The effect of peripheral visual feedforward system…* Transportation Research Part F 58:678–692. DOI [10.1016/j.trf.2018.06.046](https://doi.org/10.1016/j.trf.2018.06.046) | 차량 행동을 미리 보여주는 주변시 단서 — RideDots와 가장 가까운 선행 연구 | 상황 인식↑, 멀미↓, 정신 부하 증가 없음 |
| 26 | de Winkel, Pretto, Nooij, Cohen, Bülthoff (2021) *Efficacy of augmented visual environments for reducing sickness in autonomous vehicles.* Applied Ergonomics 90:103282. DOI [10.1016/j.apergo.2020.103282](https://doi.org/10.1016/j.apergo.2020.103282) | 뒤 보기 승객, VR 헤드셋 보강 시각 | 일반 시야와 차이 없음(천장 효과·작은 표본 추정) |
| 27 | Brooke (1996) *SUS: a "quick and dirty" usability scale.* In *Usability Evaluation in Industry* (Taylor & Francis) | **SUS** 10문항 5점, 0~100. 68 ≈ 평균(Bangor 외 2008, 재인용) | 1~2분, 평생 1~2회면 충분 |
| 28 | Baumel, Muench, Edan, Kane (2019) *Objective user engagement with mental health apps.* JMIR 21(9):e14567 · [PMC6785720](https://pmc.ncbi.nlm.nih.gov/articles/PMC6785720) | 정신건강 앱 93개 사용 데이터 | 15일 유지율 중앙값 3.9%, 30일 3.3% — 앱 연구는 **이탈이 기본값** |

- **멀미 앱의 사용성·지속 사용률을 발표한 논문은 찾지 못했습니다.** 많은 사용자의 차멀미를 앱으로 모은 발표 연구도 찾지 못했습니다(가장 가까운 예: 겨울 연구선 승객 63명 종이 일지 + 15명 앱 기록, [PMC12138477](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC12138477/)). → RideDots 데이터는 이 빈칸을 채울 수 있습니다.

| 항목 | 폰 수집 | 연구 가치 |
|---|---|---|
| 점 켬/숨김 조건(무작위, 이미 있음) | ◎ | **상** (인과 추론의 핵심) |
| 점 설정·프리셋 | ◎ | 중 |
| 사용 횟수·간격·마지막 사용(지속 사용률) | ◎ 탑승 요약에서 자동 계산 | 상 (선행 데이터 없음) |
| SUS 1회 | ○ | 중 |
| "다음에도 쓰겠다" 1문항 | ◎ | 중 |

## 7. 습관화 (반복 노출)

- Gavgani 외 (2017, #22): 3일 연속 VR에서 사후 증상 1.6 → 1.2(p<0.001), 견딘 시간 7.0 → 12.0분.
- Lackner (2014) *Motion sickness: more than nausea and vomiting.* Exp Brain Res 232(8):2493–2510. DOI [10.1007/s00221-014-4008-8](https://doi.org/10.1007/s00221-014-4008-8) — 대부분 반복 노출에 적응하지만 일부는 오히려 민감해짐. 민감도·적응 속도·증상 소멸 시간이 핵심 개인차. 졸림(sopite)·땀·두통도 증상.
- Irmak, de Winkel, Pool, Bülthoff, Happee (2021) Exp Brain Res 239(6):1727–1745 · [PMC8006642](https://pmc.ncbi.nlm.nih.gov/articles/PMC8006642/) — N=23, 주관적 수직 시간상수와 멀미 r=0.74. 습관화 자체는 다루지 않음.
- **공백**: 실제 도로에서 같은 사람이 반복 탑승할 때의 습관화를 다룬 동료심사 연구는 찾지 못했습니다.

| 항목 | 폰 수집 | 연구 가치 |
|---|---|---|
| 같은 참여 번호의 탑승 순번·간격·MISC 추이 | ◎ 자동(가명 ID로 연결) | **상** — 점 효과와 습관화를 분리하려면 필수 |

## 8. 우리 앱에 주는 결론
- **바로 모을 수 있고 가치 큰 것**: MISC(최고·현재) · 탈것 · 화면 활동 · 좌석·방향 · 창밖 보기 · 점 조건(무작위) · 0.1~0.5 Hz 수평 MSDV · 탑승 순번(습관화) · 나이대·성별 · MSSQ-short
- **조심해서(별도 동의)**: 편두통·전정질환 여부
- **모으지 않을 것**: 생리 신호, 위치·경로, 원시 센서 시계열, 정확한 시각
- **우리만의 기여 가능성**: (1) 실제 도로 반복 탑승의 습관화, (2) 무작위 점 켬/숨김 + 노출량(MSDV) 보정, (3) 멀미 앱 사용 지속률 — 셋 다 발표된 선행 데이터가 드뭅니다.

## 확인 못한 것 (다음에 볼 것)
- Paillard 2018 편두통 연구는 찾지 못함(2013 논문으로 대체). Lamb & Kwok 2015 DOI, SSQ 하위척도 가중치 원문, MSSQ-short 미경험 보정식 원문, #19 Isu 2014 세부, #16·#18·#21·#23 표본 수.
