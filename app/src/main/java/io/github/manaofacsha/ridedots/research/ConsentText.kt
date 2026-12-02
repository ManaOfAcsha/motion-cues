package io.github.manaofacsha.ridedots.research

import io.github.manaofacsha.ridedots.i18n.T

/**
 * 연구 참여 동의 화면 문구(동의 버전 [ResearchSchema.CONSENT_VER] = "2", v0.8.0). 문구 내용을 바꾸면 버전을 올리고 서버 규칙 허용 목록도 고친다.
 * 원안: docs/consent-draft.md, 처리방침: [PRIVACY_URL] (server/hosting/privacy.html, 같은 내용을 유지할 것)
 * 쉬운 한국어, 항목마다 '무엇을, 왜, 얼마나' + 거부할 권리(개인정보보호법 제15조 제2항), 민감정보 별도 동의(제23조),
 * 국외 보관 별도 동의(제28조의8), 성인만(만 19세 이상: 생명윤리법상 미성년자 연구는 법정대리인 동의 필요, 레드팀 H5).
 *
 * v0.15.0 다국어: 문구는 모두 getter 라서 앱 언어가 바뀌면 바로 따라간다([T.r]). 영어는 한국어 원문의 충실한 번역이다.
 * 같은 판 안에서 표기만 다듬었고(가운뎃점, 줄표 제거) 항목, 목적, 보관 기간, 받는 곳, 권리는 바꾸지 않았다.
 */
object ConsentText {
    const val PRIVACY_URL = "https://ridedots.web.app/privacy"
    /** 공개 문의(누구나 봄) */
    const val CONTACT_URL = "https://github.com/ManaOfAcsha/motion-cues/issues"
    /** 비공개 요청(삭제, 열람 등 참여 번호가 필요한 일). GitHub 비공개 신고 양식, 개발자만 봄 */
    const val PRIVATE_URL = "https://github.com/ManaOfAcsha/motion-cues/security/advisories/new"
    val KEEP_UNTIL: String get() = T.r(
        "연구가 끝날 때까지(늦어도 2031년 12월 31일). 1년 동안 새 기록이 없으면 자동 삭제. 그만두면 바로 삭제",
        "Until the study ends (no later than December 31, 2031). Deleted automatically after 1 year with no new records. Deleted right away if you leave the study")

