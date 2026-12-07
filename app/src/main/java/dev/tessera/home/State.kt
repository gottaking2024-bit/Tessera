package dev.tessera.home

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal data class Cell(val id: String = UUID.randomUUID().toString(), val kind: String = "app",
    val target: String = "", val name: String = "", val page: Int = 0, val column: Int = 0,
    val row: Int = 0, val w: Int = 1, val h: Int = 1, val x: Float? = null, val y: Float? = null,
    val children: List<String> = emptyList(), val hostId: Int = -1)

internal data class IconStyle(val label: String = "", val mode: String = "", val ink: String = "",
    val fill: String = "", val end: String = "", val shape: String = "", val radius: Int = 0,
    val size: Int = 0, val alpha: Int = 0, val border: String = "", val shadow: Boolean? = null,
    val image: String = "")

internal data class Theme(val name: String = "Сумерки", val top: String = "#131830",
    val bottom: String = "#394774", val accent: String = "#B8C6FF", val surface: String = "#202944",
    val folder: String = "#222B46", val opacity: Int = 86, val blur: Int = 0,
    val font: String = "Системный", val wallpaper: String = "", val pack: String = "",
    val icons: IconStyle = IconStyle(mode = "original", ink = "#FFFFFF", fill = "#435286",
        shape = "square", radius = 30, size = 100, alpha = 100, shadow = false))

internal data class Layer(val kind: String = "Текст", val text: String = "", val x: Int = 8,
    val y: Int = 10, val w: Int = 84, val h: Int = 40, val size: Int = 24,
    val color: String = "#FFFFFF", val alpha: Int = 100, val font: String = "Системный",
    val image: String = "", val target: String = "", val seconds: Boolean = false,
    val hour24: Boolean = true, val date: Boolean = false, val dial: Boolean = true,
    val hand: String = "#FFB7A7")

internal data class Design(val name: String = "Новый виджет", val background: String = "#243055",
    val layers: List<Layer> = listOf(Layer(kind = "Часы", y = 10, h = 70, size = 34, date = true)))

internal data class Layout(val pages: Int = 1, val columns: Int = 4, val rows: Int = 4,
    val padding: Int = 12, val icon: Int = 54, val label: Int = 11, val free: Boolean = false,
    val snap: Boolean = false, val theme: Theme = Theme(), val themes: List<Theme> = emptyList(),
    val items: List<Cell> = emptyList(), val styles: Map<String, IconStyle> = emptyMap(),
    val designs: Map<String, Design> = emptyMap(), val templates: List<Design> = emptyList(),
    val gestures: List<String> = listOf("apps", "search", "none"), val initialized: Boolean = false) {
    fun place(page: Int, w: Int = 1, h: Int = 1, ignore: String = ""): Pair<Int, Int>? {
        val width = if (page == -1) 5 else columns
        val height = if (page == -1) 1 else rows
        return (0..height-h).asSequence().flatMap { row -> (0..width-w).asSequence().map { it to row } }
            .firstOrNull { (col, row) -> items.none {
                val x = it.column.coerceIn(0, width - it.w.coerceIn(1, width))
                val y = it.row.coerceIn(0, height - it.h.coerceIn(1, height))
                it.id != ignore && it.page == page && col < x + it.w && col + w > x &&
                    row < y + it.h && row + h > y
            } }
    }
}

private fun obj(vararg pairs: Pair<String, Any?>) = JSONObject().apply {
    pairs.forEach { (key, value) -> if (value != null) put(key, value) }
}
private fun JSONObject.str(key: String) = optString(key, "")
private fun JSONObject.num(key: String, default: Int, minimum: Int, maximum: Int) =
    optInt(key, default).coerceIn(minimum, maximum)
private fun JSONObject.objects(key: String, max: Int) = optJSONArray(key).let { array ->
    (0 until minOf(array?.length() ?: 0, max)).mapNotNull { array?.optJSONObject(it) }
}
private fun JSONObject.strings(key: String, max: Int) = optJSONArray(key).let { array ->
    (0 until minOf(array?.length() ?: 0, max)).mapNotNull { array?.optString(it) }
}
private fun JSONObject.section(key: String) = optJSONObject(key) ?: JSONObject()
private fun IconStyle.json() = obj("label" to label, "mode" to mode, "ink" to ink, "fill" to fill,
    "end" to end, "shape" to shape, "radius" to radius, "size" to size, "alpha" to alpha,
    "border" to border, "shadow" to shadow, "image" to image)
private fun JSONObject.style() = IconStyle(str("label"), str("mode"), str("ink"), str("fill"),
    str("end"), str("shape"), num("radius", 0, 0, 51), num("size", 0, 0, 140),
    num("alpha", 0, 0, 100), str("border"), if (has("shadow")) optBoolean("shadow") else null, str("image"))
