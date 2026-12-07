package dev.tessera.home

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.roundToInt

internal fun Context.importImage(uri: Uri, maximum: Int): String {
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,size) }
    require(size.outWidth > 0 && size.outHeight > 0) { "Файл не является изображением" }
    val sample = BitmapFactory.Options().apply {
        inSampleSize = 1
        while (maxOf(size.outWidth,size.outHeight)/inSampleSize > maximum*2) inSampleSize *= 2
        inSampleSize = inSampleSize.coerceAtLeast(1)
    }
    val source = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,sample) }
        ?: error("Изображение не прочитано")
    val scale = (maximum.toFloat()/maxOf(source.width,source.height)).coerceAtMost(1f)
    val image = if (scale == 1f) source else Bitmap.createScaledBitmap(source,
        (source.width*scale).roundToInt().coerceAtLeast(1),(source.height*scale).roundToInt().coerceAtLeast(1),true)
    val buffer = ByteArrayOutputStream()
    @Suppress("DEPRECATION")
    val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
    check(image.compress(format,84,buffer))
    return Base64.encodeToString(buffer.toByteArray(),Base64.NO_WRAP)
}

internal fun imageData(data: String): Bitmap? {
    if (data.isEmpty() || data.length > 4_000_000) return null
    return runCatching {
        val bytes = Base64.decode(data,Base64.DEFAULT)
        val info = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,info)
        require(info.outWidth in 1..2200 && info.outHeight in 1..2200)
        BitmapFactory.decodeByteArray(bytes,0,bytes.size)
    }.getOrNull()
}

@Composable
internal fun imagePicker(activity: MainActivity, max: Int, onImage: (String) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val onResult by rememberUpdatedState(onImage)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { activity.importImage(uri,max) } }
            result.onSuccess(onResult).onFailure { activity.message("Не удалось прочитать изображение") }
        }
    }
    return { picker.launch(arrayOf("image/*")) }
}

internal fun Drawable.bitmap(diameter: Int = 144, inset: Int = 0): Bitmap {
    val target = Bitmap.createBitmap(diameter,diameter,Bitmap.Config.ARGB_8888)
    setBounds(-inset,-inset,diameter+inset,diameter+inset)
    draw(Canvas(target))
    return target
}

internal fun Drawable.symbol(): Bitmap {
    if (this is AdaptiveIconDrawable) {
        if (Build.VERSION.SDK_INT >= 33) monochrome?.let { return it.bitmap(144,22) }
        foreground?.let { fg ->
            val mask = fg.bitmap(144,22)
            val opaque = listOf(0 to 0,143 to 0,0 to 143,143 to 143).all { (x,y) ->
                android.graphics.Color.alpha(mask.getPixel(x,y)) > 240
            }
            if (!opaque) return mask
        }
    }
    val base = bitmap()
    val pixels = IntArray(base.width*base.height)
    base.getPixels(pixels,0,base.width,0,0,base.width,base.height)
    val reference = base.getPixel(24,24)
    val corners = listOf(reference,base.getPixel(119,24),base.getPixel(24,119),base.getPixel(119,119))
    val background = corners.maxBy { candidate -> corners.count { distance(it,candidate) < 70 } }
    val output = IntArray(pixels.size) { i ->
        val pixel = pixels[i]
        val gap = distance(background,pixel)
        val opacity = android.graphics.Color.alpha(pixel)
        val foreground = if (android.graphics.Color.alpha(background) < 180) opacity
            else (opacity * ((gap-20)/140f).coerceIn(0f,1f)).toInt()
        (foreground shl 24) or 0x00FFFFFF
    }
    if (output.count { it ushr 24 > 70 } < pixels.size/30) return base
    return Bitmap.createBitmap(output,base.width,base.height,Bitmap.Config.ARGB_8888)
}

private fun distance(a: Int,b: Int): Int =
    kotlin.math.abs(android.graphics.Color.red(a)-android.graphics.Color.red(b)) +
        kotlin.math.abs(android.graphics.Color.green(a)-android.graphics.Color.green(b)) +
        kotlin.math.abs(android.graphics.Color.blue(a)-android.graphics.Color.blue(b))

