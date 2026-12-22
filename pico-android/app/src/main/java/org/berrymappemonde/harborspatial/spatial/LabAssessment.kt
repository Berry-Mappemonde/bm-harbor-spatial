package org.berrymappemonde.harborspatial.spatial

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import java.util.Locale
import kotlin.random.Random
import org.berrymappemonde.harborspatial.data.Bundle
import org.berrymappemonde.harborspatial.data.Escale
import org.berrymappemonde.harborspatial.domain.Verdict
import org.berrymappemonde.harborspatial.ui.theme.HText
import org.berrymappemonde.harborspatial.ui.theme.Harbor

internal data class LabAnswer(val item: LabCase, val predicted: Verdict, val actual: Verdict) {
    val correct get() = predicted == actual
}

internal fun assessmentDeck(
    cases: List<LabCase>, hasAlternate: Boolean, missed: Set<String>, random: Random,
): List<LabCase> {
    val eligible = cases.filter { hasAlternate || it.changes.record != "alternate" }
    val pool = eligible.shuffled(random).sortedByDescending { it.id in missed }
    val chosen = pool.distinctBy { it.group }.take(5)
    return (chosen + pool.filter { it !in chosen }).take(5).shuffled(random)
}

@Composable
internal fun LabAssessment(
    bundle: Bundle,
    port: Escale,
    cases: List<LabCase>,
    locale: Locale,
    t: (String) -> String,
    missed: Set<String>,
    record: (LabAnswer) -> Unit,
) {
    var deck by remember { mutableStateOf(emptyList<LabCase>()) }
    var answers by remember { mutableStateOf(emptyList<LabAnswer>()) }
    var question by remember { mutableIntStateOf(0) }
    var inspecting by remember { mutableStateOf<LabAnswer?>(null) }
    fun begin() {
        deck = assessmentDeck(cases, port.hiddenRecords.isNotEmpty(), missed, Random.Default)
        answers = emptyList()
        question = 0
        inspecting = null
    }
    if (deck.isEmpty()) {
        HText(t("assessmenthelp"),Harbor.type.body,Harbor.fg)
        LabButton(t("startassessment")) { begin() }
        return
    }
    if (question >= deck.size) {
        LabLine(t("scorelabel"), "${answers.count { it.correct }}/${deck.size}")
        cases.map { it.group }.distinct().forEach { group ->
            val groupAnswers = answers.filter { it.item.group == group }
            if (groupAnswers.isNotEmpty()) {
                LabLine(t(group), "${groupAnswers.count { it.correct }}/${groupAnswers.size}")
            }
        }
        answers.filterNot { it.correct }.forEach { attempt ->
            LabButton(t("missed") + " · " + attempt.item.title.local(locale)) { inspecting = attempt }
        }
        inspecting?.let {
            HText(t("exercisenotstatus"), Harbor.type.meta, Harbor.fg2)
            LabLine(t("your"),verdictLabel(it.predicted))
            LabLine(t("model"),verdictLabel(it.actual))
            val result = experiment(bundle,port,it.item.changes)
            result.result.reasons.forEach { reason ->
                HText(reasonLabel(reason),Harbor.type.body,Harbor.text)
            }
        }
        LabButton(t("repeat")) { begin() }
        return
    }
    val item = deck[question]
    val result = remember(item) { experiment(bundle,port,item.changes) }
    HText(t("question")+" ${question+1}/${deck.size} · "+t(item.group),Harbor.type.meta,Harbor.text)
    HText(item.title.local(locale),Harbor.type.title,Harbor.fg)
    HText(item.brief.local(locale),Harbor.type.body,Harbor.fg2)
    val answer = answers.getOrNull(question)
    if (answer == null) {
        Verdict.entries.forEach { verdict ->
            LabButton(verdictLabel(verdict)) {
                if (answers.size == question) {
                    val scored = LabAnswer(item,verdict,result.result.verdict)
                    answers = answers + scored
                    record(scored)
                }
            }
        }
    } else {
        HText(t("exercisenotstatus"), Harbor.type.meta, Harbor.fg2)
        HText(t(if (answer.correct) "correct" else "miss"),Harbor.type.body,Harbor.text)
        LabLine(t("model"),verdictLabel(answer.actual))
        if (result.result.reasons.isEmpty()) HText(t("empty"),Harbor.type.body,Harbor.fg2)
        result.result.reasons.forEach { HText(reasonLabel(it),Harbor.type.body,Harbor.fg) }
        LabButton(t(if (question == deck.lastIndex) "finish" else "continue")) { question++ }
    }
}
