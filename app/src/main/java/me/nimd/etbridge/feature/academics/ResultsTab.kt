package me.nimd.etbridge.feature.academics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.nimd.etbridge.core.data.repo.EtlabRepository
import me.nimd.etbridge.core.designsystem.AttendanceBar
import me.nimd.etbridge.core.designsystem.EmptyState
import me.nimd.etbridge.core.designsystem.EtCard
import me.nimd.etbridge.core.designsystem.NumberStyle
import me.nimd.etbridge.core.designsystem.Pill
import me.nimd.etbridge.core.designsystem.Tone
import me.nimd.etbridge.core.model.InternalResult
import me.nimd.etbridge.core.model.KtuResults
import me.nimd.etbridge.core.model.KtuSemester
import me.nimd.etbridge.core.model.KtuSubjectResult
import me.nimd.etbridge.core.model.SemesterOption
import me.nimd.etbridge.core.model.formatCompact
import me.nimd.etbridge.core.model.formatPercent
import javax.inject.Inject

/** Loading / failed / loaded, for data fetched on demand per semester. */
sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Failed(val message: String) : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
}

data class ResultsUiState(
    val university: Boolean = false,
    val semesters: List<SemesterOption> = emptyList(),
    /** null = current semester (ETLab's default). */
    val semId: Int? = null,
    val internals: Load<List<InternalResult>> = Load.Loading,
    val ktuPosition: Int? = null,
    val ktu: Load<KtuResults> = Load.Loading,
    /** From the last loaded KTU payload, so the chips stay put while another semester loads. */
    val ktuSemesters: List<KtuSemester> = emptyList(),
)

/**
 * ETLab's Results page: Internals (/resultinternal?sem_id=) and University
 * (/resultsuniversity/ktu?sem_position=), both selectable per semester. Mirrors
 * webapp/src/components/ResultsPanel.tsx.
 */
@HiltViewModel
class ResultsViewModel @Inject constructor(private val repo: EtlabRepository) : ViewModel() {
    private val _state = MutableStateFlow(ResultsUiState())
    val state: StateFlow<ResultsUiState> = _state.asStateFlow()

    private var internalsJob: Job? = null
    private var ktuJob: Job? = null
    private var started = false

    /** Called when the Results tab is first shown, so other tabs don't trigger these requests. */
    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            val semesters = repo.semesterList().getOrNull().orEmpty()
            // ETLab lists semesters oldest first; the last one is the current semester.
            _state.update { it.copy(semesters = semesters, semId = it.semId ?: semesters.lastOrNull()?.id) }
            loadInternals(force = false)
        }
        loadKtu(force = false)
    }

    fun showUniversity(university: Boolean) = _state.update { it.copy(university = university) }

    fun selectSemester(id: Int) {
        if (id == _state.value.semId) return
        _state.update { it.copy(semId = id) }
        loadInternals(force = false)
    }

    fun selectKtuSemester(position: Int) {
        val shown = _state.value.ktuPosition ?: (_state.value.ktu as? Load.Ready)?.value?.semPosition
        if (position == shown) return
        _state.update { it.copy(ktuPosition = position) }
        loadKtu(force = false)
    }

    fun retry() {
        if (_state.value.university) loadKtu(force = true) else loadInternals(force = true)
    }

    private fun loadInternals(force: Boolean) {
        internalsJob?.cancel()
        val semId = _state.value.semId
        _state.update { it.copy(internals = Load.Loading) }
        internalsJob = viewModelScope.launch {
            val r = repo.internalResults(semId, force)
            _state.update {
                it.copy(internals = r.fold({ v -> Load.Ready(v) }, { e -> Load.Failed(e.message ?: "Couldn't load internal marks.") }))
            }
        }
    }

    private fun loadKtu(force: Boolean) {
        ktuJob?.cancel()
        val position = _state.value.ktuPosition
        _state.update { it.copy(ktu = Load.Loading) }
        ktuJob = viewModelScope.launch {
            val r = repo.ktuResults(position, force)
            _state.update {
                it.copy(
                    ktu = r.fold({ v -> Load.Ready(v) }, { e -> Load.Failed(e.message ?: "Couldn't load university results.") }),
                    ktuSemesters = r.getOrNull()?.semesters?.takeIf { s -> s.isNotEmpty() } ?: it.ktuSemesters,
                )
            }
        }
    }
}

internal fun LazyListScope.results(state: ResultsUiState, vm: ResultsViewModel) {
    item("res-toggle") {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !state.university, onClick = { vm.showUniversity(false) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
            ) { Text("Internals") }
            SegmentedButton(
                selected = state.university, onClick = { vm.showUniversity(true) },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
            ) { Text("University") }
        }
    }
    if (state.university) university(state, vm) else internals(state, vm)
}

