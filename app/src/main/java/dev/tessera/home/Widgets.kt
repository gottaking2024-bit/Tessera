package dev.tessera.home

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.ceil
import kotlin.math.hypot

internal data class WidgetRequest(val id: Int,val provider: String,val page: Int,val existing: String)

internal class WidgetHost(private val activity: MainActivity) : AppWidgetHost(activity,1234) {
    override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo) =
        WidgetView(context)
}

internal class WidgetView(context: Context) : AppWidgetHostView(context) {
    var onHold: (() -> Unit)? = null
    private var startX = 0f
    private var startY = 0f
    private var held = false
    private val hold = Runnable { onHold?.let { held = true; it() } }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                held=false
                startX=event.x
                startY=event.y
                postDelayed(hold,ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> if (hypot(event.x-startX,event.y-startY) >
                ViewConfiguration.get(context).scaledTouchSlop) removeCallbacks(hold)
            MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL -> removeCallbacks(hold)
        }
        if (held) {
            val cancel = MotionEvent.obtain(event)
            cancel.action=MotionEvent.ACTION_CANCEL
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
            return true
        }
        return super.dispatchTouchEvent(event) || event.actionMasked==MotionEvent.ACTION_DOWN
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(hold)
        super.onDetachedFromWindow()
    }
}

internal class Widgets(private val activity: MainActivity) {
    val manager = AppWidgetManager.getInstance(activity)
    val host = WidgetHost(activity)
    private var request: WidgetRequest? = null
    private val bindResult = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (request != null) {
            if (result.resultCode == Activity.RESULT_OK) configure() else cancel()
        }
    }
    companion object { const val ConfigureCode = 4231 }

    fun configurationResult(result: Int) {
        if (request != null) {
            if (result == Activity.RESULT_OK) finish() else cancel()
        }
    }

    fun restore(state: Bundle?) {
        val data=state?.getBundle("widget") ?: return
        val id=data.getInt("id",-1)
        if(id>=0) request=WidgetRequest(id,data.getString("provider").orEmpty(),data.getInt("page"),data.getString("existing").orEmpty())
    }

    fun save(state: Bundle) {
        request?.let { value -> state.putBundle("widget",Bundle().apply {
            putInt("id",value.id);putString("provider",value.provider);putInt("page",value.page);putString("existing",value.existing)
        }) }
    }

    fun releaseUnplaced(layout: Layout) {
        val retained=layout.items.map { it.hostId }.toSet()+listOfNotNull(request?.id)
        runCatching { host.appWidgetIds }.getOrNull()?.filterNot { it in retained }?.forEach(::release)
    }

    fun providers(): List<AppWidgetProviderInfo> = manager.installedProviders.filter {
        it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0
    }.sortedBy { it.loadLabel(activity.packageManager) }

    fun info(cell: Cell): AppWidgetProviderInfo? = if(cell.hostId<0) null else manager.getAppWidgetInfo(cell.hostId)
    fun release(id: Int) { if (id >= 0) runCatching { host.deleteAppWidgetId(id) } }

    fun select(provider: AppWidgetProviderInfo,page: Int,existing: Cell? = null) {
        if (request != null) return
        val id=host.allocateAppWidgetId()
        request=WidgetRequest(id,provider.provider.flattenToString(),page,existing?.id.orEmpty())
        val allowed=runCatching { manager.bindAppWidgetIdIfAllowed(id,provider.profile,provider.provider,null) }
            .getOrDefault(false)
        if (allowed) configure()
        else runCatching {
            bindResult.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER,provider.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE,provider.profile))
        }.onFailure { cancel("Android не разрешил привязку виджета") }
    }

    private fun configure() {
        val current=request ?: return
        val widget=manager.getAppWidgetInfo(current.id)
        if (widget == null) {
            cancel("Виджет не привязан")
            return
        }
        val screen=widget.configure
        val optional=Build.VERSION.SDK_INT>=31 &&
            widget.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if(screen==null || optional) finish()
        else runCatching {
            host.startAppWidgetConfigureActivityForResult(activity,current.id,0,ConfigureCode,null)
        }.onFailure { cancel("Экран настройки виджета недоступен") }
    }

    private fun finish() {
        val current=request ?: return
        val widget=manager.getAppWidgetInfo(current.id)
        if (widget==null) { cancel("Виджет не привязан"); return }
        val old=activity.layout.items.firstOrNull { it.id==current.existing }
        val density=activity.resources.displayMetrics.density
        val columns=activity.layout.columns
        val rows=activity.layout.rows
        val desktopWidth=(activity.resources.displayMetrics.widthPixels/density - 32 - activity.layout.padding*2)
            .coerceAtLeast(160f)
        val desktopHeight=(activity.resources.displayMetrics.heightPixels/density - 260).coerceAtLeast(150f)
        val w=if(Build.VERSION.SDK_INT>=31 && widget.targetCellWidth>0) widget.targetCellWidth
            else ceil(widget.minWidth/(desktopWidth/columns)).toInt()
        val h=if(Build.VERSION.SDK_INT>=31 && widget.targetCellHeight>0) widget.targetCellHeight
            else ceil(widget.minHeight/(desktopHeight/rows)).toInt()
        val name = widget.loadLabel(activity.packageManager)
        request=null
        if(old != null) activity.replace(old.copy(hostId=current.id,name=name))
        else if (!activity.add(Cell(kind="system",target=current.provider,name=name,hostId=current.id,
                w=w.coerceIn(1,columns),h=h.coerceIn(1,rows)),current.page.coerceIn(0,activity.layout.pages-1)))
            release(current.id)
    }

    private fun cancel(message: String?=null) {
        request?.let { release(it.id) }
        request=null
        if(message!=null) activity.message(message)
    }

    fun rebind(cell: Cell) {
        val provider=ComponentName.unflattenFromString(cell.target)
        val match=providers().firstOrNull { it.provider==provider }
        if(match!=null) select(match,cell.page,cell) else activity.message("Сначала установите приложение виджета")
    }
}

