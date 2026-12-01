# 연구 데이터 서버 (v0.7.0~) — 구조·운영·내려받기

> 설계: [DATA_PLAN.md](DATA_PLAN.md) · 법·정책: [LEGAL_CHECK.md](LEGAL_CHECK.md) · 플레이 콘솔 답: [PLAY_DATA_SAFETY.md](PLAY_DATA_SAFETY.md)
> 공개 처리방침: **https://ridedots.web.app/privacy** (원본 `server/hosting/privacy.html`)

## 1. 한눈에
| 항목 | 값 |
|---|---|
| Firebase 프로젝트 | `perceptive-bay-127207` (표시 이름 "RideDots Research") |
| 요금제 | **Spark(무료)** · 결제 계정 연결 없음 → 한도를 넘으면 그날 요청이 거절될 뿐, 요금이 나올 수 없음 |
| 데이터베이스 | Cloud Firestore `(default)`, **서울 `asia-northeast3`**, 삭제 보호 켬 |
| 로그인 | Firebase Authentication **익명** 로그인(REST, SDK 없음). 계정 정보는 Google 이 미국에서 처리 → 국외 보관 별도 동의 |
| 웹 호스팅 | `ridedots.web.app` (처리방침 페이지만) |
| 앱 쪽 코드 | `app/.../research/` (`ResearchSync` 통신, `ResearchStore` 상태·대기열, `ResearchSchema` 필드, `ConsentText` 문구) |
| 서버 설정 | `server/` (`firebase.json`, `firestore.rules`, `hosting/`, `test_rules.py`) |
| 내려받기 | `scripts/export_research.py` (서비스 계정 키: 저장소 밖 `~/.config/motion-cues/research-sa.json`) |

**왜 이 프로젝트 ID 인가**: 2026-12-01 새 프로젝트를 만들려 했으나 Google 계정의 프로젝트 개수 한도에 걸렸다. 기존 프로젝트를 지우는 것은 되돌릴 수 없어서, 2016년에 만든 **비어 있던** 'My Project'(`perceptive-bay-127207`, 결제 계정 없음)를 재사용했다. 그 안의 옛 Datastore 데이터베이스(미국 nam5)는 종류·네임스페이스가 하나도 없는 빈 상태임을 확인한 뒤 지우고, 서울 리전 Firestore 로 다시 만들었다. 같은 프로젝트에 2016년 지도 API 테스트 키(`GoogleMapDistance_TEST`)가 있어, 지도 API 2개만 쓰도록 제한을 걸었다(원래 용도는 유지).
(처음 시도한 2013년 `returnnoticetest` 프로젝트는 옛 데이터(`NOTICE`)가 있어 손대지 않고 이름을 원래대로 되돌렸다. 그 프로젝트에는 Firebase 가 추가된 상태로 남아 있다 — 쓰지 않음, 비용 없음.)

## 2. 데이터 구조
```
participants/{uid}                 동의 기록 1개 (동의 버전·날짜·항목, 앱·안드로이드 버전)
participants/{uid}/profile/current 1회성 프로필(나이대·성별·MSSQ·편두통 여부 — 동의 범위만)
participants/{uid}/rides/{YYYYWww-NN}  탑승 1건 = 문서 1개 (주당 최대 60건: NN 00~59)
deletions/{uid}                    철회 증빙(날짜·지운 개수) — 내려받기 스크립트가 정리 후 지움
config/collection                  수집 스위치 { open: true/false } — 서비스 계정만 바꿈
```
필드 목록은 `ResearchSchema.kt` 와 `firestore.rules` 가 같고, `ResearchSchemaTest.rulesFileMatchesSchema` 가 둘을 비교한다.

**재식별 줄이기(레드팀 반영)**: 날짜 대신 ISO 주+요일, 시각 대신 시간대 5구간(새벽·출근·낮·퇴근·밤), 탑승 시간 5분 단위, 기기 모델·정확한 시각·위치 없음. 건강 동의가 없으면 '멀미 심함' 설정 이름도 '직접 설정'으로 뭉갠다.

## 3. 보안 규칙 요점 (`server/firestore.rules`)
- 앱(익명 로그인)은 **자기 uid 아래 만들기·지우기만**. 읽기·목록·수정은 모두 금지(자기 것도). 회장 내려받기는 서비스 계정(규칙 우회).
- 모든 문서: `hasOnly`(모르는 필드 거절) + 타입·범위·허용값 검사. 자유 텍스트 필드 없음.
- 건강 필드(`misc_max`·`misc_end`·`onset_min`·`migraine`, v0.8.0 `quick_feel`·`weak_score`)는 동의 문서의 `consent_health == true` 일 때만.
- v0.8.0 동의 문구 2판 항목(`dot_style`·`remedy`·`longest_use_min`·`stopped_in_vehicle`·`quick_feel`·`weak_score`)은 `consent_ver == '2'` 일 때만. 규칙은 요청당 식 평가 한도 때문에 `let` 으로 나눈 함수 4개(`rideF1~4`)로 검사.
- 동의 문서가 있어야 탑승·프로필·삭제 증빙을 만들 수 있음. 동의 문서는 `age19`·`korea`·필수 동의 2개가 모두 true 여야 함.
- 탑승 문서 이름이 '주-번호(00~59)'라 한 계정이 한 주에 만들 수 있는 탑승은 60건. 주는 최근 7주 안이어야 함(오프라인 대기열 감안).
- **수집 스위치**: `config/collection.open != true` 이면 새 문서를 받지 않는다. 지우기(철회)는 늘 된다.
- 규칙 평가 한도 때문에 탑승 검사는 `d.get(키, 기본값)` 으로 함수 호출을 줄였다(처음 버전은 선택 필드가 10개를 넘으면 거절됐다 — 실측으로 발견).

