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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import org.berrymappemonde.harborspatial.data.Escale
import org.berrymappemonde.harborspatial.domain.AgeBoundary
import org.berrymappemonde.harborspatial.domain.Evaluation
import org.berrymappemonde.harborspatial.domain.ReasonCode
import org.berrymappemonde.harborspatial.domain.ReviewCheck
import org.berrymappemonde.harborspatial.domain.ReviewKey
import org.berrymappemonde.harborspatial.domain.ReviewNotes
import org.berrymappemonde.harborspatial.domain.ReviewPlan
import org.berrymappemonde.harborspatial.domain.reviewPlan
import org.berrymappemonde.harborspatial.ui.theme.HText
import org.berrymappemonde.harborspatial.ui.theme.Harbor

private enum class Page(val title: Int) {
    TIMELINE(R.string.plan_timeline),
    REFRESH(R.string.plan_refresh),
    CHECKS(R.string.plan_checks),
}

@Composable
internal fun ReviewPanel(
    bundle: Bundle,
    port: Escale,
    locale: Locale,
    initialDate: LocalDate,
    notes: ReviewNotes,
    updateNotes: (ReviewNotes) -> Unit,
    back: () -> Unit,
) {
    var page by remember(port.id) { mutableStateOf(Page.TIMELINE) }
    var date by remember(port.id, initialDate) { mutableStateOf(initialDate) }
    val plan = remember(bundle, port, date) {
        reviewPlan(BundleParser.inputFromEscale(bundle, port), date)
    }
    val noteKey = ReviewKey(port.id, date)
    val simulated = date.toString() != bundle.referenceDate
    Column(
        Modifier.fillMaxSize().background(Harbor.panel, RoundedCornerShape(sp(10)))
            .padding(horizontal = sp(12), vertical = sp(8)),
        verticalArrangement = Arrangement.spacedBy(sp(5)),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            HText(stringResource(R.string.plan_title, port.name), Harbor.type.title, Harbor.fg)
            val label = if (simulated) R.string.compare_simulated_date else R.string.compare_reference_date
            HText(stringResource(label, formatDate(date.toString(), locale)), Harbor.type.body, Harbor.text)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(sp(5))) {
            Page.entries.forEach { item ->
                ReviewButton(stringResource(item.title), page == item, Modifier.weight(1f)) { page = item }
            }
        }
        // Fixed navigation at both ends. Long translations scroll only inside this viewport.
        key(page, date) {
            Column(
                Modifier.fillMaxWidth().weight(1f).clipToBounds().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(sp(5)),
            ) {
                when (page) {
                    Page.TIMELINE -> Timeline(plan, locale) { date = it }
                    Page.REFRESH -> RefreshPreview(plan)
                    Page.CHECKS -> Checklist(port, plan, locale, notes[noteKey]) {
                        updateNotes(notes.toggle(noteKey, it))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(sp(6))) {
            PanelAction(stringResource(R.string.plan_back), Modifier.weight(1f), back)
            if (page == Page.CHECKS) {
                PanelAction(stringResource(R.string.plan_clear), Modifier.weight(1f)) {
                    updateNotes(notes.clear(noteKey))
                }
            } else {
                PanelAction(stringResource(R.string.plan_reset), Modifier.weight(1f)) {
                    date = LocalDate.parse(bundle.referenceDate)
                    page = Page.TIMELINE
                }
            }
        }
    }
}

@Composable
private fun ReviewButton(label: String, selected: Boolean, modifier: Modifier, click: () -> Unit) {
    val color = if (selected) Harbor.abyss else Harbor.fg
    Button(
        onClick = click,
        modifier = modifier.heightIn(min = sp(30)).spatialHoverEffect(),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) Harbor.text else Harbor.raised,
            contentColor = color,
        ),
    ) { HText(label, Harbor.type.body, color) }
}

@Composable
private fun StatusLine(label: String, result: Evaluation, hypothetical: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        HText(label, Harbor.type.body, Harbor.fg2)
        if (hypothetical) {
            HText(
                stringResource(R.string.plan_hypothetical_verdict, verdictLabel(result.verdict)),
                Harbor.type.body,
                Harbor.fg,
            )
        } else {
            HText(verdictLabel(result.verdict), Harbor.type.body, Harbor.statusFg(result.verdict))
        }
    }
}

