package com.skd.dictionary.utils

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.skd.dictionary.R

/** One picture on a chart: its vector drawing, its name, and the [id] its star is kept under. */
data class ChartPicture(val id: String, val name: String, @DrawableRes val drawing: Int)

/**
 * A classroom chart: pictures of one kind, with a colour of their own. One with an [onlyClass] is
 * shown to that class alone, which sees all of it.
 */
data class Chart(
    val key: String,
    @StringRes val title: Int,
    @ColorRes val color: Int,
    val onlyClass: Int? = null
)

/**
 * The charts behind the Charts card. The six every class has hold sixty pictures each in
 * [ChartPictures], easiest first: a class sees its own part of them and none of the others'.
 */
object Charts {

    private const val UKG = 2

    val all = listOf(
        Chart("fruits", R.string.chart_fruits, R.color.chart_fruits),
        Chart("vegetables", R.string.chart_vegetables, R.color.chart_vegetables),
        Chart("vehicles", R.string.chart_vehicles, R.color.chart_vehicles),
        Chart("animals", R.string.chart_animals, R.color.chart_animals),
        Chart("birds", R.string.chart_birds, R.color.chart_birds),
        Chart("professions", R.string.chart_professions, R.color.chart_professions),
        Chart("body_parts", R.string.chart_body_parts, R.color.chart_body_parts, onlyClass = UKG),
        Chart("buildings", R.string.chart_buildings, R.color.chart_buildings, onlyClass = UKG)
    )

    /** The charts one class has. */
    fun chartsFor(classIndex: Int): List<Chart> = all.filter { it.onlyClass == null || it.onlyClass == classIndex }

    /** How many pictures Nursery, LKG and UKG each have. */
    private val SHARES = listOf(10, 20, 30)

    /** The part of a chart's whole list that one class sees. */
    fun forClass(pictures: List<ChartPicture>, classIndex: Int): List<ChartPicture> =
        pictures.drop(SHARES.take(classIndex).sum()).take(SHARES[classIndex])

    /** A class's pictures on [chart]. */
    fun pictures(chart: Chart, classIndex: Int): List<ChartPicture> {
        val whole = ChartPictures.byChart.getValue(chart.key)
        return when (chart.onlyClass) {
            null -> forClass(whole, classIndex)
            classIndex -> whole
            else -> emptyList()
        }
    }
}
