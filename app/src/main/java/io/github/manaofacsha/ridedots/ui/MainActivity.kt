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
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import io.github.manaofacsha.ridedots.Prefs
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.research.CsvProvider
import io.github.manaofacsha.ridedots.research.SessionLog
import io.github.manaofacsha.ridedots.service.CueService

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var log: SessionLog
    private var stopRequestedHere = false
    private val refresh: () -> Unit = { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)
        log = SessionLog(this)

        findViewById<Button>(R.id.btnPermission).setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        }
        findViewById<Button>(R.id.btnToggle).setOnClickListener { toggle() }

        bindSeek(R.id.seekSize, R.id.labelSize, 4, 16, prefs.dotSizeDp, { "점 크기: $it" }) { prefs.dotSizeDp = it }
        bindSeek(R.id.seekCount, R.id.labelCount, 4, 14, prefs.dotCount, { "점 개수(한 줄): $it" }) { prefs.dotCount = it }
        bindSeek(R.id.seekOpacity, R.id.labelOpacity, 20, 80, prefs.opacityPct, { "진하기: $it%" }) { prefs.opacityPct = it }
        bindSeek(R.id.seekSens, R.id.labelSens, 50, 200, prefs.sensitivityPct, { "민감도: $it%" }) { prefs.sensitivityPct = it }

        findViewById<Switch>(R.id.swAutoHide).apply {
            isChecked = prefs.autoHide
            setOnCheckedChangeListener { _: CompoundButton, c: Boolean -> prefs.autoHide = c }
        }
        findViewById<Switch>(R.id.swResearch).apply {
            isChecked = prefs.researchEnabled
            setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
                if (c && !prefs.researchEnabled) confirmResearch() else { prefs.researchEnabled = c; render() }
            }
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
        findViewById<Button>(R.id.btnClear).setOnClickListener {
            AlertDialog.Builder(this)
                .setMessage("기기에 저장된 연구 기록을 모두 지울까요? 되돌릴 수 없습니다.")
                .setPositiveButton("지우기") { _, _ -> log.clear(); prefs.pendingSurveyId = null; render() }
                .setNegativeButton("취소", null)
                .show()
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        CueService.listeners += refresh
        render()
    }

    override fun onPause() {
        CueService.listeners -= refresh
        super.onPause()
    }

    private fun toggle() {
        if (CueService.running) {
            stopRequestedHere = true
            CueService.stop(this)
        } else {
            if (!Settings.canDrawOverlays(this)) {
                findViewById<View>(R.id.cardPermission).requestFocus()
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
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
                    "• 시작·끝 시각, 사용 시간\n• 흔들림 크기 요약(평균·최대)\n• 점 설정값\n" +
                    "• 탑승 후 설문(멀미 정도 0~10, 탈것 종류)\n\n" +
                    "위치, 이름, 연락처는 저장하지 않으며 인터넷으로 보내지 않습니다. " +
                    "직접 '기록 내보내기'를 눌러야만 파일이 밖으로 나갑니다."
            )
            .setPositiveButton("켜기") { _, _ -> prefs.researchEnabled = true; render() }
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

    private fun render() {
        val hasOverlay = Settings.canDrawOverlays(this)
        findViewById<View>(R.id.cardPermission).visibility = if (hasOverlay) View.GONE else View.VISIBLE
        val running = CueService.running
        findViewById<Button>(R.id.btnToggle).apply {
            text = if (running) "정지" else "시작"
            setBackgroundResource(if (running) R.drawable.bg_button_stop else R.drawable.bg_button_start)
        }
        findViewById<TextView>(R.id.txtStatus).text = when {
            !hasOverlay -> "먼저 위의 권한을 허용해 주세요."
            running && prefs.researchEnabled && !prefs.researchCuesOn -> "기록 중 (이번 탑승은 점 숨김 · 비교용)"
            running -> "켜짐 · 다른 앱을 써도 화면 가장자리에 점이 보입니다"
            else -> "꺼짐"
        }
        val research = prefs.researchEnabled
        findViewById<View>(R.id.researchBox).visibility = if (research) View.VISIBLE else View.GONE
        val pending = prefs.pendingSurveyId
        findViewById<Button>(R.id.btnSurvey).visibility = if (pending != null) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.txtCount).text = "저장된 탑승 기록: ${log.count()}건"

        // 이 화면에서 정지를 눌렀고 기록이 남았다면 바로 설문을 띄운다.
        if (!running && stopRequestedHere) {
            stopRequestedHere = false
            if (research && pending != null) startActivity(Intent(this, SurveyActivity::class.java))
        }
    }

    private fun bindSeek(
        seekId: Int, labelId: Int, min: Int, max: Int, value: Int,
        label: (Int) -> String, save: (Int) -> Unit,
    ) {
        val seek = findViewById<SeekBar>(seekId)
        val text = findViewById<TextView>(labelId)
        seek.max = max - min
        seek.progress = (value - min).coerceIn(0, max - min)
        text.text = label(value)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                text.text = label(p + min)
                if (fromUser) save(p + min)
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
    }
}
