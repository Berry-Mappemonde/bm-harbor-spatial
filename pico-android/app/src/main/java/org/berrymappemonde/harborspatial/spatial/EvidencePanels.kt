package org.berrymappemonde.harborspatial.spatial

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import java.net.URI
import java.net.URLDecoder
import java.text.DecimalFormatSymbols
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.berrymappemonde.harborspatial.data.Bundle
import org.berrymappemonde.harborspatial.data.Escale
import org.berrymappemonde.harborspatial.data.Zone
import org.berrymappemonde.harborspatial.R
import org.berrymappemonde.harborspatial.domain.Evaluation
import org.berrymappemonde.harborspatial.domain.ReasonCode
import org.berrymappemonde.harborspatial.domain.ReviewNotes
import org.berrymappemonde.harborspatial.domain.Verdict
import org.berrymappemonde.harborspatial.ui.theme.HText
import org.berrymappemonde.harborspatial.ui.theme.Harbor
import org.berrymappemonde.harborspatial.ui.theme.HarborTokens.Dimensions

// One merged detail panel per port: same content and guards as the former left (sources) and right (diagnosis) panels
// (spatial-workbench-web/src/ui/panels.tsx), now with EN and FR strings from res/values and res/values-fr.

fun hostOf(url: String): String = runCatching { URI(url).host.removePrefix("www.") }.getOrDefault(url)

fun titleOf(url: String): String = runCatching {
    val leaf = URLDecoder.decode(URI(url).path, "UTF-8").split("/").lastOrNull { it.isNotEmpty() } ?: ""
    leaf.replace(Regex("[-_]+"), " ").replace(Regex("\\.\\w+$"), "").trim().replaceFirstChar { it.uppercase() }.ifEmpty { hostOf(url) }
}.getOrDefault(hostOf(url))

/** English keeps the UK style ("26 Aug 2026"); French follows the device locale ("26 août 2026"). */
fun panelLocale(language: String): Locale = if (language == "fr") Locale.FRANCE else Locale.UK

// The evaluator already rounded to tenths. Keep its canonical string for shared tests.
internal fun localizedGap(value: String, locale: Locale): String =
    value.replace('.', DecimalFormatSymbols.getInstance(locale).decimalSeparator)

@Composable
private fun profileLabel(id: String, fallback: String): String = when (id) {
    "illustrated_sailing_directions" -> stringResource(R.string.profile_directions)
    "pilot_sketch" -> stringResource(R.string.profile_sketch)
    "aerial_imagery" -> stringResource(R.string.profile_ortho)
    "historical_chart" -> stringResource(R.string.profile_historical)
    "oblique_aerial" -> stringResource(R.string.profile_oblique)
    else -> fallback
}

fun formatDate(iso: String, locale: Locale = Locale.UK): String = runCatching {
    val d = if (iso.length == 10) java.time.LocalDate.parse(iso) else OffsetDateTime.parse(iso).withOffsetSameInstant(ZoneOffset.UTC).toLocalDate()
    d.format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
}.getOrDefault(iso)


/** Localised badge text; the data code (Verdict.name) is never changed. */
@Composable
fun verdictLabel(v: Verdict): String = stringResource(
    when (v) {
        Verdict.READY -> R.string.verdict_ready
        Verdict.NEEDS_REVIEW -> R.string.verdict_needs_review
        Verdict.BLOCKED -> R.string.verdict_blocked
    },
)

@Composable
fun reasonLabel(r: ReasonCode): String = stringResource(
    when (r) {
        ReasonCode.ZONE_MISMATCH -> R.string.reason_zone_mismatch
        ReasonCode.GAP_OVER_LIMIT -> R.string.reason_gap_over_limit
        ReasonCode.SOURCE_EXPIRED -> R.string.reason_source_expired
        ReasonCode.NOT_VALIDATED -> R.string.reason_not_validated
        ReasonCode.GAP_REVIEW -> R.string.reason_gap_review
        ReasonCode.SOURCE_AGING -> R.string.reason_source_aging
        ReasonCode.NO_OFFICIAL_RECORD -> R.string.reason_no_official_record
        ReasonCode.SOURCE_DATE_INVALID -> R.string.reason_source_date_invalid
    },
)

