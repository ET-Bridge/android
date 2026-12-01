package me.nimd.etbridge.feature.attendance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import me.nimd.etbridge.core.model.DutyLeave
import me.nimd.etbridge.ui.StudentSnapshot
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.nimd.etbridge.core.designsystem.EmptyState
import me.nimd.etbridge.core.designsystem.EtCard
import me.nimd.etbridge.core.designsystem.EtTheme
import me.nimd.etbridge.core.designsystem.Pill
import me.nimd.etbridge.core.designsystem.SectionHeader
import me.nimd.etbridge.core.designsystem.Tone
import me.nimd.etbridge.core.model.DateStyle
import me.nimd.etbridge.core.model.PendingDutyLeave
import me.nimd.etbridge.core.model.formatCompact
import me.nimd.etbridge.core.model.formatIndianDate
import me.nimd.etbridge.ui.EtScreen
import me.nimd.etbridge.ui.LocalAppActions
import me.nimd.etbridge.ui.LocalOnlyNotice
import me.nimd.etbridge.ui.LogDutyLeaveSheet
import me.nimd.etbridge.ui.StudentViewModel
import me.nimd.etbridge.ui.keyedUniquely

@Composable
fun DutyLeavesScreen(vm: StudentViewModel = hiltViewModel()) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val app = LocalAppActions.current
    var logging by rememberSaveable { mutableStateOf(false) }
    val pending = snap.pendingDutyLeaves.filter { !it.reconciled }
    val reconciled = snap.pendingDutyLeaves.filter { it.reconciled }

    EtScreen(
        title = "Duty leaves",
        onBack = app.back,
        actions = { IconButton(onClick = { logging = true }) { Icon(Icons.Rounded.Add, "Log duty leave") } },
    ) {
        item("summary") { DutyLeaveSourcesCard(snap, onLog = { logging = true }) }

        // 1. What ETLab has on record (official).
        item("official-h") {
            val s = snap.dutyLeaveSummary
            SourceHeader(
                Icons.Rounded.VerifiedUser, "From ETLab · official", EtTheme.status.safe,
                if (s != null) "${s.approvedRequests} approved · ${s.pendingRequests} pending · ${s.rejectedRequests} rejected. Entered by your college; already part of your attendance."
                else "Entered by your college; already part of your attendance.",
            )
        }
        if (snap.dutyLeaveCredits.isNotEmpty()) {
            item("credited") {
                EtCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Hours credited to attendance", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(
                            "${snap.dutyLeaveCredits.sumOf { it.total }.formatCompact()} hrs",
                            style = MaterialTheme.typography.titleSmall, color = EtTheme.status.safe,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    snap.dutyLeaveCredits.forEach { c ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.subject, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(c.displayCode ?: c.code, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                buildString {
                                    append(c.dutyLeaveHours.formatCompact())
                                    if (c.onDutyHours > 0) append(" + ${c.onDutyHours.formatCompact()} OD")
                                    append(" h")
                                },
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
        if (snap.dutyLeaves.isEmpty()) {
            item("official-empty") {
                Text(
                    "No duty leaves recorded in ETLab yet.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp),
                )
            }
        }
        snap.dutyLeaves.keyedUniquely { "o-${it.id}-${it.startDate}" }.forEach { (k, d) ->
            item(k) { OfficialRow(d, Modifier.animateItem()) }
        }

        // 2. What the student logged on this phone (never sent anywhere).
        item("self-h") {
            SourceHeader(
                Icons.Rounded.PhoneAndroid, "Self-reported · this phone", EtTheme.status.pending,
                "Waiting for your faculty to enter them in ETLab; then they move to \"Now in ETLab\". Swipe left to delete.",
            )
        }
        item("local-notice") { LocalOnlyNotice(compact = true) }
        if (pending.isEmpty()) {
            item("pending-empty") {
                EmptyState(
                    Icons.Rounded.HourglassTop, "Nothing waiting for ETLab",
                    message = "Log a duty leave as soon as it's approved to see your projected attendance.",
                    action = { TextButton(onClick = { logging = true }) { Text("Log duty leave") } },
                )
            }
        }
        pending.forEach { p ->
            item("p-${p.id}") { SwipeToDelete(Modifier.animateItem(), onDelete = { vm.deleteDutyLeave(p.id) }) { PendingRow(p) } }
        }

        if (reconciled.isNotEmpty()) {
            item("rec-h") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionHeader("Now in ETLab", subtitle = "Self-reported leaves ETLab has since recorded", modifier = Modifier.weight(1f))
                    TextButton(onClick = vm::clearReconciled) { Text("Clear") }
                }
            }
            reconciled.forEach { p -> item("r-${p.id}") { PendingRow(p, Modifier.animateItem()) } }
        }
    }

    if (logging) {
        LogDutyLeaveSheet(
            days = snap.allDays,
            onDismiss = { logging = false },
            onSave = { reason, date, hours, notes -> vm.logDutyLeave(reason, date, hours, notes = notes) },
        )
    }
}

@Composable
private fun PendingRow(p: PendingDutyLeave, modifier: Modifier = Modifier) {
    EtCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (p.reconciled) Icons.Rounded.CheckCircle else Icons.Rounded.PhoneAndroid, null,
                tint = if (p.reconciled) EtTheme.status.safe else EtTheme.status.pending,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.reason, style = MaterialTheme.typography.titleSmall)
                Text(
                    listOfNotNull(
                        formatIndianDate(p.date, DateStyle.DayShort),
                        p.selectedHours.takeIf { it.isNotEmpty() }?.joinToString(", ", prefix = "Hours ") ?: "${p.hours} hrs",
                        p.subjectName,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                p.notes?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            Pill(if (p.reconciled) "Now in ETLab" else "Self-reported", tone = if (p.reconciled) Tone.Safe else Tone.Pending)
        }
    }
}

