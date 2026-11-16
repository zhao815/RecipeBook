package com.example.recipebook.data

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 整个数据文件夹打成一个 ZIP。这是「手机丢了 / 换手机」唯一的一条命，
 * 也是「整套复制」在安卓上的落地方式：不要求用户去碰裸文件夹。
 */
object Backup {

    fun export(context: Context, target: Uri): Boolean {
        return try {
            val out = context.contentResolver.openOutputStream(target)
            if (out == null) {
                false
            } else {
                out.use { os ->
                    ZipOutputStream(os).use { zip ->
                        val files = Store.root.walkTopDown().filter { it.isFile }
                        for (f in files) {
                            val rel = f.relativeTo(Store.root).path.replace(File.separatorChar, '/')
                            zip.putNextEntry(ZipEntry(rel))
                            f.inputStream().use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                }
                true
            }
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 返回导入后的菜谱数；负数表示失败：
     * -1 打不开 / 不是整包，-2 格式版本对不上，-3 落盘失败。
     * 导入前把现有数据原样挪走留一份，失败可回退。
     */
    fun import(context: Context, source: Uri): Int {
        val tmp = File(context.cacheDir, "import_" + System.currentTimeMillis())
        var backup: File? = null
        try {
            tmp.mkdirs()
            val input = context.contentResolver.openInputStream(source) ?: return -1
            input.use { inStream ->
                ZipInputStream(inStream).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        val name = entry.name.replace('\\', '/')
                        // 按路径段拦「..」，不能按整串 contains——否则「菜花..jpg」这类合法文件名会被误跳过。
                        val unsafe = name.startsWith("/") || name.split('/').any { it == ".." }
                        if (!unsafe) {
                            val dest = File(tmp, name)
                            if (entry.isDirectory) {
                                dest.mkdirs()
                            } else {
                                dest.parentFile?.mkdirs()
                                FileOutputStream(dest).use { dst -> zip.copyTo(dst) }
                            }
                        }
                        zip.closeEntry()
                    }
                }
            }

            val fmt = File(tmp, "format.json")
            if (!fmt.exists()) return -1
            val version = try {
                JSONObject(fmt.readText()).optInt("version", -1)
            } catch (e: Exception) {
                -1
            }
            if (version != Store.FORMAT_VERSION) return -2

            if (Store.root.exists()) {
                val b = File(context.filesDir, "recipebook_backup_" + System.currentTimeMillis())
                if (!Store.root.renameTo(b)) return -3
                backup = b
            }

            val ok = try {
                tmp.copyRecursively(Store.root, overwrite = true)
            } catch (e: Exception) {
                false
            }
            if (!ok) {
                Store.root.deleteRecursively()
                backup?.let { if (it.exists()) it.renameTo(Store.root) }
                return -3
            }
            Store.ensure()
            return Store.listRecipes().size
        } catch (e: Exception) {
            backup?.let { if (it.exists() && !Store.root.exists()) it.renameTo(Store.root) }
            return -3
        } finally {
            if (tmp.exists()) tmp.deleteRecursively()
        }
    }
}
