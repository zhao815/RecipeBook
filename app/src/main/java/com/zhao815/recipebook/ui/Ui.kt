package com.zhao815.recipebook.ui

import com.zhao815.recipebook.R

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import java.io.File

/**
 * 配色全部走系统资源：`res/values/colors.xml`（浅色）与 `res/values-night/colors.xml`（深色）。
 * 界面不写死任何背景色 / 文字色，跟随系统深色、浅色模式切换。
 *
 * 设计规范（Material 3）：
 * ① 层级清晰：大标题 / 卡片标题 / 正文 / 次级文字四级字号，区块头统一弱化。
 * ② 控件一致：所有按钮同一套药丸形制（主按钮实底、次按钮浅底、文字按钮透明），
 *    按下都有涟漪反馈，触摸高度不低于 44dp，主按钮 48dp。
 * ③ 深浅色：全部经 [Palette] 取系统资源，代码不写死颜色。
 */
object Palette {
    @Volatile
    private var app: Context? = null

    fun init(context: Context) {
        app = context.applicationContext
    }

    private fun color(@ColorRes id: Int): Int = ContextCompat.getColor(app!!, id)

    val BG: Int get() = color(R.color.bg)
    val CARD: Int get() = color(R.color.card)
    val LINE: Int get() = color(R.color.line)
    val BORDER: Int get() = color(R.color.border)
    val TEXT: Int get() = color(R.color.text)
    val MUTED: Int get() = color(R.color.muted)
    val ACCENT: Int get() = color(R.color.accent)
    val DANGER: Int get() = color(R.color.danger)
    val ACCENT_TEXT: Int get() = color(R.color.accent_text)
    val SEG_SEL: Int get() = color(R.color.seg_selected)
    val RIPPLE: Int get() = color(R.color.ripple)
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

fun rounded(color: Int, radiusDp: Int = 10): GradientDrawable = GradientDrawable().apply {
    setColor(color)
    cornerRadius = radiusDp * Resources.getSystem().displayMetrics.density
}

/** 卡片可点的涟漪：卡片实底 + 圆角蒙版，按下即反馈。 */
fun cardRipple(radiusDp: Int): RippleDrawable = RippleDrawable(
    ColorStateList.valueOf(Palette.RIPPLE),
    rounded(Palette.CARD, radiusDp),
    rounded(Palette.RIPPLE, radiusDp)
)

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

/** 导航栏标题：17pt 半粗。 */
fun Context.navTitle(text: String): TextView = TextView(this).apply {
    this.text = text
    textSize = 17f
    setTextColor(Palette.TEXT)
    typeface = Typeface.DEFAULT_BOLD
}

/** 页面大标题：28pt 粗体。 */
fun Context.largeTitle(text: String): TextView = TextView(this).apply {
    this.text = text
    textSize = 28f
    setTextColor(Palette.TEXT)
    typeface = Typeface.DEFAULT_BOLD
    setPadding(0, dp(2), 0, dp(10))
}

fun Context.title(text: String): TextView = TextView(this).apply {
    this.text = text
    textSize = 20f
    setTextColor(Palette.TEXT)
    typeface = Typeface.DEFAULT_BOLD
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

/** 搜索框：统一的灰色圆角药丸，焦点时描边变亮。 */
fun Context.searchField(hint: String, value: String): EditText = EditText(this).apply {
    setHint(hint)
    setText(value)
    setTextColor(Palette.TEXT)
    setHintTextColor(Palette.MUTED)
    textSize = 15f
    isSingleLine = true
    background = rounded(Palette.LINE, 12)
    setPadding(dp(14), dp(11), dp(14), dp(11))
    setOnFocusChangeListener { _, hasFocus ->
        background = if (hasFocus) {
            GradientDrawable().apply {
                setColor(Palette.LINE)
                cornerRadius = 12 * Resources.getSystem().displayMetrics.density
                setStroke(dp(1), Palette.BORDER)
            }
        } else {
            rounded(Palette.LINE, 12)
        }
    }
}

/**
 * 主按钮：实底药丸，44dp 高，按下涟漪。
 * accent = true 用强调色（保存 / 播放这类主行动），否则白底次级。
 */
fun Context.button(text: String, accent: Boolean = false, onClick: () -> Unit): Button =
    Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = if (accent) 16f else 15f
        typeface = if (accent) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        setTextColor(if (accent) Palette.ACCENT_TEXT else Palette.TEXT)
        val h = dp(48)
        minHeight = h
        minimumHeight = h
        val fill = if (accent) Palette.ACCENT else Palette.CARD
        background = RippleDrawable(
            ColorStateList.valueOf(Palette.RIPPLE),
            rounded(fill, h / 2),
            rounded(fill, h / 2)
        )
        setPadding(dp(16), 0, dp(16), 0)
        stateListAnimator = null
        setOnClickListener { onClick() }
    }

/** 危险操作（删除 / 清掉）：透明底 + 红字药丸，38dp。 */
fun Context.dangerButton(text: String, onClick: () -> Unit): Button =
    Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 14f
        setTextColor(Palette.DANGER)
        val h = dp(44)
        minHeight = h
        minimumHeight = h
        // M3 破坏性动作用文字按钮：无底红字，别做成灰药丸
        background = RippleDrawable(
            ColorStateList.valueOf((Palette.DANGER and 0x00FFFFFF) or 0x33000000),
            null,
            null
        )
        setPadding(dp(14), 0, dp(14), 0)
        stateListAnimator = null
        setOnClickListener { onClick() }
    }

