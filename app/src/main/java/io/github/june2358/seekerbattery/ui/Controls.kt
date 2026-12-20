package io.github.june2358.seekerbattery.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.text.InputType
import android.view.*
import android.widget.*
import io.github.june2358.seekerbattery.R
import io.github.june2358.seekerbattery.requireService

internal fun Context.themeColor(light: Long, night: Long) =
    (if (resources.configuration.isNightModeActive) night else light).toInt()

internal val Context.BG get() = themeColor(0xfff2f2f5, 0xff101012)
internal val Context.PANEL get() = themeColor(0xffffffff, 0xff202024)
internal val Context.INK get() = themeColor(0xff141519, 0xfff5f5f7)
internal val Context.MUTE get() = themeColor(0xff62646b, 0xffb2b4bc)
internal val Context.ACCENT get() = themeColor(0xff185dd1, 0xff87b7ff)
internal val Context.WARN get() = themeColor(0xff9c4611, 0xffffb28b)

internal fun Context.dp(value: Int) = Math.round(resources.displayMetrics.density * value)

internal fun Context.shape(color: Int, radius: Int) =
    GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat()
        setColor(color)
    }

internal fun Activity.header(title: String) =
    Toolbar(this).apply {
        minimumHeight = dp(64)
        navigationIcon = getDrawable(R.drawable.seeker_back)?.mutate()?.apply { setTint(INK) }
        navigationContentDescription = "뒤로"
        setNavigationOnClickListener { finish() }
        addView(
            TextView(context).apply {
                text = title
                textSize = 20f
                setTextColor(INK)
                typeface = Typeface.DEFAULT_BOLD
                isAccessibilityHeading = true
            }
        )
    }

internal fun View.padForSystemBars(includeKeyboard: Boolean = false) {
    val types =
        WindowInsets.Type.systemBars() or
            WindowInsets.Type.displayCutout() or
            (if (includeKeyboard) WindowInsets.Type.ime() else 0)
    setOnApplyWindowInsetsListener { view, window ->
        val p = window.getInsets(types)
        view.setPadding(p.left, p.top, p.right, p.bottom)
        window
    }
}

internal fun TextView.showValue(value: String) {
    if (!value.contentEquals(text)) text = value
}

internal fun View.show(visible: Boolean) {
    visibility = if (visible) View.VISIBLE else View.GONE
}

internal fun View.pad(horizontal: Int, top: Int, bottom: Int = top) = with(context) {
    setPadding(dp(horizontal), dp(top), dp(horizontal), dp(bottom))
}

internal fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

internal fun <T : View> LinearLayout.place(child: T, top: Int = 0): T {
    val params = LinearLayout.LayoutParams(-1, -2)
    params.topMargin = context.dp(top)
    addView(child, params)
    return child
}

internal fun LinearLayout.label(
    text: String,
    size: Int,
    color: Int = context.MUTE,
    top: Int = 0,
    bold: Boolean = false,
) = place(TextView(context), top).apply {
    this.text = text
    textSize = size.toFloat()
    setTextColor(color)
    if (bold) typeface = Typeface.DEFAULT_BOLD
    breakStrategy = android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED
    setLineSpacing(context.dp(3).toFloat(), 1f)
}

internal fun Context.digits(length: Int, secret: Boolean = false) = EditText(this).apply {
    setSingleLine()
    inputType = InputType.TYPE_CLASS_NUMBER or
        (if (secret) InputType.TYPE_NUMBER_VARIATION_PASSWORD else 0)
    filters = arrayOf(InputFilter.LengthFilter(length))
    importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
    isSaveEnabled = false
}

internal fun LinearLayout.actionButton(
    label: String,
    fill: Int = Color.TRANSPARENT,
    top: Int = 6,
    click: ((Button) -> Unit)? = null,
) = place(Button(context), top).apply {
    text = label
    isAllCaps = false
    stateListAnimator = null
    elevation = 0f
    textSize = 16f
    typeface = Typeface.DEFAULT_BOLD
    minHeight = context.dp(52)
    background = context.shape(fill, 30)
    val contrast = context.themeColor(0xffffffff, 0xff071c3a)
    setTextColor(if (fill == context.ACCENT) contrast else context.ACCENT)
    pad(10, 13)
    if (click != null) setOnClickListener { click(this) }
}

internal fun Context.toast(message: String, duration: Int = Toast.LENGTH_LONG) {
    Toast.makeText(this, message, duration).show()
}

internal fun Context.copyText(label: String, text: String, message: String) {
    requireService<ClipboardManager>()
        .setPrimaryClip(ClipData.newPlainText(label, text))
    toast(message, Toast.LENGTH_SHORT)
}