    val INTRO_TITLE: String get() = T.r("멀미 연구 참여 (선택)", "Join the motion sickness study (optional)")
    /** v0.10.0 첫 화면에 보이는 요약(아이콘 + 한 줄). 전문 [INTRO] 는 '자세히 ▸' 안에. */
    val INTRO_SHORT: List<Pair<String, String>> get() = listOf(
        "📊" to T.r("탑승 요약 숫자만 보내요", "Only ride summary numbers are sent"),
        "🙅" to T.r("이름, 위치, 연락처는 안 받아요", "No name, location, or contacts"),
        "↩" to T.r("언제든 그만두면 지워요", "Leave anytime and your data is deleted"),
        "📱" to T.r("안 해도 앱은 똑같아요", "The app works the same if you don't join"),
    )
    /** 저장, 이용, 그만두기 요약. 전문 [WHERE] 는 '자세히 ▸' 안에. */
    val WHERE_SHORT: List<Pair<String, String>> get() = listOf(
        "🏢" to T.r("서울 서버(Google Firebase)에 저장해요", "Stored on a server in Seoul (Google Firebase)"),
        "🔒" to T.r("개발자 1명만 분석하고, 통계로만 공개해요", "Only the developer analyzes it. Only statistics are published"),
        "🗑" to T.r("앱을 지우기 전에 '그만두기'를 눌러 주세요", "Tap \"Leave the study\" before uninstalling"),
    )
    val INTRO: List<String> get() = listOf(
        T.r("RideDots는 무료 앱이에요. 개발자(개인)는 '어떤 상황에서 멀미가 나고, 점이 언제 도움이 되는지' 알아보고 앱을 고치려고 해요.",
            "RideDots is a free app. The developer (an individual) wants to learn when motion sickness happens and when the dots help, and use that to improve the app."),
        T.r("참여하면 탑승이 끝날 때마다 **요약 숫자**(탑승 후 질문을 켰다면 그 답도)가 연구 서버(Google Firebase, 서울)로 가요. 질문은 선택이라 안 받아도 참여할 수 있어요. 원래 센서 기록과 정확한 시각은 보내지 않아요.",
            "If you join, **summary numbers** (plus your answers, if you turned on after-ride questions) go to the study server (Google Firebase, Seoul) after each ride. The questions are optional, so you can join without them. Raw sensor data and exact times are not sent."),
        T.r("이름, 전화번호, 이메일, 위치(GPS), 연락처, 사진, 광고 ID, 기기 번호, 폰 모델은 **받지 않아요.** 글을 직접 쓰는 칸도 없어요.",
            "We **don't collect** your name, phone number, email, location (GPS), contacts, photos, advertising ID, device ID, or phone model. There are no free-text fields either."),
        T.r("참여하지 않아도 앱은 똑같이 작동해요. 점 표시 방식도 바뀌지 않아요.",
            "The app works the same if you don't join. The way the dots are shown doesn't change either."),
        T.r("언제든 '그만두기'를 한 번 누르면 보내기를 멈추고, 서버에 보낸 내 기록을 지워요.",
            "Tap \"Leave the study\" once, anytime. Sending stops and the records you sent to the server are deleted."),
        T.r("보상은 없어요. 아직 윤리 심의(IRB)를 받지 않은 개인 연구라서, 지금 모은 자료는 앱 개선용 통계와 연구 준비에만 써요. " +
            "논문에 쓰기 전에는 심의를 받고, 필요하면 다시 동의를 여쭤요. 심의를 받으면 이 화면과 처리방침에 알릴게요.",
            "There is no compensation. This is a personal study that has not had an ethics review (IRB) yet, so the data collected now is used only for app-improvement statistics and study preparation. " +
                "Before using it in a paper, we will get a review and ask for your consent again if needed. Once reviewed, we will announce it on this screen and in the privacy policy."),
    )

    val AGE_Q: String get() = T.r("만 19세 이상인가요?", "Are you 19 or older?")
    val AGE_NO: String get() = T.r("만 19세 이상만 참여할 수 있어요.\n앱은 그대로 쓰시면 돼요. 이 답은 저장하지 않아요.",
        "Only people 19 or older can join.\nYou can keep using the app. Your answer is not saved.")
    val KOREA_Q: String get() = T.r("지금 대한민국에 살고 있나요?", "Do you currently live in South Korea?")
    val KOREA_NO: String get() = T.r("지금은 대한민국에 사는 분만 참여할 수 있어요.\n앱은 그대로 쓰시면 돼요. 이 답은 저장하지 않아요.",
        "For now, only people living in South Korea can join.\nYou can keep using the app. Your answer is not saved.")

    /** 늘 보이는 요약 줄과 전문의 이름표(무엇을, 누가, 왜, 얼마나, 거부) */
    val K_WHAT: String get() = T.r("무엇을", "What")
    val K_WHO: String get() = T.r("누가", "Who")
    val K_WHY: String get() = T.r("왜", "Why")
    val K_KEEP: String get() = T.r("얼마나", "How long")
    val K_REFUSE: String get() = T.r("거부", "Saying no")

    /**
     * [short] = v0.10.0 화면에 늘 보이는 요약(무엇, 왜, 얼마나, 거부권 각 한 줄. 레드팀: 핵심 고지 항목은 접지 않는다).
     * 전문([rows], [note])은 지우지 않고 '자세히 ▸' 안에 그대로 둔다. 동의 문구 내용은 바뀌지 않아 CONSENT_VER 유지.
     */
    data class Item(val tag: String, val title: String, val rows: List<Triple<String, String, String>>, val note: String, val check: String,
                    val headline: String = title, val short: List<Pair<String, String>> = emptyList())

