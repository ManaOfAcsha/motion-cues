package io.github.manaofacsha.ridedots.i18n

import java.util.Locale

/**
 * v0.15.0 다국어(영어 + 한국어). 2026-12-16 전 세계 출시로 화면 틀(XML) 기본 언어를 영어로 바꿨다(res/values=영어, res/values-ko=한국어).
 *
 * 화면 틀(XML) 글은 안드로이드 표준대로 res/values(영어, 기본)·res/values-ko(한국어) 문자열로 둔다.
 * 코드 안에서 만드는 글(알림, 상태 문구, 기록 요약 등)은 [r] 로 두 언어를 나란히 적는다.
 *  - 안드로이드 없이 도는 단위 테스트에서도 그대로 쓸 수 있고(기본 한국어), 두 언어가 한 줄에 있어 한쪽만 고쳐지는 일이 적다.
 * 언어는 앱별 언어 설정(안드로이드 13+, res/xml/locales_config.xml) 또는 기기 언어를 따른다. 한국어가 아니면 영어.
 */
object T {
    /** 테스트에서 강제로 바꿀 때만 쓴다(null 이면 기기·앱 언어) */
    @Volatile var override: String? = null

    val en: Boolean get() = (override ?: Locale.getDefault().language) != "ko"

    fun r(ko: String, en: String): String = if (this.en) en else ko
}
