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
    compileSdk = 34

    defaultConfig {
        applicationId = "io.github.manaofacsha.ridedots"
        minSdk = 26
        targetSdk = 34
        versionCode = 19
        versionName = "0.11.2"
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

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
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
    testImplementation("junit:junit:4.13.2")
}

// 화면 캡처(Paparazzi): -Pscreenshots 를 줄 때만 플러그인과 캡처 코드(src/screenshotTest)를 붙인다.
// 평소 빌드·테스트·릴리스 APK 에는 영향 없음. 실행법은 README '화면 캡처 다시 만들기'.
if (project.hasProperty("screenshots")) {
    apply(plugin = "app.cash.paparazzi")
    android.sourceSets.getByName("test").java.srcDir("src/screenshotTest/kotlin")
}
