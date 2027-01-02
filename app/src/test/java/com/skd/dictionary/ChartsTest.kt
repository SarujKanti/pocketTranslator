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
    fun everyChartHasDifferentVectorPictures() {
        val sizes = mapOf("body_parts" to 24, "buildings" to 20)
        assertEquals(8, Charts.all.size)
        Charts.all.forEach { chart ->
            val pictures = ChartPictures.byChart.getValue(chart.key)
            val size = sizes[chart.key] ?: 60
            assertEquals(chart.key, size, pictures.map { it.name }.toSet().size)
            assertEquals(chart.key, size, pictures.map { it.id }.toSet().size)
            assertEquals(chart.key, size, pictures.map { it.drawing }.toSet().size)
            pictures.forEach {
                val file = File("src/main/res/drawable/chart_${it.id.replace('/', '_')}.xml")
                assertTrue(it.id, file.readText().contains("<vector"))
            }
        }
    }

    @Test
    fun theClassesShareNoPicture() {
        Charts.all.filter { it.onlyClass == null }.forEach { chart ->
            val classes = (0..2).map { Charts.pictures(chart, it) }
            assertEquals(listOf(10, 20, 30), classes.map { it.size })
            assertEquals(ChartPictures.byChart.getValue(chart.key), classes.flatten())
        }
    }

    @Test
    fun bodyPartsAndBuildingsAreForUkgAlone() {
        val extra = listOf("body_parts", "buildings")
        (0..1).forEach { classIndex ->
            assertTrue(Charts.chartsFor(classIndex).none { it.key in extra })
        }
        assertEquals(extra, Charts.chartsFor(2).map { it.key }.takeLast(2))
        Charts.all.filter { it.key in extra }.forEach { chart ->
            assertEquals(ChartPictures.byChart.getValue(chart.key), Charts.pictures(chart, 2))
            assertTrue(Charts.pictures(chart, 0).isEmpty())
        }
    }

    @Test
    fun aListCountsOnlyItsOwnPictures() {
        val birds = Charts.pictures(Charts.all.first { it.key == "birds" }, 0)
        assertEquals(1, ChartProgress.count(birds, setOf(birds[0].id, "vehicles/car")))
    }
}
