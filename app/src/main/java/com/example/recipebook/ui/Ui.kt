package com.example.recipebook.ui

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File

object Palette {
    val BG = Color.parseColor("#121417")
    val CARD = Color.parseColor("#1E2228")
    val LINE = Color.parseColor("#30363E")
    val BORDER = Color.parseColor("#5C6675")
    val TEXT = Color.parseColor("#ECEFF3")
    val MUTED = Color.parseColor("#8B949E")
    val ACCENT = Color.parseColor("#E8A33D")
    val DANGER = Color.parseColor("#E06767")
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

fun rounded(color: Int, radiusDp: Int = 10): GradientDrawable = GradientDrawable().apply {
    setColor(color)
    cornerRadius = radiusDp * Resources.getSystem().displayMetrics.density
}

/** 输入框的线条框：平时灰描边，正在输入时描边变亮 + 加粗，看得出焦点在哪一格。 */
fun Context.inputBox(focused: Boolean = false): GradientDrawable = GradientDrawable().apply {
    setColor(Palette.BG)
    cornerRadius = 8 * Resources.getSystem().displayMetrics.density
    setStroke(dp(if (focused) 2 else 1), if (focused) Palette.ACCENT else Palette.BORDER)
}

fun Context.label(text: String, size: Float = 13f, color: Int = Palette.MUTED): TextView =
    TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
    }

fun Context.title(text: String): TextView = TextView(this).apply {
    this.text = text
    textSize = 20f
    setTextColor(Palette.TEXT)
    setPadding(0, dp(4), 0, dp(10))
}

fun Context.input(hint: String, value: String, single: Boolean = true): EditText =
    EditText(this).apply {
        setHint(hint)
        setText(value)
        setTextColor(Palette.TEXT)
        setHintTextColor(Palette.MUTED)
        textSize = 15f
        isSingleLine = single
        if (!single) {
            gravity = Gravity.TOP or Gravity.START
            maxLines = 6
        }
        background = inputBox(false)
        setPadding(dp(12), dp(11), dp(12), dp(11))
        setOnFocusChangeListener { _, hasFocus -> background = inputBox(hasFocus) }
    }

fun Context.button(text: String, accent: Boolean = false, onClick: () -> Unit): Button =
    Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 14f
        setTextColor(if (accent) Color.parseColor("#201708") else Palette.TEXT)
        background = rounded(if (accent) Palette.ACCENT else Palette.CARD, 10)
        minHeight = dp(44)
        minimumHeight = dp(44)
        setPadding(dp(14), 0, dp(14), 0)
        stateListAnimator = null
        setOnClickListener { onClick() }
    }

fun Context.smallButton(text: String, onClick: () -> Unit): Button =
    Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 12f
        setTextColor(Palette.MUTED)
        background = rounded(Palette.BG, 8)
        minHeight = dp(34)
        minimumHeight = dp(34)
        setPadding(dp(10), 0, dp(10), 0)
        stateListAnimator = null
        setOnClickListener { onClick() }
    }

fun Context.card(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = rounded(Palette.CARD, 12)
    setPadding(dp(14), dp(14), dp(14), dp(14))
    val lp = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )
    lp.bottomMargin = dp(12)
    layoutParams = lp
}

fun Context.row(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
}

/** 文件按最长边采样，避免大照片直接解码把内存撑爆。 */
fun loadBitmap(file: File, maxPx: Int): Bitmap? = try {
    val probe = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, probe)
    var sample = 1
    val longest = maxOf(probe.outWidth, probe.outHeight)
    if (longest > 0) {
        while (longest / sample > maxPx) sample *= 2
    }
    val opt = BitmapFactory.Options().apply { inSampleSize = sample }
    BitmapFactory.decodeFile(file.absolutePath, opt)
} catch (e: Exception) {
    null
}

fun Context.thumb(file: File?, sizeDp: Int = 44): ImageView = ImageView(this).apply {
    val px = dp(sizeDp)
    layoutParams = LinearLayout.LayoutParams(px, px)
    scaleType = ImageView.ScaleType.CENTER_CROP
    background = rounded(Palette.LINE, 6)
    if (file != null && file.isFile) {
        loadBitmap(file, 500)?.let { setImageBitmap(it) }
    }
}

fun Context.largeImage(file: File?, heightDp: Int = 200): ImageView = ImageView(this).apply {
    layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, dp(heightDp)
    )
    scaleType = ImageView.ScaleType.CENTER_CROP
    background = rounded(Palette.LINE, 12)
    if (file != null && file.isFile) {
        loadBitmap(file, 1200)?.let { setImageBitmap(it) }
    }
}

fun Context.hint(text: String): TextView = label(text, 12f).apply {
    setLineSpacing(dp(3).toFloat(), 1f)
    setPadding(0, 0, 0, dp(6))
}

fun Context.toast(msg: String) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

/** 铺满卡片宽度的成品照，不自带圆角，由外层卡片裁剪。 */
fun Context.photo(file: File, heightDp: Int): ImageView = ImageView(this).apply {
    layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, dp(heightDp)
    )
    scaleType = ImageView.ScaleType.CENTER_CROP
    loadBitmap(file, 1200)?.let { setImageBitmap(it) }
}

/** 有成品照就铺大图；没有就留个占位，不至于空一块。 */
fun Context.coverArea(file: File?, heightDp: Int): android.view.View =
    if (file != null && file.isFile) {
        photo(file, heightDp)
    } else {
        TextView(this).apply {
            text = "还没成品照"
            textSize = 13f
            setTextColor(Palette.MUTED)
            gravity = Gravity.CENTER
            setBackgroundColor(Palette.LINE)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(heightDp)
            )
        }
    }

/** 大图卡片：圆角、裁剪，里面可以塞整张成品照。 */
fun Context.photoCard(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = rounded(Palette.CARD, 16)
    clipToOutline = true
    setPadding(0, 0, 0, 0)
    layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = dp(12) }
}

/** 步骤序号的小圆点。 */
fun Context.stepBadge(n: Int): TextView = TextView(this).apply {
    text = n.toString()
    textSize = 11f
    setTextColor(Color.parseColor("#201708"))
    gravity = Gravity.CENTER
    background = rounded(Palette.ACCENT, 20)
    layoutParams = LinearLayout.LayoutParams(dp(20), dp(20))
}
