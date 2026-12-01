# 법·정책 점검 — RideDots 사용자 멀미 데이터 연구 수집

> **전문가 자문을 대신하지 않습니다.** 매드캣 법무 검토 역할이 공개된 공식 자료를 보고 정리한 메모이며, 변호사의 법률 의견이 아닙니다. 실제 수집 전에 아래 '확인 목록'을 공용IRB와 (가능하면) 개인정보 전문 변호사 또는 개인정보보호위원회 상담(국번없이 118, privacy.go.kr)으로 확인하세요.
> 조사일 2026-12-01. 기준 법령은 law.go.kr 에서 확인했습니다: 개인정보보호법(법률 제21445호, 2026.9.11. 시행), 시행령(2026.11.10. 시행), 생명윤리법(법률 제21065호, 2025.10.1.), 같은 법 시행규칙(보건복지부령 제1115호, 2025.12.3.). 공식 원문으로 확인하지 못한 항목은 **[미확인]** 으로 표시했습니다.
> 관련 문서: [DATA_PLAN.md](DATA_PLAN.md) · [privacy-policy-draft.md](privacy-policy-draft.md) · [consent-draft.md](consent-draft.md) · [LIT_DATA.md](LIT_DATA.md)

## 0. 결론 (요약)
**수집할 수는 있습니다. 다만 "기본은 꺼짐 + 항목별 동의 + 민감정보 별도 동의 + 만 14세 미만 차단 + 논문을 쓸 거면 수집 전에 IRB"가 조건입니다.**

| # | 꼭 지킬 조건 | 근거 |
|---|---|---|
| 1 | 연구 참여는 **기본 꺼짐 선택 기능**. 거절해도 앱 기능에 제한 없음 | 개인정보보호법 제22조 제5항, Play User Data 정책 |
| 2 | 멀미 증상 점수·편두통/어지럼 병력은 **민감정보(건강)로 보고 별도 체크박스**로 동의 | 법 제23조 제1항 제1호, 제22조 제1항 제5호, Play Data safety "symptoms = Health info" |
| 3 | **만 14세 미만은 참여 차단** (법정대리인 동의 절차를 만들지 않는 대신) | 법 제22조의2 |
| 4 | **논문·학회 발표를 하려면 수집 시작 전에 공용IRB 심의(또는 면제 확인)** — 사후 승인은 대부분의 학술지가 인정하지 않음 | 생명윤리법 제15조, 시행규칙 제13조, ICMJE |
| 5 | 공개 **처리방침 URL + 앱 안 고지 화면 + Data safety·Health apps 신고 갱신**. 현재 "업데이트 외 통신 없음" 문구를 고친 뒤 기능 출시 | 법 제30조, Play User Data·Data safety·Health 정책 |

권장: 연구 참여 기능은 **대한민국 거주자로 한정**합니다(GDPR 제9조·제27조 부담을 피하기 위해). 서버는 **서울 리전**에 둡니다(국외 이전 쟁점을 줄이기 위해).

---

## 1. 한국 개인정보보호법 ([원문](https://www.law.go.kr/법령/개인정보보호법))

### 1.1 우리가 모으려는 것이 '개인정보'인가
- 제2조 제1호에 따르면, 그 정보만으로는 누구인지 몰라도 다른 정보와 **"쉽게 결합하여 알아볼 수 있는"** 정보(나목)는 개인정보이고, 가명정보(다목)도 개인정보입니다.
- 앱이 만든 참여 번호로 여러 탑승 기록을 이어 붙이고, 나이대·성별·탑승 시각을 함께 두면 **익명정보(제58조의2, 법 적용 제외)로 인정받기 어렵습니다**. 따라서 **개인정보(가명 수준)로 다룬다**는 전제로 설계합니다.
- 서버 접속 시 남는 IP 주소도 개인정보가 될 수 있습니다. 연구 테이블에는 IP를 저장하지 않습니다.