private fun LazyListScope.semesterChips(key: String, options: List<Pair<Int, String>>, selected: Int?, onSelect: (Int) -> Unit) {
    if (options.isEmpty()) return
    item(key) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(options, key = { it.first }) { (id, name) ->
                FilterChip(selected = id == selected, onClick = { onSelect(id) }, label = { Text(name) })
            }
        }
    }
}

private fun LazyListScope.loading(key: String) = item(key) {
    Row(Modifier.fillMaxWidth().padding(32.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
}

private fun LazyListScope.failed(key: String, message: String, vm: ResultsViewModel) = item(key) {
    EmptyState(Icons.Rounded.EmojiEvents, "Couldn't load results", message = message, action = { TextButton(onClick = vm::retry) { Text("Retry") } })
}

private fun LazyListScope.internals(state: ResultsUiState, vm: ResultsViewModel) {
    semesterChips("int-sems", state.semesters.map { it.id to it.name }, state.semId, vm::selectSemester)
    when (val l = state.internals) {
        Load.Loading -> loading("int-loading")
        is Load.Failed -> failed("int-failed", l.message, vm)
        is Load.Ready -> {
            if (l.value.isEmpty()) {
                item("int-empty") { EmptyState(Icons.Rounded.EmojiEvents, "No internal marks yet", message = "They appear here once your college publishes them for this semester.") }
            }
            l.value.forEachIndexed { i, r -> item("int-$i-${r.code}") { InternalCard(r) } }
        }
    }
}

@Composable
private fun InternalCard(r: InternalResult) {
    EtCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(r.code, tone = Tone.Brand)
                    r.type?.let { Pill(it) }
                    r.grade?.let { Pill(it, tone = Tone.Safe) }
                }
                Spacer(Modifier.height(6.dp))
                Text(r.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "${r.mark?.formatCompact() ?: "-"} / ${r.maxMark.takeIf { it > 0 }?.formatCompact() ?: "-"}",
                    style = MaterialTheme.typography.titleMedium.merge(NumberStyle), fontWeight = FontWeight.Bold,
                )
                r.percent?.let { Text("${it.formatPercent()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
            }
        }
        r.percent?.let {
            Spacer(Modifier.height(10.dp))
            AttendanceBar(it, target = 0.0)
        }
    }
}

private fun LazyListScope.university(state: ResultsUiState, vm: ResultsViewModel) {
    val ready = (state.ktu as? Load.Ready)?.value
    semesterChips("ktu-sems", state.ktuSemesters.map { it.position to it.name }, state.ktuPosition ?: ready?.semPosition, vm::selectKtuSemester)
    when (val l = state.ktu) {
        Load.Loading -> loading("ktu-loading")
        is Load.Failed -> failed("ktu-failed", l.message, vm)
        is Load.Ready -> {
            val r = l.value
            item("ktu-summary") { KtuSummary(r) }
            if (r.subjects.isEmpty()) {
                item("ktu-empty") { EmptyState(Icons.Rounded.School, "No university courses listed for this semester") }
            }
            r.subjects.forEachIndexed { i, s -> item("ktu-$i-${s.code}") { KtuSubjectCard(s) } }
        }
    }
}

private fun Double?.orDash(digits: Boolean = false): String =
    this?.let { if (digits) String.format(java.util.Locale.US, "%.2f", it) else it.formatCompact() } ?: "-"

@Composable
private fun KtuSummary(r: KtuResults) {
    EtCard {
        Row {
            listOf(
                "SGPA" to r.sgpa.orDash(digits = true),
                "CGPA" to r.cgpa.orDash(digits = true),
                "Earned" to r.earnedCredits.orDash(),
                "Credits" to r.totalCredits.orDash(),
            ).forEach { (label, value) ->
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, style = MaterialTheme.typography.titleMedium.merge(NumberStyle), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun KtuSubjectCard(s: KtuSubjectResult) {
    EtCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(s.code, tone = Tone.Brand)
                    s.credits?.let { Pill("Credit ${it.formatCompact()}") }
                }
                Spacer(Modifier.height(6.dp))
                Text(s.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(
                        s.attendance?.let { "Attendance ${it.present}/${it.total} (${it.percent.formatCompact()}%)" },
                        "Earned credits ${s.earnedCredits.orDash()}",
                        s.status,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Pill(s.grade ?: "-", tone = gradeTone(s.grade.orEmpty()))
        }
    }
}
