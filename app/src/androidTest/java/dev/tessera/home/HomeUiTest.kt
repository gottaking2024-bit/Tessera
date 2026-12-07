package dev.tessera.home

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val ui = instrumentation.uiAutomation

    private fun start() {
        context.startActivity(Intent.makeMainActivity(ComponentName(context,MainActivity::class.java))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        assertTrue(foreground(context.packageName))
    }

    private fun find(vararg values: String, timeout: Long = 35_000): AccessibilityNodeInfo? {
        val deadline = SystemClock.uptimeMillis() + timeout
        do {
            val root = runCatching { ui.rootInActiveWindow }.getOrNull()
            val pending = ArrayDeque<AccessibilityNodeInfo>()
            if (root != null) pending.add(root)
            while (pending.isNotEmpty()) {
                val node = pending.removeFirst()
                if (values.any { node.text?.toString()==it || node.contentDescription?.toString()==it }) return node
                repeat(node.childCount){ index -> node.getChild(index)?.let(pending::addLast) }
            }
            SystemClock.sleep(200)
        } while (SystemClock.uptimeMillis()<deadline)
        return null
    }

    private fun click(vararg labels: String, long: Boolean=false) {
        var node = find(*labels)
        val action = if(long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK
        while(node!=null) {
            if(node.performAction(action)) { SystemClock.sleep(450); return }
            node=node.parent
        }
        throw AssertionError("Could not activate ${labels.toList()}")
    }

    private fun role() = context.getSystemService(android.app.role.RoleManager::class.java)
        .isRoleHeld(android.app.role.RoleManager.ROLE_HOME)

    private fun foreground(packageName: String): Boolean {
        val deadline=SystemClock.uptimeMillis()+120_000
        do {
            if(runCatching { ui.rootInActiveWindow?.packageName?.toString() }.getOrNull()==packageName) return true
            SystemClock.sleep(280)
        } while(SystemClock.uptimeMillis()<deadline)
        return false
    }

    @Test fun homeWorkflow() {
        start()
        chooseLauncherThroughSystemDialog()
        launchSettingsFromAppDrawer()
        addsDesktopPage()
        recolorsAllIconsAndOverridesOne()
        hostsClockWidgetFromInstalledProvider()
    }

    private fun chooseLauncherThroughSystemDialog() {
        if(!role()) {
            click("Сделать Tessera домашним экраном")
            click("Tessera")
            if(!role()) click("Set as default","Always","OK","Установить по умолчанию","Всегда")
        }
        assertTrue(role())
        ui.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME)
        assertTrue(foreground(context.packageName))
        android.util.Log.i("TesseraSmoke","HOME resolved to Tessera")
    }

    private fun launchSettingsFromAppDrawer() {
        click("Все приложения")
        click("Settings","Настройки")
        assertTrue(foreground("com.android.settings"))
        ui.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME)
        assertTrue(foreground(context.packageName))
        android.util.Log.i("TesseraSmoke","Settings started from the app drawer")
    }

    private fun addsDesktopPage() {
        val before=LayoutStore(context).read().pages
        click("Редактор рабочего стола","Настроить")
        click("Добавить страницу")
        assertEquals(before+1, LayoutStore(context).read().pages)
        android.util.Log.i("TesseraSmoke","Desktop page added")
    }

    private fun recolorsAllIconsAndOverridesOne() {
        click("Редактор рабочего стола","Настроить")
        click("Стиль всех иконок")
        click("Перекрасить")
        click("Сохранить")
        assertEquals("tint", LayoutStore(context).read().theme.icons.mode)
        click("Все приложения")
        click("Settings","Настройки",long=true)
        click("Оформление иконки")
        click("Цвет символа")
        click("#78DCC4")
        click("Применить")
        click("Сохранить")
        val config=LayoutStore(context).read()
        val key=config.styles.keys.first { it.startsWith("com.android.settings/") }
        assertEquals("#78DCC4",config.styles[key]?.ink)
        assertEquals("tint",config.theme.icons.mode)
        ui.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME)
        assertTrue(foreground(context.packageName))
        android.util.Log.i("TesseraSmoke","Global recolor and personal color override persisted")
    }

    private fun hostsClockWidgetFromInstalledProvider() {
        val manager=AppWidgetManager.getInstance(context)
        val provider=manager.installedProviders.firstOrNull {
            it.provider.packageName=="com.android.deskclock" && it.configure==null
        }
        assumeTrue("Requires a Clock widget from the AOSP image",provider!=null)
        val label=checkNotNull(provider).loadLabel(context.packageManager)
        click("Редактор рабочего стола","Настроить")
        click("Виджеты приложений")
        click(label)
        val deadline=SystemClock.uptimeMillis()+55_000
        do {
            find("Create","Allow","Создать","Разрешить",timeout=650)?.let { node ->
                node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            val found=LayoutStore(context).read().items.any {
                it.kind=="system" && manager.getAppWidgetInfo(it.hostId)?.provider==provider.provider
            }
            if(found) {
                android.util.Log.i("TesseraSmoke","Clock widget bound and stored")
                return
            }
            SystemClock.sleep(250)
        } while(SystemClock.uptimeMillis()<deadline)
        fail("The widget provider was not bound to a placed widget")
    }
}