@Composable
private fun ReasonList(title: Int, reasons: List<ReasonCode>) {
    HText(stringResource(title), Harbor.type.meta, Harbor.text)
    if (reasons.isEmpty()) HText(stringResource(R.string.plan_none), Harbor.type.body, Harbor.fg2)
    reasons.forEach { HText("• " + reasonLabel(it), Harbor.type.body, Harbor.fg) }
}

@Composable
private fun Timeline(plan: ReviewPlan, locale: Locale, select: (LocalDate) -> Unit) {
    if (plan.events.isEmpty()) {
        HText(stringResource(R.string.plan_unavailable), Harbor.type.body, Harbor.amber)
        ReasonList(R.string.plan_remaining, plan.original.reasons)
        return
    }
    plan.selected.ageDays?.let { age ->
        StatusLine(stringResource(R.string.plan_age, age), plan.selected)
    }
    plan.events.forEach { event ->
        val label = if (event.kind == AgeBoundary.REVIEW) R.string.plan_review else R.string.plan_expiry
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(sp(8)),
        ) {
            ReviewButton(
                stringResource(R.string.plan_event, stringResource(label), formatDate(event.date.toString(), locale)),
                plan.date == event.date, Modifier.weight(1f),
            ) { select(event.date) }
            val before = event.before.ageDays
            val after = event.after.ageDays
            if (before != null && after != null) {
                HText(stringResource(R.string.plan_step, before, after), Harbor.type.meta, Harbor.fg2)
            }
        }
        if (plan.date == event.date) {
            HText(
                verdictLabel(event.before.verdict) + " → " + verdictLabel(event.after.verdict),
                Harbor.type.meta, Harbor.statusFg(event.after.verdict),
            )
        }
    }
    HText(stringResource(R.string.plan_select), Harbor.type.meta, Harbor.fg2)
    if (plan.addedSinceReference.isNotEmpty()) ReasonList(R.string.plan_new, plan.addedSinceReference)
}

@Composable
private fun RefreshPreview(plan: ReviewPlan) {
    val fresh = plan.refreshed
    if (fresh == null) {
        HText(stringResource(R.string.plan_unavailable), Harbor.type.body, Harbor.amber)
        ReasonList(R.string.plan_remaining, plan.original.reasons)
        return
    }
    HText(stringResource(R.string.plan_preview), Harbor.type.meta, Harbor.amber)
    StatusLine(stringResource(R.string.plan_stored), plan.selected)
    StatusLine(stringResource(R.string.plan_fresh), fresh, hypothetical = true)
    ReasonList(R.string.plan_remaining, fresh.reasons)
    ReasonList(R.string.plan_cleared, plan.removedByRefresh)
}

@Composable
private fun Checklist(
    port: Escale, plan: ReviewPlan, locale: Locale, marks: Set<ReviewCheck>,
    toggle: (ReviewCheck) -> Unit,
) {
    HText(stringResource(R.string.plan_notes, marks.size, plan.checks.size), Harbor.type.meta, Harbor.fg2)
    port.primaryRecord?.let {
        HText(stringResource(R.string.plan_record, it.name), Harbor.type.body, Harbor.text)
    }
    plan.checks.forEach { check ->
        val marked = check in marks
        val label = checkLabel(port, plan.selected, locale, check)
        ReviewButton(
            stringResource(if (marked) R.string.plan_marked else R.string.plan_unmarked, label),
            marked, Modifier.fillMaxWidth(),
        ) { toggle(check) }
    }
}

@Composable
private fun checkLabel(port: Escale, result: Evaluation, locale: Locale, check: ReviewCheck): String {
    val record = port.primaryRecord
    return when (check) {
        ReviewCheck.FIND_RECORD -> stringResource(R.string.plan_find)
        ReviewCheck.CHECK_DATE -> stringResource(R.string.plan_date)
        ReviewCheck.CHECK_ZONE -> stringResource(
            R.string.plan_zone, port.stopZone?.mrgid?.toString() ?: "?", record?.mrgid?.toString() ?: "?",
        )
        ReviewCheck.CHECK_POSITION -> {
            val gap = localizedGap(result.gapKmDisplay ?: "?", locale)
            stringResource(R.string.plan_gap, stringResource(R.string.value_km, gap))
        }
        ReviewCheck.VERIFY_VALIDATION -> stringResource(R.string.plan_validation)
        ReviewCheck.CHECK_SOURCE -> {
            val source = record?.sourceUrls?.firstOrNull { it.startsWith("https://") || it.startsWith("http://") }
            if (source == null) stringResource(R.string.plan_no_source)
            else stringResource(R.string.plan_source, hostOf(source))
        }
    }
}
