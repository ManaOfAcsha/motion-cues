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
import io.github.manaofacsha.ridedots.i18n.T
import io.github.manaofacsha.ridedots.research.Research
import io.github.manaofacsha.ridedots.research.SessionLog

/**
 * 탑승 후 설문. 멀미 정도는 MISC(MIsery SCale, Bos 등 2005)의 0~10 단계를 쉬운 말로 옮겨 쓴다.
 * v0.2.0: 슬라이더를 건드리지 않으면 저장되지 않는다(예전에는 0 으로 저장돼 '괜찮음'과 '안 답함'이 섞였다).
 * 설문할 탑승이 여러 건이면 오래된 것부터 하나씩 묻는다.
 */
class SurveyActivity : Activity() {
    private val misc = arrayOf(
        T.r("0: 아무렇지 않음", "0: No problems"),
        T.r("1: 약간 불편하지만 특별한 증상 없음", "1: Some discomfort, no specific symptoms"),
        T.r("2: 어지러움, 더위, 두통, 배(위) 불편감, 식은땀이 아주 희미하게 있음", "2: Very mild dizziness, warmth, headache, stomach awareness, or sweating"),
        T.r("3: 이 증상들이 조금 있음", "3: Some of those symptoms"),
        T.r("4: 이 증상들이 중간 정도", "4: Moderate symptoms"),
        T.r("5: 이 증상들이 심함(메스꺼움은 아직 없음)", "5: Severe symptoms (no nausea yet)"),
        T.r("6: 약간 메스꺼움", "6: Slight nausea"),
        T.r("7: 꽤 메스꺼움", "7: Moderate nausea"),
        T.r("8: 아주 메스꺼움", "8: Severe nausea"),
        T.r("9: (거의) 헛구역질", "9: Retching (or nearly)"),
        T.r("10: 구토", "10: Vomiting"),
    )
    private val touched = mutableSetOf<Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_survey)
        Adaptive.capActivity(this) // v0.12.0 넓은 화면에서 내용 폭 제한
        val prefs = Prefs(this)
        val log = SessionLog(this)
        val id = prefs.pendingSurveyIds.firstOrNull()
        if (id == null) {
            Toast.makeText(this, T.r("설문할 탑승 기록이 없어요.", "No rides to survey."), Toast.LENGTH_SHORT).show()
            finish(); return
        }
        val start = log.startOf(id)
        val remaining = prefs.pendingSurveyIds.size
        findViewById<TextView>(R.id.txtWhich).text = buildString {
            append(T.r("탑승 시작: ", "Ride started: ")).append(start?.replace('T', ' ')?.dropLast(5) ?: T.r("알 수 없음", "unknown"))
            if (remaining > 1) append(T.r(", 남은 설문 ${remaining}건", ", $remaining left"))
        }
        // v0.7.0 연구 참여 중이면: 앉은 방향(선택)을 묻고, 무엇이 서버로 가는지 밝힌다.
        val study = Research.state(this)
        if (Research.participating(this)) {
            findViewById<android.view.View>(R.id.cardSeat).visibility = android.view.View.VISIBLE
            findViewById<TextView>(R.id.txtStudyNote).apply {
                visibility = android.view.View.VISIBLE
                text = if (study.consent?.health == true)
                    T.r("연구에 참여 중이에요. 저장하면 답(멀미 점수 포함)도 서버로 보내요", "You're in the study. Saving also sends your answers (including sickness scores) to the server")
                else T.r("연구에 참여 중이에요. 저장하면 답(멀미 점수는 빼고)도 서버로 보내요", "You're in the study. Saving also sends your answers (except sickness scores) to the server")
            }
        }
        bind(R.id.seekMax, R.id.labelMax, T.r("가장 심할 때", "At worst"))
        bind(R.id.seekEnd, R.id.labelEnd, T.r("지금", "Now"))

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
                Toast.makeText(this, T.r("네 가지를 모두 골라 주세요(0도 괜찮아요)", "Please answer all four (0 is fine)"), Toast.LENGTH_LONG).show()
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
                this, if (ok) T.r("저장했어요. 고마워요.", "Saved. Thank you.") else T.r("탑승 기록을 찾지 못해서 저장하지 못했어요.", "Couldn't find that ride, so nothing was saved."),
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
        label.text = T.r("$prefix: 막대를 움직여 고르세요", "$prefix: move the slider")
        if (Build.VERSION.SDK_INT >= 30) seek.stateDescription = T.r("아직 고르지 않았어요", "Not chosen yet")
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
