package io.github.manaofacsha.ridedots.shots

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import io.github.manaofacsha.ridedots.Prefs
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.ai.Ai
import io.github.manaofacsha.ridedots.ai.Bandit
import io.github.manaofacsha.ridedots.ai.Forecast
import io.github.manaofacsha.ridedots.ai.Remedy
import io.github.manaofacsha.ridedots.ai.RideRecord
import io.github.manaofacsha.ridedots.context.Ctx
import io.github.manaofacsha.ridedots.i18n.T
import io.github.manaofacsha.ridedots.ui.Adaptive
import io.github.manaofacsha.ridedots.ui.AiText
import io.github.manaofacsha.ridedots.ui.DotsOverlayView
import io.github.manaofacsha.ridedots.ui.HomeInputs
import io.github.manaofacsha.ridedots.ui.MainState
import io.github.manaofacsha.ridedots.ui.MainUi
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * 플레이스토어 그림(2026-12-16): 스크린샷(영어·한국어), 태블릿 7"/10"(영어), 512 아이콘, 1024x500 그래픽 이미지.
 * play 판으로 찍는다(연구 카드 없음): ./gradlew -Pscreenshots -Pandroid.useAndroidX=true :app:recordPaparazziPlayDebug (Store 로 시작하는 클래스만)
 * 결과(app/build/play-graphics-raw, 원래 크기 — FullRes) → docs/play-graphics/ (scripts/play_graphics.sh 가 옮기고 이름을 붙인다)
 * 플레이 규칙: 스크린샷은 긴 변이 짧은 변의 2배 이하 → 폰 1080x1920(9:16).
 */
/**
 * Paparazzi 는 그림을 긴 변 1000px 로 줄여서만 넘겨준다(ImageUtils.getThumbnailScale 고정) → 스토어용 원래 크기는
 * 같은 렌더 세션에서 배치가 끝난 뷰를 안드로이드 Bitmap 에 직접 그려 PNG 로 쓴다(java.awt 는 컴파일 경로에 없어 PNG 를 직접 만든다).
 * 결과: app/build/play-graphics-raw/<클래스>_<테스트>.png
 */
object FullRes {
    private val dir = java.io.File("build/play-graphics-raw").apply { mkdirs() }

    fun shoot(p: Paparazzi, v: View, cls: String, name: String) {
        p.snapshot(v) // 세션 안에서 기기 크기로 배치·그리기(줄인 사본은 snapshots 에, 스크립트가 지운다)
        val w = v.width; val h = v.height
        require(w > 0 && h > 0) { "배치 안 됨: $cls $name" }
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val px = IntArray(w * h); bmp.getPixels(px, 0, w, 0, 0, w, h)
        java.io.File(dir, "${cls}_$name.png").writeBytes(png(w, h, px))
    }

    /** RGBA 8bit PNG(필터 없음) */
    private fun png(w: Int, h: Int, argb: IntArray): ByteArray {
        val raw = java.io.ByteArrayOutputStream(h * (w * 4 + 1))
        for (y in 0 until h) {
            raw.write(0)
            for (x in 0 until w) { val c = argb[y * w + x]; raw.write(c shr 16 and 255); raw.write(c shr 8 and 255); raw.write(c and 255); raw.write(c ushr 24) }
        }
        val z = java.io.ByteArrayOutputStream()
        java.util.zip.DeflaterOutputStream(z, java.util.zip.Deflater(9)).use { it.write(raw.toByteArray()) }
        val out = java.io.ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10))
        fun chunk(type: String, data: ByteArray) {
            val d = java.io.DataOutputStream(out)
            d.writeInt(data.size); val t = type.toByteArray(Charsets.US_ASCII); d.write(t); d.write(data)
            val crc = java.util.zip.CRC32(); crc.update(t); crc.update(data); d.writeInt(crc.value.toInt())
        }
        val ihdr = java.io.ByteArrayOutputStream().also { java.io.DataOutputStream(it).apply { writeInt(w); writeInt(h); write(byteArrayOf(8, 6, 0, 0, 0)) } }
        chunk("IHDR", ihdr.toByteArray()); chunk("IDAT", z.toByteArray()); chunk("IEND", ByteArray(0))
        return out.toByteArray()
    }
}

