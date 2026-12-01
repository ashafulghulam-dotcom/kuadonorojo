package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MarriageSchedule
import com.example.data.formatIndonesianDate
import com.example.util.ExportImageFormat
import com.example.util.KehendakNikahPosterGenerator
import com.example.util.MonthlyGallerySaveResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun KehendakNikahMonthlyTab(
    schedules: List<MarriageSchedule>,
    initialMonth: Int,
    initialYear: Int,
    onInspectCouple: (MarriageSchedule) -> Unit,
    onPostMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedMonth by remember(initialMonth) { mutableIntStateOf(initialMonth.coerceIn(1, 12)) }
    var selectedYear by remember(initialYear) { mutableIntStateOf(initialYear) }
    var monthDropdownExpanded by remember { mutableStateOf(false) }
    var yearDropdownExpanded by remember { mutableStateOf(false) }

    var isExporting by remember { mutableStateOf(false) }
    var exportTaskLabel by remember { mutableStateOf("") }
    var progressDone by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(0) }
    var pendingZipFormat by remember { mutableStateOf(ExportImageFormat.JPG) }

    val availableYears = remember(schedules, initialYear) {
        val fromData = schedules.mapNotNull { it.weddingDate.take(4).toIntOrNull() }
        val baseRange = ((initialYear - 2)..(initialYear + 2)).toList()
        (fromData + baseRange).distinct().sorted()
    }

    val monthlySchedules = remember(schedules, selectedMonth, selectedYear) {
        KehendakNikahPosterGenerator.filterSchedulesForMonth(
            schedules = schedules,
            month = selectedMonth,
            year = selectedYear
        )
    }

    val monthLabel = remember(selectedMonth, selectedYear) {
        "${KehendakNikahPosterGenerator.monthName(selectedMonth)} $selectedYear"
    }

    val createMonthlyPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri == null || monthlySchedules.isEmpty()) return@rememberLauncherForActivityResult
        val targetList = monthlySchedules
        val targetMonth = selectedMonth
        val targetYear = selectedYear
        val targetLabel = monthLabel
        scope.launch {
            isExporting = true
            exportTaskLabel = "Menyusun PDF 1 Bulan ($targetLabel)..."
            progressDone = 0
            progressTotal = targetList.size
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        KehendakNikahPosterGenerator.writeMonthlyPdfToStream(
                            context = context,
                            schedules = targetList,
                            month = targetMonth,
                            year = targetYear,
                            outputStream = os,
                            onProgress = { done, total ->
                                scope.launch {
                                    progressDone = done
                                    progressTotal = total
                                }
                            }
                        )
                    } ?: error("Gagal membuka lokasi penyimpanan PDF.")
                }
            }
            isExporting = false
            exportTaskLabel = ""
            result.fold(
                onSuccess = {
                    onPostMessage(
                        "PDF Pengumuman Kehendak Nikah $targetLabel (${targetList.size} catin) berhasil disimpan."
                    )
                },
                onFailure = { err ->
                    onPostMessage("Gagal menyimpan PDF bulanan: ${err.localizedMessage ?: "terjadi kesalahan"}")
                }
            )
        }
    }

    val createMonthlyZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri == null || monthlySchedules.isEmpty()) return@rememberLauncherForActivityResult
        val targetList = monthlySchedules
        val targetLabel = monthLabel
        val format = pendingZipFormat
        scope.launch {
            isExporting = true
            exportTaskLabel = "Mengemas ZIP ${format.label} ($targetLabel)..."
            progressDone = 0
            progressTotal = targetList.size
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        KehendakNikahPosterGenerator.writeMonthlyZipToStream(
                            context = context,
                            schedules = targetList,
                            format = format,
                            outputStream = os,
                            onProgress = { done, total ->
                                scope.launch {
                                    progressDone = done
                                    progressTotal = total
                                }
                            }
                        )
                    } ?: error("Gagal membuka lokasi penyimpanan ZIP.")
                }
            }
            isExporting = false
            exportTaskLabel = ""
            result.fold(
                onSuccess = {
                    onPostMessage(
                        "Arsip ZIP Pengumuman Kehendak Nikah $targetLabel (${targetList.size} poster ${format.label}) berhasil disimpan."
                    )
                },
                onFailure = { err ->
                    onPostMessage("Gagal menyimpan ZIP bulanan: ${err.localizedMessage ?: "terjadi kesalahan"}")
                }
            )
        }
    }

    fun startGalleryBatchDownload(format: ExportImageFormat) {
        if (monthlySchedules.isEmpty()) {
            onPostMessage("Tidak ada jadwal nikah aktif pada bulan $monthLabel.")
            return
        }
        val targetList = monthlySchedules
        val targetMonth = selectedMonth
        val targetYear = selectedYear
        val targetLabel = monthLabel
        scope.launch {
            isExporting = true
            exportTaskLabel = "Menyimpan ${targetList.size} poster ${format.label} ke Galeri..."
            progressDone = 0
            progressTotal = targetList.size
            val saveResult = withContext(Dispatchers.IO) {
                KehendakNikahPosterGenerator.saveMonthlyPostersToGallery(
                    context = context,
                    schedules = targetList,
                    month = targetMonth,
                    year = targetYear,
                    format = format,
                    onProgress = { done, total ->
                        scope.launch {
                            progressDone = done
                            progressTotal = total
                        }
                    }
                )
            }
            isExporting = false
            exportTaskLabel = ""
            when (saveResult) {
                is MonthlyGallerySaveResult.Completed -> {
                    val suffix = if (saveResult.failedCount > 0) {
                        " (${saveResult.failedCount} gagal)"
                    } else {
                        ""
                    }
                    onPostMessage(
                        "${saveResult.savedCount} poster Pengumuman Kehendak Nikah $targetLabel (${format.label}) tersimpan di Galeri (${saveResult.folderLabel})$suffix."
                    )
                }
                is MonthlyGallerySaveResult.RequiresZipFallback -> {
                    pendingZipFormat = format
                    createMonthlyZipLauncher.launch(
                        KehendakNikahPosterGenerator.suggestedMonthlyZipFileName(targetMonth, targetYear)
                    )
                }
                is MonthlyGallerySaveResult.Failure -> {
                    onPostMessage(saveResult.message)
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Month & Year Picker Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(modifier = Modifier.weight(1.45f)) {
                OutlinedTextField(
                    value = KehendakNikahPosterGenerator.monthName(selectedMonth),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Bulan") },
                    leadingIcon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null) },
                    trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("kehendak_monthly_month_picker")
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable(enabled = !isExporting) { monthDropdownExpanded = true }
                )
                DropdownMenu(
                    expanded = monthDropdownExpanded,
                    onDismissRequest = { monthDropdownExpanded = false }
                ) {
                    KehendakNikahPosterGenerator.INDONESIAN_MONTHS.forEachIndexed { idx, name ->
                        DropdownMenuItem(
                            text = { Text(name) },
                            onClick = {
                                selectedMonth = idx + 1
                                monthDropdownExpanded = false
                            }
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                OutlinedTextField(
                    value = selectedYear.toString(),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Tahun") },
                    trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("kehendak_monthly_year_picker")
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable(enabled = !isExporting) { yearDropdownExpanded = true }
                )
                DropdownMenu(
                    expanded = yearDropdownExpanded,
                    onDismissRequest = { yearDropdownExpanded = false }
                ) {
                    availableYears.forEach { yr ->
                        DropdownMenuItem(
                            text = { Text(yr.toString()) },
                            onClick = {
                                selectedYear = yr
                                yearDropdownExpanded = false
                            }
                        )
                    }
                }
            }
        }

        // Monthly Summary Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Periode $monthLabel",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (monthlySchedules.isEmpty()) {
                            "Belum ada pendaftaran nikah aktif pada bulan ini."
                        } else {
                            "Siap mengunduh ${monthlySchedules.size} poster resmi Pengumuman Kehendak Nikah sekaligus."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = "${monthlySchedules.size} Catin",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Live Progress Bar during batch generation
        if (isExporting) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = exportTaskLabel.ifBlank { "Memproses poster bulanan..." },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$progressDone / $progressTotal",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    val fraction = if (progressTotal > 0) {
                        (progressDone.toFloat() / progressTotal.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Action Buttons
        Button(
            onClick = { startGalleryBatchDownload(ExportImageFormat.JPG) },
            enabled = !isExporting && monthlySchedules.isNotEmpty(),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(vertical = 14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("kehendak_monthly_download_gallery_jpg_button")
        ) {
            if (isExporting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Memproses ($progressDone/$progressTotal)...")
            } else {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Download Semua ke Galeri (${monthlySchedules.size} JPG)",
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    createMonthlyPdfLauncher.launch(
                        KehendakNikahPosterGenerator.suggestedMonthlyPdfFileName(selectedMonth, selectedYear)
                    )
                },
                enabled = !isExporting && monthlySchedules.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("kehendak_monthly_download_pdf_button")
            ) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("PDF 1 Bulan", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            OutlinedButton(
                onClick = {
                    pendingZipFormat = ExportImageFormat.JPG
                    createMonthlyZipLauncher.launch(
                        KehendakNikahPosterGenerator.suggestedMonthlyZipFileName(selectedMonth, selectedYear)
                    )
                },
                enabled = !isExporting && monthlySchedules.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("kehendak_monthly_download_zip_button")
            ) {
                Icon(Icons.Filled.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("ZIP 1 Bulan", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        OutlinedButton(
            onClick = { startGalleryBatchDownload(ExportImageFormat.PNG) },
            enabled = !isExporting && monthlySchedules.isNotEmpty(),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(vertical = 11.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("kehendak_monthly_download_gallery_png_button")
        ) {
            Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Download Semua ke Galeri (${monthlySchedules.size} PNG)",
                fontWeight = FontWeight.Medium
            )
        }

        // Included Couples List
        if (monthlySchedules.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Daftar Catin Bulan $monthLabel (${monthlySchedules.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        monthlySchedules.forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isExporting) { onInspectCouple(item) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = (idx + 1).toString().padStart(2, '0'),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${item.groomName} & ${item.brideName}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${formatIndonesianDate(item.weddingDate)} • ${item.weddingTime} WIB • ${item.villageName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Lihat poster catin",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (idx < monthlySchedules.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            }
        }
    }
}
