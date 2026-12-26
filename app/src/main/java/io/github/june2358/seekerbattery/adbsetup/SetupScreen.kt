package io.github.june2358.seekerbattery.adbsetup

import android.content.Intent
import android.view.Gravity
import android.view.View
import android.widget.*
import io.github.june2358.seekerbattery.R
import io.github.june2358.seekerbattery.ui.*

internal fun SetupActivity.setupScreen() {
    val scroll = ScrollView(this)
    scroll.padForSystemBars(includeKeyboard = true)
    val box = column().apply { pad(10, 0, 20) }
    scroll.addView(box)
    setContentView(scroll)
    box.place(header("배터리 보호 설정"))
    box.label("신뢰하는 Wi-Fi에서 한 번만 설정하세요.", 14).pad(18, 6, 16)
    val steps = box.place(column()).apply {
        background = shape(PANEL, 26)
        pad(18, 9)
    }
    steps.step(1, "개발자 옵션 켜기", "설정 → 휴대전화 정보로 이동하세요.\n빌드 번호를 7번 누르세요.\n이미 켜져 있다면 건너뛰세요.").apply {
        val arrow = ImageView(context).apply {
            setImageResource(R.drawable.seeker_back)
            rotation = 180f
            setColorFilter(MUTE)
        }
        addView(arrow, LinearLayout.LayoutParams(dp(20), dp(20)).apply { gravity = Gravity.CENTER_VERTICAL })
        isFocusable = true
        setOnClickListener { openDeviceInfo() }
    }
    steps.step(2, "무선 디버깅 켜기", "자동 검색을 시작하고 알림을 허용하세요.\n개발자 옵션에서 무선 디버깅을 켜세요.")
    steps.step(
        3,
        "알림에 6자리 코드 입력",
        "무선 디버깅 항목을 누르고\n‘페어링 코드로 기기 페어링’을 여세요.\n코드를 입력할 때까지 창을 닫지 마세요.",
    )
    box.label("이 앱에 보안 설정 쓰기 권한을 부여합니다.\n설정을 마치면 무선 디버깅을 꺼도 됩니다.", 14)
        .pad(18, 16, 12)
    val auto = box.actionButton("자동 검색 시작", ACCENT)
    val direct = box.actionButton("포트 직접 입력", PANEL, 10)
    var form: LinearLayout? = null

    fun closeManual() {
        form?.let(box::removeView)
        form = null
        direct.text = "포트 직접 입력"
    }

    auto.setOnClickListener {
        closeManual()
        automatic()
    }
    direct.setOnClickListener {
        if (form != null) return@setOnClickListener closeManual()
        stopService(Intent(this, PairService::class.java))
        form = box.place(manualForm(auto, direct), 12)
        direct.text = "직접 입력 닫기"
        scroll.post { scroll.smoothScrollTo(0, direct.top - dp(10)) }
    }
}

private fun LinearLayout.step(number: Int, name: String, help: String): LinearLayout = with(context) {
    val row = place(LinearLayout(context))
    row.pad(0, 12)
    val index = TextView(context).apply {
        text = number.toString()
        textSize = 15f
        gravity = Gravity.CENTER
        setTextColor(ACCENT)
        background = shape(themeColor(0xffe8f0ff, 0xff253854), 16)
    }
    row.addView(index, dp(29), dp(29))
    val copy = column()
    row.addView(copy, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(14) })
    copy.label(name, 17, INK, bold = true)
    copy.label(help, 14, top = 4)
    row
}

private fun SetupActivity.manualForm(auto: Button, direct: Button): LinearLayout {
    val form = column().apply {
        background = shape(PANEL, 24)
        pad(18, 8, 16)
    }
    fun instruction(text: String, size: Int = 15) = form.label(text, size).apply { pad(0, 8) }
    form.actionButton("개발자 옵션 열기") { openSettings() }
    instruction("1. 설정과 이 앱을 분할 화면으로 여세요.\n무선 디버깅을 켜고 항목을 누르세요.\nIP 주소 뒤의 포트만 입력하세요.")
    val connect = form.place(digits(5)).apply { hint = "연결 포트" }
    instruction("2. ‘페어링 코드로 기기 페어링’을 누르세요.\n창을 열어 둔 채 새 포트와 코드를 입력하세요.")
    val pair = form.place(digits(5)).apply { hint = "페어링 포트" }
    val pin = form.place(digits(6, secret = true)).apply { hint = "6자리 페어링 코드" }
    instruction("이 기기에서만 연결해 보안 설정 쓰기 권한을 부여합니다.\n페어링 키는 파일에 저장하지 않습니다.", 14)
    val status = form.label("서로 다른 포트 두 개와 코드 6자리를 확인하세요.", 14, WARN).apply {
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        show(false)
    }
    form.actionButton("페어링하고 권한 부여", ACCENT) { start ->
        val ports = Ports(connect.text.toString().toIntOrNull() ?: 0, pair.text.toString().toIntOrNull() ?: 0)
        val code = pin.text.toString()
        if (!ports.accepts(code)) return@actionButton status.show(true)
        status.show(false)
        start.text = "페어링 중…"
        direct.isEnabled = false
        start.isEnabled = false
        auto.isEnabled = false
        pin.text.clear()
        pairing.start(ports, code)
    }
    form.actionButton("ADB 명령 복사") {
        copyText("ADB", "pm grant $packageName ${SetupActivity.PERM}", "ADB 셸 명령을 복사했습니다")
    }
    return form
}
