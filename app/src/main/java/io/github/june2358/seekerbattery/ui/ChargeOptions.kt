package io.github.june2358.seekerbattery.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.View
import android.widget.*
import io.github.june2358.seekerbattery.MainActivity
import io.github.june2358.seekerbattery.protection
import io.github.june2358.seekerbattery.charge.*

private fun MainActivity.choice(box: LinearLayout) =
    RadioButton(this).apply {
        buttonTintList = indicatorColors
        textSize = 16f
        setTextColor(INK)
        setSingleLine(false)
        setPadding(dp(12), dp(14), dp(6), dp(14))
        box.place(this)
    }

private fun MainActivity.describe(button: RadioButton, title: String, hint: String) {
    val value = "$title\n$hint"
    if (value.contentEquals(button.text)) return
    button.text =
        SpannableStringBuilder(value).apply {
            setSpan(RelativeSizeSpan(0.875f), title.length + 1, length, 0)
            setSpan(ForegroundColorSpan(MUTE), title.length + 1, length, 0)
        }
}

internal fun MainActivity.chargeOptions(body: LinearLayout): (HomeState?, HomeState) -> Unit {
    var dragging = false
    val box = body.place(RadioGroup(this), 11)
    box.background = shape(PANEL, 27)
    box.setPadding(dp(12), dp(2), dp(18), dp(9))
    val basic = choice(box)
    describe(basic, "기본", "100%에서 충전을 멈추고 95%에서 다시 시작합니다.")
    val line = View(this)
    line.setBackgroundColor(themeColor(0xffe4e4e8, 0xff37373b))
    box.addView(line, LinearLayout.LayoutParams(-1, dp(1)).apply { leftMargin = dp(52) })
    val maximum = choice(box)
    val slider = LimitSlider(this)
    box.addView(slider, LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(2) })

    fun showMode(profile: Profile) {
        box.check(if (profile.basic) basic.id else maximum.id)
    }

    fun choose(useBasic: Boolean, index: Int = protection.profile.slot) {
        val profile = protection.profile
        if (!protection.enabled || !canControlCharge) {
            showMode(profile)
            slider.progress = profile.slot
            return
        }
        slider.show(!useBasic)
        protection.select(useBasic, profile.stops[index])
    }

    basic.setOnClickListener { choose(useBasic = true) }
    maximum.setOnClickListener { choose(useBasic = false) }

    fun preview(profile: Profile, index: Int = profile.slot) {
        val value = profile.stops[index]
        val hint =
            if (profile.gap == Profile.DEFAULT_GAP) "$value%에서 충전을 멈춥니다."
            else "$value%에서 멈추고 ${value - profile.gap}%에서 다시 시작합니다."
        describe(maximum, "최대", hint)
        slider.stateDescription = slider.stopLabels[index]
    }

    slider.setOnSeekBarChangeListener(
        object : SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(bar: SeekBar) {
                dragging = bar.isEnabled
            }

            override fun onProgressChanged(bar: SeekBar, index: Int, user: Boolean) {
                if (!user || !bar.isEnabled) return
                preview(protection.profile, index)
                if (!dragging) choose(useBasic = false, index = index)
            }

            override fun onStopTrackingTouch(bar: SeekBar) {
                if (!dragging) return
                dragging = false
                if (bar.isEnabled && bar.progress != protection.profile.slot) {
                    choose(useBasic = false, index = bar.progress)
                }
            }
        }
    )
    return { last, state ->
        val enabled = state.canChoose
        val profile = state.profile
        val stops = profile.stops
        if (last?.profile?.stops != stops) {
            slider.stopLabels = Array(stops.size) { "${stops[it]}%" }
        }
        if (!enabled) dragging = false
        showMode(profile)
        basic.isEnabled = enabled
        maximum.isEnabled = enabled
        box.alpha = if (enabled) 1f else 0.4f
        slider.isEnabled = enabled
        slider.show(!profile.basic)
        if (!dragging) {
            slider.progress = profile.slot
            preview(profile)
        }
    }
}

/** Keep the platform's touch, keyboard and accessibility handling. */
private class LimitSlider(context: Context) : SeekBar(context) {
    var stopLabels = emptyArray<String>()
        set(value) {
            field = value
            max = value.lastIndex
            invalidate()
        }

    private val trackY = context.dp(15).toFloat()
    private val tickRadius = context.dp(4).toFloat()
    private val labelY = context.dp(43).toFloat()
    private val thumbRadius = context.dp(10).toFloat()
    private val innerRadius = context.dp(8).toFloat()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeWidth = context.dp(14).toFloat()
        textAlign = Paint.Align.CENTER
        textSize = context.dp(13).toFloat()
    }

    init {
        layoutDirection = LAYOUT_DIRECTION_LTR
        keyProgressIncrement = 1
        contentDescription = "최대 충전량"
        pad(26, 0)
    }

    override fun onDraw(canvas: Canvas) = with(context) {
        val left = paddingLeft.toFloat()
        val lastIndex = stopLabels.lastIndex
        if (lastIndex < 1) return@with
        val step = (width - left * 2) / lastIndex
        val selected = progress
        val thumbX = left + step * selected
        val blue = 0xff397bf8.toInt()
        paint.color = if (isEnabled) themeColor(0xffe4e4e9, 0xff41424b) else themeColor(0xfff2f2f5, 0xff303036)
        canvas.drawLine(left, trackY, left + step * lastIndex, trackY, paint)
        paint.color = if (isEnabled) blue else themeColor(0xffdedee2, 0xff43434a)
        if (selected > 0) canvas.drawLine(left, trackY, thumbX, trackY, paint)
        val labelColor = MUTE
        stopLabels.forEachIndexed { index, label ->
            val center = left + index * step
            paint.color = if (index < selected) Color.WHITE else 0xffa5a7ad.toInt()
            canvas.drawCircle(center, trackY, tickRadius, paint)
            paint.color = labelColor
            canvas.drawText(label, center, labelY, paint)
        }
        paint.color = if (isEnabled) blue else themeColor(0xffdedee2, 0xff606066)
        canvas.drawCircle(thumbX, trackY, thumbRadius, paint)
        paint.color = PANEL
        canvas.drawCircle(thumbX, trackY, innerRadius, paint)
    }
}
