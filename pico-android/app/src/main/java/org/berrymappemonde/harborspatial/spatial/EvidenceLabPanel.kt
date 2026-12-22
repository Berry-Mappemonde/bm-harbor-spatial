package org.berrymappemonde.harborspatial.spatial

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import java.util.Locale
import kotlinx.serialization.json.Json
import org.berrymappemonde.harborspatial.data.Bundle
import org.berrymappemonde.harborspatial.data.Escale
import org.berrymappemonde.harborspatial.domain.Verdict
import org.berrymappemonde.harborspatial.ui.theme.HText
import org.berrymappemonde.harborspatial.ui.theme.Harbor
import org.berrymappemonde.harborspatial.ui.theme.HarborTokens
import org.berrymappemonde.harborspatial.R

internal fun unit(value: Int) = (value * HarborTokens.Dimensions.Easel.PANEL_TEXT_SCALE).dp
private enum class LabPage { HOME, RECORDS, CASES, PREDICT, RESULT, EDIT, HISTORY, PINS, DIFFERENCE, MAP, ASSESSMENT }

@Composable
internal fun LabButton(label: String, modifier: Modifier = Modifier.fillMaxWidth(), action: () -> Unit) {
    Button(
        onClick = action,
        modifier = modifier.heightIn(min = unit(28)).spatialHoverEffect(),
        colors = ButtonDefaults.buttonColors(containerColor = Harbor.raised, contentColor = Harbor.fg),
    ) { HText(label, Harbor.type.body, Harbor.fg) }
}

@Composable
internal fun LabLine(label: String, value: String) {
    Column(Modifier.fillMaxWidth().background(Harbor.raised, RoundedCornerShape(unit(5))).padding(unit(6))) {
        HText(label, Harbor.type.meta, Harbor.text)
        HText(value, Harbor.type.body, Harbor.fg)
    }
}

private data class LabAssets(val cases: List<LabCase>, val words: Map<String, LabText>)