abstract class StoreShotsBase(config: DeviceConfig, private val lang: String) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config.copy(locale = lang), theme = "AppTheme", maxPercentDifference = 0.0)
    @get:Rule val testName = org.junit.rules.TestName()
    private fun snap(v: View) = FullRes.shoot(paparazzi, v, javaClass.simpleName, testName.methodName)

    @Before fun lang() { T.override = lang }
    @After fun reset() { T.override = null }

    private val rides by lazy {
        val rnd = kotlin.random.Random(8)
        (0 until 14).map { i ->
            val arm = Remedy.entries[i % 4]
            var e = 0.0
            val mins = (1..30).map { m -> e += 2.0 * (0.7 + rnd.nextDouble() * 0.6); Forecast.Minute(m, kotlin.math.sqrt(e), kotlin.math.sqrt(10.0), 0.2, 0.8) }
            val onset = if (i % 4 == 0 || i == 5) 14.5 + i % 3 else null
            RideRecord("s$i", i * 1000L, 8, 30, onset, if (i % 3 == 0) (if (onset != null) 2 else 0) else null,
                emptyList(), arm.id, true, mins.takeWhile { onset == null || it.minute < onset + 1 })
        }
    }
    private val ai by lazy { Ai.compute(rides) }
    private val off = HomeInputs(hasOverlay = true, running = false)
    private val moving = HomeInputs(hasOverlay = true, running = true, active = true)

    private fun state(home: HomeInputs, fc: io.github.manaofacsha.ridedots.ui.ForecastCard? = null) = MainState(home = home, versionName = "0.15.0",
        forecast = fc ?: AiText.forecastCard(home.running, null, null, ai, Ctx.ROAD, false),
        modelHeadline = AiText.modelHeadline(ai), modelDetails = AiText.modelDetails(ai),
        tailorHeadline = Bandit.headline(ai.bandit, null), tailorDetails = Bandit.details(ai.bandit),
        aiHasData = true, ai = ai)

    private fun main(s: MainState, tab: Int = 0, setup: (Prefs) -> Unit = {}): View {
        val c = PrefsContext(paparazzi.context)
        val prefs = Prefs(c)
        setup(prefs)
        val root = LayoutInflater.from(c).inflate(R.layout.activity_main, null)
        val cfg = c.resources.configuration
        val dual = Adaptive.applyMain(root.findViewById(R.id.mainRoot), Adaptive.spec(cfg.screenWidthDp, cfg.screenHeightDp))
        val ui = MainUi(root = root.findViewById(R.id.mainRoot), prefs = prefs, onAction = {}, dualPane = dual)
        ui.selectTab(tab, announce = false)
        ui.syncControls()
        ui.render(s, nowMs = 0)
        return root
    }

    private fun now(p: Double, eta: Int?, reason: String?) = Forecast.Now(p, Forecast.level(p), eta, reason, false)

    @Test fun s1_home_forecast() = snap(main(state(moving, AiText.forecastCard(true,
        now(0.31, 9, T.r("흔들림이 평소보다 빨리 쌓여서", "Motion is building up faster than usual")), null, ai, Ctx.ROAD, false))))

    /** 다른 앱(뉴스 읽기 화면을 흉내 낸 가상의 기사) 위에 뜬 점. 기사·매체는 지어낸 것. */
    @Test fun s2_dots_overlay() {
        val c = paparazzi.context
        val d = c.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val screen = FrameLayout(c).apply { setBackgroundColor(Color.WHITE) }
        // 넓은 화면(태블릿)은 실제 뉴스 앱처럼 가운데 한 단(최대 640dp)
        val side = maxOf(56, (c.resources.configuration.screenWidthDp - 640) / 2)
        val page = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(side), dp(28), dp(side), 0) }
        fun t(text: String, size: Float, color: String, bold: Boolean = false, top: Int = 0, line: Float = 1.25f) = TextView(c).apply {
            this.text = text; textSize = size; setTextColor(Color.parseColor(color)); setLineSpacing(0f, line)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }.also { page.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }) }
        t(T.r("오늘의 여행", "Daily Travel"), 13f, "#B3261E", bold = true)
        t(T.r("주말 기차 여행, 덜 피곤하게 다녀오는 법", "Weekend train trips: how to arrive less tired"), 24f, "#111111", bold = true, top = 8, line = 1.15f)
        t(T.r("여행팀 · 4분 읽기", "Travel desk · 4 min read"), 13f, "#6B6B6B", top = 8)
        page.addView(View(c).apply { setBackgroundColor(Color.parseColor("#DADCE0")) }, LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(14) })
        // 기사 사진 자리(창밖 풍경 느낌의 단색 띠 — 실제 사진 아님)
        page.addView(LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            addView(View(c).apply { setBackgroundColor(Color.parseColor("#B9D7EA")) }, LinearLayout.LayoutParams(-1, 0, 3f))
            addView(View(c).apply { setBackgroundColor(Color.parseColor("#8DB580")) }, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(View(c).apply { setBackgroundColor(Color.parseColor("#6F8F63")) }, LinearLayout.LayoutParams(-1, 0, 1f))
        }, LinearLayout.LayoutParams(-1, dp(150)).apply { topMargin = dp(16) })
        t(T.r("창가 자리에서는 진행 방향을 보고 앉으면 좋다.", "Window seats are best facing the direction of travel."), 12.5f, "#6B6B6B", top = 6)
        val bodyKo = listOf(
            "연말이 다가오면서 주말 열차 좌석이 빠르게 차고 있다. 짧은 일정이라도 이동 시간을 어떻게 보내느냐에 따라 도착했을 때의 컨디션이 크게 달라진다.",
            "창가 자리를 고를 수 있다면 진행 방향을 보고 앉는 편이 좋다. 바깥 풍경이 몸이 느끼는 움직임과 맞아떨어져 눈이 덜 피로하다.",
            "가방은 발밑보다 선반에 두고, 다리를 펼 공간을 확보하자. 한 시간에 한 번쯤 일어나 통로를 걸으면 몸이 한결 가볍다.",
            "휴대폰으로 영상을 볼 때는 화면 밝기를 낮추고 잠깐씩 먼 곳을 바라보는 습관이 도움이 된다. 물을 조금씩 자주 마시는 것도 잊지 말자.",
            "마지막으로, 내리기 10분 전에는 짐을 미리 챙겨 두자. 서두르지 않고 내리는 것만으로도 여행의 마무리가 훨씬 여유로워진다.",
        )
        val bodyEn = listOf(
            "As the holidays approach, weekend train seats are filling up fast. Even on a short trip, how you spend the ride can change how you feel when you arrive.",
            "If you can pick a seat, face the direction of travel. The view outside matches the motion your body feels, which is easier on the eyes.",
            "Put your bag on the rack instead of at your feet, and keep some room to stretch. A short walk down the aisle once an hour helps a lot.",
            "When watching videos, turn the brightness down and look into the distance now and then. Sipping water often helps, too.",
            "Finally, pack up about ten minutes before your stop. Getting off without rushing makes the end of the trip much calmer.",
        )
        val body = if (T.en) bodyEn else bodyKo
        body.forEachIndexed { i, para -> t(para, 16.5f, "#202124", top = if (i == 0) 16 else 14, line = 1.4f) }
        screen.addView(page, FrameLayout.LayoutParams(-1, -1))
        val w = (DotsOverlayView.STRIP_WIDTH_DP * d).toInt()
        val screenW = c.resources.displayMetrics.widthPixels.toFloat()
        for (right in listOf(false, true)) {
            val v = DotsOverlayView(c, right)
            v.setScreenGeometry(screenW, if (right) screenW - w else 0f)
            v.dotSizeDp = 10
            v.depth = true
            v.setOffset(-0.35f, 0.5f)
            screen.addView(v, FrameLayout.LayoutParams(w, -1, if (right) Gravity.END else Gravity.START))
            v.alpha = 0.8f
        }
        snap(screen)
    }

    @Test fun s3_records_ai() = snap(main(state(off), tab = MainUi.TAB_RECORDS) { it.tailor = true })

    @Test fun s4_breath() {
        val c = paparazzi.context
        val root = LayoutInflater.from(c).inflate(R.layout.activity_breath, null)
        root.findViewById<FrameLayout>(R.id.breathBox).addView(io.github.manaofacsha.ridedots.ui.BreathCircle(c).apply { size = 0.65f },
            FrameLayout.LayoutParams(-1, -1))
        root.findViewById<TextView>(R.id.txtBreathPhase).text = T.r("들이쉬기", "Breathe in") + " 2"
        root.findViewById<TextView>(R.id.txtBreathCount).text = T.r("3번 · 0분 32초", "3 breaths · 0:32")
        snap(root)
    }

    @Test fun s5_tips_help() = snap(main(state(off), tab = MainUi.TAB_HELP))

    @Test fun s6_settings() = snap(main(state(off), tab = MainUi.TAB_SETTINGS))
}

