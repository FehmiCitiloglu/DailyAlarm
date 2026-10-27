package com.fehmicitiloglu.dailyalarm.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fehmicitiloglu.dailyalarm.ui.theme.OnSkippedOrangeContainer
import com.fehmicitiloglu.dailyalarm.ui.theme.SkippedOrangeContainer
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.DayGroupTimelineUiState
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.TimelineItemUiState
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.TimelineOccurrenceStatus
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.UpcomingTimelineViewModel
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpcomingTimelineScreen(
    viewModel: UpcomingTimelineViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearError()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Upcoming",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.headlineMedium
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                uiState.isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                uiState.dayGroups.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No upcoming occurrences found for active alarms.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(20.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        item {
                            Text("Your next 14 days", style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        items(
                            items = uiState.dayGroups,
                            key = { it.date.toString() }
                        ) { group ->
                            DayGroupSection(
                                group = group,
                                onSkip = { alarmId, date -> viewModel.skipOccurrence(alarmId, date) },
                                onRestore = { alarmId, date -> viewModel.restoreOccurrence(alarmId, date) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DayGroupSection(
    group: DayGroupTimelineUiState,
    onSkip: (alarmId: Long, date: LocalDate) -> Unit,
    onRestore: (alarmId: Long, date: LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = group.formattedDayHeader,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            group.items.forEach { item ->
                TimelineOccurrenceCard(
                    item = item,
                    onSkip = { onSkip(item.alarmId, item.date) },
                    onRestore = { onRestore(item.alarmId, item.date) }
                )
            }
        }
    }
}

@Composable
fun TimelineOccurrenceCard(
    item: TimelineItemUiState,
    onSkip: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = item.formattedTime,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    TimelineBadge(status = item.status)
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "${item.alarmTitle} • ${item.repeatSummary}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            when (item.status) {
                TimelineOccurrenceStatus.NORMAL -> {
                    OutlinedButton(
                        onClick = onSkip,
                        enabled = item.date == LocalDate.now(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.SkipNext, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Skip today")
                    }
                }
                TimelineOccurrenceStatus.SKIPPED -> {
                    OutlinedButton(
                        onClick = onRestore,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.Restore, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Restore")
                    }
                }
                TimelineOccurrenceStatus.PAUSED, TimelineOccurrenceStatus.DISABLED -> {}
            }
        }
    }
}

@Composable
fun TimelineBadge(status: TimelineOccurrenceStatus) {
    val (bgColor, txtColor, text) = when (status) {
        TimelineOccurrenceStatus.NORMAL -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            "SCHEDULED"
        )
        TimelineOccurrenceStatus.SKIPPED -> Triple(
            SkippedOrangeContainer,
            OnSkippedOrangeContainer,
            "SKIPPED"
        )
        TimelineOccurrenceStatus.PAUSED -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            "PAUSED"
        )
        TimelineOccurrenceStatus.DISABLED -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            "DISABLED"
        )
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = txtColor,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
