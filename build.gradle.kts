plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
    // 화면 캡처 전용(테스트에서만, -Pscreenshots 일 때만 적용). 앱 APK 에는 들어가지 않는다.
    id("app.cash.paparazzi") version "1.3.4" apply false
}
