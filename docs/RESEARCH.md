# RideDots (motion-cues) — 배경 조사 (RESEARCH)

> 작성일: 2026-12-01 (v0.2.0 에서 5A~5C 추가) · 웹 검색 기반 조사. 각 항목에 출처 URL, 근거 강도(강/중/약), 한계를 적었다.
> 서지 정보(저자·연도·제목·학술지)는 Crossref/Semantic Scholar/출판사 페이지에서 확인된 것만 적었고, 확인하지 못한 내용은 "확인 못함"으로 표시했다.
> 이 문서는 의학적 조언이 아니다.

## 요약 (5줄)

1. Apple은 2024-05-15 iOS 18 / iPadOS 18용 "Vehicle Motion Cues"를 발표했다. 화면 가장자리의 애니메이션 점이 차량 움직임 변화를 나타내며, 자동으로 켜지거나 제어센터에서 켤 수 있다.
2. 안드로이드에는 KineStop(2018~), MotionEase, F-Droid의 GPL "Vehicle Motion Cues"가 이미 있다. Google도 2026년 Android 17에서 "Motion Assist"(가장자리 점)를 배포하기 시작했다.
3. 이론적 근거는 감각 충돌 이론(Reason & Brand 1975; Oman 1990)이다. 실험 근거는 대부분 N=10~25 규모의 소규모 연구다(Bubble Margin N=10, Karjanto PVFS 등).
4. 리뷰(Emond 등, 2023, *Ergonomics*)에 따르면 시각 단서는 "특정 차량 내 구성에서" 멀미를 줄일 수 있고, 중심시보다 **주변시**에 제시할 때 더 효과적이었다.
5. 우리 앱은 가장자리 배치, 낮은 지연, 관성(가속 반대 방향) 이동을 기본값으로 삼는다. 다만 효과 증거가 약하므로 MISC/MSSQ-Short를 쓰는 대조 연구 설계를 갖춘 "연구용 도구"로 두어야 한다.

---

## 1. Apple iOS 18 Vehicle Motion Cues

**공식 발표**: Apple Newsroom, "Apple announces new accessibility features, including Eye Tracking", 2024-05-15.
- https://www.apple.com/hk/en/newsroom/2024/05/apple-announces-new-accessibility-features-including-eye-tracking/ (지역 미러. 미국판 URL은 `apple.com/newsroom/2024/05/...` 형식으로 보이지만 직접 열어 확인하지는 못함)

**보도자료에서 확인된 내용** (근거 강도: **강**. 1차 출처)
- "Vehicle Motion Cues is a new experience for iPhone and iPad that can help reduce motion sickness"
- "animated dots on the edges of the screen represent changes in vehicle motion"
- 기기 내장 센서로 사용자가 움직이는 차량 안에 있는지를 인식한다.
- "can be set to show automatically on iPhone, or can be turned on and off in Control Center"
- Apple은 "research"를 근거로 멀미가 보는 것과 느끼는 것 사이의 감각 충돌에서 온다고 설명한다. 다만 Apple이 이 기능을 검증한 논문은 **확인 못함**.

**설정 경로·동작 세부** (근거 강도: **중**. 2차 보도)
- 설정 → 손쉬운 사용 → 동작 → "차량 모션 신호 보기"에서 켬/자동 중 선택하고, 제어센터에 추가할 수 있다. 출처: MacRumors https://www.macrumors.com/how-to/prevent-motion-sickness-vehicle-cues-ios/ , 9to5Mac https://9to5mac.com/2024/07/05/ios-18-iphone-motion-sickness-feature
- 이동 방향: 9to5Mac 요약에 따르면 "차가 좌회전하면 점이 오른쪽으로 움직인다". PopSci는 전진 중 점이 창밖 물체처럼 글 옆을 "지나가고", 후진 때는 반대로 움직인다고 설명한다. https://www.popsci.com/diy/vehicle-motion-cues-iphone-carsickness/
  - 정리하면 점은 **차량 가속의 반대 방향**(관성 방향)으로 움직여 외부 풍경이 보이는 방식을 흉내 낸다. 다만 Apple 공식 문서에는 "반대 방향"이라는 표현이 없고, 이는 보도와 시연에서 추론한 것이다(근거 강도: 중).
- 점 개수·크기·필터 상수·지연 같은 내부 구현: **확인 못함**.

**독립 평가**: Rethnam & Zulkifli (2026), "Assessing the Effectiveness of iOS Motion Cueing Technologies in Autonomous Vehicles", *Progress in Engineering Application and Technology* 7(1):439–447, DOI 10.30880/peat.2026.07.01.051.
- 말레이시아 UTHM 캠퍼스의 실제 도로에서 30~35 km/h로 주행했고, 참가자는 iPad로 과제를 수행했다. **N=12(조건별 6명, 피험자 간 설계)**이며, MSAQ 평균은 3.5에서 1.5로 낮아졌다고 보고했다.
- 한계: 표본이 매우 작다. 무작위 배정 여부는 확인 못했다. 보고된 t-검정은 df=191로 문항 단위 반복을 피험자 수처럼 다룬 것으로 보인다(유사 반복, pseudo-replication 의심). 맹검도 없다. 근거 강도: **약**.
- https://periodical.uthm.edu.my/index.php/peat/article/download/22809/7171/138288

## 2. 안드로이드 유사 앱·기능

| 이름 | 출처 | 기능 요약 | 근거 강도 / 한계 |
|---|---|---|---|
| **KineStop: Car sickness aid** (`com.urbandroid.kinestop`) | Play: https://play.google.com/store/apps/details?id=com.urbandroid.kinestop · AlternativeTo: https://alternativeto.net/software/kinestop-car-sickness-aid/about/ · Android Authority: https://www.androidauthority.com/google-motion-cues-feature-demo-3507554/ | 2018년 출시, 무료. 반투명 점과 수평선을 "다른 앱 위에 표시" 권한으로 화면 전체에 겹쳐 그리고, 차량 움직임에 따라 점이 움직인다. Android 7.0 이상, 빠른 설정 타일 지원. 상태바·잠금화면 위에 그리려면 접근성 서비스를 쓸 수 있다고 함. | 중(2차 보도·스토어 미러). Play 페이지 본문은 직접 읽지 못함. 설치 수는 출처마다 10만~90만으로 엇갈림. 효과 검증 연구는 확인 못함. |
| **MotionEase – Car Sickness Aid** (`com.panshen.motioncure`) | Play: https://play.google.com/store/apps/details?id=com.panshen.motioncure · AppGoblin: https://appgoblin.info/apps/com.panshen.motioncure | 화면 가장자리에 점을 표시해 멀미를 줄인다는 앱. 2024-06 출시, 인앱 결제, 광고 없음(집계 사이트 기준). | 약(제3자 집계 추정치). 개발사명·세부 기능은 Play 본문으로 확인 못함. 효과 연구는 확인 못함. |
| **Vehicle Motion Cues** (F-Droid, `dev.davidv.motionsickness`) | https://f-droid.org/en/packages/dev.davidv.motionsickness/ · IzzyOnDroid: https://apt.izzysoft.de/fdroid/index/apk/dev.davidv.motionsickness?repo=main | **오픈소스(GPL-3.0-only)**, 작성자 David Ventura. 다른 앱 위에 떠다니는 점을 그린다. Android 8.0 이상. 권한은 오버레이, 알림, 200 Hz 초과 센서 샘플링, specialUse 포그라운드 서비스. 버전 0.0.3(2026-04). | 중(저장소 메타데이터). 우리 앱과 가장 직접적으로 겹치는 OSS 선행 사례이므로 코드·라이선스 호환성을 검토해야 한다. |
| **Google Motion Assist** (구 "Motion Cues", OS 기능) | Android Authority: https://www.androidauthority.com/google-motion-assist-android-17-3624642/ , https://www.androidauthority.com/android-17-motion-assist-wide-rollout-3711124/ · 9to5Google: https://9to5google.com/2024/12/11/google-preparing-motion-cues-for-android/ · MobileSyrup: https://mobilesyrup.com/2026/08/26/motion-assist-by-google-rolling-out/ | 가속도계와 자이로로 가장자리 점을 움직인다. 점의 색·모양·불투명도를 조절할 수 있다. Google Play 서비스로 배포되고, 모든 시스템 화면 위에 그리려면 Android 17이 필요하다. 2026-08 말부터 일부 Pixel에 배포되기 시작했다. | 중(언론, APK 분석). Google 공식 발표문은 확인 못함. 지원 기기 범위도 보도마다 다르다. |

