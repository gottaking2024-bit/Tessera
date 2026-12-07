package dev.tessera.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun IconPanel(activity: MainActivity, app: AppEntry?, close: () -> Unit) {
    val state = activity.layout
    val isGlobal = app == null
    val initial = if (isGlobal) state.theme.icons else state.styles[app.id] ?: IconStyle()
    var style by remember(app?.id) { mutableStateOf(initial) }
    val preview = app ?: activity.apps.firstOrNull()
    val sampling = state.theme
    val selectImage = imagePicker(activity,384) { style = style.copy(image=it, mode="image") }
    val resolved = style.resolved(sampling.icons)
    Panel(if (isGlobal) "Стиль всех иконок" else "Иконка · ${app?.label}",close) {
        Box(Modifier.fillMaxWidth().height(100.dp).clip(RoundedCornerShape(20.dp)),contentAlignment=Alignment.Center) {
            Wallpaper(sampling,Modifier.matchParentSize())
            Column(horizontalAlignment=Alignment.CenterHorizontally) {
                val theme = if (isGlobal) sampling.copy(icons=style) else sampling
                AppIcon(preview,if(isGlobal) IconStyle() else style,59.dp,theme)
                Text(style.label.ifEmpty { preview?.label ?: "Пример" },fontSize=12.sp,color=Paper)
            }
        }
        Button({
            if (isGlobal) activity.update { it.copy(theme=it.theme.copy(icons=style)) }
            else activity.update { it.copy(styles=it.styles + (checkNotNull(app).id to style)) }
            close()
        },Modifier.fillMaxWidth()) { Text("Сохранить") }
        if (!isGlobal) {
            OutlinedTextField(style.label,{style=style.copy(label=it.take(60))},
                label={Text("Название иконки")},singleLine=true,modifier=Modifier.fillMaxWidth())
        }
        val modes = buildList {
            if (!isGlobal) add("" to "Как в теме")
            add("original" to "Оригинал")
            add("tint" to "Перекрасить")
            if (!isGlobal) add("image" to "Файл")
        }
        Options(modes,style.mode) {
            if (it == "image" && style.image.isEmpty()) selectImage() else style=style.copy(mode=it)
        }
        if (!isGlobal) Action("Выбрать PNG или WebP",sampling.accent.color(),selectImage)
        ColorField("Цвет символа",style.ink,sampling) { style=style.copy(ink=it,mode="tint") }
        ColorField("Цвет фона",style.fill,sampling) { style=style.copy(fill=it,mode="tint") }
        ColorField("Второй цвет градиента",style.end,sampling) { style=style.copy(end=it.ifEmpty { "-" },mode="tint") }
        ColorField("Цвет обводки",style.border,sampling) { style=style.copy(border=it.ifEmpty { "-" }) }
        Options(listOf("square" to "Скруглённая","circle" to "Круглая"),resolved.shape) { style=style.copy(shape=it) }
        NumberSetting("Скругление (%)", (resolved.radius-1).coerceIn(0,50),0,50) { style=style.copy(radius=it+1) }
        NumberSetting("Масштаб (%)",resolved.size.coerceAtLeast(60),60,140) { style=style.copy(size=it) }
        NumberSetting("Непрозрачность (%)",((resolved.alpha-1)*100/99f).let { kotlin.math.round(it).toInt() }.coerceIn(0,100),0,100) {
            style=style.copy(alpha=1+(it*99/100f).let { value -> kotlin.math.round(value).toInt() })
        }
        Toggle("Тень",resolved.shadow==true) { style=style.copy(shadow=it) }
        if (!isGlobal) {
            Action("Вернуть оригинал") {
                val id=checkNotNull(app).id
                activity.update { it.copy(styles=it.styles + (id to IconStyle(mode="original",
                    shape="square",radius=1,size=100,alpha=100,border="-",shadow=false))) }
                close()
            }
            Action("Убрать индивидуальные настройки",Coral) {
                activity.update { it.copy(styles=it.styles - checkNotNull(app).id) };close()
            }
        }
    }
}

private val Stock = listOf(Theme(),
    Theme(name="Мята",top="#102D2A",bottom="#317467",accent="#9FF0D7",surface="#1C4840",folder="#26564E",
        icons=IconStyle(mode="tint",ink="#C6FFF0",fill="#266457",end="#438F7D",shape="circle",radius=31,size=100,alpha=100,shadow=true)),
    Theme(name="Песок",top="#2E202D",bottom="#A25652",accent="#FFD1B7",surface="#472B3C",folder="#57344B",
        icons=IconStyle(mode="tint",ink="#FFE4D1",fill="#693D58",end="#A45E65",shape="square",radius=34,size=100,alpha=100,shadow=true)))