private val PHONE = DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 1920)
/** 7인치 태블릿: 1200x1920 @320dpi = 600x960dp(옆 탭 막대) */
private val TAB7 = DeviceConfig.PIXEL_5.copy(screenWidth = 1200, screenHeight = 1920, xdpi = 320, ydpi = 320, density = Density.XHIGH)
/** 10인치 태블릿: 2560x1600 가로 @320dpi = 1280x800dp(두 칸) */
private val TAB10 = DeviceConfig.PIXEL_5.copy(screenWidth = 2560, screenHeight = 1600, xdpi = 320, ydpi = 320, density = Density.XHIGH,
    orientation = com.android.resources.ScreenOrientation.LANDSCAPE)

class StorePhoneEn : StoreShotsBase(PHONE, "en")
class StorePhoneKo : StoreShotsBase(PHONE, "ko")
class StoreTab7En : StoreShotsBase(TAB7, "en")
class StoreTab10En : StoreShotsBase(TAB10, "en")

/** 512x512 앱 아이콘(정사각형 전체 — 플레이가 모양을 잘라 씀) */
class StoreIcon {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 512, screenHeight = 512, xdpi = 160, ydpi = 160,
        density = Density.MEDIUM), theme = "AppTheme", maxPercentDifference = 0.0)
    @get:Rule val testName = org.junit.rules.TestName()

    @Test fun icon512() {
        val c = paparazzi.context
        val layer = LayerDrawable(arrayOf(c.getDrawable(R.drawable.ic_launcher_background)!!, c.getDrawable(R.drawable.ic_launcher_foreground)!!))
        // 적응형 아이콘 108dp 중 가운데 72dp 가 보이는 영역 → 512 칸에 그 영역이 꽉 차게(바깥 1/6 씩 잘라 냄)
        val inset = -512 / 4
        layer.setLayerInset(0, inset, inset, inset, inset); layer.setLayerInset(1, inset, inset, inset, inset)
        FullRes.shoot(paparazzi, FrameLayout(c).apply { addView(View(c).apply { background = layer }, FrameLayout.LayoutParams(512, 512)) }, "StoreIcon", "icon512")
    }
}

