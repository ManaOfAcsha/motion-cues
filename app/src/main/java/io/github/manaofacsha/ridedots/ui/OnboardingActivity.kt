package io.github.manaofacsha.ridedots.ui

import android.Manifest
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import android.widget.Button
import io.github.manaofacsha.ridedots.Prefs
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.ui.OnboardingContent.Step

/**
 * 첫 실행 안내(v0.3.0): 원리 → 다른 앱 위에 표시 → 알림 → (선택) 배터리 → 빠른 설정 타일.
 * 한 단계 = 한 화면, 언제든 건너뛰기. 권한을 안 켜도 다음으로 갈 수 있고, 홈의 카드로 나중에 복구한다.
 * v0.3.1: 화면에 '이전' 버튼, 뒤로 가기(제스처·예측형 포함)=이전 단계, 지나온 단계 점 누르면 그 단계로.
 * 설계와 레드팀 반영: docs/UX.md 4.1
 */
class OnboardingActivity : Activity() {

    private lateinit var prefs: Prefs
    private val handler = Handler(Looper.getMainLooper())
    private var steps: List<OnboardingContent.Step> = OnboardingContent.Step.values().toList()
    private var index = 0
    /** 이번 단계에서 설정을 열었거나 요청했는지(돌아온 뒤 '아직 꺼져 있어요' 안내용) */
    private var tried = false
    private var notifPermanentlyDenied = false
    /** 타일: null=아직, true=추가됨, false=손 안내 필요 */
    private var tileResult: Boolean? = null
    private var joinFailed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_onboarding)
        EdgeInsets.keepPadding(this) // edge-to-edge(targetSdk 35+)에서 원래 여백 유지
        Adaptive.capActivity(this) // v0.12.0 넓은 화면에서 내용 폭 제한
        prefs = Prefs(this)
        // 안드로이드 12 이하는 알림 권한을 묻지 않는다.
        if (Build.VERSION.SDK_INT < 33) steps = steps - OnboardingContent.Step.NOTIF
        // 플레이스토어판 첫 출시에는 연구 참여가 없다 → 마지막 '연구 참여' 단계를 뺀다(타일 단계가 마지막이 된다).
        if (io.github.manaofacsha.ridedots.BuildConfig.PLAY) steps = steps - OnboardingContent.Step.STUDY
        savedInstanceState?.let {
            index = it.getInt("i").coerceIn(0, steps.lastIndex)
            tried = it.getBoolean("tried")
            notifPermanentlyDenied = it.getBoolean("perm")
            tileResult = if (it.containsKey("tile")) it.getBoolean("tile") else null
        }
        findViewById<Button>(R.id.btnSkip).setOnClickListener { finishOnboarding() }
        findViewById<Button>(R.id.btnStudyPolicy).setOnClickListener {
            SystemActions.openUrl(this, io.github.manaofacsha.ridedots.research.ConsentText.PRIVACY_URL)
        }
        findViewById<Button>(R.id.btnPrimary).setOnClickListener { primary() }
        findViewById<Button>(R.id.btnSecondary).setOnClickListener { next() }
        findViewById<Button>(R.id.btnBack).setOnClickListener { back() }
        // 안드로이드 13+ : 매니페스트에서 enableOnBackInvokedCallback 을 켰으므로 onBackPressed 대신 이 콜백이 불린다.
        if (Build.VERSION.SDK_INT >= 33) {
            backCallback = OnBackInvokedCallback { back() }.also {
                onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, it)
            }
        }
        render(announce = savedInstanceState == null)
    }

    private var backCallback: OnBackInvokedCallback? = null

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= 33) backCallback?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
        super.onDestroy()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("i", index); out.putBoolean("tried", tried); out.putBoolean("perm", notifPermanentlyDenied)
        tileResult?.let { out.putBoolean("tile", it) }
    }

    override fun onResume() {
        super.onResume()
        render(announce = false)
        // 일부 기기(안드로이드 8)는 설정에서 돌아온 직후 권한 값이 늦게 바뀐다 → 0.6초 뒤 한 번 더 확인.
        handler.postDelayed({ if (!isFinishing) render(announce = false) }, 600)
    }

    override fun onPause() { handler.removeCallbacksAndMessages(null); super.onPause() }

    /** 안드로이드 12 이하의 뒤로 가기 */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = back()

    /** 이전 단계로. 첫 단계에서 뒤로 가기면 안내를 닫는다(도움말 탭에서 다시 볼 수 있음). */
    private fun back() {
        if (index > 0) goTo(index - 1) else finishOnboarding()
    }

    private fun goTo(i: Int) {
        index = i.coerceIn(0, steps.lastIndex); tried = false
        render(announce = true)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_NOTIF || Build.VERSION.SDK_INT < 33) return
        val granted = grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED
        // 거절했고 시스템이 더 이상 이유 설명을 권하지 않으면 = 다시 묻지 않음 상태 → 설정 화면으로 안내
        if (!granted && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) notifPermanentlyDenied = true
        render(announce = false)
    }

    private val step get() = steps[index]

    private fun primary() {
        when (step) {
            Step.INTRO -> next()
            Step.OVERLAY -> if (SystemActions.hasOverlay(this)) next() else { tried = true; SystemActions.openOverlay(this) }
            Step.NOTIF -> when {
                SystemActions.notifGranted(this) -> next()
                notifPermanentlyDenied -> { tried = true; SystemActions.openNotifSettings(this) }
                else -> {
                    tried = true
                    prefs.notifRequested = true
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
                }
            }
            Step.BATTERY -> if (SystemActions.ignoringBattery(this)) next() else { tried = true; SystemActions.requestIgnoreBattery(this) }
            Step.TILE -> if (tileResult != null) next() else SystemActions.requestAddTile(this) { ok ->
                tileResult = ok; render(announce = false)
            }
            Step.STUDY -> if (io.github.manaofacsha.ridedots.research.Research.participating(this)) finishOnboarding() else {
                joinFailed = !io.github.manaofacsha.ridedots.research.Research.quickJoin(this)
                render(announce = false)
            }
        }
    }

    private fun next() {
        if (index >= steps.lastIndex) { finishOnboarding(); return }
        goTo(index + 1)
    }

    private fun finishOnboarding() {
        prefs.onboardingDone = true
        finish()
    }

    private fun content(): OnboardingContent.Ui = OnboardingContent.of(
        step, overlayOk = SystemActions.hasOverlay(this), notifOk = SystemActions.notifGranted(this),
        batteryOk = SystemActions.ignoringBattery(this), tried = tried,
        notifPermanentlyDenied = notifPermanentlyDenied, tileResult = tileResult, sdk = Build.VERSION.SDK_INT,
        samsung = SystemActions.isSamsung(),
        participating = io.github.manaofacsha.ridedots.research.Research.participating(this), joinFailed = joinFailed,
    )

    private fun render(announce: Boolean) {
        val title = OnboardingContent.render(findViewById(android.R.id.content), content(), index, steps.size, onDot = ::goTo)
        // 연구 단계에서만 개인정보처리방침 링크
        findViewById<android.view.View>(R.id.boxStudy).visibility =
            if (step == Step.STUDY) android.view.View.VISIBLE else android.view.View.GONE
        if (announce) {
            // 단계가 바뀌면 TalkBack 초점을 제목으로(제목부터 읽게)
            title.post { title.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) }
        }
    }

    companion object { private const val REQ_NOTIF = 7 }
}
