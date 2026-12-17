package org.berrymappemonde.harborspatial.spatial

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.util.Locale
import kotlin.math.max
import org.berrymappemonde.harborspatial.data.Escale
import org.berrymappemonde.harborspatial.ui.theme.HText
import org.berrymappemonde.harborspatial.ui.theme.Harbor

@Composable
internal fun LabMap(port: Escale, locale: Locale, t: (String) -> String) {
    val rows = remember(port) { listOfNotNull(port.primaryRecord) + port.hiddenRecords }
    if (rows.isEmpty()) {
        HText(t("missingrec"), Harbor.type.body, Harbor.fg)
        return
    }
    var selected by remember(port.id) { mutableIntStateOf(0) }
    val positions = remember(rows) { rows.map { relativePosition(port,it) } }
    val pos = positions[selected]
    val record = rows[selected]
    val color = Harbor.text
    val accent = Harbor.amber
    val neutral = Harbor.line
    val description = t("plane") + " · " + record.name
    Canvas(Modifier.fillMaxWidth().height(unit(90)).background(Harbor.abyss)
        .semantics { contentDescription = description }) {
        val centre = Offset(size.width/2,size.height/2)
        val maximum = max(0.05, positions.maxOf { it.distanceKm })
        val scale = (size.minDimension*0.41 / maximum).toFloat()
        drawLine(neutral, Offset(0f,centre.y), Offset(size.width,centre.y))
        drawLine(neutral, Offset(centre.x,0f), Offset(centre.x,size.height))
        positions.forEachIndexed { i, p ->
            val point = Offset(centre.x + p.eastKm.toFloat()*scale, centre.y - p.northKm.toFloat()*scale)
            drawLine(if (i==selected) accent else neutral, centre, point, 3f)
            val side = size.minDimension * 0.06f
            drawRect(if (i==selected) accent else color, point - Offset(side,side), Size(side*2,side*2), style=Stroke(width=3f))
        }
        drawCircle(color, size.minDimension*0.035f, centre)
    }
    HText("● " + t("stop") + "   □ " + t("displayed") + "   ↑ N", Harbor.type.meta, Harbor.fg2)
    LabButton("${selected+1}/${rows.size} · " + record.name + " · " + t("next")) {
        selected = (selected+1) % rows.size
    }
    fun metric(v: Double) = String.format(locale,"%.3f km",v)
    LabLine(t("displayed"), t(if (record == port.primaryRecord) "primary" else "hidden") + " · " + record.id)
    LabLine(t("separation"), metric(pos.distanceKm))
    LabLine(t("bearing"), pos.bearingDeg?.let { String.format(locale,"%.0f°",it) } ?: "—")
    LabLine(t("east"), metric(pos.eastKm))
    LabLine(t("north"), metric(pos.northKm))
    LabLine(t("zones"), "${port.stopZone?.mrgid ?: "—"} / ${record.mrgid}")
    val citations = remember(port) { sharedCitations(port) }
    LabLine(t("unique"), citations.size.toString())
    citations.filterValues { it > 1 }.forEach { (url, count) ->
        LabLine(t("sourcesoverlap") + " · " + count, url)
    }
}
