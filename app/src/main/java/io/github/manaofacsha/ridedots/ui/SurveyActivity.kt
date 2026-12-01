package io.github.manaofacsha.ridedots.ui

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import io.github.manaofacsha.ridedots.Prefs
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.research.SessionLog

/**
 * 탑승 후 설문. 멀미 정도는 MISC(MIsery SCale, Bos 등 2005)의 0~10 단계를 쉬운 말로 옮겨 쓴다.
 */
class SurveyActivity : Activity() {
    private val misc = arrayOf(
        "0 · 아무렇지 않음",
        "1 · 약간 불편하지만 특별한 증상 없음",
        "2 · 어지러움·더위·두통·속 울렁임 등이 아주 희미함",
        "3 · 위 증상이 조금 있음",
        "4 · 위 증상이 중간 정도",
        "5 · 위 증상이 심함 (메스꺼움은 아직 없음)",
        "6 · 약간 메스꺼움",
        "7 · 꽤 메스꺼움",
        "8 · 아주 메스꺼움",
        "9 · 헛구역질",
        "10 · 구토",
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_survey)
        val prefs = Prefs(this)
        val id = prefs.pendingSurveyId
        if (id == null) {
            Toast.makeText(this, "설문할 탑승 기록이 없습니다.", Toast.LENGTH_SHORT).show()
            finish(); return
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
                R.id.screenMixed -> "mixed"
                R.id.screenLittle -> "little"
                else -> ""
            }
            val max = findViewById<SeekBar>(R.id.seekMax).progress
            val end = findViewById<SeekBar>(R.id.seekEnd).progress
            SessionLog(this).fillSurvey(id, ride, screen, max, end)
            prefs.pendingSurveyId = null
            Toast.makeText(this, "저장했습니다. 고맙습니다!", Toast.LENGTH_SHORT).show()
            finish()
        }
        findViewById<Button>(R.id.btnSkip).setOnClickListener {
            prefs.pendingSurveyId = null
            finish()
        }
    }

    private fun bind(seekId: Int, labelId: Int, prefix: String) {
        val seek = findViewById<SeekBar>(seekId)
        val label = findViewById<TextView>(labelId)
        seek.max = 10
        seek.progress = 0
        label.text = "$prefix: ${misc[0]}"
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) { label.text = "$prefix: ${misc[p]}" }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
    }
}