    val RIDE: Item get() = Item(
        T.r("필수", "Required"), T.r("연구용 탑승 요약 수집 및 이용", "Collection and use of ride summaries for research"),
        listOf(
            Triple(T.r("무작위 참여 번호(앱이 만든 번호, 기기 번호 아님), 앱 버전, 안드로이드 버전(숫자 하나), 동의한 날, 동의 문구 버전, 동의한 항목",
                    "Random participant ID (made by the app, not a device ID), app version, Android version (one number), consent date, consent text version, and the items you agreed to"),
                T.r("기록을 한 사람 단위로 묶고, 오류를 거르고, 동의를 증명하려고",
                    "To group records by person, filter out errors, and prove consent"), KEEP_UNTIL),
            Triple(T.r("탑승 요약: 몇 번째 탑승인지, 주(연도-주차)와 요일, 시간대(새벽, 출근, 낮, 퇴근, 밤의 5구간), 탑승 시간(5분 단위), " +
                    "점 설정과 상황 설정 이름, 흔들림 요약 숫자(평균 흔들림, 큰 흔들림, 느린 흔들림 양, 폰 기울기), 점이 보인 비율과 화면 꺼진 시간, " +
                    "앱 작동 상태(센서 종류, 센서 멈춤 횟수, 끝난 이유), 설문까지 걸린 시간, " +
                    "점 모양(균일 또는 깊이)과 완화법 이름, 화면을 끊지 않고 본 최장 시간(분), 타는 중에 직접 껐는지",
                    "Ride summary: ride number, week (year-week) and weekday, time of day (5 bands: early morning, morning commute, daytime, evening commute, night), ride length (in 5-minute steps), " +
                        "dot settings and situation preset names, motion summary numbers (average shaking, strong shaking, slow sway amount, phone tilt), share of time the dots were visible and screen-off time, " +
                        "app status (sensor type, sensor stall count, why the ride ended), time until the survey, " +
                        "dot style (uniform or depth) and relief method name, longest continuous screen time (minutes), and whether you turned it off yourself during the ride"),
                T.r("흔들림, 시간대, 설정이 멀미와 어떤 관계인지 보려고",
                    "To see how motion, time of day, and settings relate to motion sickness"), KEEP_UNTIL),
            Triple(T.r("설문 중 건강과 무관한 답: 탈것 종류, 화면으로 한 일, 앉은 방향",
                    "Survey answers unrelated to health: vehicle type, what you did on the screen, seat direction"),
                T.r("상황별 차이를 보려고", "To compare situations"), KEEP_UNTIL),
        ),
        T.r("동의하지 않을 수 있어요. 그러면 연구 참여만 안 되고 앱 사용에는 아무 제한이 없어요.",
            "You may refuse. If you do, you just can't join the study. There are no limits on using the app."),
        T.r("위 내용을 읽었고 동의해요. (필수)", "I have read the above and agree. (Required)"),
        headline = T.r("탑승 요약 보내기", "Send ride summaries"),
        short = listOf(
            K_WHAT to T.r("흔들림, 시간대, 설정 요약 숫자", "Summary numbers for motion, time of day, and settings"),
            K_WHY to T.r("멀미와 어떤 관계인지 분석", "Analyze how they relate to motion sickness"),
            K_KEEP to T.r("연구 끝까지(최대 2031년)", "Until the study ends (2031 at the latest)"),
            K_REFUSE to T.r("할 수 있어요. 앱은 그대로예요", "You can. The app works the same")),
    )