internal fun Context.iconPacks(): List<Pair<String,String>> = listOf("org.adw.launcher.THEMES",
    "com.novalauncher.THEME","com.anddoes.launcher.THEME").flatMap { action ->
    packageManager.queryIntentActivities(Intent(action),0).map {
        it.activityInfo.packageName to it.loadLabel(packageManager).toString()
    }
}.distinctBy { it.first }.sortedBy { it.second }

@SuppressLint("DiscouragedApi") // Icon packs specify resources by name in their published appfilter.
internal class IconPack private constructor(private val context: Context, private val name: String) {
    companion object {
        private val packs = android.util.LruCache<String, IconPack>(4)
        fun installed(context: Context, name: String): IconPack {
            val updated = runCatching { context.packageManager.getPackageInfo(name, 0).lastUpdateTime }.getOrNull()
            val key = "$name:$updated"
            return packs.get(key) ?: IconPack(context.applicationContext, name).also { packs.put(key,it) }
        }
    }
    private val info = runCatching { context.packageManager.getResourcesForApplication(name) }.getOrNull()
    private val entries = if (info == null) emptyMap() else read()
    private val icons = mutableMapOf<String,Bitmap?>()

    fun icon(component: String): Bitmap? = icons.getOrPut(component) {
        val resources = info ?: return@getOrPut null
        val drawable = entries[component] ?: entries[component.substringBefore('/')] ?: return@getOrPut null
        val id = resources.getIdentifier(drawable,"drawable",name)
        if (id == 0) null else runCatching { resources.getDrawable(id,null).bitmap() }.getOrNull()
    }

    private fun read(): Map<String,String> = runCatching {
        val resources = checkNotNull(info)
        val id = resources.getIdentifier("appfilter","xml",name)
        val stream = if (id == 0) resources.assets.open("appfilter.xml") else null
        val parser = if (id != 0) resources.getXml(id) else android.util.Xml.newPullParser().apply {
            setInput(stream,"UTF-8")
        }
        try {
            buildMap {
                while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                    if (parser.eventType == XmlPullParser.START_TAG && parser.name == "item") {
                        val raw = parser.getAttributeValue(null,"component").orEmpty()
                        val key = android.content.ComponentName.unflattenFromString(raw.removePrefix("ComponentInfo{").removeSuffix("}"))
                        val drawable = parser.getAttributeValue(null,"drawable")
                        if (key != null && drawable != null) {
                            put(key.flattenToString(),drawable)
                            putIfAbsent(key.packageName,drawable)
                        }
                    }
                    parser.next()
                }
            }
        } finally {
            stream?.close()
            (parser as? android.content.res.XmlResourceParser)?.close()
        }
    }.getOrDefault(emptyMap())
}

@Composable
internal fun Wallpaper(theme: Theme, modifier: Modifier = Modifier) {
    val image = remember(theme.wallpaper) { imageData(theme.wallpaper)?.asImageBitmap() }
    Box(modifier.background(Brush.verticalGradient(listOf(theme.top.color(),theme.bottom.color())))) {
        if (image != null) Image(image,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
    }
}

@Composable
internal fun Toggle(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f))
        Switch(checked,change)
    }
}

@Composable
internal fun Options(values: List<Pair<String,String>>, current: String, change: (String) -> Unit) {
    values.chunked(3).forEach { group ->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            group.forEach { (id,label) ->
                FilterChip(current==id,{change(id)},modifier=Modifier.weight(1f),
                    label={Text(label,fontSize=11.sp,maxLines=2,overflow=TextOverflow.Ellipsis)})
            }
        }
    }
}

internal val Fonts = listOf("Системный","Моноширинный","С засечками","Акцентный")

private val Swatches = listOf("#FFFFFF","#141A2E","#B8C6FF","#78DCC4","#FFB7A7","#FFC96D",
    "#FB7CAD","#778DFF","#B694F4","#F65858","#536E9A","#222B46")