/** Same thresholds / bands as the web workbench; only the wording is localised. */
@Composable
private fun bandText(value: Double?, review: Double, block: Double, unit: String): Pair<Verdict, String> = when {
    value == null || value < 0 -> Verdict.NEEDS_REVIEW to stringResource(R.string.band_date_invalid)
    value > block -> Verdict.BLOCKED to stringResource(R.string.band_over, block.toInt(), unit)
    value >= review -> Verdict.NEEDS_REVIEW to stringResource(R.string.band_range, review.toInt(), block.toInt(), unit)
    else -> Verdict.READY to stringResource(R.string.band_under, review.toInt(), unit)
}

/** Panel scale: sizes in dp below are written for scale 1 and multiplied by this token (type is scaled through the panel density). */
private val U: Float get() = Dimensions.Easel.PANEL_TEXT_SCALE
internal fun sp(v: Int): Dp = (v * U).dp

@Composable
fun VerdictChip(verdict: Verdict) {
    val c = Harbor.status(verdict)
    Row(Modifier.background(c.copy(alpha = 0.14f), RoundedCornerShape(50)).border(2.dp, c, RoundedCornerShape(50)).padding(horizontal = sp(12), vertical = sp(4))) {
        HText(verdictLabel(verdict), Harbor.type.title, Harbor.statusFg(verdict))
    }
}

@Composable
fun BeaconLabel(e: Escale, ev: Evaluation, onSelect: () -> Unit) {
    // Also selectable as a native Button; the beacon itself is selectable through its collision shape.
    Button(onClick = onSelect, colors = ButtonDefaults.buttonColors(containerColor = Harbor.abyss, contentColor = Harbor.text)) {
        HText("${e.name} · ${verdictLabel(ev.verdict)}", Harbor.type.title, Harbor.statusFg(ev.verdict))
    }
}

@Composable
fun ChartGuide(atOverview: Boolean, destination: String?) {
    val message = when {
        atOverview -> stringResource(R.string.guide_select)
        destination != null -> stringResource(R.string.guide_opening, destination)
        else -> stringResource(R.string.guide_returning)
    }
    Row(
        Modifier.widthIn(max = 1100.dp)
            .background(Harbor.abyss, RoundedCornerShape(24.dp))
            .border(2.dp, Harbor.text.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
            .padding(horizontal = 32.dp, vertical = 16.dp),
    ) {
        HText(message, Harbor.type.panelTitle.copy(size = 32f, lineHeight = 42f), Harbor.text)
    }
}

@Composable
fun GapLabel(ev: Evaluation) {
    val locale = panelLocale(LocalContext.current.resources.configuration.locales[0].language)
    Column(
        Modifier.background(Harbor.abyss, RoundedCornerShape(14.dp))
            .border(2.dp, Harbor.status(ev.verdict), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HText(stringResource(R.string.gap_caption), Harbor.type.meta, Harbor.text)
        HText(stringResource(R.string.value_km, localizedGap(ev.gapKmDisplay ?: "?", locale)), Harbor.type.panelTitle, Harbor.statusFg(ev.verdict))
    }
}

@Composable
fun BorderLabel(text: String) {
    Row(Modifier.background(Harbor.abyss, RoundedCornerShape(6.dp)).border(2.dp, Harbor.borderHighlight, RoundedCornerShape(6.dp)).padding(8.dp)) {
        HText(text.uppercase(), Harbor.type.meta, Harbor.borderHighlight)
    }
}

@Composable
private fun ZoneLine(label: String, zone: Zone?) {
    Row(horizontalArrangement = Arrangement.spacedBy(sp(10))) {
        HText(label, Harbor.type.meta, Harbor.fg3)
        HText(zone?.let { "${it.geoname} · ${it.sovereign} · MRGID ${it.mrgid}" + if (it.matchMethod == "nearest-boundary") " *" else "" } ?: stringResource(R.string.zone_unknown), Harbor.type.body, Harbor.fg)
    }
}

@Composable
private fun Metric(label: String, value: String, band: Pair<Verdict, String>) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(sp(12))) {
        HText(label, Harbor.type.meta, Harbor.fg3)
        HText(value, Harbor.type.title, Harbor.fg)
        HText("${verdictLabel(band.first)} · ${band.second}", Harbor.type.meta, Harbor.statusFg(band.first))
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Harbor.raised, RoundedCornerShape(sp(6))).padding(horizontal = sp(12), vertical = sp(8))) { content() }
}

