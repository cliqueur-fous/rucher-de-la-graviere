package fr.kurzawa.abeille.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import fr.kurzawa.abeille.Measure
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong

private val TICK_STEPS = listOf(0.1, 0.2, 0.5, 1.0, 2.0, 5.0, 10.0, 20.0, 50.0, 100.0)

/** Au-delà, un point par pesée surcharge la courbe : seul le dernier garde son marqueur. */
private const val MAX_MARKERS = 40

/**
 * Graduations rondes couvrant [min, max] en au plus [maxIntervals] intervalles.
 * Un poids constant reçoit une marge d'un demi-kilo de part et d'autre.
 */
internal fun niceTicks(min: Double, max: Double, maxIntervals: Int = 4): List<Double> {
    val low = if (max - min < 1e-9) min - 0.5 else min
    val high = if (max - min < 1e-9) max + 0.5 else max
    val step = TICK_STEPS.firstOrNull { ceil(high / it - 1e-9) - floor(low / it + 1e-9) <= maxIntervals }
        ?: TICK_STEPS.last()
    val first = floor(low / step + 1e-9).toLong()
    val last = ceil(high / step - 1e-9).toLong()
    // Arrondi au dixième : les multiples de 0,1 calculés en flottant traînent des 0,30000000000000004.
    return (first..last).map { (it * step * 10).roundToLong() / 10.0 }
}

/** Position horizontale de chaque pesée, proportionnelle au temps écoulé. */
internal fun timeToX(times: List<Long>, left: Float, right: Float): List<Float> {
    val start = times.first()
    val span = times.last() - start
    if (span <= 0L) return times.indices.map { left + (right - left) * it / (times.size - 1).coerceAtLeast(1) }
    return times.map { left + (right - left) * (it - start).toFloat() / span }
}

/** Position verticale d'un poids, entre la première et la dernière graduation. */
internal fun weightToY(weight: Double, low: Double, high: Double, top: Float, bottom: Float): Float =
    (bottom - (bottom - top) * ((weight - low) / (high - low))).toFloat()

/** Le point le plus proche du doigt, hauteur comprise : deux pesées de la même heure restent distinctes. */
internal fun nearestPoint(xs: List<Float>, ys: List<Float>, x: Float, y: Float): Int =
    xs.indices.minBy { (xs[it] - x) * (xs[it] - x) + (ys[it] - y) * (ys[it] - y) }

/**
 * Courbe du poids dans le temps. Toucher un point affiche sa pesée dans la ligne du haut, avec
 * « Supprimer » ; un glissé parcourt les dates. La liste sous la courbe sert de tableau.
 */
@Composable
fun WeightChart(history: List<Measure>, onDelete: (Measure) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val measures = remember(history) { history.filter { it.reading.weight != null } }
    val points = remember(measures) { measures.map { it.takenAt to it.reading.weight!! } }
    if (points.size < 2) {
        Text(
            if (points.isEmpty()) "Les pesées s'afficheront ici." else "La courbe s'affichera dès la deuxième pesée.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = modifier,
        )
        return
    }

    // Couleurs validées (contraste ≥ 3:1 sur la carte, dans la bande de luminosité de chaque mode).
    val lineColor = if (isSystemInDarkTheme()) Color(0xFFC08419) else Color(0xFFB87700)
    val surface = colors.surfaceContainerHigh
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var selected by remember(history) { mutableStateOf<Int?>(null) }

    val ticks = remember(points) { niceTicks(points.minOf { it.second }, points.maxOf { it.second }) }
    val tickDecimals = if (ticks.any { abs(it - Math.round(it)) > 1e-9 }) 1 else 0
    val tickLabels = remember(ticks) { ticks.map { formatValue(it, tickDecimals) } }
    val axisWidth = remember(tickLabels) {
        tickLabels.maxOf { measurer.measure(it, labelStyle).size.width } + with(density) { 8.dp.toPx() }
    }
    val edge = with(density) { 8.dp.toPx() }
    val dateHeight = with(density) { 20.dp.toPx() }
    fun nearestTo(finger: Offset, width: Float, height: Float): Int = nearestPoint(
        timeToX(points.map { it.first }, axisWidth, width - edge),
        points.map { weightToY(it.second, ticks.first(), ticks.last(), edge, height - dateHeight) },
        finger.x,
        finger.y,
    )
    fun nearestDate(x: Float, width: Float): Int {
        val xs = timeToX(points.map { it.first }, axisWidth, width - edge)
        return xs.indices.minBy { abs(xs[it] - x) }
    }

    val (shownAt, shownWeight) = points[selected ?: points.lastIndex]
    Column(modifier) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${formatValue(shownWeight, 1)} kg · ${formatShortDate(shownAt)} à ${formatHour(shownAt)}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            selected?.let {
                TextButton(colors = linkColors(), onClick = { onDelete(measures[it]) }) { Text("Supprimer") }
            }
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(180.dp)
                .pointerInput(points) {
                    detectTapGestures { selected = nearestTo(it, size.width.toFloat(), size.height.toFloat()) }
                }
                .pointerInput(points) {
                    detectHorizontalDragGestures { change, _ ->
                        selected = nearestDate(change.position.x, size.width.toFloat())
                    }
                }
                .semantics {
                    contentDescription = "Courbe du poids : ${formatValue(points.first().second, 1)} kg le " +
                        "${formatShortDate(points.first().first)}, ${formatValue(points.last().second, 1)} kg le " +
                        "${formatShortDate(points.last().first)}. Minimum ${formatValue(points.minOf { it.second }, 1)} kg, " +
                        "maximum ${formatValue(points.maxOf { it.second }, 1)} kg."
                },
        ) {
            val top = edge
            val bottom = size.height - dateHeight
            val left = axisWidth
            val right = size.width - edge
            fun y(weight: Double) = weightToY(weight, ticks.first(), ticks.last(), top, bottom)

            ticks.forEachIndexed { i, tick ->
                drawLine(colors.outlineVariant, Offset(left, y(tick)), Offset(right, y(tick)), strokeWidth = 1f)
                val label = measurer.measure(tickLabels[i], labelStyle)
                drawText(label, topLeft = Offset(0f, y(tick) - label.size.height / 2f))
            }

            val xs = timeToX(points.map { it.first }, left, right)
            val firstDate = measurer.measure(formatShortDate(points.first().first), labelStyle)
            drawText(firstDate, topLeft = Offset(left, bottom + with(density) { 4.dp.toPx() }))
            val lastDate = measurer.measure(formatShortDate(points.last().first), labelStyle)
            drawText(lastDate, topLeft = Offset(right - lastDate.size.width, bottom + with(density) { 4.dp.toPx() }))

            selected?.let { drawLine(colors.outline, Offset(xs[it], top), Offset(xs[it], bottom), strokeWidth = 1f) }

            val path = Path().apply {
                points.forEachIndexed { i, (_, weight) ->
                    if (i == 0) moveTo(xs[i], y(weight)) else lineTo(xs[i], y(weight))
                }
            }
            drawPath(
                path,
                lineColor,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )

            val ring = 2.dp.toPx()
            points.forEachIndexed { i, (_, weight) ->
                val isSelected = i == selected
                if (!isSelected && points.size > MAX_MARKERS && i != points.lastIndex) return@forEachIndexed
                val radius = (if (isSelected) 6.dp else 4.dp).toPx()
                drawCircle(surface, radius + ring, Offset(xs[i], y(weight)))
                drawCircle(lineColor, radius, Offset(xs[i], y(weight)))
            }
        }
    }
}