    val OVERSEAS: Item get() = Item(
        T.r("필수, 국외 보관", "Required, stored abroad"), T.r("익명 계정 정보의 국외(미국) 보관", "Storage of anonymous account data abroad (United States)"),
        listOf(
            Triple(T.r("받는 곳: Google LLC (Firebase 인증)\n연락처: support.google.com/policies/contact/general_privacy_form\n나라: 미국\n" +
                    "항목: 앱이 만든 익명 계정 번호, 계정 만든 시각과 마지막 접속 시각, 접속 기록(IP 주소)",
                    "Recipient: Google LLC (Firebase Authentication)\nContact: support.google.com/policies/contact/general_privacy_form\nCountry: United States\n" +
                        "Items: anonymous account ID made by the app, account creation time and last sign-in time, access logs (IP address)"),
                T.r("보낼 때 '이 번호의 주인만 자기 기록을 쓰고 지울 수 있게' 확인하려고(연구 기록 자체는 서울에 저장)",
                    "To check, when records are sent, that only the owner of this ID can write and delete their own records (the study records themselves are stored in Seoul)"),
                T.r("참여하는 동안. 그만두면 계정을 바로 지워요(Google의 보안 기록은 Google 정책에 따라 일정 기간 남을 수 있어요)",
                    "While you take part. If you leave, the account is deleted right away (Google's security logs may remain for a period under Google's policies)")),
        ),
        T.r("언제, 어떻게: 참여를 시작할 때와 기록을 보낼 때 인터넷으로 보내요(암호화). Google은 운영과 지원을 위해 서울 밖에서 서버에 접근할 수도 있어요. " +
            "동의하지 않을 수 있어요. 그러면 연구 참여만 안 돼요.",
            "When and how: over the internet (encrypted), when you start taking part and when records are sent. Google may access the servers from outside Seoul for operations and support. " +
                "You may refuse. If you do, you just can't join the study."),
        T.r("익명 계정 정보의 국외 보관에 동의해요. (필수)", "I agree to my anonymous account data being stored abroad. (Required)"),
        headline = T.r("익명 계정을 미국에 보관", "Anonymous account stored in the US"),
        short = listOf(
            K_WHAT to T.r("익명 계정 번호, 접속 기록(IP)", "Anonymous account ID, access logs (IP)"),
            K_WHO to T.r("Google LLC, 미국", "Google LLC, United States"),
            K_WHY to T.r("내 기록은 나만 쓰게 확인", "Make sure only you can write your records"),
            K_KEEP to T.r("참여하는 동안", "While you take part"),
            K_REFUSE to T.r("할 수 있어요. 참여만 안 돼요", "You can. You just can't join")),
    )

    val HEALTH: Item get() = Item(
        T.r("선택, 민감정보", "Optional, sensitive data"), T.r("건강 관련 정보 수집 및 이용 (별도 동의)", "Collection and use of health-related data (separate consent)"),
        listOf(
            Triple(T.r("멀미 정도 점수 0~10(설문을 켰을 때), 탑승 끝 한 번 누르기(괜찮음, 조금, 불편), 앱이 사용 패턴으로 짐작한 불편 정도(0~0.7), " +
                    "'속 불편해요'를 누른 때(탑승 시작 후 몇 분), 편두통이나 어지럼 진단을 받은 적 있는지(답하지 않아도 됨), '멀미 심함' 설정을 썼는지",
                    "Motion sickness score from 0 to 10 (if the survey is on), one-tap rating at the end of a ride (fine, a little, uncomfortable), discomfort level the app estimates from usage patterns (0 to 0.7), " +
                        "when you tapped \"I feel sick\" (minutes after the ride started), whether you have ever been diagnosed with migraine or dizziness (you don't have to answer), and whether you used the \"Strong motion sickness\" preset"),
                T.r("점이 멀미를 줄이는지, 누구에게 잘 듣는지 분석하려고",
                    "To analyze whether the dots reduce motion sickness and who they work best for"), KEEP_UNTIL),
        ),
        T.r("멀미 증상은 건강에 관한 정보(민감정보)라서 따로 여쭤요. 동의하지 않아도 참여할 수 있어요. 그러면 위 항목은 보내지 않고 이 휴대폰에만 남아요. " +
            "이 동의만 거두고 싶으면 '그만두기'를 누른 뒤 다시 참여하면서 체크를 빼 주세요(새 번호로 시작해요).",
            "Motion sickness symptoms are health information (sensitive data), so we ask separately. You can join without agreeing. If you don't agree, the items above are not sent and stay only on this phone. " +
                "To withdraw only this consent, tap \"Leave the study\", then join again and leave this box unchecked (you will start with a new ID)."),
        T.r("건강 관련 정보 제공에 **따로** 동의해요. (선택)", "I **separately** agree to provide health-related data. (Optional)"),
        headline = T.r("멀미 점수 보내기", "Send motion sickness scores"),
        short = listOf(
            K_WHAT to T.r("멀미 점수, '속 불편해요'를 누른 때", "Motion sickness scores, when you tapped \"I feel sick\""),
            K_WHY to T.r("점 효과 분석", "Analyze how well the dots work"),
            K_KEEP to T.r("연구 끝까지(최대 2031년)", "Until the study ends (2031 at the latest)"),
            K_REFUSE to T.r("안 해도 참여할 수 있어요", "You can still join without it")),
    )

