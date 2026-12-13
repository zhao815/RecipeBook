package com.zhao815.recipebook

import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.zhao815.recipebook.data.Backup
import com.zhao815.recipebook.data.ImageMatcher
import com.zhao815.recipebook.data.IngredientRow
import com.zhao815.recipebook.data.Recipe
import com.zhao815.recipebook.data.Store
import com.zhao815.recipebook.data.StepRow
import com.zhao815.recipebook.ui.Palette
import com.zhao815.recipebook.ui.dangerButton
import com.zhao815.recipebook.ui.divider
import com.zhao815.recipebook.ui.emptyState
import com.zhao815.recipebook.ui.searchField
import com.zhao815.recipebook.ui.segmentedControl
import com.zhao815.recipebook.ui.styleSegment
import com.zhao815.recipebook.ui.addRow
import com.zhao815.recipebook.ui.button
import com.zhao815.recipebook.ui.card
import com.zhao815.recipebook.ui.coverArea
import com.zhao815.recipebook.ui.dp
import com.zhao815.recipebook.ui.formField
import com.zhao815.recipebook.ui.formRow
import com.zhao815.recipebook.ui.groupCard
import com.zhao815.recipebook.ui.hint
import com.zhao815.recipebook.ui.input
import com.zhao815.recipebook.ui.inputBox
import com.zhao815.recipebook.ui.insetDivider
import com.zhao815.recipebook.ui.label
import com.zhao815.recipebook.ui.largeImage
import com.zhao815.recipebook.ui.linkButton
import com.zhao815.recipebook.ui.photoCard
import com.zhao815.recipebook.ui.removeButton
import com.zhao815.recipebook.ui.rounded
import com.zhao815.recipebook.ui.row
import com.zhao815.recipebook.ui.smallButton
import com.zhao815.recipebook.ui.stepBadge
import com.zhao815.recipebook.ui.textButton
import com.zhao815.recipebook.ui.thumb
import com.zhao815.recipebook.ui.title
import com.zhao815.recipebook.ui.toast
import com.zhao815.recipebook.ui.InlineVideoPlayer
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var page: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var topTitle: TextView
    private lateinit var topAction: TextView
    private lateinit var topBack: TextView
    private lateinit var detailOps: LinearLayout
    /** 底部主导航。详情页、编辑页是子页面，要收起来。 */
    private lateinit var tabBar: LinearLayout

    private val tabViews = mutableMapOf<String, LinearLayout>()

    private var view = "list"
    private var query = ""
    private var currentId = ""
    private var draft: Recipe? = null
    /** 进编辑页那一刻的草稿快照（JSON 串），用来判断有没有改过、要不要拦一下问保存。 */
    private var editBase: String? = null
    private var uiBuilt = false

    /** 当前页面上的就地播放器，切页或退出时统一暂停/释放。 */
    private val inlinePlayers = mutableListOf<InlineVideoPlayer>()

    private var mediaCallback: ((Uri) -> Unit)? = null
    private val pickMedia =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val cb = mediaCallback
            mediaCallback = null
            if (uri != null && cb != null) cb(uri)
        }

    private var saveCallback: ((Uri) -> Unit)? = null
    private val createDoc =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            val cb = saveCallback
            saveCallback = null
            if (uri != null && cb != null) cb(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Palette.init(this)
        Store.init(this)

        // 系统返回（含侧滑手势）：详情页/编辑页先回列表，只有列表页才真的退出软件。
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!uiBuilt) {
                    finish()
                    return
                }
                when (view) {
                    "list" -> finish()
                    "detail" -> {
                        currentId = ""
                        view = "list"
                        render()
                    }
                    "edit" -> confirmLeaveEdit { leaveEditNow() }
                    else -> { // images / settings
                        view = "list"
                        render()
                    }
                }
            }
        })

        if (!Store.hasPermission(this)) {
            setContentView(permissionGateView())
            return
        }
        uiBuilt = true

        val fmt = Store.formatVersion()
        if (fmt != Store.FORMAT_VERSION) {
            MaterialAlertDialogBuilder(this)
                .setTitle("数据格式对不上")
                .setMessage("这套数据按第 $fmt 版存，本软件只认第 ${Store.FORMAT_VERSION} 版。不会硬读，请先导入对应版本的备份。")
                .setPositiveButton("知道了", null)
                .show()
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Palette.BG)
        }

        val bar = row().apply {
            setBackgroundColor(Palette.BG)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            minimumHeight = dp(56)
        }
        topBack = TextView(this).apply {
            text = "←"
            textSize = 24f
            setTextColor(Palette.TEXT)
            setPadding(0, 0, dp(12), 0)
            visibility = android.view.View.GONE
            setOnClickListener { onBackArrow() }
        }
        topTitle = TextView(this).apply {
            text = "菜谱本"
            textSize = 20f
            setTextColor(Palette.TEXT)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        topAction = TextView(this).apply {
            textSize = 16f
            setTextColor(Palette.ACCENT)
            setPadding(dp(8), 0, 0, 0)
            setOnClickListener { onTopAction() }
        }
        bar.addView(topBack)
        bar.addView(topTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(topAction)
        root.addView(bar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(56))
        }
        scroll = ScrollView(this).apply { setBackgroundColor(Palette.BG) }
        scroll.addView(page, FrameLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        // 详情页固定操作栏：不随滚动跑，滑到哪都能点。
        detailOps = row().apply {
            setBackgroundColor(Palette.CARD)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            visibility = android.view.View.GONE
        }
        val editAct = button("编辑") { Store.get(currentId)?.let { startEdit(it) } }
        val delAct = dangerButton("删除") { Store.get(currentId)?.let { confirmDelete(it) } }
        detailOps.addView(editAct, lpWeight(1f).apply { rightMargin = dp(6) })
        detailOps.addView(delAct, lpWeight(1f).apply { leftMargin = dp(6) })
        root.addView(detailOps, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val tabDefs = listOf("list" to "菜谱", "images" to "图文件夹", "settings" to "设置")
        val tabs = segmentedControl(tabDefs) { key ->
            val go = {
                view = key
                currentId = ""
                draft = null
                editBase = null
                render()
            }
            // 正在编辑且改过东西时，切标签也要先问一句，不能静默丢掉草稿。
            if (view == "edit") confirmLeaveEdit(go) else go()
        }
        // 把每一段登记进 tabViews，render() 才能给选中的那段换上白色药丸 + 粗体。
        tabDefs.forEachIndexed { i, (key, _) ->
            tabViews[key] = tabs.getChildAt(i) as LinearLayout
        }
        // 底部标签栏：给一层不透明底衬，滚动内容不会从药丸两侧透出来。
        tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Palette.BG)
            setPadding(0, dp(4), 0, dp(8))
        }
        tabBar.addView(tabs, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(40)
        ).apply {
            leftMargin = dp(14)
            rightMargin = dp(14)
        })
        root.addView(tabBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        setContentView(root)

        // Material 3 在 Android 15 起强制全面屏：顶栏要避开状态栏，底栏要避开手势条。
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(v.paddingLeft, bars.top, v.paddingRight, bars.bottom)
            insets
        }

        // 键盘弹出时把底部标签收起来。iOS 里键盘就是直接把 Tab Bar 盖住，
        // 不会像 adjustResize 那样把它顶到屏幕中间、压住正在填的字段。
        root.viewTreeObserver.addOnGlobalLayoutListener {
            val shrunkPx = resources.displayMetrics.heightPixels - root.height
            // 子页面（详情/编辑）本来就不显示底部导航；键盘弹起时也收起来。
            // 这里要一起判断，否则监听器会把 render() 里设好的隐藏状态又改回显示。
            val subPage = view == "detail" || view == "edit"
            tabBar.visibility = when {
                subPage -> android.view.View.GONE
                shrunkPx > dp(140) -> android.view.View.GONE
                else -> android.view.View.VISIBLE
            }
        }

        render()
        maybeShowGuide()
    }

    /** 这些说明只在第一次打开时说一遍，不往每个页面上贴小字。 */
    private fun maybeShowGuide() {
        val sp = getSharedPreferences("recipebook", MODE_PRIVATE)
        if (sp.getBoolean("guide_shown", false)) return
        MaterialAlertDialogBuilder(this)
            .setTitle("菜谱本")
            .setMessage(
                "菜谱、照片、视频都存在 文档/菜谱本，文件管理器里能直接看到、整套拷走。\n\n" +
                    "不联网、不上传、不用账号。\n\n" +
                    "图文件夹里，文件名就是食材名（多个叫法用顿号隔开），菜谱里同名的食材会自动配上图。\n\n" +
                    "手机丢了、换手机：设置里导一个 ZIP 存档。"
            )
            .setPositiveButton("开始用") { _, _ ->
                sp.edit().putBoolean("guide_shown", true).apply()
            }
            .setCancelable(false)
            .show()
    }

    override fun onResume() {
        super.onResume()
        if (!uiBuilt && Store.hasPermission(this)) recreate()
    }

    override fun onPause() {
        inlinePlayers.forEach { it.pause() }
        super.onPause()
    }

    override fun onDestroy() {
        stopInlineVideo()
        super.onDestroy()
    }

    /** 切页或退出时释放所有就地播放器，免得声音留着播。 */
    private fun stopInlineVideo() {
        inlinePlayers.forEach { it.release() }
        inlinePlayers.clear()
    }

    private fun permissionGateView(): android.view.View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Palette.BG)
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(28), dp(28), dp(28))
        }
        box.addView(TextView(this).apply {
            text = "菜谱本"
            textSize = 24f
            setTextColor(Palette.TEXT)
        })
        box.addView(TextView(this).apply {
            text = "数据放在你能在文件管理器里点开的文件夹：\n\n" +
                Store.publicRoot.absolutePath +
                "\n\n安卓要求先给一次「所有文件访问权限」。开完回来，这个文件夹就能看见、能整套复制，也能自己往 images 里丢图、改名。"
            textSize = 15f
            setTextColor(Palette.MUTED)
            setPadding(0, dp(20), 0, dp(24))
        })
        box.addView(button("去开权限") { openPermissionSettings() })
        return box
    }

    private fun openPermissionSettings() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            val i = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
            i.data = Uri.parse("package:$packageName")
            startActivity(i)
        } else {
            requestPermissions(arrayOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE), 1001)
        }
    }

    // ---------- 框架 ----------

    private fun lpMatch() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = dp(12) }

    private fun lpWeight(w: Float) = LinearLayout.LayoutParams(
        0, LinearLayout.LayoutParams.WRAP_CONTENT, w
    )

    private fun section(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 14f
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        setTextColor(Palette.MUTED)
        setPadding(dp(4), dp(24), 0, dp(8))
    }

    private fun simpleWatcher(onChange: (String) -> Unit): TextWatcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            onChange(s?.toString() ?: "")
        }
        override fun afterTextChanged(s: Editable?) {}
    }

    private fun chooseMedia(mime: Array<String>, cb: (Uri) -> Unit) {
        mediaCallback = cb
        try {
            pickMedia.launch(mime)
        } catch (e: Exception) {
            mediaCallback = null
            toast("打不开文件选择器")
        }
    }

    /** 顶部返回：详情/编辑回列表，其余标签页也回列表。 */
    private fun onBackArrow() {
        when (view) {
            "edit" -> {
                confirmLeaveEdit { leaveEditNow() }
                return
            }
            else -> {
                currentId = ""
                view = "list"
            }
        }
        render()
    }

    // ---------- 编辑页的「未保存」保护 ----------

    private fun snapshotOf(r: Recipe): String = r.toJson().toString()

    /** 草稿和进页时的快照不一样，就算改过；新建时全空则不算。 */
    private fun editDirty(): Boolean {
        val d = draft ?: return false
        val base = editBase ?: return true
        return snapshotOf(d) != base
    }

    private fun leaveEditNow() {
        draft = null
        editBase = null
        view = if (currentId.isEmpty()) "list" else "detail"
        render()
    }

    /**
     * 退出编辑页前先看一眼：没改过就安静地走，改过就弹一句问保存，
     * 免得误触返回（或误点底部标签）把刚填的东西全丢了。
     */
    private fun confirmLeaveEdit(onLeave: () -> Unit) {
        val d = draft
        if (d == null || !editDirty()) {
            draft = null
            editBase = null
            onLeave()
            return
        }
        val isNew = currentId.isEmpty()
        val dlg = MaterialAlertDialogBuilder(this)
            .setTitle(if (isNew) "这道菜还没保存" else "改动还没保存")
            .setMessage(
                if (isNew) "刚填的内容还没存进菜谱，直接离开会全部丢掉。"
                else "现在离开会还原成改之前的样子。"
            )
            .setPositiveButton("保存") { _, _ ->
                if (persistDraft()) {
                    toast("存好了")
                    onLeave()
                }
            }
            .setNegativeButton("不保存") { _, _ ->
                draft = null
                editBase = null
                onLeave()
            }
            .setNeutralButton("继续编辑", null)
            .create()
        dlg.setOnCancelListener { /* 点空白或再按返回：留在编辑页，什么都不丢 */ }
        dlg.show()
        // 三个按钮按轻重排好颜色：保存（主，accent 粗体）/ 不保存（红）/ 继续编辑（次要灰）。
        dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).apply {
            setTextColor(Palette.ACCENT)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        dlg.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).setTextColor(Palette.DANGER)
        dlg.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setTextColor(Palette.MUTED)
    }

    private fun render() {
        stopInlineVideo()
        page.removeAllViews()
        scroll.scrollTo(0, 0)
        topBack.visibility = if (view == "detail" || view == "edit")
            android.view.View.VISIBLE else android.view.View.GONE
        topAction.visibility = if (view == "detail") android.view.View.GONE else android.view.View.VISIBLE
        detailOps.visibility = if (view == "detail")
            android.view.View.VISIBLE else android.view.View.GONE
        // 详情页、编辑页是菜谱的子页面，底部主导航让位给页面本身
        tabBar.visibility = if (view == "detail" || view == "edit")
            android.view.View.GONE else android.view.View.VISIBLE
        tabViews.forEach { (key, t) ->
            val active = key == view || ((view == "detail" || view == "edit") && key == "list")
            styleSegment(t, active)
        }
        when (view) {
            "list" -> renderList()
            "detail" -> renderDetail()
            "edit" -> renderEdit()
            "images" -> renderImages()
            "settings" -> renderSettings()
        }
    }

    private fun onTopAction() {
        when (view) {
            "list" -> {
                draft = Recipe()
                editBase = snapshotOf(draft!!)
                currentId = ""
                view = "edit"
                render()
            }
            "detail" -> Store.get(currentId)?.let { startEdit(it) }
            "edit" -> saveDraft()
            "images" -> chooseMedia(arrayOf("image/*")) { uri ->
                val n = Store.importMedia(this, uri, "image", null)
                toast(if (n != null) "搬进图文件夹：$n" else "搬图失败")
                render()
            }
            else -> {}
        }
    }

    private fun startEdit(r: Recipe) {
        draft = r.deepCopy()
        editBase = snapshotOf(draft!!)
        view = "edit"
        render()
    }

    /**
     * 就地播放：视频摆在页面里，点一下就播。
     * 宽度撑满卡片，高度按视频真实比例，不裁切、不压缩。
     */
    private fun inlineVideo(f: File, caption: String): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val player = InlineVideoPlayer(this)
        inlinePlayers.add(player)

        val playBtn = button("▶ 播放", accent = true) { player.togglePlay() }
        playBtn.elevation = dp(10).toFloat()
        playBtn.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        )
        player.onState = { playing ->
            playBtn.visibility = if (playing) android.view.View.GONE else android.view.View.VISIBLE
            playBtn.text = "▶ 播放"
        }

        val frame = FrameLayout(this).apply {
            layoutParams = lpMatch()
            setBackgroundColor(Palette.LINE)
        }
        frame.addView(player, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        frame.addView(playBtn)
        player.setOnClickListener { player.togglePlay() }
        player.setVideo(f)

        box.addView(frame)
        box.addView(hint(caption))
        return box
    }

    // ---------- 菜谱列表 ----------

    private fun renderList() {
        topTitle.text = "菜谱本"
        topAction.text = "＋ 新建"

        val search = searchField("搜菜名、食材名，比如 排骨", query)
        search.addTextChangedListener(simpleWatcher { q ->
            query = q
            fillRecipeList(listBox, q)
        })
        page.addView(search, lpMatch())

        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(listBox)
        fillRecipeList(listBox, query)
    }

    /** 只重画卡片区，不整页 render——否则每敲一个字键盘就掉、焦点就没。 */
    private lateinit var listBox: LinearLayout

    private fun fillRecipeList(box: LinearLayout, q: String) {
        box.removeAllViews()
        val all = Store.listRecipes()
        if (all.isEmpty()) {
            box.addView(emptyState("还没有菜谱。点右上角「＋ 新建」录第一道；\n菜谱、照片、视频全靠你自己填。"))
            return
        }

        val key = q.trim()
        val matched = if (key.isEmpty()) all else all.filter { r ->
            r.name.contains(key, ignoreCase = true) ||
                r.ingredients.any { it.name.contains(key, ignoreCase = true) } ||
                r.seasonings.any { it.name.contains(key, ignoreCase = true) }
        }

        if (key.isNotEmpty()) {
            box.addView(label("找到 ${matched.size} 道", 12f).apply { setPadding(0, 0, 0, dp(8)) })
        }
        if (matched.isEmpty()) {
            box.addView(emptyState("没找到跟「$key」沾边的菜。换个词试试。"))
            return
        }

        matched.forEach { r ->
            val c = photoCard()
            c.addView(coverArea(Store.imageFile(r.cover), 140))
            val info = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(14))
            }
            val head = row()
            head.addView(TextView(this).apply {
                text = r.name.ifEmpty { "(未命名)" }
                textSize = 16f
                setTextColor(Palette.TEXT)
            }, lpWeight(1f))
            info.addView(head)
            info.addView(label(
                "食材 ${r.ingredients.size} · 调料 ${r.seasonings.size} · 步骤 ${r.steps.size}", 12f
            ).apply { setPadding(0, dp(6), 0, 0) })
            c.addView(info)
            c.setOnClickListener {
                currentId = r.id
                view = "detail"
                render()
            }
            box.addView(c)
        }
    }

    // ---------- 详情 ----------

    private fun ingredientLine(item: IngredientRow, images: List<File>): LinearLayout =
        row().apply {
            setPadding(dp(12), dp(13), dp(12), dp(13))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            val matched = ImageMatcher.resolve(item.name, item.image, images)
            val name = label(item.name, 15f, Palette.TEXT)
            if (matched != null) {
                addView(thumb(matched, 36))
                name.setPadding(dp(10), 0, 0, 0)
            }
            addView(name, lpWeight(1f))
            val amount = label(item.amount, 14f, Palette.ACCENT).apply {
                gravity = Gravity.END
                setPadding(dp(12), 0, 0, 0)
            }
            addView(amount)
        }

    /** 出品/储存的一项：小标题 + 内容，行间发丝分隔，内容可换行。 */
    private fun specLine(name: String, value: String): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(13))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            addView(label(name, 12f, Palette.ACCENT))
            addView(label(value, 15f, Palette.TEXT).apply { setPadding(0, dp(6), 0, 0) })
        }

    private fun renderDetail() {
        val r = Store.get(currentId) ?: run {
            view = "list"
            render()
            return
        }
        topTitle.text = r.name.ifEmpty { "未命名" }
        topAction.text = "编辑"

        val coverFile = Store.imageFile(r.cover)
        if (coverFile != null) {
            val hero = FrameLayout(this).apply {
                layoutParams = lpMatch()
                clipToOutline = true
                background = rounded(Palette.CARD, 16)
            }
            val cover = coverArea(coverFile, 190)
            cover.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(190)
            )
            hero.addView(cover)
            val cap = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.BOTTOM
                setBackgroundColor(Color.parseColor("#A6000000"))
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }
            cap.addView(TextView(this).apply {
                text = r.name.ifEmpty { "(未命名)" }
                textSize = 17f
                setTextColor(Color.WHITE)
            })
            hero.addView(cap, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM
            ))
            page.addView(hero)
        } else {
            page.addView(title(r.name.ifEmpty { "(未命名)" }))
        }

        val images = Store.images()
        page.addView(section("食材"))
        if (r.ingredients.isEmpty()) {
            page.addView(hint("没填"))
        } else {
            val ingCard = groupCard()
            // 全空的行（比如加了一行又没填）不占位置
            r.ingredients.filter { it.name.isNotBlank() || it.amount.isNotBlank() }
                .forEachIndexed { i, item ->
                    if (i > 0) ingCard.addView(insetDivider(12))
                    ingCard.addView(ingredientLine(item, images))
                }
            page.addView(ingCard)
        }

        page.addView(section("调料"))
        if (r.seasonings.isEmpty()) {
            page.addView(hint("没填"))
        } else {
            val seaCard = groupCard()
            r.seasonings.filter { it.name.isNotBlank() || it.amount.isNotBlank() }
                .forEachIndexed { i, item ->
                    if (i > 0) seaCard.addView(insetDivider(12))
                    seaCard.addView(ingredientLine(item, images))
                }
            page.addView(seaCard)
        }

        page.addView(section("操作步骤"))
        if (r.steps.isEmpty()) page.addView(hint("没填")) else
            r.steps.forEachIndexed { i, s ->
                val c = card()
                val head = row()
                head.addView(stepBadge(i + 1))
                head.addView(label("第 ${i + 1} 步", 12f).apply { setPadding(dp(8), 0, 0, 0) })
                c.addView(head)
                c.addView(label(s.text, 15f, Palette.TEXT).apply { setPadding(0, dp(8), 0, 0) })
                Store.imageFile(s.image)?.let { c.addView(largeImage(it, 160)) }
                Store.videoFile(s.video)?.let { f ->
                    c.addView(inlineVideo(f, "这一步的视频：" + f.name))
                }
                page.addView(c)
            }

        Store.videoFile(r.tutorial)?.let { f ->
            page.addView(section("整段教程视频"))
            page.addView(inlineVideo(f, f.name))
        }

        val specs = listOf(
            "色泽" to r.color,
            "口感" to r.taste,
            "形态" to r.shape,
            "卫生标准" to r.hygiene,
            "储存规范" to r.storage
        ).filter { it.second.isNotBlank() }
        if (specs.isNotEmpty()) {
            page.addView(section("出品与储存"))
            val specCard = groupCard()
            specs.forEachIndexed { i, (name, value) ->
                if (i > 0) specCard.addView(insetDivider(12))
                specCard.addView(specLine(name, value))
            }
            page.addView(specCard)
        }


    }

    private fun confirmDelete(r: Recipe) {
        MaterialAlertDialogBuilder(this)
            .setTitle("删掉「${r.name}」？")
            .setPositiveButton("删") { _, _ ->
                Store.delete(r.id)
                currentId = ""
                view = "list"
                render()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    // ---------- 编辑 ----------

    /** 成品照容器：只有图（或居中占位），移除/更换按钮由外层卡片底行放。 */
    private fun refreshCover(holder: LinearLayout, d: Recipe) {
        holder.removeAllViews()
        holder.addView(coverArea(Store.imageFile(d.cover), 180))
    }

    private fun pickForRow(item: IngredientRow, images: List<File>, done: () -> Unit) {
        if (images.isEmpty()) {
            toast("图文件夹还是空的，先去「图文件夹」导一张")
            return
        }
        val names = images.map { it.name }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle("给「${item.name}」挑一张图")
            .setItems(names) { _, which ->
                item.image = names[which]
                done()
            }
            .setNegativeButton("恢复自动匹配") { _, _ ->
                item.image = null
                done()
            }
            .show()
    }

    /**
     * 食材 / 调料：一整块分组卡，一行一样——
     * 左 36dp 小图（点它手动挑图）→ 名字字段 → 右缘固定宽用量字段 → 26dp 删除圆钮。
     * 行间发丝线从名字处缩进；组底一条「＋ 添加」行。不再每样一个卡片、三行堆叠。
     */
    private fun buildRows(list: MutableList<IngredientRow>, holder: LinearLayout, what: String) {
        holder.removeAllViews()
        val images = Store.images()
        val c = groupCard()

        if (list.isEmpty()) {
            val empty = formRow(46)
            empty.addView(label("还没有$what", 13f))
            c.addView(empty)
        }

        list.forEachIndexed { i, item ->
            if (i > 0) c.addView(insetDivider(60))
            val r = formRow(54)

            val matched = ImageMatcher.resolve(item.name, item.image, images)
            // 没图时给一个轻量的「＋」占位，暗示这里可以手动挑图。
            val pic: View = if (matched != null) thumb(matched, 36) else TextView(this).apply {
                text = "＋"
                textSize = 14f
                setTextColor(Palette.MUTED)
                gravity = Gravity.CENTER
                includeFontPadding = false
                background = rounded(Palette.LINE, 6)
            }
            pic.setOnClickListener {
                pickForRow(item, images) { buildRows(list, holder, what) }
            }
            r.addView(pic, LinearLayout.LayoutParams(dp(36), dp(36)).apply { rightMargin = dp(10) })

            val name = formField("${what}名", item.name)
            name.addTextChangedListener(simpleWatcher { item.name = it })
            r.addView(name, lpWeight(1f))

            val amount = formField("用量", item.amount, size = 14f, end = true)
            amount.setTextColor(Palette.ACCENT)
            amount.addTextChangedListener(simpleWatcher { item.amount = it })
            r.addView(amount, LinearLayout.LayoutParams(
                dp(74), LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = dp(10)
                rightMargin = dp(8)
            })

            r.addView(removeButton {
                list.removeAt(i)
                buildRows(list, holder, what)
            })
            c.addView(r)
        }

        c.addView(addRow("＋ 添加$what") {
            list.add(IngredientRow())
            buildRows(list, holder, what)
        })
        holder.addView(c)

    }

    /**
     * 操作步骤：一步一张分组卡——序号 +「第 N 步」+ 行尾减号、无边框多行正文、
     * 底部「挂图 / 挂视频 / 清掉媒体」链接按钮，媒体预览收在同一张卡里。
     */
    private fun buildSteps(list: MutableList<StepRow>, holder: LinearLayout) {
        holder.removeAllViews()
        list.forEachIndexed { i, s ->
            val c = groupCard()

            val head = row().apply { setPadding(dp(14), dp(10), dp(10), 0) }
            head.addView(stepBadge(i + 1))
            head.addView(label("第 ${i + 1} 步", 13f, Palette.ACCENT).apply {
                setPadding(dp(8), 0, 0, 0)
            }, lpWeight(1f))
            head.addView(removeButton {
                list.removeAt(i)
                buildSteps(list, holder)
            })
            c.addView(head)

            val text = formField("写清楚这一步怎么做", s.text, single = false)
            text.minLines = 2
            text.addTextChangedListener(simpleWatcher { s.text = it })
            c.addView(text, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(14), dp(2), dp(14), dp(6)) })

            val ops = row().apply { setPadding(dp(6), 0, dp(10), dp(6)) }
            ops.addView(linkButton("添加图片") {
                chooseMedia(arrayOf("image/*")) { uri ->
                    val n = Store.importMedia(this, uri, "image", null)
                    if (n != null) {
                        s.image = n
                        buildSteps(list, holder)
                    } else toast("搬图失败")
                }
            })
            ops.addView(linkButton("添加视频") {
                chooseMedia(arrayOf("video/*")) { uri ->
                    val n = Store.importMedia(this, uri, "video", null)
                    if (n != null) {
                        s.video = n
                        buildSteps(list, holder)
                    } else toast("搬视频失败")
                }
            })
            ops.addView(android.view.View(this), lpWeight(1f))
            if (s.image != null || s.video != null) {
                ops.addView(linkButton("移除图片和视频", Palette.DANGER) {
                    s.image = null
                    s.video = null
                    buildSteps(list, holder)
                })
            }
            c.addView(ops)

            Store.imageFile(s.image)?.let { f ->
                val img = largeImage(f, 150)
                img.layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(150)
                ).apply { setMargins(dp(14), dp(2), dp(14), dp(10)) }
                c.addView(img)
            }
            Store.videoFile(s.video)?.let { f ->
                val v = inlineVideo(f, "已挂视频：" + f.name)
                v.layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(dp(14), dp(2), dp(14), dp(8)) }
                c.addView(v)
            }
            holder.addView(c)
        }

        val addCard = groupCard()
        addCard.addView(addRow("＋ 添加一步") {
            list.add(StepRow())
            buildSteps(list, holder)
        })
        holder.addView(addCard)
    }

    /** 出品与储存的一项：标签在上（12pt muted）+ 无边框多行字段，项间发丝分隔。 */
    private fun specInput(
        holder: LinearLayout,
        name: String,
        hintText: String,
        value: String,
        lines: Int = 2,
        last: Boolean = false,
        onEdit: (String) -> Unit
    ) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(9), dp(14), dp(9))
        }
        box.addView(label(name, 12f, Palette.MUTED))
        val field = formField(hintText, value, single = false)
        field.minLines = lines
        field.addTextChangedListener(simpleWatcher { onEdit(it) })
        box.addView(field, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        holder.addView(box)
        if (!last) holder.addView(insetDivider())
    }

    private fun renderEdit() {
        val d = draft ?: run {
            view = "list"
            render()
            return
        }
        topTitle.text = if (d.id.isEmpty()) "新建菜谱" else "编辑菜谱"
        topAction.text = "保存"

        // ① 成品照：白卡里一张圆角大图，卡片底部「更换 / 移除」两个文字按钮并排。
        page.addView(section("成品照"))
        val coverCard = groupCard()
        val coverHolder = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(2))
        }
        coverCard.addView(coverHolder)
        refreshCover(coverHolder, d)

        lateinit var removeCover: android.widget.Button
        removeCover = linkButton("移除成品照", Palette.DANGER) {
            d.cover = null
            refreshCover(coverHolder, d)
            removeCover.visibility = android.view.View.GONE
        }
        removeCover.visibility =
            if (d.cover != null) android.view.View.VISIBLE else android.view.View.GONE

        val coverOps = row().apply {
            gravity = Gravity.CENTER
            setPadding(dp(4), 0, dp(4), dp(2))
        }
        coverOps.addView(linkButton("更换成品照", Palette.ACCENT) {
            chooseMedia(arrayOf("image/*")) { uri ->
                val n = Store.importMedia(this, uri, "image", null)
                if (n != null) {
                    d.cover = n
                    refreshCover(coverHolder, d)
                    removeCover.visibility = android.view.View.VISIBLE
                } else toast("搬图失败")
            }
        })
        coverOps.addView(removeCover)
        coverCard.addView(insetDivider(10))
        coverCard.addView(coverOps)
        page.addView(coverCard)

        // ② 菜名：分组卡里的单行大号字段，页面第一视觉焦点。
        page.addView(section("菜名"))
        val nameCard = groupCard()
        val nameRow = formRow(54)
        val nameInput = formField("菜名", d.name, size = 17f)
        nameInput.addTextChangedListener(simpleWatcher { d.name = it })
        nameRow.addView(nameInput, lpWeight(1f))
        nameCard.addView(nameRow)
        page.addView(nameCard)

        // ③ 食材：一整块分组卡，一行一样（图 / 名字 / 用量 / 删除同一水平线）。
        page.addView(section("食材"))
        val ingHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(ingHolder)
        buildRows(d.ingredients, ingHolder, "食材")

        // ④ 调料：与 ③ 完全同一套组件、同一间距。
        page.addView(section("调料"))
        val seaHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(seaHolder)
        buildRows(d.seasonings, seaHolder, "调料")

        // ⑤ 操作步骤（每步一张分组卡）。
        page.addView(section("操作步骤"))
        val stepHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(stepHolder)
        buildSteps(d.steps, stepHolder)

        // ⑥ 出品与储存：五项合并进一张分组卡，项间发丝分隔。
        page.addView(section("出品与储存"))
        val specCard = groupCard()
        specInput(specCard, "色泽", "自己描述", d.color) { d.color = it }
        specInput(specCard, "口感", "自己描述", d.taste) { d.taste = it }
        specInput(specCard, "形态", "自己描述", d.shape) { d.shape = it }
        specInput(specCard, "卫生标准", "自己描述", d.hygiene) { d.hygiene = it }
        specInput(specCard, "储存规范", "怎么冷藏、冷冻、复热……", d.storage, 3, last = true) { d.storage = it }
        page.addView(specCard)

        // ⑦ 整段教程视频：有视频 → 卡里就地播放器 + 移除行；无视频 → 一条添加入口。
        page.addView(section("整段教程视频"))
        val tutorialCard = groupCard()
        val tutFile = d.tutorial?.let { Store.videoFile(it) }
        if (tutFile != null) {
            val tutHolder = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(10), dp(10), dp(2))
            }
            tutHolder.addView(inlineVideo(tutFile, "已挂：" + d.tutorial))
            tutorialCard.addView(tutHolder)
            tutorialCard.addView(addRow("移除教程视频") {
                d.tutorial = null
                val pos = scroll.scrollY
                render()
                scroll.post { scroll.scrollTo(0, pos) }
            })
        } else {
            tutorialCard.addView(addRow("＋ 从相册 / 下载目录选视频", divider = false) {
                chooseMedia(arrayOf("video/*")) { uri ->
                    val n = Store.importMedia(this, uri, "video", null)
                    if (n != null) {
                        d.tutorial = n
                        val pos = scroll.scrollY
                        render()
                        scroll.post { scroll.scrollTo(0, pos) }
                    } else toast("搬视频失败")
                }
            })
        }
        page.addView(tutorialCard)

        // ⑧ 底部操作：保存（主按钮）+ 取消（次按钮），各占一半。
        val ops = row().apply { setPadding(0, dp(16), 0, dp(10)) }
        val save = button("保存", accent = true) { saveDraft() }
        val cancel = button("取消") { leaveEditNow() }
        save.textSize = 16f
        save.typeface = android.graphics.Typeface.DEFAULT_BOLD
        cancel.textSize = 16f
        ops.addView(save, lpWeight(1f).apply { rightMargin = dp(6) })
        ops.addView(cancel, lpWeight(1f).apply { leftMargin = dp(6) })
        page.addView(ops)
    }

    private fun saveDraft() {
        if (!persistDraft()) return
        view = "detail"
        toast("存好了")
        render()
    }

    /** 只负责把草稿落盘，不动当前页面；返回 false 表示菜名没填、没存。 */
    private fun persistDraft(): Boolean {
        val d = draft ?: return false
        if (d.name.trim().isEmpty()) {
            toast("菜名还没填")
            return false
        }
        Store.save(d)
        currentId = d.id
        draft = null
        editBase = null
        return true
    }

    // ---------- 图文件夹 ----------

    private fun renameDialog(f: File) {
        val edit = EditText(this).apply {
            setText(f.name.substringBeforeLast('.', f.name))
            setTextColor(Palette.TEXT)
            setHintTextColor(Palette.MUTED)
            textSize = 15f
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("改文件名")
            .setMessage("多个叫法用顿号隔开。改名后，靠旧名字配的菜谱会断链。")
            .setView(edit)
            .setPositiveButton("改") { _, _ ->
                val n = Store.renameImage(f, edit.text.toString())
                if (n == null) toast("没改成：名字为空或已存在同名") else {
                    toast("改成 $n")
                    render()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun countRefs(name: String, images: List<File>): Int {
        var n = 0
        for (r in Store.listRecipes()) {
            if (r.cover == name) n++
            n += r.ingredients.count { ImageMatcher.resolve(it.name, it.image, images)?.name == name }
            n += r.seasonings.count { ImageMatcher.resolve(it.name, it.image, images)?.name == name }
            n += r.steps.count { it.image == name }
        }
        return n
    }

    private fun renderImages() {
        topTitle.text = "图文件夹"
        topAction.text = "＋ 导图"


        // 导入入口：一张分组卡两条行，替掉原来的两个大胶囊按钮。
        val importCard = groupCard()
        importCard.addView(addRow("从相册导入图片", divider = false) {
            chooseMedia(arrayOf("image/*")) { uri ->
                val n = Store.importMedia(this, uri, "image", null)
                toast(if (n != null) "已搬进图文件夹：$n" else "搬图失败")
                render()
            }
        })
        importCard.addView(addRow("从相册导入视频") {
            chooseMedia(arrayOf("video/*")) { uri ->
                val n = Store.importMedia(this, uri, "video", null)
                toast(if (n != null) "已搬进视频文件夹：$n" else "搬视频失败")
                render()
            }
        })
        page.addView(importCard)

        val images = Store.images()
        page.addView(section("图片（${images.size}）"))
        if (images.isEmpty()) {
            page.addView(hint("还没有图。食材那行会只显示文字，菜谱照样能用。"))
        } else {
            val listCard = groupCard()
            images.forEachIndexed { i, f ->
                if (i > 0) listCard.addView(insetDivider(72))
                val refs = countRefs(f.name, images)
                val r = formRow(64)
                r.addView(thumb(f, 48))

                val info = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(10), dp(4), dp(6), dp(4))
                }
                info.addView(label(f.name, 15f, Palette.TEXT))
                info.addView(label("叫法：" + ImageMatcher.aliases(f).joinToString(" / "), 11f, Palette.MUTED))
                info.addView(label(
                    if (refs > 0) "被 $refs 处引用" else "还没被引用",
                    11f, if (refs > 0) Palette.ACCENT else Palette.MUTED
                ))
                r.addView(info, lpWeight(1f))

                // 行尾「更多」：点开再选改名 / 删图，列表本身保持干净。
                val more = TextView(this).apply {
                    text = "⋯"
                    textSize = 20f
                    setTextColor(Palette.MUTED)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    setPadding(dp(12), 0, dp(6), 0)
                    setOnClickListener { imageActions(f, refs) }
                }
                r.addView(more, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(44)
                ))
                listCard.addView(r)
            }
            page.addView(listCard)
        }

        val videos = Store.videos()
        page.addView(section("视频（${videos.size}）"))
        if (videos.isEmpty()) {
            page.addView(hint("还没有视频。"))
        } else {
            val vCard = groupCard()
            val holder = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(10), dp(10), dp(10))
            }
            videos.forEach { f ->
                holder.addView(inlineVideo(f, f.name))
            }
            vCard.addView(holder)
            page.addView(vCard)
        }
    }

    /** 图片行的操作：改名 / 删图，都放在一个弹窗里，列表不堆按钮。 */
    private fun imageActions(f: File, refs: Int) {
        MaterialAlertDialogBuilder(this)
            .setTitle(f.name)
            .setItems(arrayOf("改名", "删图")) { _, which ->
                if (which == 0) {
                    renameDialog(f)
                } else {
                    MaterialAlertDialogBuilder(this)
                        .setTitle("删掉 ${f.name}？")
                        .setMessage(if (refs > 0) "有 $refs 处引用会断链。" else "这张图还没被任何菜谱引用。")
                        .setPositiveButton("删") { _, _ ->
                            Store.deleteImage(f)
                            render()
                        }
                        .setNegativeButton("取消", null)
                        .show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    // ---------- 设置 ----------

    private fun confirmImport(uri: Uri) {
        MaterialAlertDialogBuilder(this)
            .setTitle("覆盖现有数据？")
            .setMessage("会把现在这套菜谱整体换成 ZIP 里的那套。当前数据会先原样留一份。")
            .setPositiveButton("导入") { _, _ ->
                val n = Backup.import(this, uri)
                when {
                    n >= 0 -> toast("导入好了，共 $n 道菜")
                    n == -2 -> toast("格式版本对不上，没导入")
                    else -> toast("导入失败")
                }
                currentId = ""
                view = "list"
                render()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    /** 设置里的一行「名称 —— 值」：名字在左，值右对齐，不发散。 */
    private fun kvRow(name: String, value: String): LinearLayout {
        val r = formRow(48)
        r.addView(label(name, 15f, Palette.TEXT))
        val v = label(value, 15f, Palette.MUTED).apply {
            gravity = Gravity.END
        }
        r.addView(v, lpWeight(1f).apply { gravity = Gravity.END })
        return r
    }

    private fun renderSettings() {
        topTitle.text = "设置"
        topAction.text = ""

        page.addView(section("数据"))
        val info = groupCard()
        info.addView(kvRow("格式版本", "${Store.formatVersion()} 版 · 本软件认 ${Store.FORMAT_VERSION} 版"))
        info.addView(insetDivider())
        info.addView(kvRow("内容", "菜谱 ${Store.listRecipes().size} 道 · 图 ${Store.images().size} 张 · 视频 ${Store.videos().size} 段"))
        info.addView(insetDivider())
        info.addView(kvRow("位置", "公共 Documents/菜谱本"))
        page.addView(info)

        page.addView(section("整包存档"))
        val backupCard = groupCard()
        backupCard.addView(addRow("导出一个 ZIP 存档", divider = false) {
            saveCallback = { uri ->
                val ok = Backup.export(this, uri)
                toast(if (ok) "导出好了" else "导出失败")
            }
            val name = "菜谱本-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.getDefault()).format(Date()) + ".zip"
            try {
                createDoc.launch(name)
            } catch (e: Exception) {
                saveCallback = null
                toast("打不开保存位置")
            }
        })
        backupCard.addView(addRow("从 ZIP 恢复") {
            chooseMedia(arrayOf("application/zip", "*/*")) { uri -> confirmImport(uri) }
        })
        page.addView(backupCard)

        page.addView(section("关于"))
        val about = groupCard()
        about.addView(kvRow("版本", "菜谱本 RecipeBook v1.1"))
        about.addView(insetDivider())
        about.addView(kvRow("许可", "GPL-3.0 开源"))
        page.addView(about)

    }
}
