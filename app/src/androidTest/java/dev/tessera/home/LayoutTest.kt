package dev.tessera.home

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LayoutTest {
    @Test fun backupKeepsDesignsAndPersonalOverridesButDropsDeviceWidgetId() {
        val widget = Cell(kind="system",target="com.example/.Clock",hostId=17)
        val icon = IconStyle(mode="tint",ink="#ABCDEF",image="embedded")
        val layer = Layer(kind="Циферблат",seconds=true,alpha=72,font="С засечками")
        val theme = Theme(icons=IconStyle(mode="tint",end="#121212"),wallpaper="embedded")
        val layout = Layout(items=listOf(widget),theme=theme,themes=listOf(theme),
            styles=mapOf("my-app" to icon),designs=mapOf("my-clock" to Design(layers=listOf(layer))),
            free=true,snap=true,gestures=listOf("my-app","search","apps"))
        assertEquals(layout,decodeLayout(layout.encode()))
        assertEquals(layout.copy(items=listOf(widget.copy(hostId=-1))),decodeLayout(layout.encode(true),true))
    }

    @Test fun convertingFreePositionsAvoidsOverlap() {
        val first = Cell(id="a",x=.99f,y=.95f)
        val second = Cell(id="b",x=.98f,y=.96f)
        val result = checkNotNull(Layout(free=true,items=listOf(first,second)).regrid(3,3,false))
        assertEquals(2,result.items.size)
        assertFalse(result.free)
        assertEquals(2,result.items.map { Triple(it.page,it.column,it.row) }.toSet().size)
        assertEquals(2,result.items.first().column)
        assertEquals(2,result.items.first().row)
        assertNull(result.items.first().x)
    }

    @Test fun overfilledGridCreatesNewPageAndKeepsDock() {
        val dock = Cell(id="dock",page=-1,column=4)
        val cells = (0 until 8).map { Cell(id=it.toString(),column=it%4,row=it/4) }
        val result=checkNotNull(Layout(items=cells+dock).regrid(3,2,false))
        assertEquals(2,result.pages)
        assertEquals(dock,result.items.first())
        assertEquals(9,result.items.size)
        assertNull(Layout(items=listOf(Cell(w=4,h=2))).regrid(3,2,false))
    }

    @Test fun unknownBackupSchemaIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { decodeLayout("""{"schema":999}""",true) }
    }
}