    val PROFILE: Item get() = Item(
        T.r("선택", "Optional"), T.r("내 정보 (한 번만 물어요. 언제든 고치거나 '답하지 않음'을 고를 수 있어요)",
            "About you (asked once. You can edit it or choose \"Prefer not to say\" anytime)"),
        listOf(Triple(T.r("나이대(10년 단위), 성별('답하지 않음' 선택 가능), 평소 멀미 정도 설문(MSSQ 단축형, 1~2분)",
                "Age group (10-year bands), sex (you can choose \"Prefer not to say\"), usual motion sickness questionnaire (MSSQ short form, 1 to 2 minutes)"),
            T.r("사람마다 효과가 다른지 보려고", "To see whether the effect differs from person to person"), KEEP_UNTIL)),
        T.r("동의하지 않아도 참여할 수 있어요.", "You can join without agreeing."),
        T.r("나이대, 성별, 평소 멀미 정도 제공에 동의해요. (선택)", "I agree to provide my age group, sex, and usual motion sickness level. (Optional)"),
        headline = T.r("나이대와 멀미 성향", "Age group and motion sickness tendency"),
        short = listOf(
            K_WHAT to T.r("나이대, 성별, 평소 멀미", "Age group, sex, usual motion sickness"),
            K_WHY to T.r("사람마다 다른지 보기", "See how people differ"),
            K_KEEP to T.r("연구 끝까지(최대 2031년)", "Until the study ends (2031 at the latest)"),
            K_REFUSE to T.r("안 해도 참여할 수 있어요", "You can still join without it")),
    )

    val ITEMS: List<Item> get() = listOf(RIDE, OVERSEAS, HEALTH, PROFILE)

