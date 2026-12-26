package io.github.june2358.seekerbattery.ui

import android.os.Build
import io.github.june2358.seekerbattery.*
import io.github.june2358.seekerbattery.charge.*

internal fun MainActivity.diagnostics() {
    val guard = protection.service
    val recovery = "앱을 강제 종료하거나 삭제하기 전에\n배터리 보호를 꺼 주세요.\n\n충전이 재개되지 않으면 ADB 셸에서\n아래 명령을 실행하세요."
    val command = "settings put global set_stop_charge $ALLOW_CHARGING"
    val version = BuildConfig.VERSION_NAME
    val androidVersion = Build.VERSION.RELEASE
    val allowed = canControlCharge
    val report = guard?.report()
    val history = guard?.history
    val raw = protection.device.raw()
    fun copyReport() = buildString {
        appendLine("Seeker Battery $version · Android $androidVersion")
        appendLine("설정 쓰기 권한 ${if (allowed) "있음" else "없음"} · set_stop_charge = $raw")
        if (report != null) appendLine("$report\n")
        appendLine("충전기를 연결한 다음 정상 충전을 확인하고 보호를 적용합니다. 전류가 불안정하면 최대 두 번 재시도하고 일반 충전으로 돌아갑니다.\n")
        appendLine(recovery)
        appendLine("$command\n")
        appendLine("최근 동작 · 서비스가 종료되면 지워집니다.")
        append(history ?: "서비스 대기 중")
    }
    val box = panel("동작 기록", 4)
    box.label("Seeker Battery $version  ·  Android $androidVersion", 13, top = 5)
    box.label("보호 상태", 16, ACCENT, 18, bold = true)
    val permission = if (allowed) "설정 권한 허용" else "설정 권한 필요"
    val charge = when (raw) {
        "1" -> "충전 중단 요청"
        "0", "null" -> "충전 허용"
        else -> "설정값 확인 필요"
    }
    box.label("$permission  ·  $charge", 14, INK, 6)
    box.label(report ?: "서비스 대기 중", 14, top = 5)
    box.label("최근 동작", 16, ACCENT, 18, bold = true)
    box.label(history.orEmpty().ifBlank { "기록이 없습니다." }, 13, INK, 7)
        .setTextIsSelectable(true)
    box.label("서비스가 종료되면 기록이 지워집니다.", 13, top = 10)
    box.label("충전 복구", 16, ACCENT, 18, bold = true)
    box.label(recovery, 14, INK, 6)
    box.label(command, 13, top = 8).setTextIsSelectable(true)
    panelDialog(box) {
        setPositiveButton("닫기", null)
        setNeutralButton("기록 복사") { _, _ -> copyText("Seeker", copyReport(), "복사했습니다") }
    }.show()
}
