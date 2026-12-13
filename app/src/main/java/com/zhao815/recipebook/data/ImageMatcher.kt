package com.zhao815.recipebook.data

import java.io.File

/**
 * 图的文件名就是食材名。一个文件名里可以写多个叫法，用顿号等分隔符隔开。
 * 比对按整词全等，不做「沾边就算」，否则「盐」会命中「粗盐」。
 */
object ImageMatcher {

    private val SEPARATORS = charArrayOf('、', ',', '，', ';', '；', '|', '\n')

    fun aliases(file: File): List<String> {
        val base = file.name.substringBeforeLast('.', file.name)
        return base.split(*SEPARATORS)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    /** 按名字自动配图：第一个整词命中的图。 */
    fun auto(name: String, images: List<File>): File? {
        val key = name.trim()
        if (key.isEmpty()) return null
        return images.firstOrNull { aliases(it).contains(key) }
    }

    /**
     * 手动挑过的行优先用记下的图名；找不到就返回 null（让断链看得见），不再按名字重找。
     */
    fun resolve(name: String, manual: String?, images: List<File>): File? {
        if (!manual.isNullOrBlank()) {
            return images.firstOrNull { it.name == manual }
        }
        return auto(name, images)
    }
}