/** Accordion header: a native Button with hover feedback, large enough to select from a distance. */
@Composable
private fun SectionHeader(title: String, open: Boolean, onToggle: () -> Unit) {
    Button(
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth().heightIn(min = sp(22)).spatialHoverEffect(),
        colors = ButtonDefaults.buttonColors(containerColor = Harbor.raised, contentColor = Harbor.fg),
    ) {
        HText((if (open) "▾  " else "▸  ") + title, Harbor.type.title, Harbor.fg)
    }
}

@Composable
private fun DiagnosisSection(e: Escale, ev: Evaluation, bundle: Bundle, locale: Locale) {
    val th = bundle.thresholds
    val km = stringResource(R.string.unit_km)
    val days = stringResource(R.string.unit_days)
    ev.gapKm?.let { Metric(stringResource(R.string.metric_gap), stringResource(R.string.value_km, localizedGap(ev.gapKmDisplay ?: "?", locale)), bandText(it, th.reviewGapKm, th.blockGapKm, km)) }
    if (e.primaryRecord != null) {
        Metric(
            stringResource(R.string.metric_source_age),
            ev.ageDays?.let { stringResource(R.string.value_days, it) } ?: stringResource(R.string.value_invalid),
            bandText(ev.ageDays?.toDouble(), th.reviewAgeDays, th.blockAgeDays, days),
        )
    }
    val zm = ev.zoneMatch
    HText(
        if (zm == null) stringResource(R.string.zone_unavailable) else stringResource(
            R.string.zone_match_line,
            stringResource(if (zm) R.string.yes else R.string.no),
            e.stopZone?.mrgid?.toString() ?: "?", if (zm) "=" else "≠", e.primaryRecord?.mrgid?.toString() ?: "?",
        ),
        Harbor.type.body, when (zm) {
            true -> Harbor.statusFg(Verdict.READY)
            false -> Harbor.statusFg(Verdict.BLOCKED)
            null -> Harbor.fg2
        },
    )
    if (ev.reasons.isEmpty()) HText(stringResource(R.string.no_reasons), Harbor.type.body, Harbor.fg2)
    ev.reasons.forEach { HText("• " + reasonLabel(it), Harbor.type.body, Harbor.fg) }
    bundle.navimapProfiles.profiles[e.uncertaintyProfile.id]?.let { p ->
        Card {
            HText(stringResource(R.string.navimap_header, profileLabel(e.uncertaintyProfile.id, p.label)), Harbor.type.meta, Harbor.fg3)
            HText(stringResource(R.string.navimap_sigma, p.sigmaXyM.typical.toInt(), p.sigmaXyM.min.toInt(), p.sigmaXyM.max.toInt(), p.s57.catzoc.toString(), p.s57.quapos.toString()), Harbor.type.body, Harbor.fg)
            HText(stringResource(R.string.navimap_demo_note), Harbor.type.meta, Harbor.fg3)
        }
    }
}

@Composable
private fun ClearanceSection(e: Escale, locale: Locale) {
    val rec = e.primaryRecord
    if (rec == null) {
        HText(stringResource(R.string.clearance_no_record), Harbor.type.body, Harbor.fg2)
    } else {
        HText(stringResource(R.string.clearance_port_of_entry, listOfNotNull(rec.name, rec.zoneName).joinToString(", ")), Harbor.type.body, Harbor.fg2)
        HText(stringResource(R.string.clearance_last_checked, formatDate(rec.extractedAt, locale)), Harbor.type.meta, Harbor.fg3)
        val urls = rec.sourceUrls.filter { it.startsWith("http://") || it.startsWith("https://") }
        if (urls.isNotEmpty()) {
            HText(stringResource(R.string.clearance_sources), Harbor.type.meta, Harbor.fg3)
            urls.forEach { url ->
                Card {
                    HText(titleOf(url), Harbor.type.body, Harbor.fg)
                    HText(hostOf(url), Harbor.type.meta, Harbor.fg3) // shown as text, never fetched
                }
            }
        }
    }
    HText(stringResource(R.string.eez_attribution), Harbor.type.meta, Harbor.fg3)
    ZoneLine(stringResource(R.string.zone_record), rec?.zone)
    ZoneLine(stringResource(R.string.zone_stop), e.stopZone)
    if (e.stopZone?.matchMethod == "nearest-boundary") {
        HText(stringResource(R.string.zone_nearest_boundary_note), Harbor.type.meta, Harbor.fg3)
    }
    if (e.hiddenRecords.isNotEmpty()) {
        val n = e.hiddenRecords.size
        val reasons = e.hiddenRecords.mapNotNull { it.hiddenReason }.distinct().joinToString(", ")
        HText(pluralStringResource(R.plurals.hidden_records, n, n, reasons), Harbor.type.meta, Harbor.fg3)
    }
}

