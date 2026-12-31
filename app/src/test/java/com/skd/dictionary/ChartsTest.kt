package com.skd.dictionary

import com.skd.dictionary.utils.ChartPictures
import com.skd.dictionary.utils.ChartProgress
import com.skd.dictionary.utils.Charts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ChartsTest {

    @Test
    fun everyChartHasSixtyDifferentVectorPictures() {
        assertEquals(6, Charts.all.size)
        Charts.all.forEach { chart ->
            val pictures = ChartPictures.byChart.getValue(chart.key)
            assertEquals(chart.key, 60, pictures.map { it.name }.toSet().size)
            assertEquals(chart.key, 60, pictures.map { it.id }.toSet().size)
            assertEquals(chart.key, 60, pictures.map { it.drawing }.toSet().size)
            pictures.forEach {
                val file = File("src/main/res/drawable/chart_${it.id.replace('/', '_')}.xml")
                assertTrue(it.id, file.readText().contains("<vector"))
            }
        }
    }

    @Test
    fun theClassesShareNoPicture() {
        Charts.all.forEach { chart ->
            val classes = (0..2).map { Charts.pictures(chart, it) }
            assertEquals(listOf(10, 20, 30), classes.map { it.size })
            assertEquals(ChartPictures.byChart.getValue(chart.key), classes.flatten())
        }
    }

    @Test
    fun aListCountsOnlyItsOwnPictures() {
        val birds = Charts.pictures(Charts.all.first { it.key == "birds" }, 0)
        assertEquals(1, ChartProgress.count(birds, setOf(birds[0].id, "vehicles/car")))
    }
}
