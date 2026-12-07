package dev.tessera.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val Kinds=listOf("Текст","Картинка","Фигура","Дата","Часы","Циферблат","Ярлык")

@Composable
internal fun WidgetDesign(design: Design, theme: Theme, apps: Map<String,AppEntry>,modifier: Modifier,
    selected: Int = -1,onLayer: ((Int)->Unit)? = null,onLaunch: ((String)->Unit)? = null,
    onSettings: (() -> Unit)? = null) {
    val clock=design.layers.any { it.kind in setOf("Часы","Циферблат","Дата") }
    val fast=design.layers.any { it.seconds && it.kind in setOf("Часы","Циферблат") }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(clock,fast) {
        while(clock) {
            now=LocalDateTime.now()
            val interval=if(fast) 1000L else 60_000L
            delay(interval-System.currentTimeMillis()%interval+10)
        }
    }
    BoxWithConstraints(modifier.clip(RoundedCornerShape(18.dp)).background(design.background.color(Night)).clipToBounds()
        .then(if(onSettings!=null) Modifier.combinedClickable(onClick={},onLongClick=onSettings) else Modifier)) {
        design.layers.forEachIndexed { index,layer ->
            val w=maxWidth*layer.w/100
            val h=maxHeight*layer.h/100
            val app=apps[layer.target]
            val color=layer.color.color()
            val targetAction={
                if(onLayer!=null) onLayer(index)
                else if(layer.kind=="Ярлык" && onLaunch!=null && app!=null) onLaunch(layer.target)
                else Unit
            }
            Box(Modifier.offset(maxWidth*layer.x/100,maxHeight*layer.y/100).size(w,h)
                .then(if(index==selected) Modifier.border(1.dp,theme.accent.color(),RoundedCornerShape(3.dp)) else Modifier)
                .alpha(layer.alpha/100f).clipToBounds()
                .then(if(onLayer!=null || (layer.kind=="Ярлык" && app!=null && onLaunch!=null))
                    Modifier.combinedClickable(onClick=targetAction,onLongClick=onSettings) else Modifier),
                contentAlignment=Alignment.Center) {
                when(layer.kind) {
                    "Картинка" -> {
                        val image=remember(layer.image){ imageData(layer.image)?.asImageBitmap() }
                        if(image!=null) Image(image,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                    }
                    "Фигура" -> Box(Modifier.fillMaxSize().clip(if(layer.text=="Круг") CircleShape
                        else RoundedCornerShape(if(layer.text=="Прямоугольник") 0.dp else 12.dp)).background(color))
                    "Циферблат" -> AnalogClock(layer,now)
                    "Ярлык" -> if(app!=null) AppIcon(app,IconStyle(),minOf(w,h,layer.size.dp),theme)
                        else if(onLayer!=null) Text("Выберите приложение",color=color,fontSize=11.sp)
                    else -> {
                        val pattern=if(layer.hour24) if(layer.seconds) "HH:mm:ss" else "HH:mm"
                            else if(layer.seconds) "h:mm:ss a" else "h:mm a"
                        val main=when(layer.kind) {
                            "Часы" -> now.format(DateTimeFormatter.ofPattern(pattern))
                            "Дата" -> {
                                val patternDate=layer.text.takeIf { it in setOf("EEE, d MMM","dd.MM.yyyy","EEEE") } ?: "EEE, d MMM"
                                now.format(DateTimeFormatter.ofPattern(patternDate))
                            }
                            else -> layer.text.ifBlank{"Текст"}
                        }
                        Column(horizontalAlignment=Alignment.CenterHorizontally) {
                            Text(main,color=color,fontFamily=font(layer.font),fontSize=layer.size.sp,
                                lineHeight=(layer.size+3).sp,maxLines=2,overflow=TextOverflow.Clip)
                            if(layer.date && layer.kind=="Часы") Text(now.format(DateTimeFormatter.ofPattern("EEE, d MMM")),
                                color=color,fontFamily=font(layer.font),fontSize=(layer.size*.48f).sp,maxLines=1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalogClock(layer:Layer,time:LocalDateTime) {
    Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally) {
        Canvas(Modifier.weight(1f).fillMaxWidth()) {
            val r=size.minDimension*.44f
            val face=layer.color.color()
            val hands=layer.hand.color()
            fun point(turn: Double,length: Float): Offset {
                val angle=(turn-.25)*Math.PI*2
                return center+Offset((cos(angle)*r*length).toFloat(),(sin(angle)*r*length).toFloat())
            }
            if(layer.dial) {
                drawCircle(face,r,style=Stroke(r*.035f))
                repeat(12){drawLine(face,point(it/12.0,.84f),point(it/12.0,.95f),r*.035f,StrokeCap.Round)}
            }
            drawLine(hands,center,point((time.hour+time.minute/60.0)/12,.52f),r*.075f,StrokeCap.Round)
            drawLine(hands,center,point((time.minute+time.second/60.0)/60,.72f),r*.051f,StrokeCap.Round)
            if(layer.seconds) drawLine(Coral,center,point(time.second/60.0,.9f),r*.02f,StrokeCap.Round)
            drawCircle(hands,r*.055f)
        }
        if(layer.date) Text(time.format(DateTimeFormatter.ofPattern("d MMM")),color=layer.color.color(),fontSize=12.sp)
    }
}

@Composable
internal fun WidgetBuilder(activity:MainActivity,page:Int,cell:Cell?,initial:Design?,close:()->Unit) {
    val state=activity.layout
    var design by remember(cell?.id,initial){mutableStateOf(initial ?: Design())}
    var index by remember{mutableIntStateOf(0)}
    var selectApp by remember{mutableStateOf(false)}
    val apps=remember(activity.apps){activity.apps.associateBy { it.id }}
    val layer=design.layers.getOrNull(index)
    fun change(l:Layer) {design=design.copy(layers=design.layers.mapIndexed { i,value -> if(i==index) l else value })}
    val selectImage=imagePicker(activity,700){data -> design.layers.getOrNull(index)?.let { change(it.copy(image=data)) } }
    Panel(if(cell==null) "Конструктор виджетов" else "Редактор виджета",close) {
        WidgetDesign(design,state.theme,apps,Modifier.fillMaxWidth().height(170.dp),index,{index=it})
        Button({
            if(cell!=null) {
                activity.update { old -> old.copy(designs=old.designs+(cell.target to design),
                    items=old.items.map { if(it.id==cell.id) it.copy(name=design.name) else it }) }
                close()
            } else {
                val id=java.util.UUID.randomUUID().toString()
                val entry=Cell(kind="custom",target=id,name=design.name,w=2,h=2)
                if(activity.add(entry,page)) {
                    activity.update{it.copy(designs=it.designs+(id to design))}
                    close()
                }
            }
        },Modifier.fillMaxWidth()) { Text(if(cell==null) "Разместить на экране" else "Сохранить виджет") }
        OutlinedTextField(design.name,{design=design.copy(name=it.take(60))},
            label={Text("Название виджета")},singleLine=true,modifier=Modifier.fillMaxWidth())
        Action("Сохранить шаблон") {
            activity.update { old -> old.copy(templates=(old.templates.filterNot { it.name==design.name }+design).takeLast(100)) }
            activity.message("Шаблон сохранён")
        }
        ColorField("Фон виджета",design.background,state.theme) { design=design.copy(background=it) }
        Text("Добавить слой",color=Muted)
        Options(Kinds.map{it to it},"") { kind ->
            if(design.layers.size<32) {
                design=design.copy(layers=design.layers+Layer(kind=kind,text=when(kind) {
                    "Дата" -> "EEE, d MMM"; "Фигура" -> "Скруглённая"; else -> ""
                }))
                index=design.layers.lastIndex
            }
        }
        if(design.layers.isNotEmpty()) {
            Text("Слои · передние в конце",color=Muted)
            Options(design.layers.mapIndexed { i,part -> i.toString() to "${i+1} ${part.kind}" },
                index.toString()) { index=it.toInt() }
        }
        if(layer!=null) {
            when(layer.kind) {
                "Картинка" -> Action("Выбрать изображение",onClick=selectImage)
                "Ярлык" -> Action(apps[layer.target]?.label ?: "Выбрать приложение") {selectApp=true}
                "Фигура" -> Options(listOf("Круг","Прямоугольник","Скруглённая").map{it to it},layer.text) { change(layer.copy(text=it)) }
                "Текст" -> OutlinedTextField(layer.text,{change(layer.copy(text=it.take(250)))},label={Text("Текст слоя")})
                "Дата" -> Options(listOf("EEE, d MMM" to "День и месяц","dd.MM.yyyy" to "Числа","EEEE" to "День недели"),
                    layer.text){change(layer.copy(text=it))}
                "Часы" -> {
                    Toggle("24-часовой формат",layer.hour24){change(layer.copy(hour24=it))}
                    Toggle("Секунды",layer.seconds){change(layer.copy(seconds=it))}
                    Toggle("Дата под временем",layer.date){change(layer.copy(date=it))}
                }
                "Циферблат" -> {
                    Toggle("Отметки циферблата",layer.dial){change(layer.copy(dial=it))}
                    Toggle("Секундная стрелка",layer.seconds){change(layer.copy(seconds=it))}
                    Toggle("Дата под циферблатом",layer.date){change(layer.copy(date=it))}
                    ColorField("Цвет стрелок",layer.hand,state.theme){change(layer.copy(hand=it))}
                }
            }
            Slide("Положение X",layer.x,0,100){change(layer.copy(x=it))}
            Slide("Положение Y",layer.y,0,100){change(layer.copy(y=it))}
            Slide("Ширина",layer.w,1,100){change(layer.copy(w=it))}
            Slide("Высота",layer.h,1,100){change(layer.copy(h=it))}
            Slide("Непрозрачность",layer.alpha,0,100){change(layer.copy(alpha=it))}
            if(layer.kind in listOf("Текст","Дата","Часы","Ярлык")) {
                Slide("Размер",layer.size,8,90){change(layer.copy(size=it))}
            }
            if(layer.kind in listOf("Текст","Дата","Часы","Циферблат")) {
                Options(Fonts.map { it to it },layer.font){change(layer.copy(font=it))}
            }
            if(layer.kind !in listOf("Картинка","Ярлык"))
                ColorField("Цвет слоя",layer.color,state.theme){change(layer.copy(color=it))}
            Row {
                TextButton({
                    val layers=design.layers.toMutableList()
                    layers.add(index-1,layers.removeAt(index));index--;design=design.copy(layers=layers)
                },enabled=index>0){Text("Назад")}
                TextButton({
                    val layers=design.layers.toMutableList()
                    layers.add(index+1,layers.removeAt(index));index++;design=design.copy(layers=layers)
                },enabled=index<design.layers.lastIndex){Text("Вперёд")}
                TextButton({
                    design=design.copy(layers=design.layers.filterIndexed{i,_->i!=index})
                    index=index.coerceAtMost(design.layers.lastIndex.coerceAtLeast(0))
                }){Text("Удалить",color=Coral)}
            }
        }
    }
    if(selectApp) Panel("Приложение ярлыка",{selectApp=false}) {
        activity.apps.forEach { app -> Action(app.label) {
            layer?.let { change(it.copy(target=app.id)) };selectApp=false
        } }
    }
}

@Composable
private fun Slide(label:String,value:Int,min:Int,max:Int,onChange:(Int)->Unit) {
    Text("$label · $value",color=Muted,fontSize=12.sp)
    Slider(value.toFloat(),{onChange(it.roundToInt())},valueRange=min.toFloat()..max.toFloat())
}
