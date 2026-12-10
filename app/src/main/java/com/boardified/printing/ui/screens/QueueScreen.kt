package com.boardified.printing.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boardified.printing.R
import com.boardified.printing.domain.JobStatus
import com.boardified.printing.domain.PrintJob
import com.boardified.printing.ui.AppViewModel
import com.boardified.printing.ui.components.BoardifiedScaffold
import com.boardified.printing.ui.components.EmptyState
import com.boardified.printing.ui.components.SectionHeader
import com.boardified.printing.ui.components.StatusPill
import com.boardified.printing.ui.theme.SuccessGreen
import com.boardified.printing.ui.theme.WarningAmber
import com.boardified.printing.util.Format

@Composable
fun QueueScreen(vm: AppViewModel, onBack: () -> Unit) {
    val jobs by vm.jobs.collectAsStateWithLifecycle()
    val active = jobs.filter { !it.status.isTerminal }
    val finished = jobs.filter { it.status.isTerminal }

    BoardifiedScaffold(
        title = stringResource(R.string.queue_title),
        subtitle = if (active.isEmpty()) null else "${active.size} active",
        onBack = onBack,
        actions = {
            if (finished.isNotEmpty()) {
                TextButton(onClick = { vm.clearFinishedJobs() }) {
                    Text(stringResource(R.string.clear_completed))
                }
            }
        }
    ) { padding ->
        if (jobs.isEmpty()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                EmptyState(
                    icon = Icons.Outlined.Queue,
                    title = stringResource(R.string.queue_empty),
                    body = stringResource(R.string.queue_empty_hint)
                )
            }
            return@BoardifiedScaffold
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 60.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (active.isNotEmpty()) {
                item { SectionHeader("Active") }
                items(active, key = { it.id }) { job ->
                    JobCard(job, vm)
                }
            }
            if (finished.isNotEmpty()) {
                item { SectionHeader("Finished") }
                items(finished, key = { it.id }) { job ->
                    JobCard(job, vm)
                }
            }
        }
    }
}

@Composable
fun JobCard(job: PrintJob, vm: AppViewModel) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    when (job.status) {
                        JobStatus.COMPLETED -> Icons.Outlined.CheckCircle
                        JobStatus.FAILED -> Icons.Outlined.ErrorOutline
                        else -> Icons.Outlined.Print
                    },
                    contentDescription = null,
                    tint = statusColor(job.status),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        job.documentName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${job.printerName} · ${job.route.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusPill(job.status.label, statusColor(job.status))
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "${job.settingsSummary} · ${job.enhanceSummary}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (job.status == JobStatus.PRINTING || job.status == JobStatus.PROCESSING || job.status == JobStatus.PENDING) {
                Spacer(Modifier.height(8.dp))
                if (job.progress != null) {
                    LinearProgressIndicator(
                        progress = { job.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(MaterialTheme.shapes.small)
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(MaterialTheme.shapes.small)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    job.message ?: if (job.route == com.boardified.printing.domain.JobRoute.SYSTEM_PRINT)
                        stringResource(R.string.progress_unavailable)
                    else "Working…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                job.message?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            job.error?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Format.relative(job.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                if (!job.status.isTerminal) {
                    TextButton(onClick = { vm.cancelJob(job) }) {
                        Icon(Icons.Outlined.Cancel, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.cancel_job))
                    }
                }
                if (job.status == JobStatus.FAILED) {
                    TextButton(onClick = { vm.retryJob(job) }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.retry))
                    }
                }
                TextButton(onClick = { vm.removeJob(job) }) {
                    Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

fun statusColor(status: JobStatus) = when (status) {
    JobStatus.COMPLETED -> SuccessGreen
    JobStatus.FAILED -> androidx.compose.ui.graphics.Color(0xFFB3261E)
    JobStatus.PRINTING, JobStatus.PROCESSING, JobStatus.PENDING -> WarningAmber
    else -> androidx.compose.ui.graphics.Color(0xFF6E2BD9)
}