/** 次级小按钮：浅底药丸，38dp，用于行内操作（挑图 / 挂视频 / 改名）。 */
fun Context.smallButton(text: String, onClick: () -> Unit): Button =
    Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 13f
        setTextColor(Palette.MUTED)
        val h = dp(44)
        minHeight = h
        minimumHeight = h
        background = RippleDrawable(
            ColorStateList.valueOf(Palette.RIPPLE),
            rounded(Palette.LINE, h / 2),
            rounded(Palette.LINE, h / 2)
        )
        setPadding(dp(12), 0, dp(12), 0)
        stateListAnimator = null
        setOnClickListener { onClick() }
    }

/**
 * 文字按钮：透明底 + 彩色文字，38dp，用于「添加 / 更换 / 移除」这类轻操作。
 * 调用顺序：文字、颜色（默认 accent）、点击。中性入口传 Palette.MUTED，危险动作传 Palette.DANGER。
 */
fun Context.textButton(text: String, color: Int = Palette.ACCENT, onClick: () -> Unit): Button =
    Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 13f
        setTextColor(color)
        val h = dp(44)
        minHeight = h
        minimumHeight = h
        background = RippleDrawable(
            ColorStateList.valueOf(Palette.RIPPLE),
            rounded(Palette.BG, h / 2),
            rounded(Palette.BG, h / 2)
        )
        setPadding(dp(12), 0, dp(12), 0)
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

/** 发丝分隔线：区块内行与行之间的细线。 */
fun Context.divider(): View = View(this).apply {
    layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
    )
    setBackgroundColor(Palette.LINE)
}

/** 空状态：居中弱化文字。 */
fun Context.emptyState(text: String): TextView = TextView(this).apply {
    this.text = text
    textSize = 14f
    setTextColor(Palette.MUTED)
    gravity = Gravity.CENTER
    setPadding(0, dp(36), 0, dp(36))
    layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )
}

/**
 * 图片解码缓存：同一张图会在列表、详情、编辑页反复出现，
 * 每次都重新解码会明显卡（尤其列表滚动和搜索每敲一个字）。
 * 按「文件名 + 目标尺寸」做键，缓存总大小控制在可用内存的 1/8。
 */
object ImageCache {
    private val cache = object : android.util.LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 1024 / 8).toInt()
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun get(file: File, maxPx: Int): Bitmap? {
        val key = "${file.name}@$maxPx"
        cache.get(key)?.let { if (!it.isRecycled) return it }
        val bmp = loadBitmap(file, maxPx) ?: return null
        cache.put(key, bmp)
        return bmp
    }

    fun clear() = cache.evictAll()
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
        ImageCache.get(file, 500)?.let { setImageBitmap(it) }
    }
}

