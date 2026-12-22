package org.berrymappemonde.harborspatial.spatial

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import java.time.LocalDate
import java.util.Locale
import org.berrymappemonde.harborspatial.R
import org.berrymappemonde.harborspatial.data.Bundle
import org.berrymappemonde.harborspatial.data.BundleParser
import org.berrymappemonde.harborspatial.domain.Evaluation
import org.berrymappemonde.harborspatial.domain.HarborEvaluator
import org.berrymappemonde.harborspatial.domain.ReviewNotes
import org.berrymappemonde.harborspatial.ui.theme.HText
import org.berrymappemonde.harborspatial.ui.theme.Harbor

internal data class Comparison(val date: String, val results: List<Evaluation>)

// Only the comparison advances in time. Never replace the chart's bundled evaluations.
internal fun comparePorts(bundle: Bundle, days: Int): Comparison {
    val date = LocalDate.parse(bundle.referenceDate).plusDays(days.toLong()).toString()
    return Comparison(date, bundle.escales.map {
        HarborEvaluator.evaluate(BundleParser.inputFromEscale(bundle, it).copy(referenceDate = date))
    })
}

@Composable
private fun ComparisonRow(label: String, values: List<String>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(sp(6))) {
        Column(Modifier.weight(1f)) { HText(label, Harbor.type.meta, Harbor.fg2) }
        values.forEach { value ->
            Column(Modifier.weight(1f)) { HText(value, Harbor.type.body, Harbor.fg) }
        }
    }
}

@Composable
internal fun PortComparison(
    bundle: Bundle, current: String, locale: Locale,
    notes: ReviewNotes, updateNotes: (ReviewNotes) -> Unit,
    close: () -> Unit, onSelect: (String) -> Unit,
) {
    var days by remember { mutableIntStateOf(0) }
    val comparison = remember(bundle, days) { comparePorts(bundle, days) }
    var planning by remember(current) { mutableStateOf(false) }
    if (planning) {
        ReviewPanel(
            bundle, bundle.escales.first { it.id == current }, locale,
            LocalDate.parse(comparison.date), notes, updateNotes,
        ) { planning = false }
        return
    }
    val other = bundle.escales.first { it.id != current }
    val na = stringResource(R.string.not_available)
    Column(
        Modifier.fillMaxSize().background(Harbor.panel, RoundedCornerShape(sp(10))).padding(horizontal = sp(12), vertical = sp(8)),
        verticalArrangement = Arrangement.spacedBy(sp(4)),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            HText(stringResource(R.string.compare_ports), Harbor.type.panelTitle, Harbor.fg)
            val dateLabel = if (days == 0) R.string.compare_reference_date else R.string.compare_simulated_date
            HText(stringResource(dateLabel, formatDate(comparison.date, locale)), Harbor.type.body, Harbor.text)
        }
        // Keep the same space for both states. Never take a row away from the table on a simulated date.
        HText(
            stringResource(if (days == 0) R.string.compare_prompt else R.string.compare_simulation),
            Harbor.type.meta, if (days == 0) Harbor.fg2 else Harbor.amber,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(sp(6))) {
            listOf(0, 90, 365).forEach { offset ->
                val selected = offset == days
                val color = if (selected) Harbor.abyss else Harbor.fg
                Button(
                    onClick = { days = offset },
                    modifier = Modifier.weight(1f).heightIn(min = sp(30)).spatialHoverEffect(),
                    colors = ButtonDefaults.buttonColors(containerColor = if (selected) Harbor.text else Harbor.raised, contentColor = color),
                ) {
                    HText(if (offset == 0) stringResource(R.string.compare_base) else stringResource(R.string.compare_days, offset), Harbor.type.body, color)
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().clipToBounds().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(sp(2))) {
            ComparisonRow(stringResource(R.string.compare_port), bundle.escales.map { it.name })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(sp(6))) {
                Column(Modifier.weight(1f)) { HText(stringResource(R.string.compare_record), Harbor.type.meta, Harbor.fg2) }
                comparison.results.forEach { result ->
                    Column(Modifier.weight(1f)) { HText(verdictLabel(result.verdict), Harbor.type.body, Harbor.statusFg(result.verdict)) }
                }
            }
            ComparisonRow(stringResource(R.string.metric_gap), comparison.results.map {
                it.gapKmDisplay?.let { gap -> stringResource(R.string.value_km, localizedGap(gap, locale)) } ?: na
            })
            ComparisonRow(stringResource(R.string.compare_zone), comparison.results.map {
                when (it.zoneMatch) { true -> stringResource(R.string.yes); false -> stringResource(R.string.no); null -> na }
            })
            ComparisonRow(stringResource(R.string.metric_source_age), comparison.results.map {
                it.ageDays?.takeIf { age -> age >= 0 }?.let { age -> stringResource(R.string.value_days, age) } ?: na
            })
        }
        HText(stringResource(R.string.compare_limits, bundle.thresholds.reviewAgeDays.toInt(), bundle.thresholds.blockAgeDays.toInt()), Harbor.type.meta, Harbor.fg2)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(sp(6))) {
            PanelAction(stringResource(R.string.compare_diagnosis), Modifier.weight(1f), close)
            PanelAction(stringResource(R.string.plan_open), Modifier.weight(1f)) { planning = true }
            PanelAction(stringResource(R.string.compare_view, other.name), Modifier.weight(1f)) { onSelect(other.id) }
        }
    }
}