기타 "멀미 오버레이" 앱으로 iOS 앱 https://apps.apple.com/app/id6745721045 가 검색됐지만 내용은 확인 못함.

## 3. 자동차·산업 사례

- **Citroën SEETROËN / Boarding Ring (Boarding Glasses)**: 렌즈 없는 안경테에 4개의 링이 있고, 링 안의 액체가 인공 수평선을 만든다. Boarding Ring 측 설명에 따르면 중심시를 가리지 않고 **주변시에** 인공 수평선을 둔다. 증상 초기에 약 10분 착용하는 방식이며, 출시가는 99유로였다. 원래는 선원용으로 개발됐다.
  - 출처: Stellantis 보도자료 https://www.media.stellantis.com/uk-en/citroen/press/citroen-launches-seetroen-the-first-glasses-to-prevent-motion-sickness · SAE https://www.sae.org/news/2019/02/citroen-seetrone-anti-motion-sickness-glasses · Smithsonian https://www.smithsonianmag.com/innovation/could-these-glasses-cure-your-motion-sickness-180969722/ · Healthline https://www.healthline.com/health/glasses-for-motion-sickness
  - "95% 효과"는 **회사 주장**이다. Healthline과 ENT & Audiology News(2020)는 이를 검증한 출판 연구가 없다고 지적한다. https://www.entandaudiologynews.com/reviews/tech-reviews/post/boarding-glasses-could-these-unique-spectacles-be-the-answer-to-alleviating-motion-sickness · 근거 강도: **약**.
- **Volvo**: 게임사와 함께 자율주행 상황을 가정하고, 가속·감속·회전 약 1초 전에 **소리 단서**를 주는 실험을 했다. 참가자는 20명이었고, "덜 아프다고 보고"했다는 결과는 보도와 Volvo 제공 그래프에 근거한다. https://popsci.com/story/technology/volvo-self-driving-car-sounds · 근거 강도: **약**(동료 심사 논문 미확인). 관련 학술 논문(TNO·KTH·Volvo 공저, 실차 청각·진동 예고 단서): https://personal.fgb.vu.nl/~jsmeets/2024/Anticipation_sickness_road-TRA04.pdf (서지 세부 확인 못함).
- **Mercedes-Benz**: Daimler 매거진에 25명(21~56세)이 뒷좌석 특수 시트에서 바로 앉거나 기댄 자세로 과제를 수행한 연구가 소개됐다. 집중도가 높은 과제일수록 멀미가 컸고, 기대는 자세가 도움이 됐다. 현재 해당 URL은 404이고 검색 요약으로만 확인했다. https://group.mercedes-benz.com/company/magazine/mobility/motion-sickness-kinetosis-product-development.html · 근거 강도: **약**. Mercedes의 시각 단서 제품은 확인 못함.
- **Nissan (SAE 2008-01-0565)**: 차량 내 디스플레이에서 영상 자체의 움직임과 차량 움직임을 구별할 시각 단서를 주면 멀미가 줄었다고 보고했다. https://saemobilus.sae.org/content/2008-01-0565 · 근거 강도: **중**(원문 미열람).
- **LED 주변광 단서**: 뒷좌석 문 패널 LED로 속도 광류와 예측 단서를 줬을 때 멀미 감소 경향이 있었지만 통계적으로 유의하지 않았다(Diels 등, IEEE ITSC 2023). https://researchonline.rca.ac.uk/5638/1/Diels%20et%20al%20IEEE%20ITSC23_Design%20strategies.pdf · 테스트 트랙 LED 종방향 피드백 연구(IEEE) https://ieeexplore.ieee.org/document/9698244 (저자·제조사 확인 못함).
- Audi 사례: **확인 못함**.

## 4. 학술 배경