fun Context.largeImage(file: File?, heightDp: Int = 200): ImageView = ImageView(this).apply {
    layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, dp(heightDp)
    )
    scaleType = ImageView.ScaleType.CENTER_CROP
    background = rounded(Palette.LINE, 12)
    clipToOutline = true
    if (file != null && file.isFile) {
        ImageCache.get(file, 1200)?.let { setImageBitmap(it) }
    }
}

fun Context.hint(text: String): TextView = label(text, 12f).apply {
    setLineSpacing(dp(3).toFloat(), 1f)
    setPadding(0, 0, 0, dp(6))
}

fun Context.toast(msg: String) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

/** 铺满卡片宽度的成品照：自带圆角并裁剪，放进白卡里不会露出直角。 */
fun Context.photo(file: File, heightDp: Int): ImageView = ImageView(this).apply {
    layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, dp(heightDp)
    )
    scaleType = ImageView.ScaleType.CENTER_CROP
    background = rounded(Palette.LINE, 12)
    clipToOutline = true
    ImageCache.get(file, 1200)?.let { setImageBitmap(it) }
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
            background = rounded(Palette.LINE, 12)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(heightDp)
            )
        }
    }

/** 列表卡片：圆角实底 + 按下涟漪（点整张卡进详情）。 */
fun Context.photoCard(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = cardRipple(16)
    clipToOutline = true
    setPadding(0, 0, 0, 0)
    layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = dp(12) }
}

/** 大图卡片：圆角、裁剪，里面可以塞整张成品照。 */
fun Context.photoCardPlain(): LinearLayout = LinearLayout(this).apply {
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
    setTextColor(Palette.ACCENT_TEXT)
    gravity = Gravity.CENTER
    background = rounded(Palette.ACCENT, 20)
    layoutParams = LinearLayout.LayoutParams(dp(20), dp(20))
}

/**
 * 分段控件（苹果风格）：容器浅灰底，选中段白色实底微浮 + 加粗文字。
 * 关键点：每段用**固定高度**，段内文字用 WRAP_CONTENT + 双向居中，
 * 否则垂直 LinearLayout 的默认子布局是 MATCH_PARENT 宽，文字会全部贴左、行高也会被压扁。
 */
fun Context.segmentedControl(
    tabs: List<Pair<String, String>>,
    onSelect: (String) -> Unit
): LinearLayout {
    val boxH = dp(44)
    val box = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        background = GradientDrawable().apply {
            setColor(android.graphics.Color.TRANSPARENT)
            cornerRadius = 20 * Resources.getSystem().displayMetrics.density
        }
        setPadding(dp(4), dp(4), dp(4), dp(4))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, boxH
        )
    }
    tabs.forEach { (key, text) ->
        val seg = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 1f
            )
            isClickable = true
            setOnClickListener { onSelect(key) }
        }
        seg.addView(TextView(this).apply {
            this.text = text
            textSize = 13f
            setTextColor(Palette.MUTED)
            gravity = Gravity.CENTER
            includeFontPadding = false
            isSingleLine = true
            setPadding(dp(4), 0, dp(4), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { gravity = Gravity.CENTER }
        })
        box.addView(seg)
    }
    return box
}

/** 分段控件的段样式：选中 = 白色实底 + 轻微浮起 + 粗体主色；未选 = 透明 + 弱化色。 */
fun styleSegment(seg: LinearLayout, active: Boolean) {
    val tv = seg.getChildAt(0) as TextView
    val density = Resources.getSystem().displayMetrics.density
    seg.elevation = 0f
    tv.setTextColor(if (active) Palette.ACCENT else Palette.MUTED)
    tv.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    seg.background = if (active) {
        RippleDrawable(
            ColorStateList.valueOf(Palette.RIPPLE),
            rounded(Palette.SEG_SEL, 8),
            rounded(Palette.SEG_SEL, 8)
        )
    } else {
        RippleDrawable(
            ColorStateList.valueOf(Palette.RIPPLE),
            null,
            null
        )
    }
}

