package com.nexo.cloud.an.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.cloud.an.R
import com.nexo.cloud.an.core.data.local.TransferTaskEntity
import com.nexo.cloud.an.core.model.TransferStatus
import com.nexo.cloud.an.core.model.TransferType
import com.nexo.cloud.an.core.telegram.TdLibTelegramGateway
import com.nexo.cloud.an.ui.components.FeatureDiscoveryBanner
import com.nexo.cloud.an.ui.components.categoryIcon
import com.nexo.cloud.an.ui.components.categoryPastelColor
import com.nexo.cloud.an.ui.components.categoryTintColor
import com.nexo.cloud.an.ui.theme.NexoColors
import com.nexo.cloud.an.ui.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransfersScreen(
    transfers: List<TransferTaskEntity>,
    showDiscoveryBanner: Boolean,
    onDismissDiscovery: () -> Unit,
    onSkipDiscovery: () -> Unit,
    onPause: (String) -> Unit,
    onResumeOrRetry: (String) -> Unit,
    onCancel: (String) -> Unit,
    onClearFinished: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    val activeList = transfers.filter {
        it.status in listOf(TransferStatus.QUEUED, TransferStatus.RUNNING, TransferStatus.PAUSED)
    }
    val completedList = transfers.filter { it.status == TransferStatus.COMPLETED }
    val failedList = transfers.filter {
        it.status == TransferStatus.FAILED || it.status == TransferStatus.CANCELLED
    }

    val shownList = when (selectedTab) {
        0 -> activeList
        1 -> completedList
        else -> failedList
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 20.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.transfers_title),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.weight(1f)
            )
            if (completedList.isNotEmpty() || failedList.isNotEmpty()) {
                TextButton(
                    onClick = onClearFinished,
                    modifier = Modifier.testTag("transfers_clear_button")
                ) {
                    Text(stringResource(R.string.transfer_clear_done))
                }
            }
        }

        if (showDiscoveryBanner) {
            Spacer(modifier = Modifier.height(10.dp))
            FeatureDiscoveryBanner(
                message = stringResource(R.string.discovery_step_transfers),
                onGotIt = onDismissDiscovery,
                onDismissAll = onSkipDiscovery
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        SecondaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color.Transparent,
            divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = {
                    Text(
                        text = stringResource(R.string.transfers_active, activeList.size),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.testTag("transfers_tab_active")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = {
                    Text(
                        text = stringResource(R.string.transfers_completed, completedList.size),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.testTag("transfers_tab_completed")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = {
                    Text(
                        text = stringResource(R.string.transfers_failed, failedList.size),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.testTag("transfers_tab_failed")
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (shownList.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SwapVert,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.transfers_empty_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.transfers_empty_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(shownList, key = { it.taskId }) { task ->
                    TransferTaskCard(
                        task = task,
                        onPause = { onPause(task.taskId) },
                        onResumeOrRetry = { onResumeOrRetry(task.taskId) },
                        onCancel = { onCancel(task.taskId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TransferTaskCard(
    task: TransferTaskEntity,
    onPause: () -> Unit,
    onResumeOrRetry: () -> Unit,
    onCancel: () -> Unit
) {
    val category = TdLibTelegramGateway.categorizeFile(task.fileName, task.mimeType)
    val total = task.totalBytes.coerceAtLeast(1L)
    val progress = (task.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val percent = if (task.status == TransferStatus.COMPLETED) 100 else (progress * 100).toInt()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(categoryPastelColor(category)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon(category),
                        contentDescription = null,
                        tint = categoryTintColor(category)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (task.type == TransferType.UPLOAD) {
                                Icons.Outlined.ArrowUpward
                            } else {
                                Icons.Outlined.ArrowDownward
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = task.fileName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    val subtitle = when (task.status) {
                        TransferStatus.QUEUED -> stringResource(R.string.transfer_queued)
                        TransferStatus.PAUSED -> stringResource(R.string.transfer_paused)
                        TransferStatus.FAILED -> task.errorMessage ?: "Error"
                        TransferStatus.CANCELLED -> stringResource(R.string.cancel)
                        else -> {
                            val speed = Formatters.formatSpeed(task.speedBytesPerSec)
                            val bytesText = "${Formatters.formatBytes(task.bytesTransferred)} / ${Formatters.formatBytes(task.totalBytes)}"
                            if (speed.isNotEmpty()) "$bytesText • $speed" else bytesText
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (task.status == TransferStatus.FAILED) NexoColors.ErrorRed else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                when (task.status) {
                    TransferStatus.COMPLETED -> {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(NexoColors.SuccessGreen),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    TransferStatus.RUNNING -> {
                        IconButton(onClick = onPause, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Outlined.PauseCircle, contentDescription = null)
                        }
                    }
                    TransferStatus.QUEUED -> {
                        IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cancel))
                        }
                    }
                    TransferStatus.PAUSED, TransferStatus.FAILED, TransferStatus.CANCELLED -> {
                        Row {
                            IconButton(onClick = onResumeOrRetry, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cancel))
                            }
                        }
                    }
                }
            }

            if (task.status == TransferStatus.RUNNING || task.status == TransferStatus.COMPLETED || task.status == TransferStatus.FAILED) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(
                        progress = { if (task.status == TransferStatus.COMPLETED) 1f else progress },
                        color = if (task.status == TransferStatus.FAILED) NexoColors.ErrorRed else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