### 1.2 멀미 증상 = 민감정보(건강)인가
- 제23조 제1항은 민감정보에 **"건강"에 관한 정보**를 포함합니다. 시행령 제18조는 유전정보·범죄경력·생체인식특징·인종·민족을 추가합니다.
- 개인정보보호위원회가 "주관적 멀미 증상 점수"를 직접 판단한 공식 자료는 찾지 못했습니다 **[미확인]**.
- 그러나 다음 세 가지를 보면 **민감정보로 취급하는 것이 안전**합니다.
  - 증상은 신체 상태에 관한 정보입니다.
  - 편두통·전정질환 병력은 건강정보에 해당할 가능성이 매우 큽니다.
  - Google Play도 "symptoms"를 Health info로 정의합니다.
- 해야 할 일: **다른 동의와 분리된 별도 동의**(제23조 제1항 제1호, 제22조 제1항 제5호)와 **안전성 확보조치**(제23조 제2항).

### 1.3 동의 받는 법
- 제15조 제2항에 따라 다음 네 가지를 알려야 합니다. ①목적 ②항목 ③보유·이용 기간 ④거부할 권리와 거부 시 불이익. → [consent-draft.md](consent-draft.md) 의 표 형식.
- 제22조 제1항: 사항마다 구분해 동의를 받습니다. 제22조 제5항: 선택 동의를 거부했다는 이유로 서비스 제공을 거부하면 안 됩니다.
- 제22조의2: 만 14세 미만은 법정대리인 동의가 필요하고, 그 동의를 확인해야 합니다. → 개인 개발자가 법정대리인 확인 절차를 운영하기 어려우므로 **참여를 차단**합니다.

### 1.4 가명정보 과학적 연구 특례(제28조의2~)의 범위
- **제28조의2 제1항**: 통계작성·**과학적 연구**·공익적 기록보존을 위해 **정보주체 동의 없이 가명정보를 처리**할 수 있습니다. 조문에 민감정보를 제외한다는 문구는 없습니다.
- **오해 주의**: 이 조항은 "이미 적법하게 가진 개인정보를 가명처리해 연구에 쓰는 것"의 근거입니다. **앱 사용자에게서 처음 수집하는 행위 자체를 동의 없이 할 수 있다는 뜻이 아닙니다.** 수집 단계에는 제15조·제23조가 적용된다는 것이 조문 구조상의 해석입니다(개인정보보호위원회의 명시 문구는 **[미확인]**).
- 의미 있는 쓰임:
  - (a) 동의 받아 모은 자료를 **처음 동의한 목적과 조금 다른 후속 분석**에 가명처리해 쓸 때
  - (b) 다른 연구자에게 **가명정보를 제공**할 때. 제28조의2 제2항에 따라 특정 개인을 알아보는 데 쓰일 수 있는 정보는 빼야 합니다.
- 이 특례를 쓰면 지켜야 할 것:
  - 제28조의4: 추가정보 분리 보관, 처리 기록을 **파기 후 3년 이상** 보관
  - 제28조의5: 재식별 금지. 식별 가능한 정보가 생기면 즉시 중지·파기
  - 제30조 제1항 제4의2호: 처리방침에 가명정보 처리 사항 기재
