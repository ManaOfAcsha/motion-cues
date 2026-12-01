package io.github.manaofacsha.ridedots.ui

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import io.github.manaofacsha.ridedots.Prefs
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.research.Research
import io.github.manaofacsha.ridedots.research.SessionLog

/**
 * 탑승 후 설문. 멀미 정도는 MISC(MIsery SCale, Bos 등 2005)의 0~10 단계를 쉬운 말로 옮겨 쓴다.
 * v0.2.0: 슬라이더를 건드리지 않으면 저장되지 않는다(예전에는 0 으로 저장돼 '괜찮음'과 '안 답함'이 섞였다).
 * 설문할 탑승이 여러 건이면 오래된 것부터 하나씩 묻는다.
 */
class SurveyActivity : Activity() {
    private val misc = arrayOf(
        "0 · 아무렇지 않음",
        "1 · 약간 불편하지만 특별한 증상 없음",
        "2 · 어지러움·더위·두통·배(위) 불편감·식은땀 중 아주 희미한 것",
        "3 · 위 증상이 조금 있음",
        "4 · 위 증상이 중간 정도",
        "5 · 위 증상이 심함 (메스꺼움은 아직 없음)",
        "6 · 약간 메스꺼움",
        "7 · 꽤 메스꺼움",
        "8 · 아주 메스꺼움",
        "9 · (거의) 헛구역질",
        "10 · 구토",
    )
    private val touched = mutableSetOf<Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_survey)
        val prefs = Prefs(this)
        val log = SessionLog(this)
        val id = prefs.pendingSurveyIds.firstOrNull()
        if (id == null) {
            Toast.makeText(this, "설문할 탑승 기록이 없습니다.", Toast.LENGTH_SHORT).show()
            finish(); return
        }
        val start = log.startOf(id)
        val remaining = prefs.pendingSurveyIds.size
        findViewById<TextView>(R.id.txtWhich).text = buildString {
            append("탑승 시작: ").append(start?.replace('T', ' ')?.dropLast(5) ?: "알 수 없음")
            if (remaining > 1) append("  ·  남은 설문 ").append(remaining).append("건")
        }
        // v0.7.0 연구 참여 중이면: 앉은 방향(선택)을 묻고, 무엇이 서버로 가는지 밝힌다.
        val study = Research.state(this)
        if (Research.participating(this)) {
            findViewById<android.view.View>(R.id.cardSeat).visibility = android.view.View.VISIBLE
            findViewById<TextView>(R.id.txtStudyNote).apply {
                visibility = android.view.View.VISIBLE
                text = if (study.consent?.health == true)
                    "연구 참여 중: 저장하면 이 답(멀미 점수 포함)과 탑승 요약이 연구 서버로 가요. 건너뛰면 설문 없이 탑승 요약만 가요."
                else "연구 참여 중: 저장하면 탈것·화면·앉은 방향과 탑승 요약이 연구 서버로 가요. 멀미 점수는 보내지 않아요(건강 정보 동의 안 함)."
            }
        }
        bind(R.id.seekMax, R.id.labelMax, "탑승 중 가장 심했을 때")
        bind(R.id.seekEnd, R.id.labelEnd, "지금")

        findViewById<Button>(R.id.btnSave).setOnClickListener {
            val ride = when (findViewById<RadioGroup>(R.id.rgRide).checkedRadioButtonId) {
                R.id.rideCarFront -> "car_front"
                R.id.rideCarBack -> "car_back"
                R.id.rideBus -> "bus"
                R.id.rideTrain -> "train_subway"
                R.id.rideBoat -> "boat"
                R.id.rideOther -> "other"
                else -> ""
            }
            val screen = when (findViewById<RadioGroup>(R.id.rgScreen).checkedRadioButtonId) {
                R.id.screenRead -> "reading"
                R.id.screenVideo -> "video"
                R.id.screenGame -> "game"
                R.id.screenMixed -> "mixed"
                R.id.screenLittle -> "little"
                else -> ""
            }
            if (R.id.seekMax !in touched || R.id.seekEnd !in touched || ride.isEmpty() || screen.isEmpty()) {
                Toast.makeText(this, "멀미 정도 두 개(0도 괜찮아요)와 탈것·화면 사용을 모두 골라 주세요.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val max = findViewById<SeekBar>(R.id.seekMax).progress
            val end = findViewById<SeekBar>(R.id.seekEnd).progress
            val seat = when (findViewById<RadioGroup>(R.id.rgSeat).checkedRadioButtonId) {
                R.id.seatForward -> "forward"
                R.id.seatBackward -> "backward"
                R.id.seatSideways -> "sideways"
                R.id.seatStanding -> "standing"
                else -> ""
            }
            val ok = log.fillSurvey(id, ride, screen, max, end, System.currentTimeMillis(), seat)
            prefs.removePendingSurvey(id)
            Research.onSurveyDone(this, id)
            Toast.makeText(
                this, if (ok) "저장했습니다. 고맙습니다!" else "해당 탑승 기록을 찾지 못해 저장하지 못했어요.",
                Toast.LENGTH_SHORT,
            ).show()
            next(prefs)
        }
        findViewById<Button>(R.id.btnSkip).setOnClickListener {
            prefs.removePendingSurvey(id)
            Research.onSurveyDone(this, id)
            next(prefs)
        }
    }

    override fun onResume() { super.onResume(); visible = true }
    override fun onPause() { visible = false; super.onPause() }

    companion object {
        /** 설문 화면이 보이는 중인지(자동 업데이트가 답하는 중에 앱을 닫지 않도록). */
        @Volatile var visible = false
            private set
    }

    private fun next(prefs: Prefs) {
        if (prefs.pendingSurveyIds.isNotEmpty()) recreate() else finish()
    }

    private fun bind(seekId: Int, labelId: Int, prefix: String) {
        val seek = findViewById<SeekBar>(seekId)
        val label = findViewById<TextView>(labelId)
        seek.max = 10
        seek.progress = 0
        label.text = "$prefix: 아직 안 고름 (막대를 움직여 주세요)"
        if (Build.VERSION.SDK_INT >= 30) seek.stateDescription = "아직 안 고름"
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                if (fromUser) touched += seekId
                if (seekId in touched) {
                    label.text = "$prefix: ${misc[p]}"
                    if (Build.VERSION.SDK_INT >= 30) s.stateDescription = misc[p]
                }
            }
            override fun onStartTrackingTouch(s: SeekBar) { touched += seekId; onProgressChanged(s, s.progress, false) }
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
    }
}