### 규칙 시험
```bash
python3 -I server/test_rules.py      # 실제 서버에 익명 계정 3개로 42가지 허용/거부 확인 → 만든 문서·계정 모두 삭제
python3 -I scripts/export_research.py --purge-test <출력 끝의 uid>   # 남은 삭제 증빙 1건 정리
```
2026-12-01 결과: **42/42 통과**(동의 전 쓰기·남의 uid·로그인 없음·모르는 필드·타입·범위·5분 단위·정확한 날짜 필드·9주 전·주 60건 초과·읽기·목록·수정·남의 문서 지우기·건강 동의 없는 멀미 점수·동의 없는 삭제 증빙(스팸)·수집 닫힘 등).
에뮬레이터는 쓰지 않았다(무거움). 규칙 문법은 `firebase deploy --only firestore:rules` 의 컴파일 검사로 확인.

## 4. 웹 API 키 (공개값)
`ResearchSync.API_KEY = AIzaSyC4KMeYiNfdNjNRj5OFvLpdlbwvGR6ZL0c` 는 **비밀이 아니다** — 앱 안에 들어가 누구나 꺼낼 수 있고, Firebase 에서 권한은 키가 아니라 보안 규칙이 정한다. 그래도 Google Cloud 에서 이 키에:
1. **안드로이드 앱 제한**: 패키지 `io.github.manaofacsha.ridedots` + 배포 서명 SHA-1 `FE:02:8C:3F:…:78:66` 만. (머리글 없이 부르면 403 — 확인함)
2. **API 제한**: Identity Toolkit · Secure Token · Cloud Firestore 3개만.
안드로이드 앱 제한은 머리글로 확인하므로 흉내 낼 수 있다(남용 방지 장치일 뿐, 보안 경계는 규칙). 디버그 빌드(다른 서명)는 이 키로 통신할 수 없다.

## 5. 남은 위험·한계 (레드팀)
- **익명 쓰기 남용**: 누구나 익명 계정을 만들어 그럴듯한 가짜 탑승을 쓸 수 있고(주당 60건×계정 수), 마음먹으면 무료 한도(쓰기 2만/일)를 하루 동안 소진시킬 수 있다. 돈은 나가지 않지만 그날 진짜 업로드가 미뤄진다(앱이 대기열에 두고 다시 보냄). 막으려면 **App Check(Play Integrity)** 가 필요한데 SDK·Play 설치본이 있어야 해서 GitHub 설치본과 맞지 않아 넣지 않았다. 분석할 때 비정상 패턴(한 계정이 매주 60건 등)은 걸러야 한다.
- Firebase 가 자동으로 만든 'Browser key' 도 익명 가입에 쓸 수 있다(규칙 때문에 권한은 같음).
- Firestore 문서의 서버 생성 시각(createTime)은 탑승 끝 시각과 가깝다. 내려받기 스크립트는 이 값을 쓰지 않는다.
- 익명 계정은 앱 삭제와 함께 사라지므로 앱을 지운 참여자는 앱에서 지울 수 없다 → 1년 활동 없음 자동 삭제로 대응.

## 6. 회장 운영 방법
```bash
python3 -I scripts/export_research.py                     # 내려받기 → ~/RideDots-research/<날짜>/{participants,profiles,rides}.csv
python3 -I scripts/export_research.py --delete-pid a1b2c3d4  # 비공개 창구로 받은 삭제 요청(참여 번호 앞 8자리)
python3 -I scripts/export_research.py --collection close     # 수집 즉시 중단(법률 자문·IRB 결과에 따라) / open / status
```
- 내려받을 때마다: 철회자 남은 문서 정리 → 1년 활동 없는 참여자 삭제 → 예전 CSV 에서 철회자 행 삭제 → 처리 기록(`~/.config/motion-cues/research-export-log.csv`) 한 줄.
- `~/RideDots-research/` 는 iCloud·Dropbox 등 동기화 폴더가 아니어야 한다(처리방침 약속). 메신저로 옮기지 말 것.
- 비공개 창구(GitHub 비공개 신고)로 온 요청은 **10일 안에** 처리한다(처리방침 약속).
- 무료 한도: 읽기 5만·쓰기 2만·삭제 2만/일, 저장 1 GiB. 탑승 1건 ≈ 1 KB.

### 서비스 계정 키 다시 만들기(잃어버렸거나 유출 의심 시)
Google Cloud 콘솔 > IAM > 서비스 계정 `research-export@perceptive-bay-127207.iam.gserviceaccount.com` > 키 > 기존 키 삭제 → 새 키(JSON) → `~/.config/motion-cues/research-sa.json` 에 저장하고 `chmod 600`. 역할은 `Cloud Datastore 사용자`(읽기·쓰기·지우기) 하나뿐이다. **저장소에 넣지 말 것.**

## 7. 처리방침·문구를 바꿀 때
1. `ConsentText.kt` 문구와 `server/hosting/privacy.html` 을 같이 고친다.
2. 동의 범위가 바뀌면 `ResearchSchema.CONSENT_VER` 를 올리고 `firestore.rules` 의 `consent_ver in [...]` 에 추가.
3. `cd server && firebase deploy --only firestore:rules,hosting` → `python3 -I server/test_rules.py`.
4. 이메일 창구가 생기면 `ConsentText.PRIVATE_URL`·처리방침 11번을 이메일로 바꾼다.