/** 1024x500 그래픽 이미지(영어·한국어). 가장자리에 실제 점 그림 + 아이콘 + 이름 + 한 줄 */
abstract class StoreFeatureBase(private val lang: String) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 1024, screenHeight = 500, xdpi = 160, ydpi = 160,
        density = Density.MEDIUM, locale = lang, orientation = com.android.resources.ScreenOrientation.LANDSCAPE),
        theme = "AppTheme", maxPercentDifference = 0.0)
    @get:Rule val testName = org.junit.rules.TestName()

    @Before fun lang() { T.override = lang }
    @After fun reset() { T.override = null }

    @Test fun feature() {
        val c = paparazzi.context
        val root = FrameLayout(c).apply { setBackgroundColor(Color.parseColor("#FFD23F")) }
        val row = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(120, 0, 120, 0) }
        val layer = LayerDrawable(arrayOf(c.getDrawable(R.drawable.ic_launcher_background)!!, c.getDrawable(R.drawable.ic_launcher_foreground)!!))
        val inset = -240 / 4
        layer.setLayerInset(0, inset, inset, inset, inset); layer.setLayerInset(1, inset, inset, inset, inset)
        row.addView(ImageView(c).apply {
            setImageDrawable(layer)
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, view.width, view.height, 56f) }
            }
            clipToOutline = true
        }, LinearLayout.LayoutParams(240, 240))
        val text = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(56, 0, 0, 0) }
        text.addView(TextView(c).apply { this.text = "RideDots"; textSize = 84f; setTypeface(typeface, Typeface.BOLD); setTextColor(Color.parseColor("#111111")) })
        text.addView(TextView(c).apply {
            this.text = T.r("차 흔들림을 보여 주는 점\n나만의 멀미 예보", "Motion cue dots\n+ your own motion sickness forecast")
            textSize = 30f; setTextColor(Color.parseColor("#111111")); setLineSpacing(6f, 1f)
        })
        row.addView(text, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(row, FrameLayout.LayoutParams(-1, -1))
        val w = (DotsOverlayView.STRIP_WIDTH_DP * c.resources.displayMetrics.density).toInt()
        for (right in listOf(false, true)) {
            val v = DotsOverlayView(c, right)
            v.setScreenGeometry(1024f, if (right) 1024f - w else 0f)
            v.dotSizeDp = 14
            v.setOffset(-0.35f, 0.5f)
            root.addView(v, FrameLayout.LayoutParams(w, -1, if (right) Gravity.END else Gravity.START))
        }
        FullRes.shoot(paparazzi, root, javaClass.simpleName, "feature")
    }
}
class StoreFeatureEn : StoreFeatureBase("en")
class StoreFeatureKo : StoreFeatureBase("ko")