@Composable
internal fun HostedWidget(activity: MainActivity,cell: Cell,editing: Boolean,onSettings: () -> Unit) {
    val info=activity.widgets.info(cell)
    val latest by rememberUpdatedState(onSettings)
    BoxWithConstraints(Modifier.fillMaxSize().padding(3.dp).clip(RoundedCornerShape(15.dp))) {
        if(info==null) {
            Column(Modifier.fillMaxSize().background(Night).padding(5.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                Text(cell.name,color=Paper,fontSize=13.sp,maxLines=1)
                TextButton({ if (editing) onSettings() else activity.widgets.rebind(cell) }) {
                    Text("Привязать заново",fontSize=11.sp)
                }
            }
        } else {
            val w=maxWidth.value.toInt().coerceAtLeast(1)
            val h=maxHeight.value.toInt().coerceAtLeast(1)
            key(cell.hostId) {
                AndroidView(factory = { context ->
                    activity.widgets.host.createView(context,cell.hostId,info) as WidgetView
                }, modifier=Modifier.fillMaxSize(), update={view -> view.onHold={latest()}})
                LaunchedEffect(cell.hostId,w,h) {
                    val options=Bundle().apply {
                        putInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,w)
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH,w)
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,h)
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,h)
                    }
                    runCatching { activity.widgets.manager.updateAppWidgetOptions(cell.hostId,options) }
                }
            }
            if(editing) Box(Modifier.fillMaxSize().background(Night.copy(alpha=.65f)),contentAlignment=Alignment.Center) {
                TextButton(onSettings) { Text("Настроить") }
            }
        }
    }
}

@Composable
internal fun WidgetPicker(activity: MainActivity,page: Int,close: () -> Unit) {
    val providers=remember { activity.widgets.providers() }
    Panel("Виджеты приложений",close) {
        if(providers.isEmpty()) Text("Установленные приложения не предлагают виджеты для домашнего экрана.",color=Muted)
        providers.forEach { info ->
            Action(info.loadLabel(activity.packageManager)) { close();activity.widgets.select(info,page) }
        }
    }
}

internal fun MainActivity.resize(cell: Cell, width: Int, height: Int): Boolean {
    val state=layout
    val info=widgets.info(cell)
    val screen=resources.displayMetrics
    val cellWidth=(screen.widthPixels/screen.density-32-state.padding*2)/state.columns
    val cellHeight=(screen.heightPixels/screen.density-260).coerceAtLeast(150f)/state.rows
    if(info!=null) {
        val horizontal=info.resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0
        val vertical=info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0
        if ((width!=cell.w && !horizontal) || (height!=cell.h && !vertical)) {
            message("Поставщик запрещает изменение размера по этой оси"); return false
        }
        val minWidth=info.minResizeWidth.takeIf { it>0 } ?: info.minWidth
        val minHeight=info.minResizeHeight.takeIf { it>0 } ?: info.minHeight
        val maxWidth=if(Build.VERSION.SDK_INT>=31) info.maxResizeWidth else 0
        val maxHeight=if(Build.VERSION.SDK_INT>=31) info.maxResizeHeight else 0
        if ((width<cell.w && width*cellWidth<minWidth) || (height<cell.h && height*cellHeight<minHeight) ||
            (width>cell.w && maxWidth>0 && width*cellWidth>maxWidth) ||
            (height>cell.h && maxHeight>0 && height*cellHeight>maxHeight)) {
            message("Размер выходит за пределы, заданные поставщиком"); return false
        }
    }
    val col=cell.column.coerceIn(0,state.columns-width)
    val row=cell.row.coerceIn(0,state.rows-height)
    val overlaps=state.items.any {
        val x=it.column.coerceIn(0,state.columns-it.w.coerceIn(1,state.columns))
        val y=it.row.coerceIn(0,state.rows-it.h.coerceIn(1,state.rows))
        it.id!=cell.id && it.page==cell.page && col<x+it.w && col+width>x && row<y+it.h && row+height>y
    }
    if(overlaps && !state.free) {message("Элементы перекрываются");return false}
    replace(cell.copy(w=width,h=height,column=col,row=row))
    return true
}
