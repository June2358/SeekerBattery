package io.github.june2358.seekerbattery

import io.github.june2358.seekerbattery.charge.UNKNOWN_CURRENT
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Service-local counters and history. Nothing is persisted. */
internal class GuardLog {
    private val history = ArrayDeque<String>(32)
    private val clock = SimpleDateFormat("HH:mm:ss", Locale.US)
    val entries get() = history.joinToString("\n")
    var callbacks = 0
    var checks = 0
    var reads = 0
    var waits = 0
    var wakeCount = 0

    fun add(line: String) {
        if (history.size >= 32) history.removeFirst()
        val time = clock.format(Date())
        history.add("$time  $line")
    }

    fun decision(percent: Int, ua: Int, message: String, value: Int) {
        val current = if (ua == UNKNOWN_CURRENT) "—" else "%+,.1f mA".format(Locale.US, ua / 1000.0)
        add("$percent% · $current · $message [$value]")
    }

    fun report(watching: Boolean, scheduled: Boolean, held: Boolean): String {
        val power = if (watching) "전원 연결 · 배터리 이벤트 수신 중" else "전원 연결만 대기 중"
        val pending = if (scheduled) "예약됨" else "없음"
        val lock = if (held) "사용 중" else "해제"
        return "$power\n서비스 타이머 $pending · 절전 방지 $lock" +
            "\n서비스 시작 이후 누적 횟수\n배터리 알림 $callbacks · 정책 검사 $checks" +
            "\n전류 조회 $reads · 타이머 실행 $waits · 절전 방지 $wakeCount" +
            "\n앱 화면의 실시간 표시는 집계에서 제외됩니다."
    }
}
