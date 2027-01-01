package com.example.ui.components

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.db.BookmarkEntity
import com.example.data.db.BookmarkFolderEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pointy-top hexagon shape used for BrowserHome tiles (44x48dp) and Settings HUD nodes (80x88dp).
 */
val PointyHexagonShape: Shape = object : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.5f, 0f)
            lineTo(w, h * 0.25f)
            lineTo(w, h * 0.75f)
            lineTo(w * 0.5f, h)
            lineTo(0f, h * 0.75f)
            lineTo(0f, h * 0.25f)
            close()
        }
        return Outline.Generic(path)
    }
}

data class BrowserHomeCopiedItem(
    val title: String,
    val url: String,
)

data class BrowserHomeTile(
    val title: String,
    val url: String,
    val bookmarkId: Long? = null,
    val isCopied: Boolean = false,
)

object BrowserHomeHelper {
    fun decodeCopiedItems(json: String): List<BrowserHomeCopiedItem> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url").trim()
                    if (url.isEmpty()) continue
                    val title = obj.optString("title").trim()
                    add(BrowserHomeCopiedItem(title = title, url = url))
                }
            }.distinctBy { it.url }
        }.getOrDefault(emptyList())
    }

    fun encodeCopiedItems(items: List<BrowserHomeCopiedItem>): String {
        val arr = JSONArray()
        items.distinctBy { it.url }.forEach { item ->
            if (item.url.isNotBlank()) {
                arr.put(
                    JSONObject()
                        .put("title", item.title.trim())
                        .put("url", item.url.trim()),
                )
            }
        }
        return if (arr.length() == 0) "" else arr.toString()
    }

    fun decodeTileOrder(json: String): List<String> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val url = arr.optString(i).trim()
                    if (url.isNotEmpty()) add(url)
                }
            }.distinct()
        }.getOrDefault(emptyList())
    }

    fun encodeTileOrder(urls: List<String>): String {
        val arr = JSONArray()
        urls.map { it.trim() }.filter { it.isNotEmpty() }.distinct().forEach { arr.put(it) }
        return if (arr.length() == 0) "" else arr.toString()
    }

    fun buildTiles(
        bookmarks: List<BookmarkEntity>,
        copiedItemsJson: String,
        tileOrderJson: String,
    ): List<BrowserHomeTile> {
        val map = LinkedHashMap<String, BrowserHomeTile>()
        bookmarks
            .filter { it.folderId == BookmarkFolderEntity.SYSTEM_BROWSERHOME_ID }
            .forEach { bm ->
                if (bm.url.isNotBlank()) {
                    map[bm.url] = BrowserHomeTile(
                        title = bm.title,
                        url = bm.url,
                        bookmarkId = bm.id,
                        isCopied = false,
                    )
                }
            }
        decodeCopiedItems(copiedItemsJson).forEach { copied ->
            if (!map.containsKey(copied.url)) {
                val matching = bookmarks.firstOrNull { it.url == copied.url }
                map[copied.url] = BrowserHomeTile(
                    title = copied.title.ifBlank { matching?.title.orEmpty() },
                    url = copied.url,
                    bookmarkId = matching?.id,
                    isCopied = true,
                )
            }
        }

        val order = decodeTileOrder(tileOrderJson)
        if (order.isEmpty()) return map.values.toList()

        val ordered = ArrayList<BrowserHomeTile>(map.size)
        order.forEach { url ->
            map.remove(url)?.let { ordered.add(it) }
        }
        ordered.addAll(map.values)
        return ordered
    }
}
