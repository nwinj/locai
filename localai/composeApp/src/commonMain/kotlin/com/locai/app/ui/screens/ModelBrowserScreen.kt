package com.locai.app.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locai.app.data.model.AiModel
import com.locai.app.data.model.CheckState
import com.locai.app.data.model.CompatibilityEvaluator
import com.locai.app.data.model.CompatibilityStatus
import com.locai.app.data.model.DeviceSpecs
import com.locai.app.data.model.DownloadState
import com.locai.app.data.model.ModelCategory
import com.locai.app.platform.rememberGgufFilePicker
import com.locai.app.ui.MainUiState
import com.locai.app.ui.ModelUiItem
import com.locai.app.ui.components.CompatibilityBadge
import com.locai.app.ui.theme.LocAiAmber
import com.locai.app.ui.theme.LocAiEmerald
import com.locai.app.ui.theme.LocAiRed

private enum class BrowserFilter(val label: String) {
    RECOMMENDED("Best for This Device"),
    ALL("All Models"),
    ULTRA_LIGHT("Ultra-Light (<1B)"),
    BALANCED("1B – 2B"),
    CODING("Coding"),
    DOWNLOADED("Saved Offline")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelBrowserScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onRefreshSpecs: () -> Unit,
    onDownloadModel: (AiModel) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeleteModel: (AiModel) -> Unit,
    onLoadModel: (AiModel) -> Unit,
    onUnloadModel: () -> Unit,
    onImportLocalGguf: (String) -> Unit
) {
    var selectedFilter by remember { mutableStateOf(BrowserFilter.RECOMMENDED) }
    var searchQuery by remember { mutableStateOf("") }
    var inspectedItem by remember { mutableStateOf<ModelUiItem?>(null) }

    LaunchedEffect(Unit) {
        onRefreshSpecs()
    }

    val openFilePicker = rememberGgufFilePicker { picked ->
        if (!picked.isNullOrBlank()) {
            onImportLocalGguf(picked)
        }
    }

    val filteredModels = remember(uiState.models, selectedFilter, searchQuery) {
        val searched = if (searchQuery.isBlank()) {
            uiState.models
        } else {
            uiState.models.filter {
                it.model.name.contains(searchQuery, ignoreCase = true) ||
                    it.model.family.contains(searchQuery, ignoreCase = true) ||
                    it.model.description.contains(searchQuery, ignoreCase = true)
            }
        }

        when (selectedFilter) {
            BrowserFilter.RECOMMENDED -> searched
                .filter { it.compatibility.status != CompatibilityStatus.NOT_COMPATIBLE }
                .sortedByDescending { it.compatibility.score }
            BrowserFilter.ALL -> searched
            BrowserFilter.ULTRA_LIGHT -> searched.filter { it.model.parameterBillions < 1.0f }
            BrowserFilter.BALANCED -> searched.filter { it.model.parameterBillions in 1.0f..2.0f }
            BrowserFilter.CODING -> searched.filter { it.model.category == ModelCategory.CODING }
            BrowserFilter.DOWNLOADED -> searched.filter { it.isDownloaded }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                modifier = Modifier.statusBarsPadding(),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Browse AI Models",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${uiState.deviceSpecs.os.label} Offline Compatibility Advisor",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRefreshSpecs) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Refresh RAM & storage"
                        )
                    }
                    IconButton(onClick = openFilePicker) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = "Import local .gguf file"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                DeviceReadinessCard(
                    specs = uiState.deviceSpecs,
                    recommendedCount = uiState.models.count {
                        it.compatibility.status == CompatibilityStatus.RECOMMENDED
                    },
                    onImportClick = openFilePicker
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search Qwen, Llama, Gemma, SmolLM2...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BrowserFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { selectedFilter = filter },
                                label = { Text(filter.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                }
            }

            if (filteredModels.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "No matching models in this filter",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Switch to 'All Models' to inspect heavier models or import a .gguf file directly from device files.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredModels, key = { it.model.id }) { item ->
                    ModelCatalogCard(
                        item = item,
                        onCardClick = { inspectedItem = item },
                        onDownload = { onDownloadModel(item.model) },
                        onCancelDownload = { onCancelDownload(item.model.id) },
                        onLoad = {
                            onLoadModel(item.model)
                            onBack()
                        },
                        onUnload = onUnloadModel,
                        onDelete = { onDeleteModel(item.model) }
                    )
                }
            }
        }
    }

    inspectedItem?.let { current ->
        val latest = uiState.models.firstOrNull { it.model.id == current.model.id } ?: current
        ModalBottomSheet(
            onDismissRequest = { inspectedItem = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            CompatibilityReportSheet(
                item = latest,
                onDownload = { onDownloadModel(latest.model) },
                onLoad = {
                    onLoadModel(latest.model)
                    inspectedItem = null
                    onBack()
                },
                onDelete = {
                    onDeleteModel(latest.model)
                    inspectedItem = null
                }
            )
        }
    }
}

