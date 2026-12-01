package io.github.manaofacsha.ridedots.ui

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.CompoundButton
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import io.github.manaofacsha.ridedots.Prefs
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.research.CsvProvider
import io.github.manaofacsha.ridedots.research.SessionLog
import io.github.manaofacsha.ridedots.service.CueService
import io.github.manaofacsha.ridedots.settings.Presets
import io.github.manaofacsha.ridedots.update.UpdateInstaller
import io.github.manaofacsha.ridedots.update.Updater
import io.github.manaofacsha.ridedots.BuildConfig

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var log: SessionLog
    private var stopRequestedHere = false
    private var binding = false
    private val refresh: () -> Unit = { render() }
    private val presetButtons = mutableMapOf<String, RadioButton>()

    private lateinit var seekSize: SeekBar
    private lateinit var seekCount: SeekBar
    private lateinit var seekOpacity: SeekBar
    private lateinit var seekSens: SeekBar
    private lateinit var swAutoHide: Switch

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)
        log = SessionLog(this)

        findViewById<Button>(R.id.btnPermission).setOnClickListener { openOverlaySettings() }
        findViewById<Button>(R.id.btnToggle).setOnClickListener { toggle() }

        // 프리셋 (원터치)
        val rg = findViewById<RadioGroup>(R.id.rgPreset)
        val all = Presets.ALL.map { it.id to it.label } + (Presets.CUSTOM to "직접 설정")
        for ((id, label) in all) {
            val rb = RadioButton(this).apply {
                this.id = View.generateViewId()
                text = label
                textSize = 16f
                minHeight = (48 * resources.displayMetrics.density).toInt()
                isEnabled = id != Presets.CUSTOM // '직접 설정'은 아래 값을 바꾸면 자동으로 선택된다
            }
            rg.addView(rb)
            presetButtons[id] = rb
            rb.setOnCheckedChangeListener { _, checked ->
                if (!checked || binding) return@setOnCheckedChangeListener
                Presets.byId(id)?.let { prefs.applyPreset(it); syncControls() }
            }
        }

        seekSize = bindSeek(R.id.seekSize, R.id.labelSize, Presets.SIZE_RANGE, { "점 크기: ${it}dp (기본 ${Presets.DEFAULT.dotSizeDp})" }) { prefs.dotSizeDp = it }
        seekCount = bindSeek(R.id.seekCount, R.id.labelCount, Presets.COUNT_RANGE, { "점 개수(한 줄): $it (기본 ${Presets.DEFAULT.dotCount})" }) { prefs.dotCount = it }
        seekOpacity = bindSeek(R.id.seekOpacity, R.id.labelOpacity, Presets.OPACITY_RANGE, { "진하기: $it% (기본 ${Presets.DEFAULT.opacityPct}%)" }) { prefs.opacityPct = it }
        seekSens = bindSeek(R.id.seekSens, R.id.labelSens, Presets.SENS_RANGE, { "민감도: $it% (기본 ${Presets.DEFAULT.sensitivityPct}% · 높을수록 작은 흔들림에도 크게 움직임)" }) { prefs.sensitivityPct = it }

        swAutoHide = findViewById<Switch>(R.id.swAutoHide).apply {
            setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
                if (!binding) { prefs.autoHide = c; syncControls() }
            }
        }
        findViewById<Button>(R.id.btnReset).setOnClickListener {
            prefs.applyPreset(Presets.DEFAULT); syncControls()
        }

        findViewById<Switch>(R.id.swResearch).apply {
            isChecked = prefs.researchEnabled
            setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
                if (c && !prefs.researchEnabled) confirmResearch() else { prefs.researchEnabled = c; render() }
            }
        }
        findViewById<Switch>(R.id.swRandomize).apply {
            isChecked = prefs.researchRandomize
            setOnCheckedChangeListener { _: CompoundButton, c: Boolean -> prefs.researchRandomize = c; render() }
        }
        val on = findViewById<RadioButton>(R.id.rbCuesOn)
        val off = findViewById<RadioButton>(R.id.rbCuesOff)
        on.isChecked = prefs.researchCuesOn
        off.isChecked = !prefs.researchCuesOn
        on.setOnCheckedChangeListener { _, c -> if (c) prefs.researchCuesOn = true }
        off.setOnCheckedChangeListener { _, c -> if (c) prefs.researchCuesOn = false }

        findViewById<Button>(R.id.btnSurvey).setOnClickListener {
            startActivity(Intent(this, SurveyActivity::class.java))
        }
        findViewById<Button>(R.id.btnExport).setOnClickListener { export() }
        findViewById<Button>(R.id.btnDiag).setOnClickListener { startActivity(Intent(this, DiagnosticsActivity::class.java)) }
        findViewById<Button>(R.id.btnClear).setOnClickListener {
            AlertDialog.Builder(this)
                .setMessage("기기에 저장된 연구 기록을 모두 지울까요? 되돌릴 수 없습니다.")
                .setPositiveButton("지우기") { _, _ ->
                    log.clear(); prefs.pendingSurveyIds = emptyList(); prefs.openSessionRow = null; prefs.resetSchedule(); render()
                }
                .setNegativeButton("취소", null)
                .show()
        }
        // 앱 업데이트
        findViewById<Switch>(R.id.swAutoUpdate).apply {
            isChecked = Updater.isAuto(this@MainActivity)
            setOnCheckedChangeListener { _: CompoundButton, c: Boolean -> Updater.setAuto(this@MainActivity, c); render() }
        }
        findViewById<Switch>(R.id.swWifiOnly).apply {
            isChecked = Updater.isWifiOnly(this@MainActivity)
            setOnCheckedChangeListener { _: CompoundButton, c: Boolean -> Updater.setWifiOnly(this@MainActivity, c) }
        }
        findViewById<Button>(R.id.btnUpdateCheck).setOnClickListener {
            Updater.checkAsync(this, Updater.Trigger.MANUAL)
        }
        findViewById<Button>(R.id.btnUpdateAllow).setOnClickListener {
            runCatching { startActivity(UpdateInstaller.unknownSourcesSettings(this)) }
        }
        findViewById<Button>(R.id.btnUpdateInstall).setOnClickListener { installNow() }
        syncControls()
    }

    override fun onResume() {
        super.onResume()
        visible = true
        if (!CueService.running) CueService.recoverOpenSession(this)
        CueService.listeners += refresh
        Updater.listeners += refresh
        Updater.schedule(this)
        Updater.cleanupOld(this)
        Updater.checkAsync(this, Updater.Trigger.APP_OPEN)
        syncControls()
        render()
    }

    override fun onPause() {
        visible = false
        CueService.listeners -= refresh
        Updater.listeners -= refresh
        super.onPause()
    }

    private fun installNow() {
        val r = Updater.ready(this) ?: return
        if (!UpdateInstaller.canInstall(this)) {
            AlertDialog.Builder(this)
                .setTitle("설치 허용이 한 번 필요해요")
                .setMessage("1. 아래 '설정 열기'를 누르세요.\n2. 'RideDots' 의 '이 출처 허용'을 켜세요.\n3. 뒤로 가기로 돌아와 '지금 설치'를 다시 누르세요.\n\n한 번만 켜 두면, 안드로이드 12 이상에서는 다음부터 대부분 확인 창 없이 자동으로 업데이트됩니다.")
                .setPositiveButton("설정 열기") { _, _ -> runCatching { startActivity(UpdateInstaller.unknownSourcesSettings(this)) } }
                .setNegativeButton("나중에", null)
                .show()
            return
        }
        if (CueService.running) {
            AlertDialog.Builder(this)
                .setMessage("점 표시를 끄고 설치할까요? 설치하는 동안 앱이 잠깐 닫혔다 열립니다.")
                .setPositiveButton("끄고 설치") { _, _ ->
                    CueService.stop(this)
                    window.decorView.postDelayed({ UpdateInstaller.install(this, r) }, 1500)
                }
                .setNegativeButton("나중에", null)
                .show()
            return
        }
        UpdateInstaller.install(this, r)
    }

    private fun openOverlaySettings() {
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }

    private fun toggle() {
        if (CueService.running) {
            stopRequestedHere = true
            CueService.stop(this)
        } else {
            if (!Settings.canDrawOverlays(this)) {
                findViewById<View>(R.id.cardPermission).requestFocus()
                openOverlaySettings()
                return
            }
            // 알림 권한은 처음 시작할 때 한 번만, 이유와 함께 묻는다(첫 화면에서 바로 묻지 않음).
            if (Build.VERSION.SDK_INT >= 33 && !prefs.notifRequested &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                prefs.notifRequested = true
                AlertDialog.Builder(this)
                    .setTitle("알림을 허용해 주세요")
                    .setMessage("켜져 있는 동안 알림에 '정지' 버튼이 보여서 바로 끌 수 있어요. 탑승 후 설문 알림도 여기로 옵니다.\n\n허용하지 않아도 앱이나 빠른 설정 타일에서 끌 수 있습니다.")
                    .setPositiveButton("계속") { _, _ ->
                        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
                    }
                    .setOnDismissListener { CueService.start(this) }
                    .show()
                return
            }
            CueService.start(this)
        }
    }

    private fun confirmResearch() {
        AlertDialog.Builder(this)
            .setTitle("연구 기록 켜기")
            .setMessage(
                "켜 두면 탑승할 때마다 아래 내용만 이 휴대폰 안에 저장합니다.\n\n" +
                    "• 시작·끝 시각, 사용 시간, 화면이 꺼져 있던 시간\n• 흔들림 크기 요약(평균·상위 5%·최대, 움직인 비율)과 점이 보인 비율\n" +
                    "• 센서 종류·샘플 수·센서 멈춤 횟수, 앱 버전\n" +
                    "• 점 설정값·상황별 설정 이름, 이번 탑승 조건(점 보이기/숨기기)\n" +
                    "• 탑승 후 설문(멀미 정도 0~10, 탈것 종류, 화면으로 한 일)\n\n" +
                    "멀미 정도는 건강과 관련된 정보입니다. 위치, 이름, 연락처, 기기 번호는 저장하지 않으며 인터넷으로 보내지 않습니다. " +
                    "직접 '기록 내보내기'를 눌러야만 파일이 밖으로 나가고, 언제든 '기록 모두 지우기'로 지울 수 있습니다. " +
                    "속이 안 좋으면 언제든 실험을 멈추세요."
            )
            .setPositiveButton("동의하고 켜기") { _, _ -> prefs.researchEnabled = true; render() }
            .setNegativeButton("취소") { _, _ -> findViewById<Switch>(R.id.swResearch).isChecked = false }
            .setOnCancelListener { findViewById<Switch>(R.id.swResearch).isChecked = false }
            .show()
    }

    private fun export() {
        if (log.count() == 0) {
            AlertDialog.Builder(this).setMessage("아직 저장된 기록이 없습니다.").setPositiveButton("확인", null).show()
            return
        }
        val uri = CsvProvider.uri(packageName)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "RideDots 연구 기록")
            clipData = ClipData.newRawUri("RideDots", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, "기록 내보내기"))
    }

    /** 저장된 값 → 화면 컨트롤 (프리셋 선택 표시 포함) */
    private fun syncControls() {
        binding = true
        setSeek(seekSize, Presets.SIZE_RANGE, prefs.dotSizeDp)
        setSeek(seekCount, Presets.COUNT_RANGE, prefs.dotCount)
        setSeek(seekOpacity, Presets.OPACITY_RANGE, prefs.opacityPct)
        setSeek(seekSens, Presets.SENS_RANGE, prefs.sensitivityPct)
        swAutoHide.isChecked = prefs.autoHide
        val cur = prefs.currentPresetId()
        presetButtons[cur]?.isChecked = true
        findViewById<TextView>(R.id.txtPresetDesc).text =
            Presets.byId(cur)?.description ?: "직접 고른 값을 쓰는 중입니다. 위에서 상황을 누르면 그 설정으로 바뀝니다."
        binding = false
    }

    private fun render() {
        val hasOverlay = Settings.canDrawOverlays(this)
        findViewById<View>(R.id.cardPermission).visibility = if (hasOverlay) View.GONE else View.VISIBLE
        val running = CueService.running
        findViewById<Button>(R.id.btnToggle).apply {
            text = if (running) "정지" else "시작"
            contentDescription = if (running) "멀미 점 정지" else "멀미 점 시작"
            setBackgroundResource(if (running) R.drawable.bg_button_stop else R.drawable.bg_button_start)
        }
        val research = prefs.researchEnabled
        findViewById<TextView>(R.id.txtStatus).text = when {
            !hasOverlay -> "먼저 위의 권한을 허용해 주세요."
            running && research && !CueService.currentShowCues -> "기록 중 (이번 탑승은 점 숨김 · 비교용)"
            running && CueService.fallbackMode -> "켜짐 · 간이 센서 모드(이 폰은 센서가 부족해 정확도가 낮아요)"
            running -> "켜짐 · 다른 앱을 써도 화면 가장자리에 점이 보입니다"
            else -> "꺼짐"
        }

        // 알림 꺼짐 / 최근 문제 안내
        val notices = mutableListOf<String>()
        CueService.lastProblem?.takeIf { !running }?.let { notices += it }
        if (Build.VERSION.SDK_INT >= 33 && prefs.notifRequested &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notices += "알림이 꺼져 있어요. 끌 때는 이 화면의 '정지'나 빠른 설정 '멀미 점' 타일을 쓰세요." +
            if (research) " 탑승 후 설문은 아래 '지난 탑승 설문 남기기'로 남길 수 있어요." else ""
        findViewById<TextView>(R.id.txtNotice).apply {
            text = notices.joinToString("\n\n")
            visibility = if (notices.isEmpty()) View.GONE else View.VISIBLE
        }

        findViewById<View>(R.id.researchBox).visibility = if (research) View.VISIBLE else View.GONE
        val randomize = prefs.researchRandomize
        findViewById<View>(R.id.rgCondition).visibility = if (randomize) View.GONE else View.VISIBLE
        findViewById<TextView>(R.id.txtCondition).text = if (randomize) {
            "앱이 탑승마다 점 보이기/숨기기를 무작위로 정합니다(길게 보면 반반). 시작할 때 알림에 이번 조건이 나옵니다. 조건을 보고 그만두지 말고 그대로 타 주세요."
        } else {
            "이번 탑승 조건을 직접 고르세요(탑승마다 번갈아). 무작위 배정이 더 공정합니다."
        }
        val pending = prefs.pendingSurveyIds
        findViewById<Button>(R.id.btnSurvey).apply {
            visibility = if (pending.isNotEmpty()) View.VISIBLE else View.GONE
            text = if (pending.size > 1) "지난 탑승 설문 남기기 (${pending.size}건)" else "지난 탑승 설문 남기기"
        }
        findViewById<TextView>(R.id.txtCount).text = "저장된 탑승 기록: ${log.count()}건"

        // 앱 업데이트
        findViewById<TextView>(R.id.txtVersion).text = "지금 버전: ${BuildConfig.VERSION_NAME}"
        findViewById<View>(R.id.swWifiOnly).isEnabled = Updater.isAuto(this)
        val ready = Updater.ready(this)
        val canInstall = UpdateInstaller.canInstall(this)
        findViewById<TextView>(R.id.txtUpdateStatus).apply {
            val st = Updater.status(this@MainActivity)
            val changes = ready?.changes?.takeIf { it.isNotEmpty() }?.joinToString("\n") { "• $it" }
            text = listOfNotNull(st.ifBlank { null }, changes?.let { "바뀐 점:\n$it" }).joinToString("\n")
            visibility = if (text.isNullOrBlank()) View.GONE else View.VISIBLE
        }
        findViewById<Button>(R.id.btnUpdateInstall).apply {
            visibility = if (ready != null) View.VISIBLE else View.GONE
            text = if (ready != null) "지금 설치 (${ready.name})" else "지금 설치"
            isEnabled = !UpdateInstaller.installing
        }
        findViewById<View>(R.id.btnUpdateAllow).visibility =
            if (!canInstall && (ready != null || Updater.isAuto(this))) View.VISIBLE else View.GONE

        // 이 화면에서 정지를 눌렀고 기록이 남았다면 바로 설문을 띄운다.
        if (!running && stopRequestedHere) {
            stopRequestedHere = false
            if (research && pending.isNotEmpty()) startActivity(Intent(this, SurveyActivity::class.java))
        }
    }

    private fun setSeek(seek: SeekBar, range: IntRange, value: Int) {
        seek.progress = (value - range.first).coerceIn(0, range.last - range.first)
    }

    private fun bindSeek(
        seekId: Int, labelId: Int, range: IntRange,
        label: (Int) -> String, save: (Int) -> Unit,
    ): SeekBar {
        val seek = findViewById<SeekBar>(seekId)
        val text = findViewById<TextView>(labelId)
        seek.max = range.last - range.first
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                val v = p + range.first
                text.text = label(v)
                if (Build.VERSION.SDK_INT >= 30) s.stateDescription = label(v)
                if (fromUser) save(v)
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) { syncControls() }
        })
        text.text = label(seek.progress + range.first)
        return seek
    }

    companion object {
        private const val REQ_NOTIF = 1

        /** 이 화면이 사용자에게 보이는 중인지(업데이트가 쓰는 중에 앱을 닫지 않도록). */
        @Volatile var visible = false
            private set
    }
}
