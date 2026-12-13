package eu.kanade.tachiyomi.util.view

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File

/** The drawables' corners (values/sumi_shapes.xml) and the code's ([InkShapes]) are the same. */
class InkShapesTest {

    private fun dimens(): Map<String, Float> {
        val file = listOf("src/main/res/values/sumi_shapes.xml", "app/src/main/res/values/sumi_shapes.xml")
            .map(::File).first { it.exists() }
        return Regex("""<dimen name="(\w+)">([\d.]+)dp</dimen>""").findAll(file.readText())
            .associate { it.groupValues[1] to it.groupValues[2].toFloat() }
    }

    @Test
    fun `drawable radii match the code`() {
        val d = dimens()
        assertEquals(InkShapes.BAR_DP, d["sumi_radius_bar"])
        assertEquals(InkShapes.BAR_SHEET_DP, d["sumi_radius_bar_sheet"])
        assertEquals(InkShapes.SHEET_DP, d["sumi_radius_sheet"])
        assertEquals(InkShapes.DIALOG_DP, d["sumi_radius_dialog"])
        assertEquals(InkShapes.MENU_DP, d["sumi_radius_menu"])
    }
}