- 주의: 제28조의7에 따라 가명정보에는 제37조(처리정지 요구) 등이 적용되지 않습니다. 하지만 **우리는 동의를 근거로 모으므로 철회권을 그대로 보장**하는 편이 신뢰에 맞습니다. 처리방침에는 "가명 통계로 이미 합쳐진 결과는 되돌릴 수 없음"을 적습니다.
- 지침: 개인정보보호위원회 「가명정보 처리 가이드라인」이 2026.3월 위험도 기반으로 개정된 것으로 보입니다([보도](https://byline.network/2026/03/31-293/), [KISA 자료실](https://www.kisa.or.kr/2060202)). 원문 링크는 **[미확인]** 입니다. [PIPC 가명처리 안내](https://www.pipc.go.kr/np/default/page.do?mCode=D040010000)도 참고하세요.

### 1.5 파기·철회·처리방침
- 제21조: 보유기간이 지나거나 목적을 달성하면 지체 없이 파기합니다.
- 제37조: 동의 철회·처리정지를 요구할 수 있고, 철회하면 지체 없이 파기합니다. → 앱 안 '참여 그만두기' + '모두 지우기'.
- 제30조: 처리방침을 작성해 공개합니다(보호책임자 연락처 포함). → [privacy-policy-draft.md](privacy-policy-draft.md)

### 1.6 처리위탁·국외 이전
- 서버 업체(Firebase=Google, Supabase 등)는 **처리 수탁자**이므로 처리방침에 공개해야 합니다(제26조).
- 서버가 해외에 있으면 제28조의8(국외 이전)에 따라 별도 동의를 받거나, 처리방침에 이전받는 자·국가·항목 등을 공개해야 합니다.
- **서울 리전**(Firebase `asia-northeast3`, Supabase `ap-northeast-2`)을 쓰면 쟁점이 크게 줄어듭니다. 다만 업체가 미국 법인이라는 점은 남으므로 처리방침에 정확히 적습니다.

## 2. 생명윤리법·IRB ([법률](https://www.law.go.kr/법령/생명윤리및안전에관한법률) · [시행규칙](https://www.law.go.kr/법령/생명윤리및안전에관한법률시행규칙))

### 2.1 이 수집이 '인간대상연구'인가
- 법 제2조 제1호와 시행규칙 제2조 제1항은 다음을 인간대상연구에 포함합니다.
  - 의사소통 등 상호작용을 통한 연구(설문 포함)
  - 개인을 식별할 수 있는 정보를 이용하는 연구
- 앱 설문으로 증상을 묻는 것은 **해당 가능성이 높습니다**.
- 제15조 제1항: 연구 전에 IRB 심의를 받습니다. 제16조: 서면동의(전자문서 포함)를 받고 8개 항목을 알립니다.

### 2.2 심의 면제가 되나
- 시행규칙 제13조 제1항 제2호의 면제 조건은 "연구대상자가 특정되지 않고 「개인정보 보호법」 제23조에 따른 **민감정보를 수집하거나 기록하지 않는** 연구"입니다.
- → 증상 점수를 민감정보로 본다면 **이 면제 조건에 맞지 않을 가능성이 큽니다**.
- 면제 여부도 **연구자 스스로 판단하지 말고 IRB에서 '면제 확인'을 받는 것**이 관행입니다.

### 2.3 개인 연구자가 쓸 수 있는 곳 — 공용기관생명윤리위원회(공용IRB)
- 법 제12조 제1항 제2호: **기관에 소속되지 않은 연구자**도 공용IRB에 심의를 맡길 수 있습니다. → 회장님 같은 개인 개발자도 이용할 수 있습니다.
- 신청: [public.irb.or.kr](https://public.irb.or.kr) (e-IRB). 운영 기관은 [국가생명윤리정책원](https://nibp.kr)이고, 사무국은 irb@nibp.kr · 02-454-9521 입니다.
- 준비물:
  - 생명윤리교육 이수증(최근 2년 이내로 안내됨, 공용위원회 교육은 무료라는 공지가 있음)
  - 연구계획서
  - 동의서 → [consent-draft.md](consent-draft.md) 를 바탕으로 작성
  - 설문지
  - 개인정보 관리 계획 → [DATA_PLAN.md](DATA_PLAN.md)
- 비용: 2차 자료 기준으로 개인·무연구비 신규심의 약 5만 원, 면제 신청 약 5만 원입니다 **[미확인 — 사무국 확인 필요]**.
- 기간: 대학 IRB 기준으로 면제·신속심의는 약 1개월이고, 2~3개월 전 신청이 권고됩니다(공용IRB 기준 **[미확인]**).

### 2.4 학술지 요건
- [ICMJE 권고](https://www.icmje.org/recommendations/browse/roles-and-responsibilities/protection-of-research-participants.html): 독립 심의기구의 승인을 받고, 논문에 동의 획득 사실을 적어야 합니다.
- **IRB 승인 전에 모은 자료는 논문에 쓰기 어렵다**고 보고 계획을 세웁니다. 1단계를 "앱 개선용 내부 통계"로만 시작하고 논문용 수집은 IRB 승인 뒤에 따로 시작하는 방법도 있습니다. 이 경우 두 목적을 동의서에 구분해 적습니다.

## 3. Google Play

| 정책 | 우리에게 생기는 의무 | 출처 |
|---|---|---|
| User Data | ① Play Console과 **앱 안 모두**에 처리방침 링크. 누구나 열 수 있는 URL이어야 하고 PDF는 안 됨 ② **앱 안 눈에 띄는 고지(prominent disclosure)**: 처리방침에만 두면 안 되고, 동의 요청 직전에 보여야 하며, 버튼·체크 같은 명시적 행동으로 동의를 받음 ③ 동의 전에는 수집 금지 | [User Data](https://support.google.com/googleplay/android-developer/answer/10144311) |
| Data safety | "collect = 기기 밖으로 전송". **Health info(symptoms)**, **App activity**(설문 응답), 앱이 만든 ID를 쓰면 **Device or other IDs** 해당 여부 검토. 모두 **Optional** 로 표시할 수 있음(거부해도 앱이 작동하므로). 전송 암호화 ✓, 삭제 요청 방법 ✓ | [Data safety](https://support.google.com/googleplay/android-developer/answer/10787469) |
| Health Content and Services | **모든 개발자가 Health apps declaration form을 작성**해야 함. 건강 기능이 있으면 주목적이 아니어도 범위에 들어감. **Human Subjects Research** 조항: 참여자의 informed consent를 받고, 면제가 아니면 IRB 또는 동등한 윤리위원회 승인을 받으며, 요청 시 증빙 제출 | [Health](https://support.google.com/googleplay/android-developer/answer/16679511?hl=en) · [카테고리 설명](https://support.google.com/googleplay/android-developer/answer/13996367?hl=en) |
| Families | 타깃 연령에 아동을 넣지 않으면 적용 가능성이 낮음. 연구 참여는 만 14세 미만을 차단 | [Families](https://support.google.com/googleplay/android-developer/answer/9893335) |

- Human Subjects Research 유형은 "credentialed researchers"용으로 설명돼 있습니다. 개인 개발자가 이 유형을 골라야 하는지는 **[미확인]** 입니다. 신고서에 건강 기능을 정직하게 적고, IRB 승인서를 보관해 두는 것이 안전합니다.
- **INTERNET 권한**은 `normal` 보호 수준이라 설치할 때 자동으로 허용되고 실행 중 권한 창이 뜨지 않습니다([Manifest.permission](https://developer.android.com/reference/android/Manifest.permission#INTERNET)). 사용자가 따로 눈치챌 수단이 없으므로 **앱 안 고지와 README·처리방침의 통신 문구 갱신이 특히 중요**합니다. 현재 README와 STUDY_PROTOCOL은 "업데이트 확인에만 씀, 기록·센서 값은 어디로도 보내지 않음"이라고 약속하고 있습니다.

## 4. 해외 사용자 — GDPR ([gdpr-info.eu](https://gdpr-info.eu))
- [제3조 제2항](https://gdpr-info.eu/art-3-gdpr/): EU 밖 개발자라도 EU 안 사람에게 서비스를 제공하면 적용될 수 있습니다.
- [제4조](https://gdpr-info.eu/art-4-gdpr/) 제15호: 건강 데이터의 정의. 같은 조 제5호(가명처리)를 해도 여전히 개인정보입니다(Recital 26).
- [제9조](https://gdpr-info.eu/art-9-gdpr/): 건강 데이터는 원칙적으로 처리 금지입니다. 예외는 제2항 (a) **명시적 동의**입니다. (j) 연구 예외는 EU·회원국 법률 근거가 필요해 한국 개인 연구자가 쓰기 어렵습니다.
- [제7조 제3항](https://gdpr-info.eu/art-7-gdpr/): 철회는 동의만큼 쉬워야 합니다. [제8조](https://gdpr-info.eu/art-8-gdpr/): 아동 동의 연령은 16세(회원국이 13세까지 낮출 수 있음)입니다.
- [제27조](https://gdpr-info.eu/art-27-gdpr/): EU 대리인을 지정해야 합니다. 면제는 "간헐적이고 제9조 데이터를 대규모로 처리하지 않는" 경우뿐이라 건강 연구는 면제가 어렵습니다.
- **권장**: 연구 참여 화면은 **기기 지역이 대한민국일 때만** 보이게 하고, 동의서에 "대한민국 거주자, 만 14세 이상"을 명시합니다.
  - Play 배포 국가 자체를 한국으로 좁히면 더 확실합니다. 앱 기능은 전 세계에 두고 연구만 막는 방식이 GDPR 적용을 완전히 피하는지는 **[미확인]** 이지만, EU 사용자에게서 건강 데이터를 받지 않으면 핵심 위험은 사라집니다.

## 5. 출시 전 확인 목록
- [ ] 공용IRB 사무국(02-454-9521)에 "앱 기반 익명·가명 설문, 멀미 증상 0~10, 성인, 비대면" 연구가 면제 대상인지, 신속심의 대상인지 문의
- [ ] 생명윤리교육 이수
- [ ] 서버 서울 리전, 쓰기 전용 규칙, 2단계 인증 설정 ([DATA_PLAN.md](DATA_PLAN.md) §6)
- [ ] 처리방침을 공개 URL(GitHub Pages 등)에 게시하고 Play Console에 등록
- [ ] 앱 안 동의 화면(눈에 띄는 고지) 구현. 필수 2개 + 선택 3개 체크, 만 14세 확인, 한국 지역 확인
- [ ] Data safety 갱신(Health info·App activity·IDs, Optional, 암호화, 삭제 가능)과 Health apps declaration 갱신
- [ ] README "인터넷" 문단과 STUDY_PROTOCOL §6의 "연구 기록은 어디로도 보내지 않음" 문구를 **기능 출시와 같은 버전에서** 수정
- [ ] 동의 버전·시각을 서버에 같이 기록(동의 입증용)
- [ ] 가명정보 처리 기록 대장 작성(제28조의4, 파기 후 3년 보관)

## 6. 출처 모음
- 개인정보보호법 https://www.law.go.kr/법령/개인정보보호법 · 시행령 https://www.law.go.kr/법령/개인정보보호법시행령
- 생명윤리법 https://www.law.go.kr/법령/생명윤리및안전에관한법률 · 시행규칙 https://www.law.go.kr/법령/생명윤리및안전에관한법률시행규칙
- 공용IRB https://public.irb.or.kr · 국가생명윤리정책원 https://nibp.kr
- PIPC 가명처리 안내 https://www.pipc.go.kr/np/default/page.do?mCode=D040010000 · 안내서 게시판 https://www.pipc.go.kr/np/cop/bbs/selectBoardList.do?bbsId=BS217&mCode=D010030000
- ICMJE https://www.icmje.org/recommendations/browse/roles-and-responsibilities/protection-of-research-participants.html
- Google Play User Data https://support.google.com/googleplay/android-developer/answer/10144311 · Data safety https://support.google.com/googleplay/android-developer/answer/10787469 · Health https://support.google.com/googleplay/android-developer/answer/16679511 · Families https://support.google.com/googleplay/android-developer/answer/9893335
- Android INTERNET 권한 https://developer.android.com/reference/android/Manifest.permission#INTERNET
- GDPR https://gdpr-info.eu/art-9-gdpr/ 외


## v0.8.0 추가 점검 (2026-12-01)

- `weak_score`(수동 신호로 짐작한 불편 정도)는 이용자가 답한 값이 아니라 앱이 **만들어 낸 건강 관련 추정값**이다. 개인정보보호법 제23조 민감정보(건강)로 보고 건강 정보 별도 동의자에게만 보낸다(`ResearchSchema.HEALTH_FIELDS`, 서버 규칙 `consent_health`). `quick_feel`(한 번 누르기)도 같음.
- 새 항목은 동의 문구 2판으로만(1판 동의자는 다시 참여해야). 개인정보처리방침 1.1 게시.
- 기기 안 AI 학습 기록은 기기 밖으로 나가지 않아 '수집·제공'이 아니다. 백업 제외(`allowBackup=false`, data_extraction_rules 전부 제외), 앱 안 삭제 버튼, 최근 80탑승·180일만 보관.