@Composable
private fun SwipeToDelete(modifier: Modifier = Modifier, onDelete: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = false,
        onDismiss = { if (it == SwipeToDismissBoxValue.EndToStart) onDelete() },
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer, MaterialTheme.shapes.large).padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) { Icon(Icons.Rounded.Delete, "Delete", tint = MaterialTheme.colorScheme.onErrorContainer) }
        },
    ) { content() }
}


/** Section title with a colored source icon, so "ETLab" and "self-reported" read differently at a glance. */
@Composable
private fun SourceHeader(icon: ImageVector, title: String, color: Color, subtitle: String) {
    Column(Modifier.padding(top = 8.dp, bottom = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = color)
        }
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun OfficialRow(d: DutyLeave, modifier: Modifier = Modifier) {
    EtCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.VerifiedUser, null,
                tint = when {
                    d.isApproved -> EtTheme.status.safe
                    d.isRejected -> EtTheme.status.danger
                    else -> EtTheme.status.pending
                },
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(d.reason ?: "Duty leave", style = MaterialTheme.typography.titleSmall)
                val byDate = d.requestedHours.groupBy({ it.date }, { it.hour }).toSortedMap()
                if (byDate.isNotEmpty()) {
                    byDate.forEach { (date, hours) ->
                        Text(
                            "${formatIndianDate(date, DateStyle.Short)} · ${if (hours.size == 1) "Hour" else "Hours"} ${hours.sorted().joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    val range = listOf(d.startDate, d.endDate).filter { it.isNotBlank() }.distinct()
                        .joinToString(" → ") { formatIndianDate(it, DateStyle.Short) }
                    Text(
                        listOfNotNull(range, d.hours.takeIf { it > 0 }?.let { "${it.formatCompact()} hrs" }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                d.type?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            d.status?.let { Pill(it, tone = if (d.isApproved) Tone.Safe else if (d.isRejected) Tone.Danger else Tone.Pending) }
        }
    }
}

/**
 * The two sources side by side: hours ETLab has on record vs. hours the student logged on this
 * phone. Shared by this screen and the Campus tab.
 */
@Composable
internal fun DutyLeaveSourcesCard(snap: StudentSnapshot, onLog: (() -> Unit)? = null, onClick: (() -> Unit)? = null) {
    val officialHours = if (snap.dutyLeaveCredits.isNotEmpty()) snap.dutyLeaveCredits.sumOf { it.total }
    else snap.dutyLeaves.filter { it.isApproved }.sumOf { it.hours }
    val approved = snap.dutyLeaves.count { it.isApproved }
    val waiting = snap.unreconciledPending
    val st = EtTheme.status
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        EtCard(Modifier.weight(1f), onClick = onClick, color = st.safeContainer) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.VerifiedUser, null, tint = st.safe, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("ETLab · official", style = MaterialTheme.typography.labelMedium, color = st.onSafeContainer)
            }
            Spacer(Modifier.height(6.dp))
            Text("${officialHours.formatCompact()} hrs", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = st.onSafeContainer)
            Text("$approved approved", style = MaterialTheme.typography.bodySmall, color = st.onSafeContainer.copy(alpha = 0.8f))
        }
        EtCard(Modifier.weight(1f), onClick = onClick ?: onLog, color = st.pendingContainer) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PhoneAndroid, null, tint = st.pending, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Self-reported", style = MaterialTheme.typography.labelMedium, color = st.onPendingContainer)
            }
            Spacer(Modifier.height(6.dp))
            Text("${waiting.sumOf { it.hours }} hrs", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = st.onPendingContainer)
            Text("${waiting.size} waiting for ETLab", style = MaterialTheme.typography.bodySmall, color = st.onPendingContainer.copy(alpha = 0.8f))
        }
    }
}
