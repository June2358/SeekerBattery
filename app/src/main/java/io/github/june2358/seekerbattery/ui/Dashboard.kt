package io.github.june2358.seekerbattery.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.*
import android.view.*
import android.widget.*
import io.github.june2358.seekerbattery.*
import io.github.june2358.seekerbattery.adbsetup.SetupActivity
import io.github.june2358.seekerbattery.charge.*

internal fun MainActivity.dashboard(): (HomeState) -> Unit {
    val body = layout()
    val renderSwitch = protectionSwitch(body)
    val renderOptions = chargeOptions(body)
    val renderStatus = statusCard(body)
    var previous: HomeState? = null
    return fun(state: HomeState) {
        val last = previous
        if (last == state) return
        if (last == null || last.on != state.on || last.allowed != state.allowed || last.prompt != state.prompt)
            renderSwitch(state)
        if (last == null || last.profile != state.profile || last.canChoose != state.canChoose)
            renderOptions(state)
        renderStatus(last, state)
        previous = state
    }
}

private fun MainActivity.layout(): LinearLayout {
    val root = column()
    root.setBackgroundColor(BG)
    root.padForSystemBars()
    val bar = header("배터리 보호")
    bindMenu(bar.menu)
    bar.overflowIcon?.mutate()?.setTint(INK)
    root.addView(bar, -1, -2)
    val scroll = ScrollView(this)
    scroll.isVerticalScrollBarEnabled = false
    root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
    val body = column().apply { pad(10, 0, 25) }
    scroll.addView(body)
    setContentView(root)
    return body
}

private fun MainActivity.protectionSwitch(body: LinearLayout): (HomeState) -> Unit {
    val toggle = body.place(Switch(this), 2).apply {
        textSize = 16f
        typeface = Typeface.DEFAULT_BOLD
        showText = false
        trackTintList = indicatorColors
        thumbTintList = ColorStateList.valueOf(Color.WHITE)
        switchMinWidth = dp(38)
        setPadding(dp(18), dp(12), dp(22), dp(12))
        minHeight = dp(58)
    }

    val hint = body.label("", 14, themeColor(0xff303035, 0xffb2b4bc), 19).apply { pad(18, 0, 3) }
    val setup = body.actionButton("무선 디버깅으로 설정", ACCENT, 10) {
        startActivity(Intent(this, SetupActivity::class.java))
    }
    var rendering = false
    toggle.setOnCheckedChangeListener { _, checked ->
        if (rendering) return@setOnCheckedChangeListener
        if (checked && !canControlCharge) toggle.isChecked = false
        else protection.enable(checked)
    }
    val active = shape(themeColor(0xffe4e4e7, 0xff2c2c32), 36)
    val inactive = shape(PANEL, 36)
    return { state ->
        rendering = true
        toggle.isChecked = state.on
        rendering = false
        toggle.isEnabled = state.on || state.allowed
        toggle.background = if (state.on) active else inactive
        toggle.showValue(if (state.on) "사용 중" else "사용 안 함")
        toggle.setTextColor(if (state.on) ACCENT else INK)
        hint.showValue(state.prompt)
        setup.show(state.supported && !state.allowed)
    }
}

internal val indicatorColors =
    ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
        intArrayOf(0xff397bf8.toInt(), 0xff9999a0.toInt()),
    )

private fun MainActivity.statusCard(body: LinearLayout): (HomeState?, HomeState) -> Unit {
    body.label("현재 상태", 14, top = 19, bold = true).setPadding(dp(18), 0, 0, 0)
    val status = body.place(column(), 11)
    status.background = shape(PANEL, 27)
    status.pad(18, 15, 16)
    val head = status.place(LinearLayout(this))
    head.gravity = Gravity.CENTER_VERTICAL
    val mode = head.label("", 16, ACCENT, bold = true)
    mode.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
    // Reserve only the width of the percentage. Give the remaining width to the status.
    val percentage = head.label("", 18, INK, bold = true)
    percentage.layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(12) }
    percentage.setSingleLine(true)
    percentage.gravity = Gravity.END
    head.setBaselineAligned(false)
    val rule = View(this)
    rule.setBackgroundColor(themeColor(0xffe5e5ea, 0xff37373b))
    status.place(rule, 12)
    rule.layoutParams.height = dp(1)
    (rule.layoutParams as LinearLayout.LayoutParams).bottomMargin = dp(8)
    val watts = metric(status, "전력")
    val amps = metric(status, "전류")
    val volts = metric(status, "전압")
    val temperature = metric(status, "온도")

    val fix = body.actionButton("보호 끄고 충전 재개", PANEL, 10) { protection.enable(false) }
    return { last, state ->
        mode.showValue(state.title)
        val color = when {
            state.bypass -> themeColor(0xff087746, 0xff68dca6)
            state.warning -> WARN
            else -> ACCENT
        }
        if (mode.currentTextColor != color) mode.setTextColor(color)

        val previous = last?.battery
        val battery = state.battery
        val currentChanged = last?.ua != state.ua
        val voltageChanged = previous?.mv != battery.mv
        if (previous?.percent != battery.percent) percentage.showValue(state.level)
        if (currentChanged || voltageChanged) watts.showValue(state.watts)
        if (currentChanged) amps.showValue(state.amps)
        if (voltageChanged) volts.showValue(state.volts)
        if (previous == null || previous.temp != battery.temp || (previous.percent < 0) != (battery.percent < 0))
            temperature.showValue(state.temperature)
        if (last?.needsFix != state.needsFix) fix.show(state.needsFix)
    }
}

private fun MainActivity.metric(parent: LinearLayout, name: String): TextView {
    val row = parent.place(LinearLayout(this))
    row.gravity = Gravity.CENTER_VERTICAL
    row.minimumHeight = dp(34)
    row.label(name, 15).layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
    return row.label("", 15, INK).apply {
        layoutParams = LinearLayout.LayoutParams(-2, -2)
        fontFeatureSettings = "tnum"
    }
}
