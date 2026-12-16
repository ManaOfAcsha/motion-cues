import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 서명 정보는 저장소 밖 파일에서만 읽는다 (기본: ~/.config/motion-cues/keystore.properties).
// 파일이 없으면 release 빌드는 서명되지 않은 APK 로 만들어진다.
val signingPropsFile = file(
    System.getenv("RIDEDOTS_SIGNING_PROPS")
        ?: "${System.getProperty("user.home")}/.config/motion-cues/keystore.properties"
)
val signingProps = Properties().apply {
    if (signingPropsFile.exists()) signingPropsFile.inputStream().use { load(it) }
}

android {
    namespace = "io.github.manaofacsha.ridedots"
    // 2026-12-16 플레이 요구(targetSdk 36) 때문에 36. compileSdk 는 쓸 수 있는 API 목록일 뿐이라 github 판(targetSdk 34) 동작은 그대로.
    // 화면 캡처(-Pscreenshots, Paparazzi 1.3.4)는 36 플랫폼 정보를 못 읽어 실패 → 캡처할 때만 35 로 그린다(앱 빌드와 무관).
    compileSdk = if (project.hasProperty("screenshots")) 35 else 36

    defaultConfig {
        applicationId = "io.github.manaofacsha.ridedots"
        minSdk = 26
        targetSdk = 34
        versionCode = 25
        versionName = "0.15.0"
    }

    signingConfigs {
        if (signingProps.isNotEmpty()) {
            create("release") {
                storeFile = file(signingProps.getProperty("storeFile"))
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    if (signingProps.isEmpty()) {
        logger.warn("RideDots: 서명 설정($signingPropsFile)이 없어 release APK 가 서명되지 않습니다. 배포하지 마세요.")
    }

    // v0.15.0 배포 경로별 빌드:
    //  - github: 지금처럼 GitHub 릴리스로 배포, 앱 안 자동 업데이트 포함(targetSdk 34 유지 — 타일로 켜기 등 실기기 검증된 동작).
    //  - play: 플레이스토어용. 자동 업데이트(설치 권한)·배터리 예외 직접 요청 권한을 빼고 targetSdk 35(스토어 요구).
    flavorDimensions += "dist"
    productFlavors {
        create("github") {
            dimension = "dist"
            buildConfigField("boolean", "SELF_UPDATE", "true")
            buildConfigField("boolean", "PLAY", "false")
        }
        create("play") {
            dimension = "dist"
            // 2026-12-16 플레이 콘솔이 targetSdk 36 이상을 요구(35 거절). 안드로이드 16 변경 점검: docs/PLAY_RELEASE.md 안드로이드 16
            targetSdk = 36
            // 플레이스토어 첫 업로드(연구 참여 없는 판). 26 은 targetSdk 35 로 만들었다가 콘솔이 거절해 올리지 못함 → 27.
            // github 판은 25 그대로 — 다음 공통 릴리스는 두 판 모두 28 이상으로 올린다.
            versionCode = 27
            versionNameSuffix = "-play"
            buildConfigField("boolean", "SELF_UPDATE", "false")
            buildConfigField("boolean", "PLAY", "true")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (signingProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { buildConfig = true }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    // v0.12.0 폴더블: 접히는 선 위치·반쯤 접힘 자세(Jetpack WindowManager, Apache-2.0). 화면 그리기는 안 함 — docs/FOLDABLE.md
    implementation("androidx.window:window-java:1.3.0")
    implementation("androidx.core:core:1.8.0") // window-java 가 이미 끌어오는 버전 그대로(콜백 타입 Consumer 를 쓰려고 이름만 드러냄)
    testImplementation("junit:junit:4.13.2")
    // 2026-12-17 XR 시제품 L2: 자동 투명화 동안 통과 화면(passthrough) 불투명도 올리기. XR 기기에서만 세션을 만든다(폰은 호출 안 함).
    // scenecore 1.0.0 은 AGP 8.9.1+·Kotlin 2.1·compileSdk 36 을 요구 → 이 브랜치에서 빌드 도구를 올렸다.
    implementation("androidx.xr.scenecore:scenecore:1.0.0")
    implementation("androidx.xr.runtime:runtime:1.0.0")
}

// 화면 캡처(Paparazzi): -Pscreenshots 를 줄 때만 플러그인과 캡처 코드(src/screenshotTest)를 붙인다.
// 평소 빌드·테스트·릴리스 APK 에는 영향 없음. 실행법은 README '화면 캡처 다시 만들기'.
if (project.hasProperty("screenshots")) {
    apply(plugin = "app.cash.paparazzi")
    android.sourceSets.getByName("test").java.srcDir("src/screenshotTest/kotlin")
}
