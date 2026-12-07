package dev.tessera.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

internal val Paper = Color(0xFFF4F4FF)
internal val Muted = Color(0xFFBEC6E0)
internal val Coral = Color(0xFFFFB7A7)
internal val Night = Color(0xFF141A2E)
internal val CardShape = RoundedCornerShape(24.dp)

@Composable
internal fun Tessera(activity: MainActivity) {
    val state = activity.layout
    val theme = state.theme
    val apps = activity.apps
    val byId = remember(apps) { apps.associateBy { it.id } }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var drawer by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf(false) }
    var folder by remember { mutableStateOf<String?>(null) }
    var itemMenu by remember { mutableStateOf<String?>(null) }
    var appMenu by remember { mutableStateOf<String?>(null) }
    var gestures by remember { mutableStateOf(false) }
    var backup by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var builder by remember { mutableStateOf(false) }
    var designEdit by remember { mutableStateOf<String?>(null) }
    var templatePicker by remember { mutableStateOf(false) }
    var template by remember { mutableStateOf<Design?>(null) }
    var themes by remember { mutableStateOf(false) }
    var iconSettings by remember { mutableStateOf<String?>(null) }
    var editor by remember { mutableStateOf(false) }
    var moveMode by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf<String?>(null) }
    var addToFolder by remember { mutableStateOf<String?>(null) }
    var deletePage by remember { mutableStateOf(false) }
    val current = page.coerceIn(0,state.pages-1)
    LaunchedEffect(state.pages) { page=page.coerceIn(0,state.pages-1) }
    val color = theme.accent.color()
    val openDrawer: (Boolean) -> Unit = { focus -> search = focus; drawer = true }
    fun gesture(action:String) {
        when(action) {
            "apps" -> openDrawer(false)
            "search" -> openDrawer(true)
            "none" -> Unit
            else -> activity.launch(action)
        }
    }
    LaunchedEffect(activity.homeEvent) {
        if (activity.homeEvent == 0) return@LaunchedEffect
        drawer = false
        folder = null
        moveMode = false
        editor = false
        page = 0
    }
    BackHandler(drawer || folder != null || moveMode || current != 0) {
        when {
            folder != null -> folder = null
            drawer -> drawer = false
            moveMode -> moveMode = false
            else -> page = 0
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = color, onPrimary = Night,
        surface = Night, onSurface = Paper, surfaceVariant = Color(0xFF293451),
        onSurfaceVariant = Muted, background = Night, onBackground = Paper),
        typography = Typography(bodyLarge = MaterialTheme.typography.bodyLarge.copy(fontFamily = font(theme.font)),
            bodyMedium = MaterialTheme.typography.bodyMedium.copy(fontFamily = font(theme.font)))) {
        Box(Modifier.fillMaxSize()) {
            Wallpaper(theme,Modifier.matchParentSize())
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
                if (!activity.home) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(16.dp))
                        .background(Night.copy(alpha = .8f)).combinedClickable(onClick = activity::chooseHome)
                        .padding(vertical = 10.dp,horizontal = 13.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("Сделать Tessera домашним экраном", Modifier.weight(1f), color = Paper, fontSize = 13.sp)
                        Text("→", color = color, fontSize = 20.sp)
                    }
                }
                Header(moveMode, onEdit = { if (moveMode) moveMode = false else editor = true })
                AnimatedContent(current, Modifier.weight(1f).fillMaxWidth(),
                    transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "Рабочий стол") { active ->
                    Desktop(activity, state, active, byId, moveMode, onMenu = { itemMenu = it.id },
                        onOpen = { cell ->
                            when(cell.kind) {
                                "app" -> activity.launch(cell.target)
                                "folder" -> folder = cell.id
                            }
                        },
                        onEmpty = { editor = true },
                        onSwipe = { dx, dy ->
                            if (abs(dx) > abs(dy)) page = (current + if (dx < 0) 1 else -1).coerceIn(0,state.pages-1)
                            else gesture(state.gestures[if(dy<0) 0 else 1])
                        },
                        onDouble = { if(BuildConfig.STAGE>=4) gesture(state.gestures[2]) },
                        onMove = activity::replace)
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.Center) {
                    repeat(state.pages) { index ->
                        Box(Modifier.size(24.dp,27.dp).semantics { contentDescription = "Рабочий стол ${index + 1}" }
                            .combinedClickable(onClick = { page = index }), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(if (index == current) 16.dp else 5.dp, 5.dp).clip(CircleShape)
                                .background(if (index == current) color else Paper.copy(alpha = .38f)))
                        }
                    }
                }
                Dock(state, byId, { openDrawer(false) }, activity::launch, { itemMenu = it.id }, { editor = true })
                Spacer(Modifier.height(8.dp))
            }
            AnimatedVisibility(drawer,enter=fadeIn()+slideInVertically { it/9 },
                exit=fadeOut()+slideOutVertically { it/9 }) {
                AppDrawer(apps,state,search,{drawer=false},activity::launch,onHold={appMenu=it.id})
            }
        }
        state.items.firstOrNull { it.id == folder }?.let { cell ->
            Panel(cell.name.ifEmpty { "Папка" }, { folder = null }) {
                AppTiles(cell.children.mapNotNull(byId::get), state, activity::launch,
                    onHold = { appMenu = it.id })
                Action("Добавить приложения") { folder=null;addToFolder = cell.id }
                Action("Настройки папки") { folder = null; itemMenu = cell.id }
            }
        }
        state.items.firstOrNull { it.id == itemMenu }?.let { cell ->
            Panel(cell.name.ifEmpty { byId[cell.target]?.label ?: if (cell.kind == "folder") "Папка" else "Элемент" },
                { itemMenu = null }) {
                Action("Перетаскивать") {
                    moveMode = true
                    if (cell.page < 0) activity.move(cell, current)
                    itemMenu = null
                }
                if (cell.kind == "app") {
                    if (BuildConfig.STAGE>=2 && byId.containsKey(cell.target)) Action("Оформление иконки") {
                        iconSettings=cell.target; itemMenu=null
                    }
                    if (cell.page != -1) Action("Перенести в док") { activity.move(cell, -1); itemMenu = null }
                    state.items.filter { it.kind == "folder" && cell.target !in it.children }.forEach { target ->
                        Action("В папку «${target.name}»") {
                            activity.update { list -> list.copy(items = list.items.filterNot { it.id == cell.id }
                                .map { if (it.id == target.id) it.copy(children = it.children + cell.target) else it }) }
                            itemMenu = null
                        }
                    }
                }
                if (cell.kind == "custom") {
                    Action("Редактировать слои") { designEdit=cell.id;template=null;builder=true;itemMenu=null }
                    Action("Дублировать виджет") {
                        val design=state.designs[cell.target]
                        if (design!=null) {
                            val id=java.util.UUID.randomUUID().toString()
                            if (activity.add(cell.copy(id=java.util.UUID.randomUUID().toString(),target=id),cell.page))
                                activity.update{it.copy(designs=it.designs+(id to design))}
                        }
                        itemMenu=null
                    }
                }
                if (cell.kind == "system" && activity.widgets.info(cell)==null)
                    Action("Привязать заново") { itemMenu=null;activity.widgets.rebind(cell) }
                if (cell.kind in listOf("system","custom","folder")) {
                    NumberSetting("Ширина (ячеек)",cell.w,1,state.columns) { activity.resize(cell,it,cell.h) }
                    NumberSetting("Высота (ячеек)",cell.h,1,state.rows) { activity.resize(cell,cell.w,it) }
                }
                if (cell.kind == "folder") {
                    Action("Переименовать") { rename = cell.id; itemMenu = null }
                    Action("Приложения папки") { addToFolder = cell.id; itemMenu = null }
                }
                repeat(state.pages) { i ->
                    if (cell.page != i) Action("На рабочий стол ${i+1}") {
                        activity.move(cell,i); page = i; itemMenu = null
                    }
                }
                Action("Убрать с экрана", Coral) {
                    activity.update { it.copy(items = it.items.filterNot { entry -> entry.id == cell.id },
                        designs=if(cell.kind=="custom") it.designs-cell.target else it.designs) }
                    itemMenu = null
                }
            }
        }
        byId[appMenu]?.let { app ->
            Panel(state.styles[app.id]?.label?.ifEmpty { app.label } ?: app.label, { appMenu = null }) {
                if (BuildConfig.STAGE>=2) Action("Оформление иконки") { iconSettings=app.id;appMenu=null }
                Action("Добавить на рабочий стол") {
                    if (activity.add(Cell(target = app.id),current)) { drawer = false; appMenu = null }
                }
                Action("Добавить в док") {
                    if (activity.add(Cell(target = app.id),-1)) { drawer = false; appMenu = null }
                }
            }
        }
        if (editor) Panel("Рабочий стол", { editor = false }) {
            Text("СТРАНИЦА ${current+1} ИЗ ${state.pages}", color = Muted, fontSize = 11.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Action("Перетаскивать элементы") { moveMode = true; editor = false }
            if (BuildConfig.STAGE>=2) {
                Action("Оформление и темы",color) { themes=true;editor=false }
                Action("Стиль всех иконок",color) { iconSettings="*";editor=false }
            }
            if (BuildConfig.STAGE>=3) {
                Action("Виджеты приложений",color) { picker=true;editor=false }
                Action("Конструктор виджетов",color) { builder=true;designEdit=null;template=null;editor=false }
                if (state.templates.isNotEmpty())
                    Action("Шаблоны виджетов",color) { templatePicker=true;editor=false }
            }
            Action("Добавить страницу") {
                if (state.pages < 20) {
                    activity.update { it.copy(pages = it.pages + 1) }
                    page = state.pages
                    editor = false
                }
            }
            if (state.pages > 1) Action("Удалить текущую страницу", Coral) { editor = false; deletePage = true }
            Action("Создать папку") {
                val cell = Cell(kind = "folder", name = "Папка")
                if (activity.add(cell,current)) { addToFolder = cell.id; editor = false }
            }
            NumberSetting("Столбцы",state.columns,3,8) { value -> activity.changeGrid(columns=value) }
            NumberSetting("Строки",state.rows,2,9) { value -> activity.changeGrid(rows=value) }
            if(BuildConfig.STAGE>=4) {
                Toggle("Свободное размещение",state.free) { activity.changeGrid(free=it) }
                if(state.free) Toggle("Привязывать к направляющим",state.snap) { value -> activity.update { it.copy(snap=value) } }
                Action("Жесты рабочего стола",color) {gestures=true;editor=false}
                Action("Резервная копия",color) {backup=true;editor=false}
            }
            NumberSetting("Отступы",state.padding,0,32) { value -> activity.update { it.copy(padding = value) } }
            NumberSetting("Размер иконок",state.icon,28,84) { value -> activity.update { it.copy(icon = value) } }
            NumberSetting("Размер подписей",state.label,8,18) { value -> activity.update { it.copy(label = value) } }
            Action("Настройки домашнего приложения") { activity.chooseHome(); editor = false }
        }
        if (gestures) GesturePanel(activity){gestures=false}
        if (backup) BackupPanel(activity){backup=false}
        if (picker) WidgetPicker(activity,current) { picker=false }
        if (templatePicker) Panel("Шаблоны виджетов",{templatePicker=false}) {
            state.templates.forEach { saved ->
                Action(saved.name) { template=saved;templatePicker=false;designEdit=null;builder=true }
            }
        }
        if (builder) {
            val cell=state.items.firstOrNull { it.id==designEdit }
            WidgetBuilder(activity,current,cell,cell?.let { state.designs[it.target] } ?: template) { builder=false }
        }
        if (themes) ThemesPanel(activity) { themes=false }
        if (iconSettings == "*") IconPanel(activity,null) { iconSettings=null }
        else byId[iconSettings]?.let { app -> IconPanel(activity,app) { iconSettings=null } }
        if (deletePage) AlertDialog(onDismissRequest = { deletePage = false },
            title = { Text("Удалить рабочий стол?") },
            text = { Text("С этой страницы будут убраны все ярлыки, папки и виджеты.") },
            confirmButton = { TextButton({
                activity.update { old ->
                    val removed=old.items.filter { it.page==current && it.kind=="custom" }.map { it.target }.toSet()
                    old.copy(pages=old.pages-1,items=old.items.filterNot { it.page==current }
                        .map { if(it.page>current) it.copy(page=it.page-1) else it },designs=old.designs-removed)
                }
                deletePage = false
            }) { Text("Удалить", color = Coral) } },
            dismissButton = { TextButton({ deletePage = false }) { Text("Отмена") } })
        state.items.firstOrNull { it.id == rename }?.let { cell ->
            var name by remember(cell.id) { mutableStateOf(cell.name) }
            AlertDialog(onDismissRequest = { rename = null }, title = { Text("Название папки") },
                text = { OutlinedTextField(name,{ name = it.take(50) },singleLine = true) },
                confirmButton = { TextButton({ activity.replace(cell.copy(name = name.trim().ifEmpty { "Папка" })); rename = null }) {
                    Text("Сохранить") } },
                dismissButton = { TextButton({ rename = null }) { Text("Отмена") } })
        }
        state.items.firstOrNull { it.id == addToFolder }?.let { cell ->
            var filter by remember { mutableStateOf("") }
            Panel("Приложения папки", { addToFolder = null }) {
                OutlinedTextField(filter,{filter=it},label={Text("Поиск приложений")},singleLine=true,
                    modifier=Modifier.fillMaxWidth())
                apps.filter { it.label.contains(filter,true) }.forEach { app ->
                    val checked = app.id in cell.children
                    Row(Modifier.fillMaxWidth().combinedClickable(onClick = {
                        activity.replace(cell.copy(children = if (checked) cell.children - app.id else cell.children + app.id))
                    }).padding(horizontal = 3.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(app,state.styles[app.id] ?: IconStyle(),32.dp,state.theme)
                        Text(app.label,Modifier.weight(1f).padding(start = 10.dp))
                        Checkbox(checked, onCheckedChange = null)
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(moving: Boolean, onEdit: () -> Unit) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while(true) { delay(1000); now = LocalDateTime.now() } }
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 2.dp, top = 14.dp,bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(now.format(DateTimeFormatter.ofPattern("HH:mm")), color = Paper, fontSize = 53.sp,
                letterSpacing = (-4).sp, lineHeight = 55.sp, fontWeight = FontWeight.Light)
            Text(now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")).replaceFirstChar { it.uppercase() },
                color = Muted, fontSize = 13.sp)
        }
        TextButton(onClick = onEdit, colors = ButtonDefaults.textButtonColors(containerColor = Night.copy(alpha = .65f)),
            modifier = Modifier.semantics { contentDescription = if (moving) "Завершить перетаскивание" else "Редактор рабочего стола" }) {
            Text(if (moving) "Готово" else "Настроить")
        }
    }
}

@Composable
private fun Desktop(activity: MainActivity,state: Layout, page: Int, apps: Map<String, AppEntry>, editing: Boolean,
    onOpen: (Cell) -> Unit, onMenu: (Cell) -> Unit, onEmpty: () -> Unit,
    onSwipe: (Float,Float) -> Unit, onDouble: () -> Unit,onMove: (Cell) -> Unit) {
    val latestSwipe by rememberUpdatedState(onSwipe)
    val latestEmpty by rememberUpdatedState(onEmpty)
    val latestDouble by rememberUpdatedState(onDouble)
    val swipe = Modifier.pointerInput(editing) {
        if (!editing) {
            var dx = 0f
            var dy = 0f
            detectDragGestures(onDragStart = { dx = 0f; dy = 0f }, onDragEnd = {
                if (abs(dx) + abs(dy) > 42.dp.toPx()) latestSwipe(dx,dy)
            }) { change, amount -> change.consume(); dx += amount.x; dy += amount.y }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = state.padding.dp).then(swipe)) {
        val width = maxWidth / state.columns
        val height = maxHeight / state.rows
        val density = androidx.compose.ui.platform.LocalDensity.current
        val widthPx = with(density) { width.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { height.toPx() }.coerceAtLeast(1f)
        Box(Modifier.matchParentSize().pointerInput(Unit) {
            detectTapGestures(onLongPress={latestEmpty()},onDoubleTap={latestDouble()})
        })
        if (editing && (!state.free || state.snap)) repeat(state.rows) { row ->
            repeat(state.columns) { col ->
                Box(Modifier.offset(width * col, height * row).size(width,height).padding(2.dp)
                    .border(1.dp, Paper.copy(alpha = .19f), RoundedCornerShape(12.dp)))
            }
        }
        state.items.filter { it.page == page }.forEach { cell -> key(cell.id) {
            val w = cell.w.coerceIn(1,state.columns)
            val h = cell.h.coerceIn(1,state.rows)
            val col = cell.column.coerceIn(0,state.columns-w)
            val row = cell.row.coerceIn(0,state.rows-h)
            val free=state.free
            val limitX=(state.columns-w).toFloat()
            val limitY=(state.rows-h).toFloat()
            val startX=if(free) (cell.x?.let{it*limitX} ?: col.toFloat()) else col.toFloat()
            val startY=if(free) (cell.y?.let{it*limitY} ?: row.toFloat()) else row.toFloat()
            var dx by remember { mutableFloatStateOf(0f) }
            var dy by remember { mutableFloatStateOf(0f) }
            val latestMove by rememberUpdatedState(onMove)
            val latestState by rememberUpdatedState(state)
            val drag = if (!editing) Modifier else Modifier.pointerInput(startX,startY,widthPx,heightPx,free,state.snap,cell) {
                detectDragGestures(onDragCancel = { dx=0f; dy=0f }, onDragEnd = {
                    val x=(startX+dx/widthPx).coerceIn(0f,limitX)
                    val y=(startY+dy/heightPx).coerceIn(0f,limitY)
                    val column=x.roundToInt()
                    val targetRow=y.roundToInt()
                    val occupied = latestState.items.any { other ->
                        val ox = other.column.coerceIn(0,state.columns-other.w.coerceIn(1,state.columns))
                        val oy = other.row.coerceIn(0,state.rows-other.h.coerceIn(1,state.rows))
                        other.page == page && other.id != cell.id && column < ox+other.w && column+w > ox &&
                            targetRow < oy+other.h && targetRow+h > oy
                    }
                    if (free) latestMove(cell.copy(column=column,row=targetRow,
                        x=if(limitX==0f) 0f else (if(state.snap) column.toFloat() else x)/limitX,
                        y=if(limitY==0f) 0f else (if(state.snap) targetRow.toFloat() else y)/limitY))
                    else if (!occupied) latestMove(cell.copy(column=column,row=targetRow,x=null,y=null))
                    else if(w==1 && h==1) {
                        val target=latestState.items.firstOrNull {
                            it.page==page && it.id!=cell.id && it.column==column && it.row==targetRow && it.w==1 && it.h==1
                        }
                        if(target!=null) activity.update { old -> old.copy(items=old.items.map {
                            when(it.id) {
                                target.id -> it.copy(column=col,row=row,x=null,y=null)
                                cell.id -> it.copy(column=column,row=targetRow,x=null,y=null)
                                else -> it
                            }
                        }) }
                    }
                    dx=0f; dy=0f
                }) { change, amount -> change.consume(); dx += amount.x; dy += amount.y }
            }
            Box(Modifier.offset {
                IntOffset((widthPx*(startX+dx/widthPx).coerceIn(0f,limitX)).roundToInt(),
                    (heightPx*(startY+dy/heightPx).coerceIn(0f,limitY)).roundToInt())
            }
                .size(width*w,height*h).then(drag), contentAlignment = Alignment.Center) {
                when(cell.kind) {
                    "system" -> HostedWidget(activity,cell,editing) { onMenu(cell) }
                    "custom" -> state.designs[cell.target]?.let { design ->
                        Box(Modifier.fillMaxSize().padding(3.dp)) {
                            WidgetDesign(design,state.theme,apps,Modifier.fillMaxSize(),
                                onLaunch=if(editing) null else activity::launch,onSettings={onMenu(cell)})
                            if(editing) Box(Modifier.fillMaxSize().background(Night.copy(alpha=.65f)),contentAlignment=Alignment.Center) {
                                TextButton({onMenu(cell)}) { Text("Настроить") }
                            }
                        }
                    }
                    else -> {
                        val span = if(cell.kind=="folder") minOf(w,h) else 1
                        val iconSize=minOf(width*w-6.dp,height*h-18.dp,state.icon.dp*span).coerceAtLeast(20.dp)
                        Tile(cell,apps,state,iconSize,onClick={if(editing) onMenu(cell) else onOpen(cell)},
                            onHold={onMenu(cell)})
                    }
                }
            }
        } }
    }
}

@Composable
private fun Tile(cell: Cell, apps: Map<String, AppEntry>, state: Layout, size: Dp,
    onClick: () -> Unit, onHold: () -> Unit, label: Boolean = true) {
    val app = apps[cell.target]
    val style = state.styles[cell.target] ?: IconStyle()
    val title = if (cell.kind == "folder") cell.name else style.label.ifEmpty { app?.label ?: "Недоступно" }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .semantics { contentDescription = title }.combinedClickable(onClick = onClick, onLongClick = onHold),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        if (cell.kind == "folder") {
            Column(Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(state.theme.folder.color()).padding(4.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                repeat(2) { row ->
                    Row(horizontalArrangement = Arrangement.Center) {
                        cell.children.drop(row*2).take(2).forEach {
                            Box(Modifier.padding(1.dp)) { AppIcon(apps[it],state.styles[it] ?: IconStyle(), size*.35f,state.theme) }
                        }
                    }
                }
                if (cell.children.isEmpty()) Text("···",color = Paper,fontSize = 19.sp)
            }
        } else AppIcon(app,style,size,state.theme)
        if (label) Text(title,Modifier.padding(top = 3.dp),color=Paper,fontFamily=font(state.theme.font),
            fontSize=state.label.sp,lineHeight=(state.label+2).sp,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

@Composable
private fun Dock(state: Layout, apps: Map<String,AppEntry>, onApps: () -> Unit, onLaunch: (String) -> Unit,
    onMenu: (Cell) -> Unit,onEmpty: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(72.dp).clip(CardShape)) {
        if (android.os.Build.VERSION.SDK_INT>=31 && state.theme.blur>0)
            Wallpaper(state.theme,Modifier.matchParentSize().blur(state.theme.blur.dp))
        Row(Modifier.fillMaxSize()
            .background(state.theme.surface.color().copy(alpha=state.theme.opacity/100f)).padding(horizontal = 8.dp),
            verticalAlignment=Alignment.CenterVertically) {
        repeat(5) { i ->
            BoxWithConstraints(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                state.items.firstOrNull { it.page == -1 && it.column == i }?.let { cell ->
                    Tile(cell,apps,state,minOf(maxWidth-4.dp,state.icon.dp,48.dp),
                        onClick={onLaunch(cell.target)},onHold={onMenu(cell)},label=false)
                } ?: Box(Modifier.size(44.dp).pointerInput(onEmpty) {
                    detectTapGestures(onLongPress={onEmpty()})
                })
            }
        }
        Box(Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)).background(state.theme.accent.color())
            .semantics { contentDescription = "Все приложения" }.combinedClickable(onClick=onApps),
            contentAlignment=Alignment.Center) {
            Text("⠿",color=Night,fontSize=28.sp,fontWeight=FontWeight.Bold)
        }
        }
    }
}

@Composable
private fun AppDrawer(apps: List<AppEntry>, state: Layout, autofocus: Boolean, onClose: () -> Unit,
    onLaunch: (String) -> Unit, onHold: (AppEntry) -> Unit) {
    var query by remember { mutableStateOf("") }
    val request = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(autofocus) { if (autofocus) { delay(150); request.requestFocus() } }
    val visible = remember(apps,state.styles,query) { apps.filter {
        it.label.contains(query.trim(),true) || state.styles[it.id]?.label?.contains(query.trim(),true) == true
    } }
    Column(Modifier.fillMaxSize().background(Night).safeDrawingPadding().imePadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("КАТАЛОГ · ${apps.size}",color=Muted,fontSize=11.sp,letterSpacing=2.sp)
                Text("Приложения",color=Paper,fontSize=33.sp,fontWeight=FontWeight.Light)
            }
            TextButton(onClose) { Text("Закрыть") }
        }
        Spacer(Modifier.height(12.dp))
        if (visible.isEmpty()) Text("Приложения не найдены",color=Muted)
        LazyVerticalGrid(GridCells.Adaptive(74.dp), Modifier.weight(1f), contentPadding = PaddingValues(vertical=13.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(visible,key={it.id}) { app ->
                Tile(Cell(id=app.id,target=app.id),mapOf(app.id to app),state,minOf(state.icon.dp,60.dp),
                    onClick={focusManager.clearFocus();onLaunch(app.id)},onHold={onHold(app)})
            }
        }
        OutlinedTextField(query,{query=it},Modifier.fillMaxWidth().focusRequester(request),singleLine=true,
            label={Text("Поиск приложений")},shape=RoundedCornerShape(20.dp),
            trailingIcon = { if (query.isNotEmpty()) TextButton({ query = "" }) { Text("×") } })
    }
}

@Composable
private fun AppTiles(apps: List<AppEntry>,state: Layout,onLaunch:(String)->Unit,onHold:(AppEntry)->Unit) {
    apps.chunked(3).forEach { group ->
        Row(Modifier.fillMaxWidth()) {
            group.forEach { app ->
                Box(Modifier.weight(1f).padding(7.dp)) {
                    Tile(Cell(id=app.id,target=app.id),mapOf(app.id to app),state,54.dp,
                        {onLaunch(app.id)},{onHold(app)})
                }
            }
            repeat(3-group.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Panel(title: String,onClose: () -> Unit,content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest=onClose,containerColor=Night,
        sheetState=rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())
            .padding(start=22.dp,end=22.dp,bottom=22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(title,Modifier.weight(1f),color=Paper,fontSize=25.sp,fontWeight=FontWeight.Light)
                TextButton(onClose) { Text("Готово") }
            }
            content()
        }
    }
}

@Composable
internal fun Action(label: String,color: Color = Paper,onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF232C47))
        .combinedClickable(onClick=onClick).padding(horizontal=14.dp,vertical=12.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f),color=color,fontSize=15.sp)
        Text("›",color=Muted,fontSize=18.sp)
    }
}

@Composable
internal fun NumberSetting(label: String,value: Int,min: Int,max: Int,onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f))
        TextButton({onChange((value-1).coerceAtLeast(min))},enabled=value>min,
            modifier=Modifier.semantics { contentDescription = "Уменьшить: $label" }) { Text("−") }
        Text(value.toString(),color=Paper)
        TextButton({onChange((value+1).coerceAtMost(max))},enabled=value<max,
            modifier=Modifier.semantics { contentDescription = "Увеличить: $label" }) { Text("+") }
    }
}
