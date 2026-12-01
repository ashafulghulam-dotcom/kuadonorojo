package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarViewMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.MarriageSchedule
import com.example.data.StaffAccount
import com.example.util.CalendarEntryDisplayMode
import com.example.util.ExportImageFormat
import com.example.util.ImageExportHelper
import com.example.util.ImageSaveResult
import com.example.util.MonthlyCalendarA4LandscapePdfGenerator
import com.example.util.MonthlyCalendarPrintConfig
import com.example.util.MonthlyReportPdfGenerator
import com.example.util.PdfSaveResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthlyCalendarPrintSheet(
    schedules: List<MarriageSchedule>,
    penghuluAccounts: List<StaffAccount>,
    defaultPenghuluId: String? = null,
    onDismiss: () -> Unit,
    onPostMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val nowCal = remember { Calendar.getInstance() }
    var selectedYear by remember { mutableIntStateOf(nowCal.get(Calendar.YEAR)) }
    var selectedMonth by remember { mutableIntStateOf(nowCal.get(Calendar.MONTH) + 1) }
    var selectedPenghuluId by remember(defaultPenghuluId) { mutableStateOf(defaultPenghuluId) }
    var displayMode by remember { mutableStateOf(CalendarEntryDisplayMode.MODIN_AND_VILLAGE) }
    var colorCodeByPenghulu by remember { mutableStateOf(true) }
    var includeCancelled by remember { mutableStateOf(true) }
    var isProcessing by remember { mutableStateOf(false) }
    var showZoomPreview by remember { mutableStateOf(false) }

    val selectedPenghuluLabel = remember(selectedPenghuluId, penghuluAccounts) {
        if (selectedPenghuluId.isNullOrBlank()) {
            "Semua Penghulu"
        } else {
            penghuluAccounts.firstOrNull { it.id == selectedPenghuluId }?.officerName ?: "Penghulu KUA"
        }
    }

    val printConfig = remember(
        selectedYear,
        selectedMonth,
        selectedPenghuluId,
        selectedPenghuluLabel,
        displayMode,
        colorCodeByPenghulu,
        includeCancelled
    ) {
        MonthlyCalendarPrintConfig(
            year = selectedYear,
            month = selectedMonth,
            penghuluAccountId = selectedPenghuluId,
            penghuluLabel = selectedPenghuluLabel,
            displayMode = displayMode,
            colorCodeByPenghulu = colorCodeByPenghulu,
            includeCancelled = includeCancelled
        )
    }

    val filteredCount = remember(schedules, printConfig) {
        MonthlyCalendarA4LandscapePdfGenerator.filterSchedules(schedules, printConfig).size
    }

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(schedules, penghuluAccounts, printConfig) {
        val rendered = withContext(Dispatchers.Default) {
            MonthlyCalendarA4LandscapePdfGenerator.renderPreviewBitmap(
                config = printConfig,
                allSchedules = schedules,
                penghuluAccounts = penghuluAccounts,
                targetWidthPx = 1263
            )
        }
        previewBitmap = rendered
    }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessing = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = MonthlyCalendarA4LandscapePdfGenerator.buildPdfBytes(
                        config = printConfig,
                        allSchedules = schedules,
                        penghuluAccounts = penghuluAccounts
                    )
                    MonthlyReportPdfGenerator.writeToUri(context, uri, bytes).getOrThrow()
                }
            }
            isProcessing = false
            result.fold(
                onSuccess = {
                    onPostMessage(
                        "Jadwal Bulanan A4 Horizontal ${MonthlyReportPdfGenerator.monthName(selectedMonth)} $selectedYear berhasil disimpan."
                    )
                },
                onFailure = { err ->
                    onPostMessage("Gagal menyimpan PDF: ${err.localizedMessage ?: "terjadi kesalahan"}")
                }
            )
        }
    }

    var pendingExportImageFormat by remember { mutableStateOf(ExportImageFormat.JPG) }

    val createJpgLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/jpeg")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessing = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bmp = MonthlyCalendarA4LandscapePdfGenerator.renderHighResBitmap(
                        config = printConfig,
                        allSchedules = schedules,
                        penghuluAccounts = penghuluAccounts
                    )
                    try {
                        ImageExportHelper.writeImageToUri(context, uri, bmp, ExportImageFormat.JPG).getOrThrow()
                    } finally {
                        bmp.recycle()
                    }
                }
            }
            isProcessing = false
            result.fold(
                onSuccess = {
                    onPostMessage("Gambar JPG Jadwal Bulanan ${MonthlyReportPdfGenerator.monthName(selectedMonth)} $selectedYear berhasil disimpan.")
                },
                onFailure = { err ->
                    onPostMessage("Gagal menyimpan JPG: ${err.localizedMessage ?: "terjadi kesalahan"}")
                }
            )
        }
    }

    val createPngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessing = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bmp = MonthlyCalendarA4LandscapePdfGenerator.renderHighResBitmap(
                        config = printConfig,
                        allSchedules = schedules,
                        penghuluAccounts = penghuluAccounts
                    )
                    try {
                        ImageExportHelper.writeImageToUri(context, uri, bmp, ExportImageFormat.PNG).getOrThrow()
                    } finally {
                        bmp.recycle()
                    }
                }
            }
            isProcessing = false
            result.fold(
                onSuccess = {
                    onPostMessage("Gambar PNG Jadwal Bulanan ${MonthlyReportPdfGenerator.monthName(selectedMonth)} $selectedYear berhasil disimpan.")
                },
                onFailure = { err ->
                    onPostMessage("Gagal menyimpan PNG: ${err.localizedMessage ?: "terjadi kesalahan"}")
                }
            )
        }
    }

    fun downloadCalendarImage(format: ExportImageFormat) {
        pendingExportImageFormat = format
        scope.launch {
            isProcessing = true
            val fileName = MonthlyCalendarA4LandscapePdfGenerator.suggestedImageFileName(printConfig, format)
            val saveResult = withContext(Dispatchers.IO) {
                runCatching {
                    val bmp = MonthlyCalendarA4LandscapePdfGenerator.renderHighResBitmap(
                        config = printConfig,
                        allSchedules = schedules,
                        penghuluAccounts = penghuluAccounts
                    )
                    try {
                        ImageExportHelper.saveImageToGallery(
                            context = context,
                            bitmap = bmp,
                            fileName = fileName,
                            format = format,
                            subFolder = "KUA Donorojo"
                        )
                    } finally {
                        bmp.recycle()
                    }
                }.getOrElse { err ->
                    ImageSaveResult.Failure(err.localizedMessage ?: "Gagal membuat gambar ${format.label}.")
                }
            }
            isProcessing = false
            when (saveResult) {
                is ImageSaveResult.SavedToGallery -> {
                    onPostMessage("Jadwal Bulanan ${format.label} tersimpan di Galeri (${saveResult.folderLabel}): ${saveResult.fileName}")
                }
                is ImageSaveResult.RequiresDocumentPicker -> {
                    if (format == ExportImageFormat.JPG) {
                        createJpgLauncher.launch(fileName)
                    } else {
                        createPngLauncher.launch(fileName)
                    }
                }
                is ImageSaveResult.Failure -> {
                    onPostMessage(saveResult.message)
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Filled.CalendarViewMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(11.dp)
                            .size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Jadwal Bulanan A4 Horizontal",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Format papan jadwal 6 kolom KUA Donorojo siap unduh PDF, JPG/PNG & cetak landscape.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Year & Month Selector
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Periode Jadwal",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = { selectedYear = (selectedYear - 1).coerceAtLeast(2020) },
                                modifier = Modifier.testTag("calendar_print_prev_year")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ChevronLeft,
                                    contentDescription = "Tahun sebelumnya"
                                )
                            }
                            Text(
                                text = selectedYear.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            IconButton(
                                onClick = { selectedYear = (selectedYear + 1).coerceAtMost(2050) },
                                modifier = Modifier.testTag("calendar_print_next_year")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = "Tahun berikutnya"
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MonthlyReportPdfGenerator.INDONESIAN_MONTHS.forEachIndexed { idx, label ->
                            val monthNum = idx + 1
                            FilterChip(
                                selected = selectedMonth == monthNum,
                                onClick = { selectedMonth = monthNum },
                                label = { Text(label.take(3)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("calendar_print_month_$monthNum")
                            )
                        }
                    }
                }
            }

            // Penghulu Scope Filter
            if (penghuluAccounts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Cakupan Penghulu",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedPenghuluId == null,
                            onClick = { selectedPenghuluId = null },
                            label = { Text("Semua Penghulu") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("calendar_print_penghulu_all")
                        )
                        penghuluAccounts.forEach { acc ->
                            FilterChip(
                                selected = selectedPenghuluId == acc.id,
                                onClick = { selectedPenghuluId = acc.id },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Person,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = { Text(acc.officerName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("calendar_print_penghulu_${acc.id}")
                            )
                        }
                    }
                }
            }

            // Format & Color Options
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Tampilan Isi Kotak Tanggal",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalendarEntryDisplayMode.entries.forEach { mode ->
                        FilterChip(
                            selected = displayMode == mode,
                            onClick = { displayMode = mode },
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("calendar_print_mode_${mode.name}")
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = colorCodeByPenghulu,
                        onClick = { colorCodeByPenghulu = !colorCodeByPenghulu },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Palette,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Warna per Penghulu") },
                        modifier = Modifier.testTag("calendar_print_toggle_color")
                    )
                    FilterChip(
                        selected = includeCancelled,
                        onClick = { includeCancelled = !includeCancelled },
                        leadingIcon = if (includeCancelled) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else {
                            null
                        },
                        label = { Text("Tampilkan Batal (Coret)") },
                        modifier = Modifier.testTag("calendar_print_toggle_cancelled")
                    )
                }
            }

            // Live A4 Horizontal Paper Preview (exact match to printed PDF)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pratinjau Kertas A4 Horizontal ($filteredCount jadwal)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Ketuk untuk perbesar",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(
                            MonthlyCalendarA4LandscapePdfGenerator.A4_LANDSCAPE_WIDTH_PT.toFloat() /
                                MonthlyCalendarA4LandscapePdfGenerator.A4_LANDSCAPE_HEIGHT_PT.toFloat()
                        )
                        .clickable { showZoomPreview = true }
                        .testTag("calendar_print_live_preview")
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = previewBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Pratinjau Jadwal Bulanan A4 Horizontal",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Black.copy(alpha = 0.58f),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ZoomIn,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Perbesar",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        } else {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    }
                }
            }

            // Primary Action Buttons: Download PDF & Print A4 Horizontal
            Button(
                onClick = {
                    scope.launch {
                        isProcessing = true
                        val fileName = MonthlyCalendarA4LandscapePdfGenerator.suggestedFileName(printConfig)
                        val saveResult = withContext(Dispatchers.IO) {
                            runCatching {
                                val bytes = MonthlyCalendarA4LandscapePdfGenerator.buildPdfBytes(
                                    config = printConfig,
                                    allSchedules = schedules,
                                    penghuluAccounts = penghuluAccounts
                                )
                                MonthlyReportPdfGenerator.saveToDownloads(context, bytes, fileName)
                            }.getOrElse { err ->
                                PdfSaveResult.Failure(err.localizedMessage ?: "Gagal membuat file PDF.")
                            }
                        }
                        isProcessing = false
                        when (saveResult) {
                            is PdfSaveResult.SavedToDownloads -> {
                                onPostMessage("PDF A4 Horizontal tersimpan di folder Download: ${saveResult.fileName}")
                            }
                            is PdfSaveResult.RequiresDocumentPicker -> {
                                createPdfLauncher.launch(fileName)
                            }
                            is PdfSaveResult.Failure -> {
                                onPostMessage(saveResult.message)
                            }
                        }
                    }
                },
                enabled = !isProcessing,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("calendar_print_download_pdf_button")
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Menyiapkan PDF A4 Horizontal...")
                } else {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Download PDF (A4 Horizontal)", fontWeight = FontWeight.Bold)
                }
            }

            // High-Res Image Downloads (JPG & PNG ready for Gallery/WhatsApp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { downloadCalendarImage(ExportImageFormat.JPG) },
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("calendar_print_download_jpg_button")
                ) {
                    Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Download JPG", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = { downloadCalendarImage(ExportImageFormat.PNG) },
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("calendar_print_download_png_button")
                ) {
                    Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Download PNG", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val res = MonthlyCalendarA4LandscapePdfGenerator.launchA4LandscapePrintJob(
                            context = context,
                            config = printConfig,
                            allSchedules = schedules,
                            penghuluAccounts = penghuluAccounts
                        )
                        res.onFailure { err ->
                            onPostMessage(err.localizedMessage ?: "Gagal membuka dialog cetak A4.")
                        }
                    },
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("calendar_print_direct_button")
                ) {
                    Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Print A4 Horizontal", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = {
                        val fileName = MonthlyCalendarA4LandscapePdfGenerator.suggestedFileName(printConfig)
                        createPdfLauncher.launch(fileName)
                    },
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("calendar_print_save_as_button")
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Simpan PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    // Full-screen pinch-to-zoom preview dialog
    if (showZoomPreview && previewBitmap != null) {
        Dialog(
            onDismissRequest = { showZoomPreview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }
            val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                scale = (scale * zoomChange).coerceIn(1f, 3.5f)
                offset = if (scale > 1f) offset + panChange else Offset.Zero
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f))
                    .padding(16.dp)
            ) {
                Image(
                    bitmap = previewBitmap!!.asImageBitmap(),
                    contentDescription = "Pratinjau Penuh Jadwal Bulanan A4 Horizontal",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .align(Alignment.Center)
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                        .transformable(state = transformState)
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 24.dp)
                ) {
                    IconButton(
                        onClick = { showZoomPreview = false },
                        modifier = Modifier.testTag("calendar_print_close_zoom_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Tutup pratinjau",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}
