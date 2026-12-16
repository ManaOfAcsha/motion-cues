package io.github.manaofacsha.ridedots.debug

import android.util.Log

/**
 * L2 시험 결과(2026-12-17): 자동 투명화 때 안드로이드 XR 의 통과 화면(passthrough) 불투명도를 올리는 것은 **이번 빌드 도구로는 못 했다.**
 *
 * - 공식 API: androidx.xr.scenecore 1.0.0 의 `session.scene.spatialEnvironment.preferredPassthroughOpacity = 0..1`
 *   (지우기 = `SpatialEnvironment.NO_PASSTHROUGH_OPACITY_PREFERENCE`). 반영 조건: 앱에 `SpatialCapability.PASSTHROUGH_CONTROL` 이 있을 때
 *   (보통 Full Space). Home Space 의 2D 창에서는 시스템이 무시할 수 있다(소스 KDoc 확인).
 * - 1.0.0 은 aar-metadata 상 **AGP 8.9.1 이상·compileSdk 36·Kotlin 2.1** 을 요구한다. 이 저장소는 AGP 8.5.2·Kotlin 1.9.24.
 * - 빌드 도구를 안 바꾸고 쓸 수 있는 마지막 판 1.0.0-alpha03 으로 붙여 봤더니 빌드·설치는 됐지만, XR 에뮬레이터(android-34 google-xr)에서
 *   세션 만들기가 실패했다: `NoSuchMethodError: No virtual method attachSpatialScene(...) in class com.android.extensions.xr.XrExtensions`
 *   — 옛 라이브러리와 기기 쪽 XR 확장이 맞지 않음. 그래서 의존성은 뺐다(디버그 APK 가 26MB 로 커지기만 함).
 * - 다음 단계: 별도 브랜치에서 AGP 8.9+·Kotlin 2.1 로 올린 뒤 1.0.0 으로 다시 시험(폰 빌드 회귀 검사 필요).
 */
object XrPassthrough {
    @Volatile var enabled = false
    @Volatile var requestFullSpace = false

    fun install() {
        Log.w(DebugReceiver.TAG, "XR_PASSTHROUGH 미지원: androidx.xr.scenecore 1.0.0 에는 AGP 8.9.1+·Kotlin 2.1 이 필요(이 빌드 AGP 8.5.2·Kotlin 1.9.24). XrPassthrough.kt 참고")
    }
}
