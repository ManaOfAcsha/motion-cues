package io.github.manaofacsha.ridedots.service

/**
 * 진단 화면용 실시간 상태(v0.2.2). 서비스가 메인 스레드에서 쓰고, 진단 화면이 메인 스레드에서 읽는다.
 * 기기 밖으로 보내지 않는다.
 */
object CueDiagnostics {
    @Volatile var accelPerSec = 0f
    @Volatile var gyroPerSec = 0f
    @Volatile var gravityPerSec = 0f
    /** 마지막으로 점을 계산한 뒤 지난 시간(ms). -1 = 아직 없음 */
    @Volatile var lastFrameAgeMs = -1L
    @Volatile var accel = 0f
    @Volatile var bias = 0f
    @Volatile var offX = 0f
    @Volatile var offY = 0f
    @Volatile var handHold = false
    @Volatile var handMoving = false
    @Volatile var gyroRate = 0f
    @Volatile var fade = 0f
    @Volatile var active = false
    @Volatile var resting = false
    @Volatile var testing = false
    @Volatile var screenOn = true
    @Volatile var sensorSource = ""
    @Volatile var registerOk = true
    @Volatile var stalls = 0
    @Volatile var failures = 0
    @Volatile var recoveries = 0
    @Volatile var stalledNow = false
    @Volatile var windowsInList = 0
    @Volatile var startedAtMs = 0L
    /** v0.6.0 상황 인식: 안정된 판단 / 마지막 10초 창 판단 / 그 창의 특징 한 줄 */
    @Volatile var context = "-"
    @Volatile var contextWindow = "-"
    @Volatile var contextFeatures = "-"
    @Volatile var magPerSec = 0f
    /** v0.16.0 밤·터널에 맞추기: 바깥이 잘 안 보이는 정도 0..1. -1 = 꺼짐 */
    @Volatile var visibility = -1f
    /** v0.6.2 그리기·화면 켜짐 회복 */
    @Volatile var drawPerSec = 0f
    @Volatile var wakes = 0
    @Volatile var drawStalls = 0
    @Volatile var recreates = 0
    @Volatile var altSensorDelay = false
    /** 최근 30분 진단 기록(메모리에만. '진단 기록 공유'를 눌렀을 때만 사용자가 고른 곳으로 보낸다). */
    val log = io.github.manaofacsha.ridedots.motion.DiagLog()
}
