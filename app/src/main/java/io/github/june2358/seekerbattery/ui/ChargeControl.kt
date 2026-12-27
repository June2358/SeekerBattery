package io.github.june2358.seekerbattery.ui

import android.view.View
import android.widget.*
import io.github.june2358.seekerbattery.*
import io.github.june2358.seekerbattery.charge.*

internal fun MainActivity.control() {
    if (!canControlCharge) return toast("먼저 설정 쓰기 권한을 허용하세요.")
    val box = panel("충전 제어", 10)
    val current = box.label("", 13, top = 5)
    val dialog = panelDialog(box) { setNegativeButton("취소", null) }

    fun restore(delete: Boolean) {
        dialog.dismiss()
        val result = when {
            !protection.restore(delete) -> "요청을 완료하지 못했습니다. 현재 값  ${protection.device.raw()}"
            delete -> "설정 항목을 삭제했습니다."
            else -> "충전 제한을 해제했습니다."
        }
        toast(result)
    }

    fun action(name: String, note: String, click: () -> Unit): Pair<LinearLayout, TextView> {
        val row = box.place(column()).apply {
            pad(0, 10)
            setOnClickListener { click() }
        }
        val title = row.label(name, 16, ACCENT, bold = true)
        row.label(note, 14, top = 4)
        return row to title
    }

    action("0   충전 허용", "자동 보호를 끄고 충전 제한을 해제합니다.") { restore(false) }
    val (pause, title) = action("1   충전 중단", "이번 연결에서만 충전을 멈춥니다.\n충전기를 빼면 해제됩니다.") {
        if (!canControlCharge || !battery().canPause)
            return@action toast("충전기 연결과 잔량, 권한을 확인하세요.", Toast.LENGTH_SHORT)
        dialog.dismiss()
        protection.pause()
    }
    action("null   초기 상태로 복원", "자동 보호를 끄고 충전을 허용한 뒤 설정값을 삭제합니다.") { restore(true) }
    val reason = pause.label("", 14, WARN, 5, bold = true)
    reason.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    fun update(sample: BatterySample) {
        val canPause = sample.canPause
        pause.isEnabled = canPause
        val titleColor = if (canPause) ACCENT else MUTE
        if (title.currentTextColor != titleColor) title.setTextColor(titleColor)
        val hint = when {
            canPause -> ""
            sample.plug <= 0 -> "충전기를 연결해 주세요."
            else -> "배터리 잔량을 확인하고 있어요."
        }
        reason.showValue(hint)
        reason.show(!canPause)
        current.showValue("현재 설정값   ${protection.device.raw()}")
    }
    updateControl = ::update
    dialog.setOnDismissListener { updateControl = null }
    update(battery())
    dialog.show()
}