@Composable
internal fun ThemesPanel(activity: MainActivity,close: () -> Unit) {
    val state = activity.layout
    var theme by remember { mutableStateOf(state.theme) }
    var name by remember { mutableStateOf(state.theme.name) }
    var packs by remember { mutableStateOf<List<Pair<String,String>>?>(null) }
    val selectImage=imagePicker(activity,1440) { theme=theme.copy(wallpaper=it) }
    val preview=activity.apps.take(4)
    Panel("Оформление",close) {
        Box(Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(21.dp)),contentAlignment=Alignment.Center) {
            Wallpaper(theme,Modifier.matchParentSize())
            Row(Modifier.clip(RoundedCornerShape(20.dp)).background(theme.surface.color().copy(alpha=theme.opacity/100f))
                .padding(9.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                preview.forEach { AppIcon(it,state.styles[it.id] ?: IconStyle(),41.dp,theme) }
            }
        }
        Button({activity.update { it.copy(theme=theme.copy(name=name.trim().ifEmpty{"Моя тема"})) };close()},
            Modifier.fillMaxWidth()) { Text("Применить тему") }
        Text("Готовые темы",color=Muted)
        Options(Stock.map { it.name to it.name },theme.name) { key ->
            theme=Stock.first { it.name==key }; name=theme.name
        }
        if (state.themes.isNotEmpty()) {
            Text("Сохранённые темы",color=Muted)
            Options(state.themes.map { it.name to it.name },theme.name) { key ->
                theme=state.themes.first { it.name==key };name=theme.name
            }
        }
        OutlinedTextField(name,{name=it.take(45)},label={Text("Название темы")},singleLine=true,modifier=Modifier.fillMaxWidth())
        Action("Сохранить как тему") {
            val named=theme.copy(name=name.trim().ifEmpty{"Моя тема"})
            theme=named
            activity.update { it.copy(themes=(it.themes.filterNot { saved -> saved.name==named.name }+named).takeLast(50)) }
            activity.message("Тема сохранена")
        }
        if(state.themes.any { it.name==theme.name }) Action("Удалить сохранённую тему",Coral) {
            activity.update { it.copy(themes=it.themes.filterNot { saved -> saved.name==theme.name }) }
        }
        Action("Выбрать обои",theme.accent.color(),selectImage)
        if(theme.wallpaper.isNotEmpty()) Action("Вернуть градиент обоев") { theme=theme.copy(wallpaper="") }
        ColorField("Верхний цвет обоев",theme.top,theme) { if(it.isNotBlank()) theme=theme.copy(top=it) }
        ColorField("Нижний цвет обоев",theme.bottom,theme) { if(it.isNotBlank()) theme=theme.copy(bottom=it) }
        ColorField("Цвет акцента",theme.accent,theme) { if(it.isNotBlank()) theme=theme.copy(accent=it) }
        ColorField("Цвет дока",theme.surface,theme) { if(it.isNotBlank()) theme=theme.copy(surface=it) }
        ColorField("Цвет папок",theme.folder,theme) { if(it.isNotBlank()) theme=theme.copy(folder=it) }
        NumberSetting("Непрозрачность дока",theme.opacity,10,100) { theme=theme.copy(opacity=it) }
        if (android.os.Build.VERSION.SDK_INT>=31)
            NumberSetting("Размытие обоев под доком",theme.blur,0,24) { theme=theme.copy(blur=it) }
        Text("Шрифт",color=Muted)
        Options(Fonts.map { it to it },theme.font) { theme=theme.copy(font=it) }
        Action(if(theme.pack.isEmpty()) "Набор иконок" else "Набор иконок · ${theme.pack}") {
            packs=activity.iconPacks()
        }
    }
    packs?.let { available ->
        AlertDialog(onDismissRequest={packs=null},title={Text("Наборы иконок")},text={
            Column {
                if(available.isEmpty()) Text("Установленные наборы с поддерживаемым форматом appfilter не обнаружены.")
                (listOf("" to "Системные иконки")+available).take(16).forEach { (id,label) ->
                    TextButton({theme=theme.copy(pack=id);packs=null}) { Text(label) }
                }
            }
        },confirmButton={TextButton({packs=null}){Text("Закрыть")}})
    }
}
