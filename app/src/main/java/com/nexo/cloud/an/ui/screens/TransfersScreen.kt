package com.nexo.cloud.an.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.unit.sp
import com.nexo.cloud.an.R
import com.nexo.cloud.an.core.data.local.TransferTaskEntity
import com.nexo.cloud.an.core.model.TransferStatus
import com.nexo.cloud.an.core.model.TransferType
import com.nexo.cloud.an.core.telegram.TdLibTelegramGateway
import com.nexo.cloud.an.ui.components.FeatureDiscoveryBanner
import com.nexo.cloud.an.ui.components.NexoBentoCard
import com.nexo.cloud.an.ui.components.categoryAccentColor
import com.nexo.cloud.an.ui.components.categoryContainerColor
import com.nexo.cloud.an.ui.components.categoryIcon
import com.nexo.cloud.an.ui.theme.MonoFontFamily
import com.nexo.cloud.an.ui.theme.NexoColors
import com.nexo.cloud.an.ui.util.Formatters

@Composable
fun TransfersScreen(
    transfers: List<TransferTaskEntity>,
    isNetworkAvailable: Boolean = true,
    floodWaitUntilMs: Long = 0L,
    showDiscoveryBanner: Boolean,
    onDismissDiscovery: () -> Unit,
    onSkipDiscovery: () -> Unit,
    onPause: (String) -> Unit,
    onResumeOrRetry: (String) -> Unit,
    onPauseAll: () -> Unit = {},
    onRetryAllFailed: () -> Unit = {},
    onCancel: (String) -> Unit,
    onClearActive: () -> Unit,
    onClearCompleted: () -> Unit,
    onClearFailed: () -> Unit,
    onClearFinished: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var floodRemainingSec by remember(floodWaitUntilMs) {
        mutableIntStateOf(((floodWaitUntilMs - System.currentTimeMillis()).coerceAtLeast(0L) / 1000L).toInt())
    }
    LaunchedEffect(floodWaitUntilMs) {
        while (true) {
            val remMs = (floodWaitUntilMs - System.currentTimeMillis()).coerceAtLeast(0L)
            floodRemainingSec = ((remMs + 999L) / 1000L).toInt()
            if (remMs <= 0L) break
            kotlinx.coroutines.delay(500L)
        }
    }

    val activeList = remember(transfers) {
        sortActiveTransfers(
            transfers.filter {
                it.status in listOf(TransferStatus.QUEUED, TransferStatus.RUNNING, TransferStatus.PAUSED)
            }
        )
    }
    val completedList = remember(transfers) {
        transfers.filter { it.status == TransferStatus.COMPLETED }
            .sortedByDescending { it.updatedAt }
    }
    val failedList = remember(transfers) {
        transfers.filter {
            it.status == TransferStatus.FAILED || it.status == TransferStatus.CANCELLED
        }.sortedByDescending { it.updatedAt }
    }

    val hasRunningOrQueued = activeList.any {
        it.status == TransferStatus.RUNNING || it.status == TransferStatus.QUEUED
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
            .padding(top = 12.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.transfers_title),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.weight(1f)
            )
            if (selectedTab == 0 && hasRunningOrQueued) {
                OutlinedButton(
                    onClick = onPauseAll,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("transfers_pause_all_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PauseCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.transfer_pause_all),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            } else if (selectedTab == 2 && failedList.isNotEmpty()) {
                FilledTonalButton(
                    onClick = onRetryAllFailed,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("transfers_retry_all_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.transfer_retry_all),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }

            val showClearButton = when (selectedTab) {
                0 -> activeList.isNotEmpty()
                1 -> completedList.isNotEmpty()
                else -> failedList.isNotEmpty()
            }
            if (showClearButton) {
                FilledTonalButton(
                    onClick = {
                        when (selectedTab) {
                            0 -> onClearActive()
                            1 -> onClearCompleted()
                            else -> onClearFailed()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("transfers_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CleaningServices,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when (selectedTab) {
                            0 -> stringResource(R.string.transfer_clear_active)
                            1 -> stringResource(R.string.transfer_clear_done)
                            else -> stringResource(R.string.transfer_clear_failed)
                        },
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        if (!isNetworkAvailable) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = NexoColors.WarningAmber.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, NexoColors.WarningAmber.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("transfers_offline_banner")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WifiOff,
                        contentDescription = null,
                        tint = NexoColors.WarningAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.transfer_offline_banner),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (floodRemainingSec > 0) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, NexoColors.ErrorRed.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("transfers_flood_wait_banner")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.HourglassTop,
                        contentDescription = null,
                        tint = NexoColors.ErrorRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.flood_wait_paused, floodRemainingSec),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (showDiscoveryBanner) {
            Spacer(modifier = Modifier.height(12.dp))
            FeatureDiscoveryBanner(
                message = stringResource(R.string.discovery_step_transfers),
                onGotIt = onDismissDiscovery,
                onDismissAll = onSkipDiscovery
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Segmented Pill Tab Bar
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(4.dp)
            ) {
                SegmentedTransferTab(
                    label = stringResource(R.string.transfers_active, activeList.size),
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("transfers_tab_active")
                )
                SegmentedTransferTab(
                    label = stringResource(R.string.transfers_completed, completedList.size),
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("transfers_tab_completed")
                )
                SegmentedTransferTab(
                    label = stringResource(R.string.transfers_failed, failedList.size),
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("transfers_tab_failed")
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (shownList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                NexoBentoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SwapVert,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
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
private fun SegmentedTransferTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        modifier = modifier.height(40.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
    val rawProgress = (task.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = if (task.status == TransferStatus.COMPLETED) 1f else rawProgress,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "transfer_progress"
    )
    val percent = if (task.status == TransferStatus.COMPLETED) 100 else (rawProgress * 100).toInt()

    NexoBentoCard(
        cornerRadius = 18.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(categoryContainerColor(category)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon(category),
                        contentDescription = null,
                        tint = categoryAccentColor(category),
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (task.type == TransferType.UPLOAD) {
                                    Icons.Outlined.ArrowUpward
                                } else {
                                    Icons.Outlined.ArrowDownward
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = task.fileName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    val subtitle = when (task.status) {
                        TransferStatus.QUEUED -> stringResource(R.string.transfer_queued)
                        TransferStatus.PAUSED -> stringResource(R.string.transfer_paused)
                        TransferStatus.FAILED -> task.errorMessage ?: "Error"
                        TransferStatus.CANCELLED -> stringResource(R.string.cancel)
                        else -> {
                            val speed = Formatters.formatSpeed(task.speedBytesPerSec)
                            val bytesText = "${Formatters.formatBytes(task.bytesTransferred)} / ${Formatters.formatBytes(task.totalBytes)}"
                            val etaText = if (task.status == TransferStatus.RUNNING && task.speedBytesPerSec > 0L && task.totalBytes > task.bytesTransferred) {
                                val etaSec = (task.totalBytes - task.bytesTransferred) / task.speedBytesPerSec
                                Formatters.formatEta(etaSec)
                            } else ""
                            buildString {
                                append(bytesText)
                                if (speed.isNotEmpty()) append(" • $speed")
                                if (etaText.isNotEmpty()) append(" • ~$etaText")
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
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
                                .size(32.dp)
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
                        IconButton(onClick = onPause, modifier = Modifier.size(40.dp)) {
                            Icon(
                                Icons.Outlined.PauseCircle,
                                contentDescription = stringResource(R.string.transfer_paused),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    TransferStatus.QUEUED -> {
                        IconButton(onClick = onCancel, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cancel))
                        }
                    }
                    TransferStatus.PAUSED, TransferStatus.FAILED, TransferStatus.CANCELLED -> {
                        Row {
                            IconButton(onClick = onResumeOrRetry, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = onCancel, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cancel))
                            }
                        }
                    }
                }
            }

            if (task.status == TransferStatus.RUNNING || task.status == TransferStatus.COMPLETED || task.status == TransferStatus.FAILED) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        color = when (task.status) {
                            TransferStatus.FAILED -> NexoColors.ErrorRed
                            TransferStatus.COMPLETED -> NexoColors.SuccessGreen
                            else -> MaterialTheme.colorScheme.primary
                        },
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .height(7.dp)
                            .clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "$percent%",
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

internal fun sortActiveTransfers(tasks: List<TransferTaskEntity>): List<TransferTaskEntity> {
    return tasks.sortedWith(
        compareBy<TransferTaskEntity> { task ->
            when {
                task.status == TransferStatus.RUNNING && task.type == TransferType.UPLOAD -> 0
                task.status == TransferStatus.RUNNING -> 1
                task.status == TransferStatus.QUEUED && task.type == TransferType.UPLOAD -> 2
                task.status == TransferStatus.QUEUED -> 3
                else -> 4
            }
        }.thenBy { task ->
            if (task.status == TransferStatus.PAUSED) -task.updatedAt else task.createdAt
        }.thenBy { it.taskId }
    )
}
