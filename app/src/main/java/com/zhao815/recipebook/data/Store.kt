package com.zhao815.recipebook.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * 数据只有一份，放在公共 Documents/菜谱本，用户能在文件管理器里点开、整套复制：
 *   format.json      格式版本记号
 *   recipes/<id>.json 每道菜一个文件
 *   images/           图，平铺，不按菜谱分
 *   videos/           视频，平铺，只存一份
 * 换手机可以直接拷整个文件夹，或用 Backup 导出/导入一个 ZIP 整包。
 */
object Store {

    const val FORMAT_VERSION = 1

    /** 公共可见的数据文件夹：内部存储 / Documents / 菜谱本 */
    val publicRoot: File = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
        "菜谱本"
    )

    lateinit var root: File
        private set

    fun hasPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }

    val recipesDir: File get() = File(root, "recipes")
    val imagesDir: File get() = File(root, "images")
    val videosDir: File get() = File(root, "videos")
    val formatFile: File get() = File(root, "format.json")

    fun init(context: Context) {
        root = publicRoot
        if (!hasPermission(context)) return
        ensure()

        // 旧版本把数据放在私有目录。第一次换到公共目录时自动搬过来，不让已录的菜谱「消失」。
        val old = File(context.filesDir, "recipebook")
        if (old.exists() && File(old, "format.json").exists() &&
            (File(root, "recipes").listFiles()?.isEmpty() != false)
        ) {
            try {
                old.copyRecursively(root, overwrite = true)
            } catch (e: Exception) {
                // 搬不动就先空着，不阻断启动
            }
        }
    }

    fun ensure() {
        recipesDir.mkdirs()
        imagesDir.mkdirs()
        videosDir.mkdirs()
        if (!formatFile.exists()) {
            formatFile.writeText(JSONObject().put("version", FORMAT_VERSION).toString())
        }
    }

    fun formatVersion(): Int = try {
        JSONObject(formatFile.readText()).optInt("version", -1)
    } catch (e: Exception) {
        -1
    }

    /** 菜谱列表缓存：搜索每敲一个字都会调这里，缓存住能少读一遍磁盘。 */
    private var recipeCache: List<Recipe>? = null
    private var recipeStamp: Long = -1

    fun listRecipes(): List<Recipe> {
        val files = recipesDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?: return emptyList()
        // 目录里最新改动时间没变，说明没增删改，直接用缓存
        val stamp = files.maxOfOrNull { it.lastModified() } ?: 0L
        recipeCache?.let { if (stamp == recipeStamp) return it }

        val out = mutableListOf<Recipe>()
        for (f in files) {
            try {
                out.add(Recipe.fromJson(JSONObject(f.readText())))
            } catch (e: Exception) {
                // 坏文件不拖垮整个列表
            }
        }
        val sorted = out.sortedByDescending { it.updatedAt }
        recipeCache = sorted
        recipeStamp = stamp
        return sorted
    }

    fun get(id: String): Recipe? = try {
        val f = File(recipesDir, "$id.json")
        if (f.exists()) Recipe.fromJson(JSONObject(f.readText())) else null
    } catch (e: Exception) {
        null
    }

    fun save(r: Recipe) {
        ensure()
        if (r.id.isEmpty()) r.id = UUID.randomUUID().toString()
        r.updatedAt = System.currentTimeMillis()
        val target = File(recipesDir, "${r.id}.json")
        val tmp = File(recipesDir, "${r.id}.json.tmp")
        // 先写临时文件再整体替换，避免写到一半断电留下半个 JSON 让这道菜读不出来。
        tmp.writeText(r.toJson().toString())
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.renameTo(target)
        }
    }

    fun delete(id: String) {
        File(recipesDir, "$id.json").delete()
    }

    fun images(): List<File> =
        imagesDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name } ?: emptyList()

    fun videos(): List<File> =
        videosDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name } ?: emptyList()

    fun imageFile(name: String?): File? =
        if (name.isNullOrBlank()) null else File(imagesDir, name).takeIf { it.isFile }

    fun videoFile(name: String?): File? =
        if (name.isNullOrBlank()) null else File(videosDir, name).takeIf { it.isFile }

    /** 给图改名。返回新文件名；失败返回 null。注意：改名会让靠旧名字配的行断链，这是已知代价。 */
    fun renameImage(old: File, newBase: String): String? {
        val clean = newBase.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_")
        if (clean.isEmpty()) return null
        val dot = old.name.lastIndexOf('.')
        val ext = if (dot > 0) old.name.substring(dot) else ""
        val name = clean + ext
        if (name == old.name) return old.name
        val target = File(imagesDir, name)
        if (target.exists()) return null
        return if (old.renameTo(target)) name else null
    }

    fun deleteImage(file: File): Boolean = file.delete()

    /** 从系统给的 URI 里取原始文件名，保留用户自己起的名字。 */
    private fun displayName(context: Context, uri: Uri): String? = try {
        val cursor = context.contentResolver.query(uri, null, null, null, null)
        var result: String? = null
        cursor?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) result = it.getString(idx)
            }
        }
        result
    } catch (e: Exception) {
        null
    }

    /**
     * 从相册/下载目录把媒体复制进数据文件夹，相册原件不动。
     * 保留原文件名：图的名字要拿来配食材，不能被改成「图片+时间戳」。
     */
    fun importMedia(context: Context, uri: Uri, kind: String, suggested: String?): String? {
        val dir = if (kind == "video") videosDir else imagesDir
        dir.mkdirs()

        val fallback = (if (kind == "video") "视频" else "图片") +
            System.currentTimeMillis() + (if (kind == "video") ".mp4" else ".jpg")

        var name = when {
            !suggested.isNullOrBlank() -> suggested.trim()
            else -> displayName(context, uri)?.takeIf { it.isNotBlank() }?.trim() ?: fallback
        }.replace(Regex("[/\\\\:*?\"<>|]"), "_")
        if (name.isEmpty()) name = fallback

        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""

        var finalName = name
        var n = 2
        while (File(dir, finalName).exists()) {
            finalName = "$stem($n)$ext"
            n++
        }

        return try {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            input.use { src ->
                FileOutputStream(File(dir, finalName)).use { dst -> src.copyTo(dst) }
            }
            finalName
        } catch (e: Exception) {
            null
        }
    }
}
