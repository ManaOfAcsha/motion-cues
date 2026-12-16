package io.github.manaofacsha.ridedots.ui

import android.app.Activity

/**
 * 2026-12-17 자동 투명화(실험): 플랫폼별 추가 동작을 꽂는 자리.
 * 디버그 빌드에서는 debug/XrPassthrough.kt 가 안드로이드 XR 의 통과 화면(passthrough) 불투명도를 올리는 시험 코드를 꽂는다(L2).
 * 릴리스 빌드에는 꽂는 코드가 없어 늘 null 이다.
 */
object SeeThroughHooks {
    @Volatile var onLevel: ((Activity, Float) -> Unit)? = null
}
