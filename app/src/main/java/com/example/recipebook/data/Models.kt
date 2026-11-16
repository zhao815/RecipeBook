package com.example.recipebook.data

import org.json.JSONArray
import org.json.JSONObject

/** 一行食材或调料。image 为 null 时按名字自动配图；非空时是手动挑定的图文件名。 */
class IngredientRow(
    var name: String = "",
    var amount: String = "",
    var image: String? = null
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("name", name)
        o.put("amount", amount)
        if (image != null) o.put("image", image!!)
        return o
    }

    fun clone(): IngredientRow = IngredientRow(name, amount, image)

    companion object {
        fun fromJson(o: JSONObject): IngredientRow = IngredientRow(
            o.optString("name", ""),
            o.optString("amount", ""),
            if (o.has("image") && !o.isNull("image")) o.optString("image", "") else null
        )
    }
}

/** 一个操作步骤。图与视频都可放可不放。 */
class StepRow(
    var text: String = "",
    var image: String? = null,
    var video: String? = null
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("text", text)
        if (image != null) o.put("image", image!!)
        if (video != null) o.put("video", video!!)
        return o
    }

    fun clone(): StepRow = StepRow(text, image, video)

    companion object {
        fun fromJson(o: JSONObject): StepRow = StepRow(
            o.optString("text", ""),
            if (o.has("image") && !o.isNull("image")) o.optString("image", "") else null,
            if (o.has("video") && !o.isNull("video")) o.optString("video", "") else null
        )
    }
}

/** 一道菜。字段顺序与定稿一致，存成一个 JSON 文件。 */
class Recipe(
    var id: String = "",
    var name: String = "",
    var cover: String? = null,
    var ingredients: MutableList<IngredientRow> = mutableListOf(),
    var seasonings: MutableList<IngredientRow> = mutableListOf(),
    var steps: MutableList<StepRow> = mutableListOf(),
    /** 出品与储存，五项各占一格，留空就不显示。 */
    var color: String = "",
    var taste: String = "",
    var shape: String = "",
    var hygiene: String = "",
    var storage: String = "",
    var tutorial: String? = null,
    var updatedAt: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("name", name)
        if (cover != null) o.put("cover", cover!!)

        val ing = JSONArray()
        ingredients.forEach { ing.put(it.toJson()) }
        o.put("ingredients", ing)

        val sea = JSONArray()
        seasonings.forEach { sea.put(it.toJson()) }
        o.put("seasonings", sea)

        val st = JSONArray()
        steps.forEach { st.put(it.toJson()) }
        o.put("steps", st)

        o.put("color", color)
        o.put("taste", taste)
        o.put("shape", shape)
        o.put("hygiene", hygiene)
        o.put("storage", storage)
        if (tutorial != null) o.put("tutorial", tutorial!!)
        o.put("updatedAt", updatedAt)
        return o
    }

    /** 编辑页用深拷贝，取消编辑不污染已存的数据。 */
    fun deepCopy(): Recipe = Recipe(
        id, name, cover,
        ingredients.map { it.clone() }.toMutableList(),
        seasonings.map { it.clone() }.toMutableList(),
        steps.map { it.clone() }.toMutableList(),
        color, taste, shape, hygiene, storage, tutorial, updatedAt
    )

    companion object {
        fun fromJson(o: JSONObject): Recipe {
            val r = Recipe()
            r.id = o.optString("id", "")
            r.name = o.optString("name", "")
            r.cover = if (o.has("cover") && !o.isNull("cover")) o.optString("cover", "") else null
            r.color = o.optString("color", "")
            r.taste = o.optString("taste", "")
            r.shape = o.optString("shape", "")
            r.hygiene = o.optString("hygiene", "")
            r.storage = o.optString("storage", "")
            r.tutorial = if (o.has("tutorial") && !o.isNull("tutorial")) o.optString("tutorial", "") else null
            r.updatedAt = o.optLong("updatedAt", 0L)

            val ing = o.optJSONArray("ingredients")
            if (ing != null) {
                for (i in 0 until ing.length()) {
                    ing.optJSONObject(i)?.let { r.ingredients.add(IngredientRow.fromJson(it)) }
                }
            }
            val sea = o.optJSONArray("seasonings")
            if (sea != null) {
                for (i in 0 until sea.length()) {
                    sea.optJSONObject(i)?.let { r.seasonings.add(IngredientRow.fromJson(it)) }
                }
            }
            val st = o.optJSONArray("steps")
            if (st != null) {
                for (i in 0 until st.length()) {
                    st.optJSONObject(i)?.let { r.steps.add(StepRow.fromJson(it)) }
                }
            }
            return r
        }
    }
}
