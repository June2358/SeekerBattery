package io.github.june2358.seekerbattery.ui

import android.content.DialogInterface.*
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import io.github.june2358.seekerbattery.*
import io.github.june2358.seekerbattery.charge.*

private fun MainActivity.stopFields(row: LinearLayout, profile: Profile) =
    profile.stops.mapIndexed { index, level ->
        val params = LinearLayout.LayoutParams(0, dp(50), 1f)
        if (index > 0) params.marginStart = dp(6)
        digits(3).apply {
            setSelectAllOnFocus(true)
            gravity = Gravity.CENTER
            textSize = 17f
            setTextColor(if (index == profile.slot) ACCENT else INK)
            setText(level.toString())
            contentDescription = "${index + 1}번째 충전 상한 (%)"
            background = shape(themeColor(0xffeff0f5, 0xff303038), 12)
            pad(0, 0)
            row.addView(this, params)
        }
    }

internal fun MainActivity.chargeSettings() {
    val profile = protection.profile
    val box = panel("충전 설정", 8)
    box.label("최대 모드의 충전 상한", 16, ACCENT, 18, bold = true)
    box.label("20~100% 범위에서 눈금을 2%p 이상 띄워 주세요.\n선택한 눈금의 위치는 유지됩니다.", 14, top = 6)
    if (profile.adjusted) {
        box.label("기존 구간이 겹쳐 선택한 상한은 유지하고 눈금 또는 간격을 조정했어요.", 14, WARN, 6)
    }
    val row = box.place(LinearLayout(this), 12)
    val fields = stopFields(row, profile)
    val value = box.label("", 16, ACCENT, 20, bold = true)
    val gap = box.place(SeekBar(this), 4).apply {
        min = 1
        keyProgressIncrement = 1
        contentDescription = "재충전 간격"
        minimumHeight = dp(44)
    }
    val hint = box.label("", 14, top = 4)
    val error = box.label("20~100 사이에서 2%p 이상 차이 나도록 작은 수부터 입력하세요.", 14, WARN, 6)
    error.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    box.label("기본 모드는 100%에서 멈추고 95%에서 다시 시작합니다.", 13, top = 12)

    var levels = profile.stops
    var requestedGap = profile.gap
    fun showGap(distance: Int) {
        val limit = gap.max
        val stop = levels[profile.slot]
        value.showValue(
            if (limit == 1) "재충전 간격   1%p (고정)"
            else "재충전 간격   $distance%p  ·  최대 $limit%p"
        )
        gap.stateDescription = "$distance%포인트, 최대 $limit%포인트"
        hint.showValue("선택한 칸 기준으로 $stop%에서 충전을 멈추고 ${stop - distance}%에서 다시 시작합니다.")
    }

    fun updateStops() {
        val limit = Profile.maxGap(levels)
        error.show(false)
        gap.isEnabled = limit > 1
        if (limit == 0) {
            value.showValue("재충전 간격")
            gap.stateDescription = "눈금 확인 필요"
            hint.showValue("눈금 네 개를 2%p 이상 간격으로 입력해 주세요.")
            return
        }
        gap.max = limit
        gap.progress = requestedGap.coerceAtMost(limit)
        showGap(gap.progress)
    }

    val watcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {}
        override fun afterTextChanged(s: Editable) {
            levels = fields.map { it.text.toString().toIntOrNull() ?: -1 }
            updateStops()
        }
    }
    fields.forEach { it.addTextChangedListener(watcher) }
    gap.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onStartTrackingTouch(bar: SeekBar) {}
        override fun onStopTrackingTouch(bar: SeekBar) {}
        override fun onProgressChanged(bar: SeekBar, progress: Int, user: Boolean) {
            if (!user) return
            requestedGap = progress
            showGap(progress)
        }
    })
    updateStops()

    val dialog = panelDialog(box) {
        setPositiveButton("저장", null)
        setNegativeButton("취소", null)
        setNeutralButton("기본값", null)
    }
    dialog.show()
    dialog.getButton(BUTTON_NEUTRAL).setOnClickListener {
        levels = Profile.defaults
        fields.forEachIndexed { index, field ->
            field.removeTextChangedListener(watcher)
            field.setText(levels[index].toString())
            field.addTextChangedListener(watcher)
        }
        requestedGap = Profile.DEFAULT_GAP
        updateStops()
    }
    dialog.getButton(BUTTON_POSITIVE).setOnClickListener {
        if (gap.progress !in 1..Profile.maxGap(levels)) return@setOnClickListener error.show(true)
        protection.configure(levels, gap.progress)
        dialog.dismiss()
    }
}