@Composable
internal fun EvidenceLabPanel(bundle: Bundle, port: Escale, locale: Locale, close: () -> Unit) {
    val context = LocalContext.current
    val assets = remember(context) {
        runCatching {
            val cases = Json.decodeFromString<List<LabCase>>(
                context.assets.open("cases.json").bufferedReader().use { it.readText() },
            )
            val words = Json.decodeFromString<Map<String, LabText>>(
                context.assets.open("words.json").bufferedReader().use { it.readText() },
            )
            LabAssets(cases, words)
        }.getOrNull()
    }
    if (assets == null) {
        Column(
            Modifier.fillMaxSize().background(Harbor.panel, RoundedCornerShape(unit(10))).padding(unit(10)),
            verticalArrangement = Arrangement.spacedBy(unit(5)),
        ) {
            HText(stringResource(R.string.lab_assets_unavailable), Harbor.type.body, Harbor.amber)
            LabButton(stringResource(R.string.back_to_overview), action = close)
        }
        return
    }
    val cases = assets.cases
    val words = assets.words
    val t: (String) -> String = { key -> words[key]?.local(locale) ?: key }
    val prefs = remember { context.getSharedPreferences("harbor-evidence-lab-v1", Context.MODE_PRIVATE) }
    val prefix = "${bundle.bundleVersion}/${bundle.referenceDate}/${port.id}/"
    var revision by remember { mutableIntStateOf(0) }
    val shelf = remember(prefix) { LabShelf(prefs,prefix + "pins") }
    val pins = remember(revision, prefix) { shelf.read() }
    var first by remember { mutableIntStateOf(0) }
    var second by remember { mutableIntStateOf(1) }
    var pinMessage by remember { mutableStateOf("") }
    fun count(id: String, field: String): Int = prefs.getInt(prefix + id + "/" + field, 0)
    var page by remember(port.id) { mutableStateOf(LabPage.HOME) }
    var group by remember { mutableStateOf("all") }
    var practiceMisses by remember { mutableStateOf(false) }
    var idx by remember { mutableIntStateOf(0) }
    var recordIndex by remember { mutableIntStateOf(0) }
    var changes by remember { mutableStateOf(LabChanges()) }
    var caseId by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<Verdict?>(null) }
    var confirming by remember { mutableStateOf(false) }
    val filtered = remember(group, practiceMisses, revision) {
        cases.filter {
            (group == "all" || it.group == group) &&
                (!practiceMisses || prefs.getBoolean(prefix + it.id + "/miss", false))
        }
    }
    val item = filtered.getOrNull(idx.coerceIn(0, maxOf(0, filtered.lastIndex)))
    val current = cases.find { it.id == caseId }
    val lab = remember(bundle, port, changes) { experiment(bundle, port, changes) }
    val records = listOf(port.primaryRecord) + port.hiddenRecords
    val record = records[recordIndex]
    val title = when (page) {
        LabPage.HOME -> "launch"
        LabPage.RECORDS -> "inspect"
        LabPage.CASES -> "guided"
        LabPage.PREDICT -> "predict"
        LabPage.RESULT -> "result"
        LabPage.EDIT -> "sandbox"
        LabPage.HISTORY -> "history"
        LabPage.PINS -> "pins"
        LabPage.DIFFERENCE -> "diff"
        LabPage.MAP -> "plane"
        LabPage.ASSESSMENT -> "assessment"
    }
    fun back() {
        page = when (page) {
            LabPage.HOME -> { close(); return }
            LabPage.PREDICT -> LabPage.CASES
            LabPage.RESULT -> if (caseId.isEmpty()) LabPage.EDIT else LabPage.CASES
            LabPage.DIFFERENCE -> LabPage.PINS
            else -> LabPage.HOME
        }
        confirming = false
    }
    fun start(item: LabCase) {
        changes = item.changes
        caseId = item.id
        answer = null
        page = LabPage.PREDICT
    }
    Column(
        Modifier.fillMaxSize().background(Harbor.panel, RoundedCornerShape(unit(10))).padding(unit(10)),
        verticalArrangement = Arrangement.spacedBy(unit(5)),
    ) {
        HText(port.name + " · " + t(title), Harbor.type.title, Harbor.text)
        key(page, idx, recordIndex) {
            Column(
                Modifier.weight(1f).fillMaxWidth().clipToBounds().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(unit(5)),
            ) {
                when (page) {
                    LabPage.HOME -> {
                        LabLine(t("chart"), verdictLabel(lab.chart.verdict))
                        LabButton(t("inspect")) { page = LabPage.RECORDS }
                        LabButton(t("guided")) { practiceMisses = false; page = LabPage.CASES }
                        LabButton(t("sandbox")) {
                            caseId = ""; changes = LabChanges(); answer = null; page = LabPage.EDIT
                        }
                        LabButton(t("history")) { page = LabPage.HISTORY }
                        LabButton(t("plane")) { page = LabPage.MAP }
                        LabButton(t("pins") + " · " + pins.size) { page = LabPage.PINS }
                        LabButton(t("assessment")) { page = LabPage.ASSESSMENT }
                    }
                    LabPage.RECORDS -> {
                        HText("${recordIndex + 1}/${records.size} · " + t(if (recordIndex == 0) "primary" else "hidden"), Harbor.type.title, Harbor.fg)
                        if (records.size > 1) LabButton(t("next")) { recordIndex = (recordIndex + 1) % records.size }
                        if (record == null) {
                            HText(t("missingrec"), Harbor.type.body, Harbor.amber)
                        } else {
                            LabLine(record.name, record.id)
                            LabLine(t("validation"), t(if (record.validated) "yes" else "no"))
                            LabLine(t("zone"), record.zone?.geoname.orEmpty() + " · MRGID " + record.mrgid)
                            LabLine(t("coordinates"), String.format(locale, "%.5f / %.5f", record.lon, record.lat))
                            LabLine(t("extracted"), formatDate(record.extractedAt, locale))
                            record.hiddenReason?.let { LabLine(t("reason"), it) }
                            record.sourceUrls.distinct().forEach { LabLine(hostOf(it), it) }
                            val marker = prefix + "seen/" + record.id
                            val seen = remember(marker,revision) { prefs.getBoolean(marker,false) }
                            LabButton(t(if (seen) "unmark" else "mark")) {
                                prefs.edit().putBoolean(marker,!seen).apply(); revision++
                            }
                        }
                    }
                    LabPage.CASES -> {
                        val groups = listOf("all") + cases.map { it.group }.distinct()
                        LabButton(t("filter") + " · " + t(group)) {
                            group = groups[(groups.indexOf(group)+1) % groups.size]; idx = 0
                        }
                        if (item == null) HText(t("nomiss"), Harbor.type.body, Harbor.fg)
                        else {
                            HText("${idx.coerceAtMost(filtered.lastIndex)+1}/${filtered.size} · " + item.title.local(locale), Harbor.type.title, Harbor.fg)
                            HText(item.brief.local(locale), Harbor.type.body, Harbor.fg2)
                            LabButton(t("try")) { start(item) }
                            Row(horizontalArrangement = Arrangement.spacedBy(unit(4))) {
                                LabButton(t("previous"), Modifier.weight(1f)) { idx = Math.floorMod(idx-1,filtered.size) }
                                LabButton(t("next"), Modifier.weight(1f)) { idx = (idx+1)%filtered.size }
                            }
                        }
                    }
                    LabPage.PREDICT -> {
                        HText(current?.brief?.local(locale).orEmpty(), Harbor.type.body, Harbor.fg)
                        Verdict.entries.forEach { choice ->
                            LabButton(verdictLabel(choice)) {
                                answer = choice
                                val correct = choice == lab.result.verdict
                                val edit = prefs.edit().putInt(prefix + caseId + "/tries", count(caseId,"tries")+1)
                                    .putBoolean(prefix + caseId + "/miss", !correct)
                                if (correct) edit.putInt(prefix + caseId + "/wins", count(caseId,"wins")+1)
                                edit.apply(); revision++; page = LabPage.RESULT
                            }
                        }
                    }
                    LabPage.EDIT -> {
                        HText(t("tip"), Harbor.type.meta, Harbor.fg2)
                        labOptions.keys.forEach { field ->
                            LabButton(t(field) + " · " + t(changes.option(field))) { changes = changes.cycle(field) }
                        }
                        LabButton(t("reveal")) { page = LabPage.RESULT }
                        LabButton(t("reset")) { changes = LabChanges() }
                    }
                    LabPage.RESULT -> {
                        HText(t("exercisenotstatus"), Harbor.type.meta, Harbor.fg2)
                        answer?.let {
                            HText(t(if (it == lab.result.verdict) "correct" else "miss"), Harbor.type.body, Harbor.text)
                            LabLine(t("your"), verdictLabel(it))
                        }
                        LabLine(t("chart"), verdictLabel(lab.chart.verdict))
                        LabLine(t("model"), verdictLabel(lab.result.verdict))
                        listOf("added" to lab.added, "cleared" to lab.cleared, "retained" to lab.retained).forEach { (key, reasons) ->
                            HText(t(key), Harbor.type.meta, Harbor.text)
                            if (reasons.isEmpty()) HText(t("empty"), Harbor.type.body, Harbor.fg2)
                            reasons.forEach { HText(reasonLabel(it), Harbor.type.body, Harbor.fg) }
                        }
                        val ev = lab.result
                        LabLine(t("distance"), ev.gapKm?.let { String.format(locale,"%.3f km",it) } ?: t("unavailable"))
                        LabLine(t("age"), ev.ageDays?.toString()?.plus(" " + t("days")) ?: t("unavailable"))
                        LabLine(t("limits"), "${bundle.thresholds.reviewGapKm} / ${bundle.thresholds.blockGapKm} km · ${bundle.thresholds.reviewAgeDays.toInt()} / ${bundle.thresholds.blockAgeDays.toInt()} " + t("days"))
                        LabButton(t("edit")) { caseId = ""; answer = null; page = LabPage.EDIT }
                        LabButton(t("savecase")) {
                            pinMessage = if (shelf.pin(changes)) "saved" else "pinlimit"
                            revision++
                        }
                        if (pinMessage.isNotEmpty()) HText(t(pinMessage),Harbor.type.meta,Harbor.text)
                        LabButton(t("pins")) { page = LabPage.PINS }
                    }
                    LabPage.MAP -> LabMap(port,locale,t)
                    LabPage.ASSESSMENT -> {
                        val missed = cases.filter { prefs.getBoolean(prefix + it.id + "/miss",false) }.map { it.id }.toSet()
                        LabAssessment(bundle,port,cases,locale,t,missed) { scored ->
                            val id = scored.item.id
                            val edit = prefs.edit().putInt(prefix + id + "/tries",count(id,"tries")+1)
                                .putBoolean(prefix + id + "/miss",!scored.correct)
                            if (scored.correct) edit.putInt(prefix + id + "/wins",count(id,"wins")+1)
                            edit.apply(); revision++
                        }
                    }
                    LabPage.PINS, LabPage.DIFFERENCE -> {
                        if (pins.isEmpty()) HText(t("pinhelp"), Harbor.type.body, Harbor.fg)
                        else {
                            val left = pins[first.coerceIn(pins.indices)]
                            val right = pins[second.coerceIn(pins.indices)]
                            if (page == LabPage.PINS) {
                                LabButton(t("left") + " · #" + left.serial) { first = (first+1)%pins.size }
                                if (pins.size > 1) {
                                    LabButton(t("right") + " · #" + right.serial) { second = (second+1)%pins.size }
                                    LabButton(t("diff")) { page = LabPage.DIFFERENCE }
                                }
                                labOptions.keys.forEach { field -> LabLine(t(field),t(left.changes.option(field))) }
                                LabButton(t("load")) {
                                    changes = left.changes; caseId = ""; answer = null; page = LabPage.EDIT
                                }
                                LabButton(t("remove")) { shelf.remove(left.id); revision++ }
                            } else {
                                val a = experiment(bundle,port,left.changes).result
                                val b = experiment(bundle,port,right.changes).result
                                LabLine("#${left.serial} → #${right.serial}", verdictLabel(a.verdict) + " → " + verdictLabel(b.verdict))
                                val different = labOptions.keys.filter { left.changes.option(it) != right.changes.option(it) }
                                if (different.isEmpty()) HText(t("identical"),Harbor.type.body,Harbor.text)
                                different.forEach { field ->
                                    LabLine(t(field),t(left.changes.option(field)) + " → " + t(right.changes.option(field)))
                                }
                                HText(t("added"),Harbor.type.meta,Harbor.text)
                                (b.reasons-a.reasons.toSet()).forEach { HText(reasonLabel(it),Harbor.type.body,Harbor.fg) }
                                HText(t("cleared"),Harbor.type.meta,Harbor.text)
                                (a.reasons-b.reasons.toSet()).forEach { HText(reasonLabel(it),Harbor.type.body,Harbor.fg) }
                            }
                        }
                    }
                    LabPage.HISTORY -> {
                        LabLine(t("attempts"), cases.sumOf { count(it.id,"tries") }.toString())
                        LabLine(t("solved"), "${cases.count { count(it.id,"wins") > 0 }}/${cases.size}")
                        cases.groupBy { it.group }.forEach { (groupName, members) ->
                            LabLine(t(groupName), "${members.count { count(it.id,"wins") > 0 }}/${members.size}")
                        }
                        LabButton(t("retrylist")) { practiceMisses = true; idx = 0; group = "all"; page = LabPage.CASES }
                        LabButton(t(if (confirming) "confirm" else "clear")) {
                            if (confirming) {
                                val edit = prefs.edit()
                                prefs.all.keys.filter { it.startsWith(prefix) && it != prefix + "pins" }.forEach { edit.remove(it) }
                                edit.apply(); revision++
                            }
                            confirming = !confirming
                        }
                    }
                }
            }
        }
        LabButton(t("back")) { back() }
    }
}