@Composable
private fun DeviceReadinessCard(
    specs: DeviceSpecs,
    recommendedCount: Int,
    onImportClick: () -> Unit
) {
    val usedRamRatio = if (specs.totalRamBytes > 0L) {
        ((specs.totalRamBytes - specs.availableRamBytes).toFloat() / specs.totalRamBytes).coerceIn(0f, 1f)
    } else 0f

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = specs.displayDeviceName,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${specs.tier.label} • ${specs.socName}${if (specs.hasMetalGpu) " • Metal" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "$recommendedCount Ideal Fits",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "RAM: ${CompatibilityEvaluator.formatBytes(specs.availableRamBytes)} avail / ${CompatibilityEvaluator.formatBytes(specs.totalRamBytes)}",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        text = "Storage: ${CompatibilityEvaluator.formatBytes(specs.freeStorageBytes)} free",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LinearProgressIndicator(
                    progress = { usedRamRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            Text(
                text = specs.tier.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedButton(
                onClick = onImportClick,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Import Local .GGUF Model (Zero Internet)")
            }
        }
    }
}

@Composable
private fun ModelCatalogCard(
    item: ModelUiItem,
    onCardClick: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onLoad: () -> Unit,
    onUnload: () -> Unit,
    onDelete: () -> Unit
) {
    val model = item.model
    val report = item.compatibility

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (item.isLoaded) 1.5.dp else 1.dp,
                color = if (item.isLoaded) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onCardClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = model.name,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${model.parameterLabel} • ${model.quantization} • ${CompatibilityEvaluator.formatBytes(model.fileSizeBytes)} • ${report.estimatedSpeedLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                CompatibilityBadge(status = report.status, compact = true)
            }

            Text(
                text = report.headline,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = when (report.status) {
                    CompatibilityStatus.RECOMMENDED -> LocAiEmerald
                    CompatibilityStatus.COMPATIBLE_TIGHT -> LocAiAmber
                    CompatibilityStatus.NOT_COMPATIBLE -> LocAiRed
                }
            )

            Text(
                text = model.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            when (val dl = item.downloadState) {
                is DownloadState.Downloading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { dl.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${CompatibilityEvaluator.formatBytes(dl.bytesDownloaded)} / ${CompatibilityEvaluator.formatBytes(dl.totalBytes)} (${CompatibilityEvaluator.formatBytes(dl.speedBytesPerSec)}/s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = onCancelDownload,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Cancel,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Cancel", fontSize = 12.sp)
                            }
                        }
                    }
                }
                is DownloadState.Failed -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Error: ${dl.error}",
                            style = MaterialTheme.typography.labelSmall,
                            color = LocAiRed,
                            modifier = Modifier.weight(1f),
                            maxLines = 2
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(onClick = onDownload, shape = RoundedCornerShape(10.dp)) {
                            Text("Retry")
                        }
                    }
                }
                DownloadState.Idle -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (item.isDownloaded) {
                            if (item.isLoaded) {
                                Button(
                                    onClick = onUnload,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onBackground
                                    )
                                ) {
                                    Text("Active in Chat (Tap to Unload)")
                                }
                            } else {
                                Button(
                                    onClick = onLoad,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Load & Chat Offline")
                                }
                            }
                            IconButton(onClick = onDelete) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete model",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Button(
                                onClick = onDownload,
                                enabled = report.status != CompatibilityStatus.NOT_COMPATIBLE,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (report.status == CompatibilityStatus.NOT_COMPATIBLE) {
                                        "Incompatible (${CompatibilityEvaluator.formatBytes(model.fileSizeBytes)})"
                                    } else {
                                        "Download (${CompatibilityEvaluator.formatBytes(model.fileSizeBytes)})"
                                    }
                                )
                            }
                            OutlinedButton(
                                onClick = onCardClick,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Why?")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompatibilityReportSheet(
    item: ModelUiItem,
    onDownload: () -> Unit,
    onLoad: () -> Unit,
    onDelete: () -> Unit
) {
    val model = item.model
    val report = item.compatibility

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = model.name,
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${model.family} • ${model.parameterLabel} • ${model.quantization} • Context ${model.contextLength}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            CompatibilityBadge(status = report.status, compact = false)
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Compatibility Score: ${report.score}/100",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = report.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Memory,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Est. RAM: ${CompatibilityEvaluator.formatBytes(report.estimatedRamBytes)}",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Speed,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = report.estimatedSpeedLabel,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Storage,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = CompatibilityEvaluator.formatBytes(model.fileSizeBytes),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Text(
            text = "Hardware Compatibility Breakdown",
            style = MaterialTheme.typography.titleMedium
        )
        report.checks.forEach { check ->
            val (icon, tint) = when (check.state) {
                CheckState.PASS -> Icons.Outlined.CheckCircle to LocAiEmerald
                CheckState.WARN -> Icons.Outlined.WarningAmber to LocAiAmber
                CheckState.FAIL -> Icons.Outlined.Cancel to LocAiRed
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp)
                )
                Column {
                    Text(
                        text = check.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = check.detail,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (item.isDownloaded) {
                Button(
                    onClick = onLoad,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Load & Chat Offline")
                }
                OutlinedButton(
                    onClick = onDelete,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Delete")
                }
            } else {
                Button(
                    onClick = onDownload,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        if (report.status == CompatibilityStatus.NOT_COMPATIBLE) {
                            "Download Anyway"
                        } else {
                            "Download Model (${CompatibilityEvaluator.formatBytes(model.fileSizeBytes)})"
                        }
                    )
                }
            }
        }
    }
}