private fun hex(argb: Int): String = String.format(Locale.ROOT,"#%06X",argb and 0xFFFFFF)

@Composable
internal fun ColorField(label: String, value: String, theme: Theme, change: (String) -> Unit) {
    var show by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF232C47))
        .combinedClickable(onClick={show=true}).padding(11.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(value.color(Color.Transparent))
            .border(1.dp,Muted,CircleShape))
        Text(label,Modifier.weight(1f).padding(start=10.dp))
        Text(if (value.isBlank() || value == "-") "—" else value,color=Muted,fontSize=12.sp)
    }
    if (show) {
        var input by remember { mutableStateOf(value) }
        var palette by remember { mutableStateOf(false) }
        var picker by remember { mutableStateOf(false) }
        val wallpaper = remember(theme.wallpaper) { imageData(theme.wallpaper) }
        var brightness by remember { mutableFloatStateOf(1f) }
        val valid = input.isBlank() || input.matches(Regex("#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})"))
        AlertDialog(onDismissRequest={show=false},title={Text(label)},text={
            Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                Swatches.chunked(6).forEach { group ->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                        group.forEach { shade ->
                            Box(Modifier.size(30.dp).clip(CircleShape).background(shade.color())
                                .border(if(input==shade) 2.dp else 0.dp,Paper,CircleShape)
                                .semantics { contentDescription=shade; selected=input==shade }
                                .combinedClickable(onClick={input=shade}))
                        }
                    }
                }
                OutlinedTextField(input,{input=it.trim().take(9)},label={Text("HEX")},singleLine=true,
                    isError=!valid,modifier=Modifier.fillMaxWidth())
                Row {
                    TextButton({palette=!palette;picker=false}) { Text("Палитра") }
                    TextButton({picker=!picker;palette=false}) { Text("Пипетка обоев") }
                }
                if (palette) {
                    ComposeCanvas(Modifier.fillMaxWidth().height(80.dp).pointerInput(brightness) {
                        detectTapGestures { point ->
                            val hue = point.x/size.width*359f
                            val saturation = (1f-point.y/size.height).coerceIn(0f,1f)
                            input = hex(android.graphics.Color.HSVToColor(floatArrayOf(hue,saturation,brightness)))
                        }
                    }) {
                        drawRect(Brush.horizontalGradient((0..6).map { Color.hsv(it*59.9f,1f,brightness) }))
                        drawRect(Brush.verticalGradient(listOf(Color.Transparent,Color.hsv(0f,0f,brightness))))
                    }
                    Slider(brightness,{brightness=it},valueRange=.1f..1f)
                }
                if (picker) {
                    Box(Modifier.fillMaxWidth().height(110.dp).pointerInput(wallpaper, theme) {
                        detectTapGestures { point ->
                            if (wallpaper != null) {
                                val x = (point.x/size.width*wallpaper.width).toInt().coerceIn(0,wallpaper.width-1)
                                val y = (point.y/size.height*wallpaper.height).toInt().coerceIn(0,wallpaper.height-1)
                                input = hex(wallpaper.getPixel(x,y))
                            } else {
                                val fraction = (point.y/size.height).coerceIn(0f,1f)
                                val a = theme.top.color()
                                val b = theme.bottom.color()
                                val r = a.red+(b.red-a.red)*fraction
                                val g = a.green+(b.green-a.green)*fraction
                                val blue = a.blue+(b.blue-a.blue)*fraction
                                input = hex(android.graphics.Color.rgb((r*255).toInt(),(g*255).toInt(),(blue*255).toInt()))
                            }
                        }
                    }) {
                        if (wallpaper != null) Image(wallpaper.asImageBitmap(),null,Modifier.fillMaxSize(),
                            contentScale=ContentScale.FillBounds)
                        else Wallpaper(theme,Modifier.fillMaxSize())
                    }
                }
            }
        },confirmButton={TextButton({change(input.uppercase());show=false},enabled=valid) {Text("Применить")}},
            dismissButton={TextButton({show=false}) { Text("Отмена") }})
    }
}