### 4.1 이론
- **감각 충돌 이론**: Reason, J.T. & Brand, J.J. (1975). *Motion Sickness*. London/New York: Academic Press, xi+310 pp. (Wellcome Collection 서지 https://works.www.wellcomecollection.org/works/mdz5ec47 ). 핵심은 시각·전정·체성감각 신호가 서로, 또는 과거 경험으로 형성된 기대와 어긋날 때 멀미가 생긴다는 것이다. 근거 강도: **강**(고전적 통설). 다만 원문은 직접 확인하지 못했고, 구체 서술은 2차 문헌에 근거했다.
- **Oman 모델**: Oman, C.M. (1990). "Motion sickness: a synthesis and evaluation of the sensory conflict theory." *Canadian Journal of Physiology and Pharmacology* 68:294–303. DOI 10.1139/y90-044. https://pubmed.ncbi.nlm.nih.gov/2178753/ · 관찰자(observer, Luenberger 관찰자 유사) 구조의 내부 모델로 "예측 감각 − 실제 감각 = 충돌 신호"를 계산하고, 이 신호를 빠른·느린 경로로 누적해 메스꺼움을 예측한다(이후 문헌은 5모수 비선형 모델로 기술). 1982년 Acta Oto-Laryngologica 보충판 모델이 선행했다. NASA NTRS https://ntrs.nasa.gov/citations/19900013641 , arXiv 해설 https://arxiv.org/pdf/2011.12826 · 근거 강도: **강**(이론 모델로서). 예측력에는 개인차가 크다.
- **주관적 수직 충돌(SVC) 이론**(Bles 등, 1998)은 중력 방향 추정의 충돌을 강조한다. 자율 모빌리티 적용 예: https://arxiv.org/pdf/2302.08642 · 원 논문 서지는 확인 못함.
- **설계상 함의**: 차 안에서 화면을 보면 시각은 "정지"를, 전정계는 "가속"을 보고하므로 충돌이 생긴다. 주변시에 차량 운동과 일치하는 시각 운동을 더하면 충돌을 줄일 수 있다는 것이 이 앱 계열의 공통 가설이다.

### 4.2 주변시·예측(feedforward) 시각 단서 연구
- **Karjanto 등 (2018)**: Karjanto, J., Md. Yusof, N., Wang, C., Terken, J., Delbressine, F., Rauterberg, M. "The effect of peripheral visual feedforward system in enhancing situation awareness and mitigating motion sickness in fully automated driving." *Transportation Research Part F* 58:678–692. DOI 10.1016/j.trf.2018.06.046
  - 자동차가 **곧 할 동작**을 탑승자 주변시의 조명 장치(PVFS)로 미리 알려 준다. 실제 도로에서 Wizard-of-Oz 방식의 "자율차"로 시험했고, 상황 인식은 높아지고 멀미는 줄었으며 정신 작업부하는 그대로였다고 보고했다.
  - 예비 연구: AutomotiveUI 2017 Adjunct, pp.57–61, DOI 10.1145/3131726.3131745 (N=10). TU/e 보도에는 20명 시험으로 나온다. https://research.tue.nl/en/publications/situation-awareness-and-motion-sickness-in-automated-vehicle-driv/
  - 근거 강도: **중**(실도로·동료 심사). 2018년 본 연구의 표본 수는 원문으로 확인 못함.
- **Meschtscherjakov, Strumegger, Trösterer (2019)**: "Bubble Margin: Motion Sickness Prevention While Reading on Smartphones in Vehicles." *INTERACT 2019*, LNCS 11747, pp.660–677. DOI 10.1007/978-3-030-29384-0_39 (Salzburg 대학)
  - **스마트폰** 앱이다. 요청서의 "태블릿"은 논문 제목·초록 기준으로 정정했다. 반투명 오버레이를 독립 앱으로 띄우고, 화면 **여백의 버블**을 스마트폰 센서 값에서 얻은 힘으로 움직인다. 나머지 영역에서는 다른 앱을 쓸 수 있다. 피험자 내 설계 **N=10**, 실주행 중 읽기 과제에서 멀미 증상 완화 효과를 보고했다.
  - 우리 앱과 구조가 거의 같은 직접 선행 연구다. 근거 강도: **중~약**(N=10, 비맹검). 효과 크기는 확인 못함.
  - 선행 작업: Miksch 등, "Motion Sickness Prevention System (MSPS): Reading Between the Lines", AutomotiveUI Adjunct 2016, pp.147–152. https://dblp1.uni-trier.de/rec/conf/automotiveUI/MikschSMM16.html
- **Sawabe, Kanbara, Hagita (NAIST)**: "Diminished reality for acceleration — Motion sickness reduction with vection for autonomous driving." ISMAR-Adjunct 2016, pp.297–299 (DOI 10.1109/ISMAR-Adjunct.2016.0100). 같은 그룹의 "Diminished reality for acceleration stimulus: …" IEEE VR 2017, pp.277–278 (DOI 10.1109/VR.2017.7892284).
  - 핵심 아이디어는 시각 자극으로 **벡션(자기운동 착각)**을 만들어 가속 자극의 지각을 상쇄하거나 줄이는 것이다. 두 편 모두 2~3쪽짜리 짧은 학회 논문이고, 표본·결과 수치는 확인 못함. 근거 강도: **약**.
  - 같은 그룹의 후속 연구: "Comfort intelligence for autonomous vehicles"(ISMAR-Adjunct 2018), 차량 운동에 동기화된 게임(VRSJ 2025) https://conference.vrsj.org/ac2025/program/doc/1C1-10.pdf
- **MotionReader (AutomotiveUI 2017, Purdue)**: 버스에서 e-리더를 읽는 실험. "Text Inertia"(글자에 관성을 줌) 조건은 대조군보다 증상을 줄였고, "Gizmo" 조건은 오히려 악화시켰다고 보고했다. https://www.cs.purdue.edu/cgvlab/papers/popescu/popescuMR_AUI17.pdf · 판본마다 수치가 달라 근거 강도는 **약**이다. 전체 저자 목록은 확인 못함. **"단서가 오히려 악화시킬 수 있다"는 반례**라는 점에서 중요하다.
- **de Winkel 등 (TNO, 2020/2021, *Applied Ergonomics* 90)**: 자율주행 차량에서 증강 시각 환경의 효과를 다뤘다. 예측 시각 단서가 있을 때 멀미가 유의하게 줄었다는 선행 결과를 인용하면서, 일반적인 바깥 시야 이상의 추가 실내 단서는 추가 효과가 없었다(천장 효과)고 보고했다. https://publications.tno.nl/publication/34637359/PRaw0I/winkel-2020-efficacy.pdf · 정확한 제목은 원문으로 확인 못함.
- **역효과 사례**: Virginia Tech 학위논문(2025)에서는 반복적인 공간화 예고 **청각** 단서가 벡션을 더해 멀미를 **증가**시켰다. https://vtechworks.lib.vt.edu/items/e0a0c9db-0a5a-4071-80e2-69f78ffa981b

### 4.3 리뷰·메타분석
- **Emond, Bohrmann, Zare (2023)**: "Will visual cues help alleviating motion sickness in automated cars? A review article." *Ergonomics* 67:772–800. DOI 10.1080/00140139.2023.2286187 (PubMed 37981841). 시각 단서는 "특정 차량 내 구성에서" 멀미를 줄일 수 있었고, 상황 인식에 미치는 영향은 불명확했다. **모든 유형의 단서가 중심시보다 주변시에서 더 효과적**이었다. 근거 강도: **중**(서술적 리뷰이며 정량 메타분석은 아님).
- **Xie, He, Wu**: 차량 멀미 영향 요인 체계적 검토와 메타분석(57편 중 27편 메타분석), *Transportation Research Part F*. https://personal.hkust-gz.edu.cn/hedengbo/assets/publicationPDFs/Xie_TRF_2023a.pdf · 연도·권호는 확인 못함(파일명상 2023).
- **Transportation Engineering (2024) 리뷰**: 65편을 분석해 시각 단서와 운동 계획을 주요 흐름으로 꼽았다. https://doaj.org/article/4a5f917e05e2463fa835dc0b551c1850 (저자 확인 못함)
- **Diels, Ye, Bos, Maeda (2022)**: "Motion Sickness in Automated Vehicles: Principal Research Questions and the Need for Common Protocols." *SAE Int. J. of CAV* 5(2):121–134. DOI 10.4271/12-05-02-0011 . 연구 프로토콜 표준화가 필요하다고 지적했다. 통계 설계에 참고할 만하다.
- Dam & Jeon의 PRISMA 기반 리뷰(자율차 멀미): https://vtechworks.lib.vt.edu/items/bff951cb-1871-48b6-8f16-67228063722a · 서지 세부는 확인 못함.
- **스마트폰 가장자리 점 오버레이만을 다룬 메타분석은 확인 못함.**

### 4.4 측정 척도
- **MISC (MIsery SCale)**: 원전은 Bos, J.E., MacKinnon, S.N., Patterson, A. (2005). "Motion sickness symptoms in a ship motion simulator: effects of inside, outside, and no view." *Aviation, Space, and Environmental Medicine* 76(12):1111–1118. https://research.vu.nl/en/publications/motion-sickness-symptoms-in-a-ship-motion-simulator-effects-of-in/
  - 0~10 정의(de Winkel 등 2022, *Exp Brain Res* 240:1231–1240, Table 재인용 https://pmc.ncbi.nlm.nih.gov/articles/PMC8861616/ ):

    | 점수 | 증상 |
    |---|---|
    | 0 | 문제 없음 (No problems) |
    | 1 | 약간 불편함 (Uneasiness), 특정 증상 없음 |
    | 2 | 어렴풋한 어지러움·열감·두통·위 불편감·발한 (vague) |
    | 3 | 약한 (slight) 위 증상들 |
    | 4 | 중간 (fair) 위 증상들 |
    | 5 | 심한 (severe) 위 증상들 |
    | 6 | 약한 메스꺼움 |
    | 7 | 중간 메스꺼움 |
    | 8 | 심한 메스꺼움 |
    | 9 | (거의) 헛구역질 |
    | 10 | 구토 |

  - 0~1은 무증상, 2~5는 메스꺼움 전 단계, 6~9는 메스꺼움, 10은 구토다. 실험 중 말로 빠르게 반복 측정할 수 있다는 장점이 있다.
  - 한계: **서열 척도**이므로 점수 간 간격이 같다는 보장이 없다. 그런데도 흔히 등간 척도처럼 분석된다는 비판이 있다. https://link.springer.com/10.1007/s00221-021-06226-1 · 근거 강도: **강**(널리 쓰이는 척도).
- **MSSQ-Short (Golding 2006)**: Golding, J.F. (2006). "Predicting individual differences in motion sickness susceptibility by questionnaire." *Personality and Individual Differences* 41:237–248. DOI 10.1016/j.paid.2006.01.012 . 양식: https://www.westminster.ac.uk/sites/default/files/MSSQ-short_0.pdf
  - 원판 MSSQ(Golding 1998, *Brain Research Bulletin* 47:507–516)를 줄인 것이다. **9개 교통·운동 유형 × (A: 12세 이전 아동기, B: 최근 10년 성인기) = 18문항**이며, 경험하지 않은 유형을 보정한다. 원 규준 표본은 n=257이다.
  - 원점수 = A + B(범위 0~54로 보고됨). 원 규준 평균은 약 12.9±9.9(재인용). 규준 표본에 젊은 여성이 과대 대표됐다는 지적이 있고, Lamb & Kwok(2015)이 n=1,711로 규준을 갱신했다. https://researchers.westernsydney.edu.au/en/publications/mssq-short-norms-may-underestimate-highly-susceptible-individuals/
  - 문항별 응답 선택지와 점수값(0~3 등), 보정 공식의 정확한 형태는 원문 PDF를 해독하지 못해 **확인 못함**. 구현 전에 양식 원본을 직접 확인해야 한다.
- 참고: **MSAQ**(Motion Sickness Assessment Questionnaire)와 시각 유발 멀미용 VIMSSQ-short(6문항, Golding 등 2021, *Frontiers in VR*, DOI 10.3389/frvir.2021.576871)도 있다.

---

## 5. 우리 앱 설계 시사점

**점 이동 방향 (관성 모델)**
- 점은 **차량 가속의 반대 방향**으로 움직인다. 가속하면 뒤로, 제동하면 앞으로, 좌회전하면 오른쪽으로 간다. 승객이 몸으로 느끼는 관성력과 같은 방향이고, Apple 시연 보도("좌회전 시 점이 오른쪽")와도 일치한다.
- 화면 좌표 변환: 기기 방향(세로/가로, 기울기)과 관계없이 **차량 좌표계**의 가속을 화면 평면에 투영해야 한다. 중력을 분리(선형 가속도 센서 또는 저역통과로 중력 추정)한 뒤 회전 벡터로 변환한다.
- 이동 방식은 "속도 표현"(전진 중 계속 흐름, PopSci 서술)과 "가속 표현"(가속할 때만 변위 후 원위치 복귀) 두 가지다. 어느 쪽이 나은지 비교한 연구는 **확인 못함**. 연구 변수로 두고 A/B 조건으로 비교하는 것을 권한다.

**지연·필터**
- 감각 충돌 이론에 따르면 시각 단서가 전정 자극보다 **늦으면** 새로운 충돌을 만들 수 있다. 센서에서 화면 반영까지의 지연은 최소화하고(높은 샘플링, `SENSOR_DELAY_GAME` 이상, 프레임 동기) 실측값을 로그로 남긴다. 허용 지연의 정량 기준은 **확인 못함**.
- 노면 진동(고주파)은 저역통과 필터로 억제한다. 점이 떨리면 Gizmo 사례처럼 오히려 악화될 수 있다(MotionReader). 필터는 지연을 늘리므로 둘 사이의 균형을 파라미터로 노출한다.
- 앱은 차량의 **미래** 동작을 알 수 없으므로 Karjanto식 feedforward(예고) 단서는 구현할 수 없다. 우리 앱은 "현재 운동 동기화" 단서에 해당한다는 점을 문서화한다.

**배치**
- **주변시(화면 가장자리) 배치**를 기본으로 한다. Emond 2023 리뷰, Bubble Margin, Seetroën 설계가 같은 방향이다. 중앙 콘텐츠를 가리지 않도록 점 크기, 불투명도, 개수를 조절할 수 있게 한다(Google Motion Assist도 색·모양·불투명도를 조절할 수 있다).
- 오버레이는 `TYPE_APPLICATION_OVERLAY`, 터치 통과, 포그라운드 서비스로 구현한다. F-Droid 앱과 KineStop의 권한 구성을 참고한다.

**연구·통계 설계**
- 1차 결과변수: **MISC**(예: 1~2분 간격으로 말이나 버튼으로 입력), 최대값과 곡선하면적(AUC). 공변량/층화 변수: **MSSQ-Short**.
- 설계: 피험자 내 교차 설계(앱 ON / OFF / **위약 조건**: 차량 운동과 무관하게 움직이거나 정지한 점). 순서는 상쇄하고, 세션 사이에 충분한 휴지(≥24시간 권장. 정량 근거는 확인 못함)를 둔다. 같은 경로와 같은 시간대, 가능하면 IMU로 측정한 MSDV(ISO 2631-1)로 노출을 맞춘다.
- 분석: MISC는 서열 척도이므로 비모수 검정, 서열/누적 로짓 혼합모형, 또는 피험자 무작위효과를 넣은 모형을 쓴다. **문항·시점을 독립 표본으로 세지 말 것**(UTHM 연구의 df=191 문제).
- 표본 크기: 선행 연구 대부분이 N=10~25라 효과 크기 추정이 불안정하다. 사전 검정력 분석과 사전 등록(OSF 등)을 권한다. 중단 기준(예: MISC≥6이면 즉시 중단)과 IRB/윤리 검토도 필요하다.
- 앱 내 데이터 수집은 옵트인, 기기 내 저장을 기본으로 하고 위치정보는 최소화한다.

## 5A. v0.2.0 추가 조사 (2026-12-01) — 무엇을 근거로 무엇을 바꿨나

> 웹 검색으로 새로 확인한 내용. 원문을 직접 열지 못하고 검색 요약·2차 보도로만 본 것은 그렇다고 적었다.

### 5A.1 애플 Vehicle Motion Cues 실제 동작
- 위치: 화면 **좌우 가장자리**의 점들(PopSci). 점 개수·크기·필터 값은 애플이 공개하지 않았다 — **확인 못함**.
- 방향: 좌회전 → 점 오른쪽, 우회전 → 왼쪽, 가속 → 점 아래, 제동 → 점 위(Yahoo Autos, MacRumors 2024-05-15). → **우리 방향 규칙과 같다**. 단, v0.1.0 은 가로 화면에서 이 규칙이 뒤집혀 있었다(REDTEAM H1, 수정함).
  https://autos.yahoo.com/apple-reveals-vehicle-motion-cues-202300616.html · https://www.macrumors.com/2024/05/15/apple-reduce-motion-sickness-feature/
- 모드: **켬(항상)** / **자동(차량 움직임 감지 시)** (설정 → 손쉬운 사용 → 동작). https://www.macrumors.com/how-to/ios-motion-sickness-prevention/
- iOS 26 '모양 사용자화': 색(기본 회색 + 6색), **더 크게/더 잘 보이게**, **점 더 많이**, 패턴(규칙적/'다이내믹'). https://9to5mac.com/2025/12/03/hidden-vehicle-motion-cues-adjustment-ios-26/
  → 애플도 '크기·개수 조절'을 나중에 추가했다 = 한 가지 값이 모두에게 맞지 않는다는 근거. 우리 프리셋의 '멀미가 심한 편'(더 크고 많게)의 근거로 썼다.
- 특허 번호: **확인 못함**.

### 5A.2 사용자 피드백 (애플 VMC)
- 좋음: 차에서 다시 문자·작업을 할 수 있게 됐다는 후기(r/iOS, r/iphone 요약 — Motor1), 굽은 산길에서 효과를 봤다는 The Verge 기자, 9to5Mac 기자.
  https://www.motor1.com/news/778769/apple-iphone-car-sickness-feature/ · https://9to5mac.com/2024/10/11/ios-18-fixed-my-motion-sickness-problem-with-one-new-feature/
- 불만: **'자동' 모드가 안 켜지거나 덜컹거린 뒤 꺼짐**(레딧 스레드 — 검색 요약으로만 확인, 원문 열기 실패), 어떤 사람에게는 효과 없음, 10분 뒤 메스꺼웠다는 체험기(SELF, 검색 요약).
  https://www.islands.com/1813879/iphone-vehicle-motion-cues-stop-car-sickness-feature/
  → **자동 숨김 유지 시간을 4초 → 30초**로 늘리고 켠 직후 30초는 항상 보이게 한 근거(잦은 꺼짐 방지).
- 배터리·'점이 너무 많다' 불만: **확인 못함**.

### 5A.3 다른 앱·제조사 기능
| 이름 | 확인된 설정·기본값 | 출처 |
|---|---|---|
| F-Droid **Vehicle Motion Cues** (GPL-3, 소스 직접 확인) | 점 8 dp, 12×12=144개, 오버레이 불투명도 0.85, 가운데 25% 비움, 가속 저역 필터 τ 0.08 s(≈2 Hz), 자이로 τ 0.03 s, 정지 판정 0.8 s | https://github.com/DavidVentura/motion-sickness-app |
| **EasyQueasy** (오픈소스) | 점 반지름 4 dp, 가장자리 띠 180 dp, '영역 크기'·'속도' 슬라이더(기본 0.5, 0.6~2.7배) | https://github.com/Kalabasa/EasyQueasy |
| **KineStop** | 테마(점·수평선·풍경 등), 차량 자동 감지(활동 인식), 타일, '막힌 버튼 고치기' 설정 존재, 평점 4.82·150만+ 설치. 기본값·부정 리뷰 주제는 **확인 못함**(Play 본문 렌더링 실패) | https://appgoblin.info/apps/com.urbandroid.kinestop |
| Google **Motion Assist** (Android 17, Pixel, 2026-08~) | 가장자리 점·모양, 차량 자동 감지, 타일, 모양·색·불투명도·'무작위' 옵션 | https://www.androidauthority.com/google-android-motion-sickness-feature-rolling-out-3702494/ |
| Honor / vivo·iQOO / OPPO | 양옆 점 + **민감도 슬라이더**(Honor), 가장자리 작은 점(vivo), 파란 점(OPPO, 판매점 블로그) | Honor 지원 문서, iQOO 커뮤니티 |
| **MotionEase** | 이름이 같은 앱이 여럿이다. 조사자가 찾은 iOS 'MotionEase'는 점 앱이 아니라 100 Hz 소리 앱이었고 리뷰가 없었다. 안드로이드 `com.panshen.motioncure` 의 리뷰는 **확인 못함**. | https://apps.apple.com/app/id6744827263 |

- KineStop 의 '막힌 버튼 고치기' 설정은 **오버레이가 다른 앱 버튼을 막는 문제가 실제로 있다**는 간접 근거다 → 우리는 화면 전체 창을 없애고 가장자리 띠 창 2개로 바꿨다(REDTEAM H3).

### 5A.4 논문 추가
- **Hainich 등 (2021)**, *Information* 12(4):176 — 레벨4 차량·테스트 트랙, n=16, 피험자 내. 다음 회전 방향 쪽 LED 띠를 회전 2초 전에 1 Hz 로 깜빡임. **멀미 민감도가 높은 절반(n=8)에서만** SSQ 증가가 유의하게 작았다(p=.039, d=0.90). https://www.mdpi.com/2078-2489/12/4/176
  → '멀미가 심한 편' 프리셋을 따로 둔 근거. 효과가 사람마다 다르다는 근거.
- **Kuiper, Bos, Diels (2018)**, *Applied Ergonomics* 68:169–175 — n=18, 화면을 앞유리 높이에 둘수록 덜 멀미(바깥 시야 확보). https://research.vu.nl/en/publications/looking-forward-in-vehicle-auxiliary-display-positioning-affects-/
- **Diels & Bos (2016)**, *Applied Ergonomics* 53B:374–382 — 설계 지침의 핵심은 앞길 시야 확보. https://pureportal.coventry.ac.uk/en/publications/self-driving-carsickness-2/
- **McGill, Ng, Brewster (CHI 2017)** — 차 안 VR, 민감도에 따라 맞는 방식이 달랐다(수치 확인 못함). https://eprints.gla.ac.uk/133167
- 진동수: 수평 흔들림 멀미는 **0.2 Hz 부근**이 가장 강함(0.1 Hz 8/12명, 0.2 Hz 12/12명, 0.4 Hz 7/12명이 중간 메스꺼움). ISO 2631-1 멀미 대역 0.1–0.5 Hz, 가중 최대 약 0.17 Hz(TNO 는 0.23 Hz 근처).
  https://core.ac.uk/works/8396757 · https://publications.tno.nl/publication/34645611/uTQT32eq/bos-2024-advancing.pdf
  → 저역 필터는 이 대역을 **늦추지 않아야** 한다. 1차 필터 2 Hz 의 위상 지연은 0.2 Hz 에서 약 6°(≈80 ms) 로 작다. 1.5 Hz → 2 Hz 로 올려 지연을 줄였다.
- 광과민성: WCAG 2.3.1 — 1초에 3번 넘게 번쩍이면 안 됨. 우리 점은 깜빡이지 않고, 나타나고 사라질 때 0.25초 시정수로 서서히 바뀐다(1초 3회 미만). '쉼'(v0.2.2, 조용할 때 절반 진하기)도 같은 페이드를 쓴다. **단, 점의 위치 떨림은 따로 제한하지 않는다**: 2 Hz 1차 필터는 5 Hz 진동을 약 37% 통과시켜, 민감도 200%·1 m/s² 진동이면 세로로 약 ±14dp 떨릴 수 있다. 작은 점이라 번쩍임 면적 기준에는 못 미칠 것으로 보지만 [추정], 거슬리면 민감도를 낮추거나 '영상·게임' 프리셋을 쓰도록 안내한다. https://www.w3.org/WAI/WCAG22/Understanding/three-flashes-or-below-threshold.html
- Sawabe, Miksch, Bubble Margin 의 수치·n: **확인 못함**(유료·원문 미열람).

## 5B. 기본값 검증표 (v0.1.0 → v0.2.0)

| 항목 | v0.1.0 | 근거·비교 | v0.2.0 | 판정 |
|---|---|---|---|---|
| 점 지름 | 8 dp | F-Droid 앱 8 dp, EasyQueasy 지름 8 dp | **8 dp** | 유지(근거 있음) |
| 점 개수(한 줄) | 8 (좌우 각 2줄 = 32개) | 애플 수치 비공개. F-Droid 는 144개(전체 격자), 가장자리만 쓰는 방식은 [추정] 24~40개 | **8** | 유지 [추정] |
| 진하기 | 60% | F-Droid 0.85, 안드로이드 12+ 터치 통과 상한 0.8 | **70%** | 상향(근거 범위 0.6~0.85 의 가운데, 상한 0.8 이하) |
| 민감도(가득 찰 가속) | 100% (3 m/s²에서 최대) | 도시 주행 0.5~1.5 m/s² → 최대 이동의 17~50%. Honor 등도 민감도 슬라이더 제공 | **100%** | 유지 [추정] |
| 저역 필터 | 1.5 Hz (지연 ≈106 ms) | F-Droid τ 0.08 s(≈2 Hz). 멀미 대역 0.1~0.5 Hz 를 늦추지 않아야 함 | **2.0 Hz** (≈80 ms) | 조정. 손떨림은 자이로 억제로 따로 막음 |
| 영점 제거 | 0.01 Hz, 항상 학습 | 긴 커브 뒤 반대 쏠림(REDTEAM H2) | 0.01 Hz, **조용할 때(<0.4 m/s²)만**, 최대 0.5 m/s² | 수정 [추정: 0.4·0.5] |
| 움직일 때만 보이기 | 켬 | 애플 '자동' 모드가 기본 사용 방식 | **켬** | 유지 |
| 숨김 판정 기준 | 0.35 m/s² (통계는 0.4) | 두 값 불일치 | **0.3 m/s²** 통일 | 조정 [추정] |
| 숨김 유지 시간 | 4초 | 애플 '자동' 꺼짐 불만, 신호대기마다 깜빡임. 조사자 권장 30~60초 | **30초**, 켠 직후 30초 표시 | 조정 [추정] |
| 좌우 최대 이동 | 56 dp | 한쪽 점이 화면 밖으로, 반대쪽은 본문 침범 | **24 dp** (위아래는 56 dp 유지) | 조정 [추정] |
| 손 움직임 억제 | 없음 | 손으로 폰을 움직이면 1~5 m/s² | 자이로 **1.2 rad/s** 이상이면 0.5초 억제 | 추가 [추정: 차량 요 회전은 대개 0.5 rad/s 미만] — **v0.3.2 에서 재설계, 5D 참고** |

## 5C. 프리셋 (원터치) — 연구 기록의 `preset` 열에 남는다

| 프리셋 | 크기 | 개수 | 진하기 | 민감도 | 움직일 때만 | 필터 | 근거 |
|---|---|---|---|---|---|---|---|
| **기본 (추천)** | 8 | 8 | 70% | 100% | 켬 | 2.0 Hz | 위 기본값 검증표 |
| 영상·게임 보기 | 6 | 6 | 50% | 100% | 켬 | 2.0 Hz | 영상·게임은 화면 가장자리까지 쓰므로 덜 거슬리게 [추정]. 애플도 기본은 옅은 회색 |
| 책·글 읽기 | 8 | 10 | 65% | 100% | 끔 | 2.0 Hz | 집중 과제일수록 멀미가 큼(Mercedes 25명 연구, 약한 근거), Bubble Margin·MotionReader 도 읽기 과제. 항상 보이게 [추정] |
| 시내버스 | 8 | 8 | 70% | 80% | 끔 | 2.0 Hz | 출발·정차가 잦고 가속이 커서 점이 끝까지 쏠리지 않게, 자주 꺼졌다 켜지지 않게 [추정] |
| 고속도로 | 8 | 8 | 70% | 150% | 켬 | 2.0 Hz | 가속이 작고 커브가 길다 → 작은 가속도 보이게 [추정] |
| 멀미가 심한 편 | 12 | 10 | 80% | 130% | 끔 | 2.0 Hz | 효과는 민감한 사람에서 뚜렷(Hainich 2021). 애플 iOS 26 '더 크게·더 많이' 옵션 [수치는 추정] |
| 기차·배 | 8 | 8 | 70% | 170% | 끔 | 1.0 Hz | 느리고 큰 흔들림(0.1~0.5 Hz)이 주된 자극. 가속이 작으니 민감하게, 진동은 더 걸러 부드럽게 [추정]. 배의 롤링은 중력 센서가 '기울기'로 처리해 일부만 잡힌다 — 효과 근거 **없음** |
| 직접 설정 | — | — | — | — | — | (마지막 값) | 슬라이더를 움직이면 자동으로 '직접 설정' |

'배' 프리셋을 따로 두지 않고 기차와 묶은 이유: 배에 대한 근거(Bos 2005 선박 시뮬레이터)는 '바깥 보기'의 효과이지 화면 점의 효과가 아니어서, 별도 값을 정할 근거를 찾지 못했다.

## 5D. 손 움직임 판정 재설계 (v0.3.2, 2026-12-01)

회장 제보: "멀미 점이 좀만 움직여도 바로 사라진다." v0.3.1 은 자이로 회전 속도가 1.2 rad/s 를 **한 번만** 넘어도 0.5초 유지 + 0.3초 램프 동안 점 **진하기**를 0 으로 곱했다(`fade × gain`). [확인됨: 코드, 시뮬레이션 `HandMotionSimulationTest.oldBehaviourWouldHaveHidden` 에서 1.5 rad/s·0.3초 기울이기 한 번에 진하기 0 재현] 회장 폰에서 이것이 원인인지는 [추정(유력)].

**근거 조사**

| 질문 | 찾은 것 | 강도 |
|---|---|---|
| 애플 Vehicle Motion Cues 는 손 움직임 때 점을 숨기나 | 애플 설명은 '자동' 모드에서 "차량에 탄 것을 감지하면 보이고, 움직임이 멈추면 숨긴다"뿐(MacRumors 인용 https://www.macrumors.com/how-to/ios-motion-sickness-prevention/ ). 사용자 보고: "손으로 폰을 움직여도 점이 안 움직인다", "팔을 올리내려도 점이 안 움직이지만 좌우로 옮기면 움직인다"(https://hn.svelte.dev/item/48557530 ). **손 움직임 때 숨긴다는 자료는 찾지 못함.** | 사용자 보고 수준. 내부 구현 비공개 |
| 일상 주행 차량 요 회전 속도 | 자연 주행 차로 변경의 최대 요레이트 평균: 일반도로 약 1.4°/s, 고속도로 약 0.6°/s (https://arxiv.org/pdf/1808.00869 ). 회전 시작 판정에 2°/s(SHRP2), 5°/s(현대 차량 연구) 문턱 사용. | 확인됨(논문) |
| 급회전·로터리·주차 | 측정 분포는 못 찾음. 물리 추정(요레이트 = 속도/회전 반경): 로터리 25 km/h·R20 m ≈ 0.35 rad/s, 도심 90° 회전 15 km/h·R10 m ≈ 0.4 rad/s, 주차 최대 조향 ≈ 0.27 rad/s → **일상 주행은 약 0.5 rad/s(≈30°/s) 미만** | [추정] |
| 손으로 폰을 기울일 때 회전 속도 | 측정 문헌 못 찾음(HCI 기울이기 연구는 처리량만 보고). 생리적 손떨림은 8~12 Hz·작은 진폭. | [추정] 살짝 기울이기 0.5~2 rad/s |

**바뀐 동작 (v0.3.2)**

| 항목 | v0.3.1 | v0.3.2 |
|---|---|---|
| 점 진하기 | 손 움직임 때 0 (사라짐) | **영향 없음** — 손 움직임 때도 그대로 보임 |
| 점 위치 | 가운데로 끌어당김 | 가속 입력을 버리고 **제자리 유지**. 오래(연속) 만지작거리면 1.5초 시간 상수로 천천히 가운데로 |
| 입력 멈춤 조건 | 1.2 rad/s 한 번 | **1.0 rad/s**(≈57°/s, 차량 추정 최대의 약 2배) 한 샘플 → 0.3초 멈춤(점은 보임) |
| '손 움직임' 확정 | 1.2 rad/s 한 번 | 1.0 rad/s 이상이 **120 ms 넘게 연속**(샘플 간격 100 ms 넘으면 끊김) → 0.5초 유지 [추정] |
| 흔들기 시작 순간 | (진하기 0 이라 안 보였음) | 회전의 가짜 가속(접선 r·dω/dt)은 회전 속도보다 먼저 커져 문턱 도달 전에 새어 든다 → 가속을 **60 ms 늦게 반영**하고 그 사이 회전이 시작되면 붙잡아 둔 샘플까지 버림. 시뮬레이션: 지연 0 이면 시작 순간 점이 약 34% 튀고, 60 ms 면 1% 미만. 대신 점 반응 지연이 약 80 → 140 ms [추정: 멀미 대역 0.1~0.5 Hz 에서 위상 지연 4~11°] |
| 자동 숨김·쉼 | 손 움직임 때 가속 0 으로 보고 '쉼'을 풀어 진하게 | 손 움직임 중엔 **판단을 그대로 둠**(숨김 중이면 숨김 유지, 쉼이면 쉼 유지, 시계만 흐름) |
| 자이로 속도 | UI(약 16 Hz) | GAME(약 50 Hz) — 시작 감지가 늦으면 그만큼 새어 든다 |

**한계** — 문턱(1.0 rad/s) 아래의 느린 기울이기, 회전 없이 폰을 좌우로 옮기는 움직임은 차 움직임과 구분하지 못해 점이 조금 움직이거나 '쉼'에서 잠깐 진해질 수 있다(숨기지는 않음). 실제 폰·차량 검증은 아직 못 했다.

## 6. 한계

- **효과 증거 부족**: 스마트폰 가장자리 점 방식을 직접 검증한 연구는 Bubble Margin(N=10)과 UTHM(N=12, 통계 문제)뿐이고, 둘 다 소규모이며 맹검이 없다. Apple과 Google 모두 자체 검증 논문을 공개하지 않았다(확인 못함).
- **위약·기대 효과**: 참가자가 조건을 알고 있고 결과변수가 주관 척도라서 기대 효과를 배제하기 어렵다. Seetroën의 "95%"처럼 회사 주장은 독립 검증이 없다.
- **역효과 가능성**: 부적절한 단서(Gizmo, 반복 청각 예고)는 멀미를 **악화**시킨 사례가 있다. 지연이 크거나 떨리는 점도 같은 위험이 있다.
- **개인차**: 민감도(MSSQ) 차이가 크고, 규준 표본도 편향돼 있다. 일부에게만 효과가 있을 수 있다.
- **생태적 타당도**: 자율차 시뮬레이션(Wizard-of-Oz), 테스트 트랙, 저속 캠퍼스 도로의 결과를 일반 도로·버스·기차로 일반화하기 어렵다.
- **본 조사의 한계**: 다수 논문의 원문(PDF)을 읽지 못해 초록과 2차 인용에 의존했다. 2차 보도는 오류가 있을 수 있다.
- **의학적 조언 아님**: 이 앱과 문서는 연구용이며 진단·치료 목적이 아니다. 심한 증상이나 반복되는 증상은 의료 전문가와 상담해야 한다. 운전자는 사용하면 안 된다(승객 전용).

---

## 참고문헌

**공식·제품**
1. Apple Newsroom (2024-05-15). Apple announces new accessibility features, including Eye Tracking. https://www.apple.com/hk/en/newsroom/2024/05/apple-announces-new-accessibility-features-including-eye-tracking/
2. MacRumors. Prevent motion sickness with Vehicle Motion Cues. https://www.macrumors.com/how-to/prevent-motion-sickness-vehicle-cues-ios/
3. 9to5Mac (2024-07-05). https://9to5mac.com/2024/07/05/ios-18-iphone-motion-sickness-feature
4. PopSci. Why you get carsick—and how an iPhone feature might help. https://www.popsci.com/diy/vehicle-motion-cues-iphone-carsickness/
5. KineStop (Google Play). https://play.google.com/store/apps/details?id=com.urbandroid.kinestop ; AlternativeTo https://alternativeto.net/software/kinestop-car-sickness-aid/about/
6. MotionEase (Google Play). https://play.google.com/store/apps/details?id=com.panshen.motioncure ; AppGoblin https://appgoblin.info/apps/com.panshen.motioncure
7. Vehicle Motion Cues (F-Droid). https://f-droid.org/en/packages/dev.davidv.motionsickness/ ; https://apt.izzysoft.de/fdroid/index/apk/dev.davidv.motionsickness?repo=main
8. Android Authority: Google Motion Assist. https://www.androidauthority.com/google-motion-assist-android-17-3624642/ ; https://www.androidauthority.com/android-17-motion-assist-wide-rollout-3711124/ ; https://www.androidauthority.com/google-motion-cues-feature-demo-3507554/
9. 9to5Google (2024-12-11). https://9to5google.com/2024/12/11/google-preparing-motion-cues-for-android/
10. MobileSyrup (2026-08-26). https://mobilesyrup.com/2026/08/26/motion-assist-by-google-rolling-out/

**자동차·산업**
11. Stellantis/Citroën. SEETROËN press release. https://www.media.stellantis.com/uk-en/citroen/press/citroen-launches-seetroen-the-first-glasses-to-prevent-motion-sickness
12. SAE News (2019-02). https://www.sae.org/news/2019/02/citroen-seetrone-anti-motion-sickness-glasses
13. Smithsonian. https://www.smithsonianmag.com/innovation/could-these-glasses-cure-your-motion-sickness-180969722/
14. Healthline. https://www.healthline.com/health/glasses-for-motion-sickness
15. ENT & Audiology News. https://www.entandaudiologynews.com/reviews/tech-reviews/post/boarding-glasses-could-these-unique-spectacles-be-the-answer-to-alleviating-motion-sickness
16. PopSci: Volvo sound cues. https://popsci.com/story/technology/volvo-self-driving-car-sounds
17. Mercedes-Benz Group magazine (현재 404). https://group.mercedes-benz.com/company/magazine/mobility/motion-sickness-kinetosis-product-development.html
18. SAE 2008-01-0565 (Nissan). https://saemobilus.sae.org/content/2008-01-0565
19. Diels et al., IEEE ITSC 2023, Design strategies. https://researchonline.rca.ac.uk/5638/1/Diels%20et%20al%20IEEE%20ITSC23_Design%20strategies.pdf

**학술**
20. Reason, J.T., Brand, J.J. (1975). *Motion Sickness*. Academic Press. https://works.www.wellcomecollection.org/works/mdz5ec47
21. Oman, C.M. (1990). Motion sickness: a synthesis and evaluation of the sensory conflict theory. *Can J Physiol Pharmacol* 68:294–303. https://doi.org/10.1139/y90-044
22. Karjanto, J. et al. (2018). *Transportation Research Part F* 58:678–692. https://doi.org/10.1016/j.trf.2018.06.046
23. Karjanto, J. et al. (2017). Situation Awareness and Motion Sickness in Automated Vehicle Driving Experience. AutomotiveUI Adjunct, 57–61. https://doi.org/10.1145/3131726.3131745
24. Meschtscherjakov, A., Strumegger, S., Trösterer, S. (2019). Bubble Margin. INTERACT 2019, LNCS 11747:660–677. https://doi.org/10.1007/978-3-030-29384-0_39
25. Miksch, M. et al. (2016). Motion Sickness Prevention System (MSPS). AutomotiveUI Adjunct, 147–152. https://dblp1.uni-trier.de/rec/conf/automotiveUI/MikschSMM16.html
26. Sawabe, T., Kanbara, M., Hagita, N. (2016). ISMAR-Adjunct, 297–299. https://doi.org/10.1109/ISMAR-Adjunct.2016.0100
27. Sawabe, T., Kanbara, M., Hagita, N. (2017). IEEE VR, 277–278. https://doi.org/10.1109/VR.2017.7892284
28. MotionReader (AutomotiveUI 2017). https://www.cs.purdue.edu/cgvlab/papers/popescu/popescuMR_AUI17.pdf
29. de Winkel et al. (TNO). https://publications.tno.nl/publication/34637359/PRaw0I/winkel-2020-efficacy.pdf
30. Emond, W., Bohrmann, D., Zare, M. (2023). *Ergonomics* 67:772–800. https://doi.org/10.1080/00140139.2023.2286187
31. Xie, He, Wu. Meta-analysis, *Transportation Research Part F*. https://personal.hkust-gz.edu.cn/hedengbo/assets/publicationPDFs/Xie_TRF_2023a.pdf
32. Diels, C., Ye, J., Bos, J.E., Maeda, S. (2022). *SAE Int J CAV* 5(2):121–134. https://doi.org/10.4271/12-05-02-0011
33. Transportation Engineering (2024) review. https://doaj.org/article/4a5f917e05e2463fa835dc0b551c1850
34. Virginia Tech dissertation (2025). https://vtechworks.lib.vt.edu/items/e0a0c9db-0a5a-4071-80e2-69f78ffa981b
35. Rethnam, K.V., Zulkifli, A.F.H. (2026). *PEAT* 7(1):439–447. https://doi.org/10.30880/peat.2026.07.01.051
36. Bos, J.E., MacKinnon, S.N., Patterson, A. (2005). *Aviat Space Environ Med* 76(12):1111–1118. https://research.vu.nl/en/publications/motion-sickness-symptoms-in-a-ship-motion-simulator-effects-of-in/
37. de Winkel, K.N. et al. (2022). Relating individual motion sickness levels to subjective discomfort ratings. *Exp Brain Res* 240:1231–1240. https://pmc.ncbi.nlm.nih.gov/articles/PMC8861616/
38. Golding, J.F. (2006). *Personality and Individual Differences* 41:237–248. https://doi.org/10.1016/j.paid.2006.01.012 ; 양식 https://www.westminster.ac.uk/sites/default/files/MSSQ-short_0.pdf
39. Lamb, S., Kwok, K. (2015). MSSQ-Short norms may underestimate highly susceptible individuals. https://researchers.westernsydney.edu.au/en/publications/mssq-short-norms-may-underestimate-highly-susceptible-individuals/
40. Golding, J.F., Rafiq, A., Keshavarz, B. (2021). *Frontiers in Virtual Reality* 2. https://doi.org/10.3389/frvir.2021.576871
41. NASA NTRS (Oman model). https://ntrs.nasa.gov/citations/19900013641
