package dev.tessera.home

import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class AppEntry(val id: String, val label: String, val icon: Bitmap, val symbol: Bitmap)

class MainActivity : ComponentActivity() {
    private lateinit var store: LayoutStore
    internal lateinit var widgets: Widgets
        private set
    internal var layout by mutableStateOf(Layout())
        private set
    internal var apps by mutableStateOf(emptyList<AppEntry>())
        private set
    internal var home by mutableStateOf(false)
        private set
    internal var homeEvent by mutableIntStateOf(0)
        private set

    private val changes = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = loadApps()
    }
    private var lastAppsKey: List<Pair<String, Long>>? = null
    private var appLoad: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle=SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle=SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        window.isNavigationBarContrastEnforced=false
        widgets = Widgets(this).also { it.restore(savedInstanceState) }
        store = LayoutStore(this)
        layout = store.read()
        if (BuildConfig.STAGE>=3) widgets.releaseUnplaced(layout)
        ContextCompat.registerReceiver(this, changes, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }, ContextCompat.RECEIVER_EXPORTED)
        setContent { Tessera(this) }
    }

    override fun onStart() {
        super.onStart()
        if (BuildConfig.STAGE>=3) widgets.host.startListening()
    }

    override fun onStop() {
        if (BuildConfig.STAGE>=3) widgets.host.stopListening()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        widgets.save(outState)
        super.onSaveInstanceState(outState)
    }

    @Deprecated("Needed for the system AppWidgetHost configuration flow")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode==Widgets.ConfigureCode) widgets.configurationResult(resultCode)
    }

    override fun onResume() {
        super.onResume()
        home = getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
        loadApps()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homeEvent++
    }

    override fun onDestroy() {
        unregisterReceiver(changes)
        super.onDestroy()
    }

    internal fun chooseHome() {
        val role = getSystemService(RoleManager::class.java)
        val intent = if (role.isRoleAvailable(RoleManager.ROLE_HOME) && !role.isRoleHeld(RoleManager.ROLE_HOME)) {
            role.createRequestRoleIntent(RoleManager.ROLE_HOME)
        } else Intent(Settings.ACTION_HOME_SETTINGS)
        runCatching { startActivity(intent) }.onFailure { message("Откройте настройки домашних приложений Android") }
    }

    internal fun message(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    internal fun update(change: (Layout) -> Layout) {
        val previous=layout
        val updated=change(previous)
        layout=updated
        store.write(updated)
        val currentIds=updated.items.mapNotNull { it.hostId.takeIf { id -> id >= 0 } }.toSet()
        previous.items.map { it.hostId }.filter { it>=0 && it !in currentIds }.distinct().forEach(widgets::release)
    }

    internal fun launch(id: String) {
        val component = ComponentName.unflattenFromString(id)
        if (component == null || component.packageName == packageName) return
        runCatching {
            startActivity(Intent.makeMainActivity(component).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
        }
            .onFailure { message("Приложение недоступно") }
    }

    internal fun add(cell: Cell, page: Int): Boolean {
        var result = layout
        var target = page
        if (cell.w > result.columns || cell.h > result.rows) {
            message("Увеличьте сетку, чтобы добавить этот элемент")
            return false
        }
        var position = result.place(target, cell.w, cell.h)
        if (position == null && page >= 0 && result.pages < 20) {
            target = result.pages
            result = result.copy(pages = result.pages + 1)
            position = result.place(target, cell.w, cell.h)
        }
        if (position == null) {
            message("Свободных мест нет")
            return false
        }
        val added = cell.copy(page = target, column = position.first, row = position.second, x = null, y = null)
        update { result.copy(items = result.items + added) }
        return true
    }

    internal fun replace(cell: Cell) = update { state ->
        state.copy(items = state.items.map { if (it.id == cell.id) cell else it })
    }

    internal fun move(cell: Cell, page: Int) {
        val position = layout.place(page, cell.w, cell.h, cell.id)
        if (position == null) message("На этой странице нет места")
        else replace(cell.copy(page = page, column = position.first, row = position.second, x = null, y = null))
    }

    private fun loadApps() {
        appLoad?.cancel()
        val previous = lastAppsKey
        appLoad = lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val entries = packageManager.queryIntentActivities(launcher, 0)
                    .filter { it.activityInfo.packageName != packageName && it.activityInfo.exported }
                    .distinctBy { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
                val stamps = entries.map {
                    val name = it.activityInfo.packageName
                    val stamp = runCatching { packageManager.getPackageInfo(name, 0).lastUpdateTime }.getOrDefault(0)
                    ComponentName(name, it.activityInfo.name).flattenToString() to stamp
                }
                if (previous == stamps) return@withContext null
                val loaded = entries.zip(stamps).mapNotNull { (entry, stamp) ->
                    runCatching {
                        val drawable = entry.loadIcon(packageManager).mutate()
                        AppEntry(stamp.first, entry.loadLabel(packageManager).toString(), drawable.bitmap(), drawable.symbol())
                    }.getOrNull()
                }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
                stamps to loaded
            } ?: return@launch
            lastAppsKey = result.first
            apps = result.second
            initializeHome()
        }
    }

    private fun initializeHome() {
        if (!layout.initialized && apps.isNotEmpty()) {
            val dock = listOf("com.android.dialer", "com.android.messaging", "com.android.camera2",
                "com.android.chrome", "com.android.settings", "com.google.android.apps.messaging",
                "com.google.android.GoogleCamera").mapNotNull { pkg ->
                apps.firstOrNull { it.id.substringBefore('/') == pkg }
            }.distinctBy { it.id }.take(4)
            val desktop = apps.filterNot { it in dock }.take(4)
            update { state -> state.copy(initialized = true, items = desktop.mapIndexed { i, app ->
                Cell(target = app.id, column = i % state.columns, row = i / state.columns)
            } + dock.mapIndexed { i, app -> Cell(target = app.id, page = -1, column = i) }) }
        }
    }
}
