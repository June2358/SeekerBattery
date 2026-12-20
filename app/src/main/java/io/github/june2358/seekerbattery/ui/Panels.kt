package io.github.june2358.seekerbattery.ui

import android.app.AlertDialog
import android.widget.LinearLayout
import android.widget.ScrollView
import io.github.june2358.seekerbattery.MainActivity

internal fun MainActivity.panel(title: String, bottom: Int) = column().apply {
    pad(22, 20, bottom)
    label(title, 20, INK, bold = true).isAccessibilityHeading = true
}

internal fun MainActivity.panelDialog(box: LinearLayout, buttons: AlertDialog.Builder.() -> Unit): AlertDialog {
    val dialog = AlertDialog.Builder(this)
        .setView(ScrollView(this).apply { addView(box) })
        .apply(buttons)
        .create()
    dialog.setOnShowListener {
        dialog.window?.setBackgroundDrawable(shape(PANEL, 26))
        val width = window.decorView.width
        if (width > dp(64)) dialog.window?.setLayout(minOf(dp(470), width - dp(32)), -2)
    }
    return dialog
}
