package com.example.recipebook

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.example.recipebook.data.Backup
import com.example.recipebook.data.ImageMatcher
import com.example.recipebook.data.IngredientRow
import com.example.recipebook.data.Recipe
import com.example.recipebook.data.Store
import com.example.recipebook.data.StepRow
import com.example.recipebook.ui.Palette
import com.example.recipebook.ui.button
import com.example.recipebook.ui.card
import com.example.recipebook.ui.coverArea
import com.example.recipebook.ui.dp
import com.example.recipebook.ui.hint
import com.example.recipebook.ui.input
import com.example.recipebook.ui.inputBox
import com.example.recipebook.ui.label
import com.example.recipebook.ui.largeImage
import com.example.recipebook.ui.photoCard
import com.example.recipebook.ui.rounded
import com.example.recipebook.ui.row
import com.example.recipebook.ui.smallButton
import com.example.recipebook.ui.stepBadge
import com.example.recipebook.ui.thumb
import com.example.recipebook.ui.title
import com.example.recipebook.ui.toast
import com.example.recipebook.ui.InlineVideoPlayer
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

    private val tabViews = mutableMapOf<String, TextView>()

    private var view = "list"
    private var query = ""
    private var currentId = ""
    private var draft: Recipe? = null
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
                    "edit" -> {
                        draft = null
                        view = if (currentId.isEmpty()) "list" else "detail"
                        render()
                    }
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
            AlertDialog.Builder(this)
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
            setBackgroundColor(Palette.CARD)
            setPadding(dp(16), dp(14), dp(16), dp(12))
        }
        topBack = TextView(this).apply {
            text = "‹ 返回"
            textSize = 15f
            setTextColor(Palette.ACCENT)
            setPadding(0, 0, dp(14), 0)
            visibility = android.view.View.GONE
            setOnClickListener { onBackArrow() }
        }
        topTitle = TextView(this).apply {
            text = "菜谱本"
            textSize = 19f
            setTextColor(Palette.TEXT)
        }
        topAction = TextView(this).apply {
            textSize = 14f
            setTextColor(Palette.ACCENT)
            setPadding(dp(12), 0, 0, 0)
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
            setPadding(dp(14), dp(14), dp(14), dp(14))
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
        val delAct = button("删除") { Store.get(currentId)?.let { confirmDelete(it) } }
        detailOps.addView(editAct, lpWeight(1f).apply { rightMargin = dp(6) })
        detailOps.addView(delAct, lpWeight(1f).apply { leftMargin = dp(6) })
        root.addView(detailOps, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val tabs = row().apply {
            setBackgroundColor(Palette.CARD)
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        listOf("list" to "菜谱", "images" to "图文件夹", "settings" to "设置").forEach { (key, text) ->
            val t = TextView(this).apply {
                this.text = text
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(Palette.MUTED)
                setPadding(dp(6), dp(10), dp(6), dp(10))
                setOnClickListener {
                    view = key
                    currentId = ""
                    draft = null
                    render()
                }
            }
            tabViews[key] = t
            tabs.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        root.addView(tabs, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        setContentView(root)
        render()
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
        textSize = 15f
        setTextColor(Palette.ACCENT)
        setPadding(0, dp(22), 0, dp(10))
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
                draft = null
                view = if (currentId.isEmpty()) "list" else "detail"
            }
            else -> {
                currentId = ""
                view = "list"
            }
        }
        render()
    }

    private fun render() {
        stopInlineVideo()
        page.removeAllViews()
        scroll.scrollTo(0, 0)
        topBack.visibility = if (view == "detail" || view == "edit")
            android.view.View.VISIBLE else android.view.View.GONE
        detailOps.visibility = if (view == "detail")
            android.view.View.VISIBLE else android.view.View.GONE
        tabViews.forEach { (key, t) ->
            val active = key == view || ((view == "detail" || view == "edit") && key == "list")
            t.setTextColor(if (active) Palette.ACCENT else Palette.MUTED)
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

        val search = input("搜菜名、食材名，比如 排骨", query)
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
            box.addView(hint("还没有菜谱。点右上角「＋ 新建」录第一道。"))
            box.addView(hint("软件是个空壳，菜谱、照片、视频全靠你自己填。"))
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
            box.addView(hint("没找到跟「$key」沾边的菜。换个词试试。"))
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
            background = inputBox(false)
            setPadding(dp(12), dp(11), dp(12), dp(11))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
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

    /** 出品/储存的一项：标题 + 内容，带描边框，内容可换行。 */
    private fun specLine(name: String, value: String): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = inputBox(false)
            setPadding(dp(12), dp(11), dp(12), dp(11))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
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
        if (r.ingredients.isEmpty()) page.addView(hint("没填")) else
            r.ingredients.forEach { page.addView(ingredientLine(it, images)) }

        page.addView(section("调料"))
        if (r.seasonings.isEmpty()) page.addView(hint("没填")) else
            r.seasonings.forEach { page.addView(ingredientLine(it, images)) }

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
            specs.forEach { (name, value) -> page.addView(specLine(name, value)) }
        }

        // 编辑/删除/返回都在固定操作栏和顶部返回，页面底部不再堆按钮。
        page.addView(hint("— 到底了 —"))
    }

    private fun confirmDelete(r: Recipe) {
        AlertDialog.Builder(this)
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

    private fun refreshCover(holder: LinearLayout, d: Recipe) {
        holder.removeAllViews()
        val f = Store.imageFile(d.cover)
        if (f != null) holder.addView(largeImage(f, 180)) else holder.addView(hint("还没挂成品照"))
        if (d.cover != null) {
            holder.addView(smallButton("移除成品照") {
                d.cover = null
                refreshCover(holder, d)
            })
        }
    }

    private fun pickForRow(item: IngredientRow, images: List<File>, done: () -> Unit) {
        if (images.isEmpty()) {
            toast("图文件夹还是空的，先去「图文件夹」导一张")
            return
        }
        val names = images.map { it.name }.toTypedArray()
        AlertDialog.Builder(this)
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

    private fun buildRows(list: MutableList<IngredientRow>, holder: LinearLayout, what: String) {
        holder.removeAllViews()
        val images = Store.images()
        list.forEachIndexed { i, item ->
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(Palette.CARD, 12)
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }

            // 第一行只放名字，宽一点，中文提示不会被挤没。
            val nameLine = row()
            val name = input("${what}名（照常打）", item.name)
            name.addTextChangedListener(simpleWatcher { item.name = it })
            nameLine.addView(name, lpWeight(1f))
            val del = smallButton("删除") {
                list.removeAt(i)
                buildRows(list, holder, what)
            }
            nameLine.addView(del, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { leftMargin = dp(10) })
            c.addView(nameLine)

            // 第二行：用量单独一格，配上了图就在右边显示小图。
            val amountLine = row().apply { setPadding(0, dp(12), 0, 0) }
            amountLine.addView(label("用量", 13f))
            val amount = input("5g / 少许 / 半个", item.amount)
            amount.addTextChangedListener(simpleWatcher { item.amount = it })
            amountLine.addView(amount, LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            ).apply { leftMargin = dp(10) })
            val matched = ImageMatcher.resolve(item.name, item.image, images)
            if (matched != null) {
                val t = thumb(matched, 40)
                t.layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply {
                    leftMargin = dp(10)
                }
                amountLine.addView(t)
            }
            c.addView(amountLine)

            // 第三行：挑图入口和状态各占一行，不跟输入框抢地方。
            val ops = row().apply { setPadding(0, dp(12), 0, 0) }
            ops.addView(smallButton("手动挑图") {
                pickForRow(item, images) { buildRows(list, holder, what) }
            })
            c.addView(ops)
            c.addView(hint(if (item.image != null) "已指定：${item.image}" else "留空 = 按名字自动配"))
            holder.addView(c, lpMatch())
        }
        holder.addView(button("＋ 加$what") {
            list.add(IngredientRow())
            buildRows(list, holder, what)
        })
    }

    private fun buildSteps(list: MutableList<StepRow>, holder: LinearLayout) {
        holder.removeAllViews()
        list.forEachIndexed { i, s ->
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(Palette.CARD, 12)
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }
            val head = row().apply { setPadding(0, 0, 0, dp(10)) }
            head.addView(label("第 ${i + 1} 步", 13f, Palette.ACCENT), lpWeight(1f))
            head.addView(smallButton("删除") {
                list.removeAt(i)
                buildSteps(list, holder)
            })
            c.addView(head)

            val text = input("这一步怎么做", s.text, single = false)
            text.minLines = 2
            text.addTextChangedListener(simpleWatcher { s.text = it })
            c.addView(text, lpMatch())

            val ops = row()
            val pickImage = smallButton("挂图") {
                chooseMedia(arrayOf("image/*")) { uri ->
                    val n = Store.importMedia(this, uri, "image", null)
                    if (n != null) {
                        s.image = n
                        buildSteps(list, holder)
                    } else toast("搬图失败")
                }
            }
            val pickVideo = smallButton("挂视频") {
                chooseMedia(arrayOf("video/*")) { uri ->
                    val n = Store.importMedia(this, uri, "video", null)
                    if (n != null) {
                        s.video = n
                        buildSteps(list, holder)
                    } else toast("搬视频失败")
                }
            }
            ops.addView(pickImage, lpWeight(1f).apply { rightMargin = dp(6) })
            ops.addView(pickVideo, lpWeight(1f).apply { leftMargin = dp(6) })
            c.addView(ops)

            Store.imageFile(s.image)?.let { f ->
                val img = largeImage(f, 150)
                img.layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(150)
                ).apply { topMargin = dp(12) }
                c.addView(img)
            }
            Store.videoFile(s.video)?.let { f ->
                c.addView(inlineVideo(f, "已挂视频：" + f.name))
            }

            if (s.image != null || s.video != null) {
                val tags = mutableListOf<String>()
                s.image?.let { tags.add("图：$it") }
                s.video?.let { tags.add("视频：$it") }
                c.addView(hint(tags.joinToString("  ·  ")))
                c.addView(smallButton("清掉这步的媒体") {
                    s.image = null
                    s.video = null
                    buildSteps(list, holder)
                })
            }
            holder.addView(c, lpMatch())
        }
        holder.addView(button("＋ 加一步") {
            list.add(StepRow())
            buildSteps(list, holder)
        })
    }

    /** 编辑页里"出品与储存"的一项：小标题 + 多行输入框。 */
    private fun specInput(name: String, hintText: String, value: String, lines: Int = 2, onEdit: (String) -> Unit) {
        page.addView(label(name, 13f, Palette.ACCENT).apply { setPadding(0, 0, 0, dp(6)) })
        val box = input(hintText, value, single = false)
        box.minLines = lines
        box.addTextChangedListener(simpleWatcher { onEdit(it) })
        page.addView(box, lpMatch())
    }

    private fun renderEdit() {
        val d = draft ?: run {
            view = "list"
            render()
            return
        }
        topTitle.text = if (d.id.isEmpty()) "新建菜谱" else "编辑菜谱"
        topAction.text = "保存"

        page.addView(section("成品照片"))
        val coverHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(coverHolder)
        refreshCover(coverHolder, d)
        page.addView(button("从相册选成品照") {
            chooseMedia(arrayOf("image/*")) { uri ->
                val n = Store.importMedia(this, uri, "image", null)
                if (n != null) {
                    d.cover = n
                    refreshCover(coverHolder, d)
                } else toast("搬图失败")
            }
        })

        page.addView(section("菜名"))
        val nameInput = input("菜名", d.name)
        nameInput.addTextChangedListener(simpleWatcher { d.name = it })
        page.addView(nameInput, lpMatch())

        page.addView(section("食材 + 用量"))
        page.addView(hint("用量写「5g」或「少许」「半个」都行，照抄不改。"))
        val ingHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(ingHolder)
        buildRows(d.ingredients, ingHolder, "食材")

        page.addView(section("调料 + 用量"))
        val seaHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(seaHolder)
        buildRows(d.seasonings, seaHolder, "调料")

        page.addView(section("操作步骤"))
        page.addView(hint("每一步的图和视频可放可不放，不填也能存。"))
        val stepHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(stepHolder)
        buildSteps(d.steps, stepHolder)

        page.addView(section("出品与储存（可留空）"))
        specInput("色泽", "比如 红亮诱人、无焦糊色", d.color) { d.color = it }
        specInput("口感", "比如 鲜嫩脱骨、咸鲜适口", d.taste) { d.taste = it }
        specInput("形态", "比如 摆盘整齐、分布均匀", d.shape) { d.shape = it }
        specInput("卫生标准", "比如 无杂质、无血水", d.hygiene) { d.hygiene = it }
        specInput("储存规范", "怎么冷藏、冷冻、复热……", d.storage, 3) { d.storage = it }

        page.addView(section("整段教程视频（可放可不放）"))
        d.tutorial?.let { n ->
            Store.videoFile(n)?.let { f -> page.addView(inlineVideo(f, "已挂：$n")) }
        }
        page.addView(button("从相册 / 下载目录选视频") {
            chooseMedia(arrayOf("video/*")) { uri ->
                val n = Store.importMedia(this, uri, "video", null)
                if (n != null) {
                    d.tutorial = n
                    render()
                } else toast("搬视频失败")
            }
        })
        if (d.tutorial != null) {
            page.addView(smallButton("移除教程视频") {
                d.tutorial = null
                render()
            })
        }

        val ops = row().apply { setPadding(0, dp(18), 0, dp(8)) }
        val save = button("保存", accent = true) { saveDraft() }
        val cancel = button("取消") {
            draft = null
            view = if (currentId.isEmpty()) "list" else "detail"
            render()
        }
        ops.addView(save, lpWeight(1f).apply { rightMargin = dp(6) })
        ops.addView(cancel, lpWeight(1f).apply { leftMargin = dp(6) })
        page.addView(ops)
    }

    private fun saveDraft() {
        val d = draft ?: return
        if (d.name.trim().isEmpty()) {
            toast("菜名还没填")
            return
        }
        Store.save(d)
        currentId = d.id
        draft = null
        view = "detail"
        toast("存好了")
        render()
    }

    // ---------- 图文件夹 ----------

    private fun renameDialog(f: File) {
        val edit = EditText(this).apply {
            setText(f.name.substringBeforeLast('.', f.name))
            setTextColor(Palette.TEXT)
            setHintTextColor(Palette.MUTED)
            textSize = 15f
        }
        AlertDialog.Builder(this)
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

        page.addView(hint("图的文件名 = 食材名。多个叫法用顿号隔开，按整词全等比。"))
        page.addView(hint("「盐」不会配到「粗盐」。改名会让靠旧名字配的行断链。"))
        page.addView(hint("也可以直接在文件管理器里往 " + Store.publicRoot.absolutePath + "/images 丢图、改名。"))

        val importRow = row()
        val importImage = button("导入图片") {
            chooseMedia(arrayOf("image/*")) { uri ->
                val n = Store.importMedia(this, uri, "image", null)
                toast(if (n != null) "已搬进图文件夹：$n" else "搬图失败")
                render()
            }
        }
        val importVideo = button("导入视频") {
            chooseMedia(arrayOf("video/*")) { uri ->
                val n = Store.importMedia(this, uri, "video", null)
                toast(if (n != null) "已搬进视频文件夹：$n" else "搬视频失败")
                render()
            }
        }
        importRow.addView(importImage, lpWeight(1f).apply { rightMargin = dp(6) })
        importRow.addView(importVideo, lpWeight(1f).apply { leftMargin = dp(6) })
        page.addView(importRow)

        val images = Store.images()
        page.addView(section("图片（${images.size}）"))
        if (images.isEmpty()) page.addView(hint("还没有图。食材那行会只显示文字，菜谱照样能用。"))
        images.forEach { f ->
            val c = card()
            val line = row()
            line.addView(thumb(f, 52))
            val info = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), 0, 0, 0)
            }
            info.addView(label(f.name, 14f, Palette.TEXT))
            info.addView(label("叫法：" + ImageMatcher.aliases(f).joinToString(" / "), 11f))
            val refs = countRefs(f.name, images)
            info.addView(label("被 $refs 处引用", 11f, if (refs > 0) Palette.ACCENT else Palette.MUTED))
            line.addView(info, lpWeight(1f))
            c.addView(line)

            val ops = row().apply { setPadding(0, dp(8), 0, 0) }
            ops.addView(smallButton("改名") { renameDialog(f) })
            ops.addView(smallButton("删图") {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("删掉 ${f.name}？")
                    .setMessage("有 $refs 处引用会断链。")
                    .setPositiveButton("删") { _, _ ->
                        Store.deleteImage(f)
                        render()
                    }
                    .setNegativeButton("取消", null)
                    .show()
            })
            c.addView(ops)
            page.addView(c)
        }

        val videos = Store.videos()
        page.addView(section("视频（${videos.size}）"))
        if (videos.isEmpty()) page.addView(hint("还没有视频。"))
        videos.forEach { f ->
            val c = card()
            c.addView(inlineVideo(f, f.name))
            page.addView(c)
        }
    }

    // ---------- 设置 ----------

    private fun confirmImport(uri: Uri) {
        AlertDialog.Builder(this)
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

    private fun renderSettings() {
        topTitle.text = "设置"
        topAction.text = ""

        page.addView(title("数据"))
        val info = card()
        info.addView(label("格式版本：${Store.formatVersion()}（本软件认 ${Store.FORMAT_VERSION}）", 14f, Palette.TEXT))
        info.addView(label("菜谱 ${Store.listRecipes().size} 道 · 图 ${Store.images().size} 张 · 视频 ${Store.videos().size} 段", 14f, Palette.TEXT))
        info.addView(hint("文件夹：" + Store.publicRoot.absolutePath))
        info.addView(hint("数据只在本机，公共目录里其他 App 也读得到。"))
        page.addView(info)

        page.addView(section("整包存档"))
        page.addView(hint("手机丢了、坏了、换手机，靠这一个 ZIP 捞回来。"))
        page.addView(button("导出一个 ZIP 存档") {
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
        page.addView(button("从 ZIP 恢复（会覆盖现有数据）") {
            chooseMedia(arrayOf("application/zip", "*/*")) { uri -> confirmImport(uri) }
        })
        page.addView(hint("导入前会先把现有数据原样留一份，失败可回退。"))

        page.addView(section("关于"))
        page.addView(hint("菜谱本 RecipeBook v1.0"))
        page.addView(hint("GPL-3.0 开源 · 数据由使用者自己填写"))
    }
}