    val WHERE: List<String> get() = listOf(
        T.r("저장하는 곳: Google Firebase(Cloud Firestore) 서울 리전. Google이 저장과 인증을 대신 처리해요(처리 위탁). 보낼 때는 암호화(HTTPS)해요.",
            "Where it's stored: Google Firebase (Cloud Firestore), Seoul region. Google handles storage and authentication on our behalf (outsourced processing). Data is encrypted when sent (HTTPS)."),
        T.r("앱에서는 누구도(나 자신도) 서버 기록을 읽을 수 없게 막아 두었어요. 연구자(개발자 1명)만 관리 도구로 내려받아 분석해요. " +
            "내가 보낸 내용은 앱의 '보낸 데이터 보기'(이 휴대폰 사본)에서 볼 수 있어요.",
            "No one, not even you, can read the server records from the app. Only the researcher (the one developer) downloads them with an admin tool for analysis. " +
                "You can see what you sent under \"View sent data\" in the app (a copy on this phone)."),
        T.r("서버가 문서를 받은 시각은 Google이 자동으로 남기지만, 분석에는 쓰지 않아요.",
            "Google automatically records when the server received each document, but we don't use it for analysis."),
        T.r("결과는 개인을 알아볼 수 없는 통계로만 보고서와 앱 안내(심의 후에는 논문)에 써요. 원본은 공개하지 않고, 남에게 주지 않아요.",
            "Results are used only as statistics that can't identify anyone, in reports and in-app guides (and in papers after review). Raw data is never published or given to anyone else."),
        T.r("그만두기: 내 기록 탭 > 연구 참여 > '그만두기'. 바로 보내기를 멈추고, 서버의 내 기록과 익명 계정을 지우고, 안 보낸 대기열도 지워요. " +
            "지웠다는 증빙(참여 번호, 날짜, 지운 개수)만 연구가 끝날 때까지 개발자 컴퓨터에 남겨요. 이미 만든 통계 결과는 되돌릴 수 없어요.",
            "Leaving: My records tab > Study > \"Leave the study\". Sending stops right away, your server records and anonymous account are deleted, and the unsent queue is deleted too. " +
                "Only proof of deletion (participant ID, date, number deleted) is kept on the developer's computer until the study ends. Statistics already produced can't be undone."),
        T.r("앱을 지우면 앱에서는 더 이상 지울 수 없어요. 앱을 지우기 전에 '그만두기'를 눌러 주세요. 잊었더라도 1년 동안 새 기록이 없으면 자동으로 지워요.",
            "Once you uninstall the app, you can't delete your data from the app anymore. Please tap \"Leave the study\" before uninstalling. If you forget, your data is deleted automatically after 1 year with no new records."),
        T.r("참여 번호가 필요한 요청(삭제, 열람)은 비공개 창구(GitHub 비공개 신고 양식)로 보내 주세요. 일반 문의는 GitHub Issues로 보내 주세요. " +
            "GitHub Issues는 공개 게시판이라 참여 번호나 건강 정보는 쓰지 마세요. 개인정보 침해신고센터: 118, 개인정보 분쟁조정위원회: 1833-6972",
            "Send requests that need your participant ID (deletion, access) through the private channel (GitHub private report form). Send general questions to GitHub Issues. " +
                "GitHub Issues is a public board, so don't post your participant ID or health information. Korea Personal Information Infringement Report Center: 118. Personal Information Dispute Mediation Committee: 1833-6972"),
    )

    val JOIN_BUTTON: String get() = T.r("동의하고 참여하기", "Agree and join")
    val LATER_BUTTON: String get() = T.r("나중에", "Later")

    val WITHDRAW_TITLE: String get() = T.r("연구 참여를 그만둘까요?", "Leave the study?")
    val WITHDRAW_BODY: String get() = T.r(
        "• 지금부터 아무것도 보내지 않아요.\n" +
            "• 서버에 보낸 내 기록과 익명 계정을 모두 지워요. 인터넷이 없으면 연결될 때 자동으로 지워요.\n" +
            "• 아직 안 보낸 기록(기기 안 대기열)은 바로 지워요.\n" +
            "• 지웠다는 증빙(참여 번호, 날짜, 개수)만 남고, 이미 만든 통계는 되돌릴 수 없어요.\n" +
            "• 이 휴대폰 안의 연구 기록과 예보 학습 기록은 그대로예요. 기록 지우기 버튼과 학습 기록 지우기 버튼으로 따로 지울 수 있어요.\n" +
            "• 다시 참여하면 새 참여 번호로 시작해요.",
        "• Nothing will be sent from now on.\n" +
            "• Your records and anonymous account on the server are all deleted. If you're offline, this happens automatically once you're connected.\n" +
            "• Records not sent yet (the queue on this device) are deleted right away.\n" +
            "• Only proof of deletion (participant ID, date, count) remains. Statistics already produced can't be undone.\n" +
            "• Study records and forecast learning data on this phone stay as they are. You can delete them separately with the buttons for deleting records and learning data.\n" +
            "• If you join again, you start with a new participant ID.")
}
