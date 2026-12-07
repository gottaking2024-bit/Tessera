package dev.tessera.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal fun Layout.regrid(columns: Int,rows: Int,free: Boolean): Layout? {
    if(items.any { it.page>=0 && (it.w>columns || it.h>rows) }) return null
    if(free) return copy(columns=columns,rows=rows,free=true)
    val processed=items.filter { it.page==-1 }.toMutableList()
    var total=pages
    val plan=copy(columns=columns,rows=rows,free=false)
    for (cell in items.filter { it.page>=0 }) {
        var page=cell.page
        val desiredCol=(cell.x?.let{it*(columns-cell.w)}?.roundToInt() ?: cell.column).coerceIn(0,columns-cell.w)
        val desiredRow=(cell.y?.let{it*(rows-cell.h)}?.roundToInt() ?: cell.row).coerceIn(0,rows-cell.h)
        val blocked=processed.any {
            it.page==page && desiredCol<it.column+it.w && desiredCol+cell.w>it.column &&
                desiredRow<it.row+it.h && desiredRow+cell.h>it.row
        }
        var position=if(blocked) plan.copy(items=processed).place(page,cell.w,cell.h) else desiredCol to desiredRow
        if(position==null) {
            for(other in (0 until total).filter{it!=page}) {
                position=plan.copy(items=processed).place(other,cell.w,cell.h)
                if(position!=null) {page=other;break}
            }
        }
        if(position==null) {
            if(total>=20) return null
            page=total++
            position=0 to 0
        }
        processed+=cell.copy(page=page,column=position.first,row=position.second,x=null,y=null)
    }
    return plan.copy(pages=total,items=processed)
}

internal fun MainActivity.changeGrid(columns:Int=layout.columns,rows:Int=layout.rows,free:Boolean=layout.free) {
    val result=layout.regrid(columns,rows,free)
    if(result==null) message("Элементы не помещаются. Сначала уменьшите их или освободите место.")
    else update { result }
}

@Composable
internal fun GesturePanel(activity:MainActivity,close:()->Unit) {
    val kinds=listOf("Свайп вверх","Свайп вниз","Двойное нажатие")
    val actions=listOf("none" to "Без действия","apps" to "Меню приложений","search" to "Поиск")
    var choose by remember{mutableIntStateOf(-1)}
    fun save(index:Int,key:String) {
        activity.update { old -> old.copy(gestures=old.gestures.mapIndexed { i,value -> if(i==index) key else value }) }
    }
    Panel("Жесты рабочего стола",close) {
        kinds.forEachIndexed { index,name ->
            val selected=activity.layout.gestures[index]
            Text(name)
            Options(actions,selected){ save(index,it) }
            val app=activity.apps.find { it.id==selected }
            Action(app?.let{"Приложение · ${it.label}"} ?: "Выбрать приложение"){choose=index}
        }
    }
    if(choose>=0) Panel("Приложение для жеста",{choose=-1}) {
        activity.apps.forEach { app -> Action(app.label) {save(choose,app.id);choose=-1} }
    }
}

private const val BackupLimit=32*1024*1024

@Composable
internal fun BackupPanel(activity:MainActivity,close:()->Unit) {
    val scope=rememberCoroutineScope()
    var pending by remember{mutableStateOf<Layout?>(null)}
    var busy by remember{mutableStateOf(false)}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if(uri!=null) {
            val snapshot=activity.layout
            busy=true
            scope.launch {
                val outcome=withContext(Dispatchers.IO) { runCatching {
                    val bytes=snapshot.encode(backup=true).toByteArray(Charsets.UTF_8)
                    require(bytes.size<=BackupLimit)
                    val stream=activity.contentResolver.openOutputStream(uri,"wt") ?: error("No output")
                    stream.use { it.write(bytes) }
                } }
                busy=false
                activity.message(if(outcome.isSuccess) "Копия сохранена" else "Не удалось записать копию")
            }
        }
    }
    val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) {
            busy=true
            scope.launch {
                val outcome=withContext(Dispatchers.IO){runCatching {
                    val stream=activity.contentResolver.openInputStream(uri) ?: error("No input")
                    stream.use {
                        val bytes=java.io.ByteArrayOutputStream()
                        val chunk=ByteArray(32*1024)
                        while(true) {
                            val count=it.read(chunk)
                            if(count<0) break
                            require(bytes.size()+count<=BackupLimit)
                            bytes.write(chunk,0,count)
                        }
                        decodeLayout(bytes.toString(Charsets.UTF_8.name()),true).copy(initialized=true)
                    }
                }}
                busy=false
                outcome.onSuccess {pending=it}.onFailure {activity.message("Файл повреждён или слишком велик")}
            }
        }
    }
    Panel("Резервная копия",{if(!busy)close()}) {
        Text("Копия включает раскладку, темы, оформление и шаблоны. Виджеты других приложений можно заново привязать на рабочем столе.",color=Muted)
        if(busy) Text("Обработка файла…",color=Muted)
        else {
            Action("Экспортировать настройки"){export.launch("tessera-backup.json")}
            Action("Импортировать настройки"){import.launch(arrayOf("application/json","text/plain","application/octet-stream"))}
        }
    }
    pending?.let { result ->
        AlertDialog(onDismissRequest={pending=null},title={Text("Восстановить раскладку?")},text={
            Column(Modifier.fillMaxWidth().heightIn(max=180.dp).verticalScroll(rememberScrollState())) {
                Text("Текущая раскладка и темы будут заменены копией. Страниц: ${result.pages}. Элементов: ${result.items.size}.")
            }
        },confirmButton={TextButton({
            activity.update{result};pending=null;close()
            activity.message("Настройки восстановлены")
        }){Text("Восстановить")}},dismissButton={TextButton({pending=null}){Text("Отмена")}})
    }
}