// ---------- 苹果分组表单（编辑页用） ----------

/** 分组表单的一整块：圆角白卡、无内边距（行自己带），圆角裁剪。 */
fun Context.groupCard(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = rounded(Palette.CARD, 12)
    clipToOutline = true
    outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
    elevation = Resources.getSystem().displayMetrics.density
    setPadding(0, 0, 0, 0)
    layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = dp(10) }
}

/** 卡片内的一行：左右 14dp、上下 7dp，垂直居中，最小高度可指定。 */
fun Context.formRow(minHDp: Int = 50): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    minimumHeight = dp(minHDp)
    setPadding(dp(14), dp(7), dp(14), dp(7))
}

/** 无边框输入框：字段靠卡片与留白分层，不再每格画线框。 */
fun Context.formField(
    hint: String,
    value: String,
    single: Boolean = true,
    size: Float = 15f,
    end: Boolean = false
): EditText = EditText(this).apply {
    setHint(hint)
    setText(value)
    setTextColor(Palette.TEXT)
    setHintTextColor(Palette.MUTED)
    textSize = size
    isSingleLine = single
    background = null
    includeFontPadding = false
    setPadding(0, dp(6), 0, dp(6))
    if (!single) {
        gravity = Gravity.TOP or Gravity.START
        minLines = 2
    } else if (end) {
        gravity = Gravity.END or Gravity.CENTER_VERTICAL
    }
}

/** 卡片内的发丝线：左缘缩进，和 iOS 分组列表一致。 */
fun Context.insetDivider(leftDp: Int = 14): View = View(this).apply {
    setBackgroundColor(Palette.LINE)
    layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
    ).apply { leftMargin = dp(leftDp) }
}

/** 组底的「添加」行：可选一条发丝线 + 居中的 accent 文字，整行可点。 */
fun Context.addRow(text: String, divider: Boolean = true, onClick: () -> Unit): LinearLayout {
    val box = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
    }
    if (divider) box.addView(insetDivider())
    val hit = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        minimumHeight = dp(46)
        background = RippleDrawable(
            ColorStateList.valueOf(Palette.RIPPLE), null, rounded(Palette.CARD, 0)
        )
        setOnClickListener { onClick() }
    }
    hit.addView(TextView(this).apply {
        this.text = text
        textSize = 14f
        setTextColor(Palette.ACCENT)
        gravity = Gravity.CENTER
        includeFontPadding = false
        setPadding(dp(10), dp(12), dp(10), dp(12))
    })
    box.addView(hit)
    return box
}

/** 行尾的删除圆钮：26dp 红底白「－」，iOS 编辑态的减号。 */
fun Context.removeButton(onClick: () -> Unit): TextView = TextView(this).apply {
    text = "－"
    textSize = 15f
    setTextColor(0xFFFFFFFF.toInt())
    gravity = Gravity.CENTER
    includeFontPadding = false
    background = RippleDrawable(
        ColorStateList.valueOf(0x33FFFFFF),
        rounded(Palette.DANGER, 12),
        rounded(Palette.DANGER, 12)
    )
    layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
    setOnClickListener { onClick() }
}

/** 组内的小链接按钮：透明底、无药丸背景，用在卡片里不打断表单。 */
fun Context.linkButton(text: String, color: Int = Palette.ACCENT, onClick: () -> Unit): Button =
    Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 13f
        setTextColor(color)
        val h = dp(36)
        minHeight = h
        minimumHeight = h
        background = RippleDrawable(
            ColorStateList.valueOf(Palette.RIPPLE), null, rounded(Palette.CARD, 8)
        )
        setPadding(dp(10), 0, dp(10), 0)
        stateListAnimator = null
        setOnClickListener { onClick() }
    }