private fun Theme.json() = obj("name" to name, "top" to top, "bottom" to bottom, "accent" to accent,
    "surface" to surface, "folder" to folder, "opacity" to opacity, "font" to font, "blur" to blur,
    "wallpaper" to wallpaper, "pack" to pack, "icons" to icons.json())
private fun JSONObject.theme(): Theme {
    val defaults = Theme()
    return Theme(optString("name", defaults.name), optString("top", defaults.top),
        optString("bottom", defaults.bottom), optString("accent", defaults.accent),
        optString("surface", defaults.surface), optString("folder", defaults.folder),
        num("opacity",86,10,100), num("blur",0,0,24), optString("font", defaults.font),
        str("wallpaper"), str("pack"), if (has("icons")) section("icons").style() else defaults.icons)
}
private fun Cell.json(backup: Boolean) = obj("id" to id, "kind" to kind, "target" to target, "name" to name,
    "page" to page, "column" to column, "row" to row, "w" to w, "h" to h, "x" to x, "y" to y,
    "children" to JSONArray(children), "host" to if (backup) -1 else hostId)
private fun JSONObject.cell(backup: Boolean) = Cell(optString("id", UUID.randomUUID().toString()),
    optString("kind", "app"), str("target"), str("name"), num("page",0,-1,19),
    num("column",0,0,7), num("row",0,0,8), num("w",1,1,8), num("h",1,1,9),
    optDouble("x").takeIf { it.isFinite() }?.toFloat()?.coerceIn(0f,1f),
    optDouble("y").takeIf { it.isFinite() }?.toFloat()?.coerceIn(0f,1f), strings("children", 100),
    if (backup) -1 else optInt("host", -1))
private fun Layer.json() = obj("kind" to kind, "text" to text, "x" to x, "y" to y, "w" to w,
    "h" to h, "size" to size, "color" to color, "alpha" to alpha, "font" to font, "image" to image,
    "target" to target, "seconds" to seconds, "hour24" to hour24, "date" to date,
    "dial" to dial, "hand" to hand)
private fun JSONObject.layer() = Layer(optString("kind","Текст"), str("text"), num("x",8,0,100),
    num("y",10,0,100), num("w",84,1,100), num("h",40,1,100), num("size",24,8,90),
    optString("color","#FFFFFF"), num("alpha",100,0,100), optString("font","Системный"),
    str("image"), str("target"), optBoolean("seconds"), optBoolean("hour24",true),
    optBoolean("date"), optBoolean("dial",true), optString("hand","#FFB7A7"))
private fun Design.json() = obj("name" to name, "background" to background,
    "layers" to JSONArray(layers.map { it.json() }))
private fun JSONObject.design() = Design(optString("name","Виджет"), optString("background","#243055"),
    objects("layers",32).map { it.layer() })
private fun <T> JSONObject.map(key: String, read: (JSONObject) -> T): Map<String,T> =
    section(key).let { values -> values.keys().asSequence().take(1000).mapNotNull {
        val value = values.optJSONObject(it)
        if (value == null) null else it to read(value)
    }.toMap() }

internal fun Layout.encode(backup: Boolean = false): String = obj("schema" to 1, "pages" to pages,
    "columns" to columns, "rows" to rows, "padding" to padding, "icon" to icon, "label" to label,
    "free" to free, "snap" to snap, "theme" to theme.json(), "themes" to JSONArray(themes.map { it.json() }),
    "items" to JSONArray(items.map { it.json(backup) }),
    "styles" to JSONObject(styles.mapValues { it.value.json() }),
    "designs" to JSONObject(designs.mapValues { it.value.json() }),
    "templates" to JSONArray(templates.map { it.json() }),
    "gestures" to JSONArray(gestures), "initialized" to initialized).toString()

internal fun decodeLayout(data: String, backup: Boolean = false): Layout = JSONObject(data).run {
    require(optInt("schema") == 1) { "Неизвестный формат резервной копии" }
    val pages = num("pages",1,1,20)
    Layout(pages, num("columns",4,3,8), num("rows",4,2,9), num("padding",12,0,32),
        num("icon",54,28,84), num("label",11,8,18), optBoolean("free"), optBoolean("snap"),
        section("theme").theme(), objects("themes", 50).map { it.theme() },
        objects("items",1200).map { it.cell(backup) }.distinctBy { it.id }.filter { it.page < pages },
        map("styles") { it.style() }, map("designs") { it.design() },
        objects("templates",100).map { it.design() }, strings("gestures",3).takeIf { it.size == 3 }
            ?: listOf("apps","search","none"), optBoolean("initialized"))
}

internal class LayoutStore(context: Context) {
    private val preferences = context.getSharedPreferences("tessera", Context.MODE_PRIVATE)
    fun read() = runCatching { preferences.getString("layout", null)?.let(::decodeLayout) }.getOrNull() ?: Layout()
    fun write(layout: Layout) { preferences.edit().putString("layout", layout.encode()).apply() }
}
