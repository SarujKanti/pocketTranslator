package com.skd.dictionary.utils

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.skd.dictionary.R

/** One picture on a chart: its vector drawing, its name, and the [id] its star is kept under. */
data class ChartPicture(val id: String, val name: String, @DrawableRes val drawing: Int)

/** A classroom chart: pictures of one kind, with a colour of their own. */
data class Chart(
    val key: String,
    @StringRes val title: Int,
    @ColorRes val color: Int
)

/**
 * The charts behind the Charts card. Each has sixty pictures in [ChartPictures], easiest first:
 * a class sees its own part of them and none of the others'.
 */
object Charts {

    val all = listOf(
        Chart("fruits", R.string.chart_fruits, R.color.chart_fruits),
        Chart("vegetables", R.string.chart_vegetables, R.color.chart_vegetables),
        Chart("vehicles", R.string.chart_vehicles, R.color.chart_vehicles),
        Chart("animals", R.string.chart_animals, R.color.chart_animals),
        Chart("birds", R.string.chart_birds, R.color.chart_birds),
        Chart("professions", R.string.chart_professions, R.color.chart_professions)
    )

    /** How many pictures Nursery, LKG and UKG each have. */
    private val SHARES = listOf(10, 20, 30)

    /** The part of a chart's whole list that one class sees. */
    fun forClass(pictures: List<ChartPicture>, classIndex: Int): List<ChartPicture> =
        pictures.drop(SHARES.take(classIndex).sum()).take(SHARES[classIndex])

    /** A class's pictures on [chart]. */
    fun pictures(chart: Chart, classIndex: Int): List<ChartPicture> =
        forClass(ChartPictures.byChart.getValue(chart.key), classIndex)
}