/**
 * The single detail panel of a port. Top: port name + status badge (+ reference date). Middle: two accordion sections, key diagnosis
 * (open by default) then official sources and clearance (one tap to open); a vertical scroll is the fallback if a section is longer
 * than the panel. The comparison replaces this content inside the same spatial attachment.
 */
@Composable
internal fun DetailPanel(
    e: Escale, ev: Evaluation, bundle: Bundle,
    notes: ReviewNotes, updateNotes: (ReviewNotes) -> Unit,
    onSelect: (String) -> Unit, onBack: () -> Unit,
) {
    val language = LocalContext.current.resources.configuration.locales[0].language
    val locale = panelLocale(language)
    var open by remember(e.id) { mutableIntStateOf(0) } // 0 = diagnosis, 1 = clearance, -1 = both closed
    var comparing by remember(e.id) { mutableStateOf(false) }
    if (comparing) {
        PortComparison(bundle, e.id, locale, notes, updateNotes, close = { comparing = false }, onSelect = onSelect)
        return
    }
    Column(
        Modifier.fillMaxSize()
            .background(Harbor.panel, RoundedCornerShape(sp(10)))
            .border(2.dp, Harbor.line, RoundedCornerShape(sp(10)))
            .padding(horizontal = sp(14), vertical = sp(10)),
        verticalArrangement = Arrangement.spacedBy(sp(8)),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                HText(e.name, Harbor.type.panelTitle, Harbor.fg)
                HText(stringResource(R.string.panel_reference_date, formatDate(bundle.referenceDate, locale)), Harbor.type.meta, Harbor.fg3)
            }
            Spacer(Modifier.width(sp(10)))
            VerdictChip(ev.verdict)
        }
        val scroll = rememberScrollState()
        Column(
            Modifier.weight(1f).fillMaxWidth().clipToBounds()
                .drawWithContent { // thin scrollbar, only when the open section is longer than the panel
                    drawContent()
                    val max = scroll.maxValue
                    if (max > 0) {
                        val h = size.height
                        val barH = h * h / (h + max)
                        drawRoundRect(Color(0xCCFFFFFF), Offset(size.width - 8.dp.toPx(), (h - barH) * scroll.value / max), Size(6.dp.toPx(), barH), CornerRadius(3.dp.toPx()))
                    }
                }
                .verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(sp(8)),
        ) {
            SectionHeader(stringResource(R.string.section_diagnosis), open == 0) { open = if (open == 0) -1 else 0 }
            if (open == 0) DiagnosisSection(e, ev, bundle, locale)
            SectionHeader(stringResource(R.string.section_clearance), open == 1) { open = if (open == 1) -1 else 1 }
            if (open == 1) ClearanceSection(e, locale)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(sp(6))) {
            PanelAction(stringResource(R.string.back_to_overview), Modifier.weight(1f), onBack)
            PanelAction(stringResource(R.string.compare_ports), Modifier.weight(1f)) { comparing = true }
        }
    }
}

@Composable
internal fun PanelAction(label: String, modifier: Modifier, action: () -> Unit) {
    Button(
        onClick = action,
        modifier = modifier.heightIn(min = sp(30)).spatialHoverEffect(),
        colors = ButtonDefaults.buttonColors(containerColor = Harbor.raised, contentColor = Harbor.fg),
    ) { HText(label, Harbor.type.body, Harbor.fg) }
}
