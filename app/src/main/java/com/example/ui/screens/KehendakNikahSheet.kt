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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.MarriageSchedule
import com.example.data.ValidationStatus
import com.example.data.WhatsAppAppPreference
import com.example.data.formatIndonesianDate
import com.example.data.todayIsoDate
import com.example.util.ExportImageFormat
import com.example.util.ImageExportHelper
import com.example.util.ImageSaveResult
import com.example.util.KehendakNikahPosterGenerator
import com.example.util.SmartReminderManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

private enum class KehendakNikahTabMode {
    SINGLE_COUPLE,
    MONTHLY_BATCH
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KehendakNikahSheet(
    schedules: List<MarriageSchedule>,
    initialScheduleId: String? = null,
    adminWhatsappNumber: String = "",
    appPreference: WhatsAppAppPreference = WhatsAppAppPreference.AUTO,
    onDismiss: () -> Unit,
    onPostMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val sortedSchedules = remember(schedules) {
        val today = todayIsoDate()
        val active = schedules.filter { it.resolvedStatus() != ValidationStatus.DIBATALKAN }
        val upcoming = active.filter { it.weddingDate >= today }
            .sortedWith(compareBy<MarriageSchedule> { it.weddingDate }.thenBy { it.weddingTime })
        val past = active.filter { it.weddingDate < today }
            .sortedWith(compareByDescending<MarriageSchedule> { it.weddingDate }.thenByDescending { it.weddingTime })
        upcoming + past
    }

    var searchQuery by remember { mutableStateOf("") }
    val filteredSchedules = remember(sortedSchedules, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            sortedSchedules
        } else {
            sortedSchedules.filter { s ->
                s.groomName.lowercase().contains(q) ||
                    s.brideName.lowercase().contains(q) ||
                    s.villageName.lowercase().contains(q) ||
                    s.registrationNumber.lowercase().contains(q) ||
                    s.groomWhatsapp.lowercase().contains(q) ||
                    s.brideWhatsapp.lowercase().contains(q) ||
                    s.catinWhatsapp.lowercase().contains(q)
            }
        }
    }

    var selectedScheduleId by remember(initialScheduleId, sortedSchedules) {
        mutableStateOf(
            initialScheduleId?.takeIf { id -> sortedSchedules.any { it.id == id } }
                ?: sortedSchedules.firstOrNull()?.id.orEmpty()
        )
    }
    val selectedSchedule = remember(selectedScheduleId, sortedSchedules, filteredSchedules) {
        sortedSchedules.firstOrNull { it.id == selectedScheduleId }
            ?: filteredSchedules.firstOrNull()
    }

    var activeTab by remember { mutableStateOf(KehendakNikahTabMode.SINGLE_COUPLE) }
    val initialMonthYear = remember(selectedSchedule) {
        val parts = selectedSchedule?.weddingDate?.split("-")
        val yr = parts?.getOrNull(0)?.toIntOrNull()
        val mo = parts?.getOrNull(1)?.toIntOrNull()
        if (yr != null && mo != null && mo in 1..12) {
            mo to yr
        } else {
            val cal = Calendar.getInstance()
            (cal.get(Calendar.MONTH) + 1) to cal.get(Calendar.YEAR)
        }
    }

    val groomSavedWa = selectedSchedule?.groomWhatsapp?.trim().orEmpty()
        .ifBlank { selectedSchedule?.catinWhatsapp?.trim().orEmpty() }
    val brideSavedWa = selectedSchedule?.brideWhatsapp?.trim().orEmpty()
    var selectedWaTarget by remember(selectedSchedule?.id) {
        mutableStateOf(
            if (groomSavedWa.isNotBlank() || brideSavedWa.isBlank()) "GROOM" else "BRIDE"
        )
    }
    var catinWaInput by remember(selectedSchedule?.id) {
        mutableStateOf(selectedSchedule?.primaryCatinWhatsapp().orEmpty())
    }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var showZoomPreview by remember { mutableStateOf(false) }

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(selectedSchedule) {
        val target = selectedSchedule
        if (target == null) {
            previewBitmap = null
        } else {
            val rendered = withContext(Dispatchers.Default) {
                KehendakNikahPosterGenerator.renderPosterBitmap(
                    context = context,
                    schedule = target,
                    targetWidthPx = 840
                )
            }
            previewBitmap = rendered
        }
    }

    val createJpgLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/jpeg")
    ) { uri ->
        val target = selectedSchedule ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessing = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bmp = KehendakNikahPosterGenerator.renderPosterBitmap(context, target)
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
                    onPostMessage("Poster Pengumuman Kehendak Nikah (JPG) berhasil disimpan.")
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
        val target = selectedSchedule ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessing = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bmp = KehendakNikahPosterGenerator.renderPosterBitmap(context, target)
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
                    onPostMessage("Poster Pengumuman Kehendak Nikah (PNG) berhasil disimpan.")
                },
                onFailure = { err ->
                    onPostMessage("Gagal menyimpan PNG: ${err.localizedMessage ?: "terjadi kesalahan"}")
                }
            )
        }
    }

    fun downloadPoster(format: ExportImageFormat) {
        val target = selectedSchedule ?: return
        scope.launch {
            isProcessing = true
            val fileName = KehendakNikahPosterGenerator.suggestedFileName(target, format)
            val saveResult = withContext(Dispatchers.IO) {
                runCatching {
                    val bmp = KehendakNikahPosterGenerator.renderPosterBitmap(context, target)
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
                    ImageSaveResult.Failure(err.localizedMessage ?: "Gagal menyimpan poster ${format.label}.")
                }
            }
            isProcessing = false
            when (saveResult) {
                is ImageSaveResult.SavedToGallery -> {
                    onPostMessage("Poster Kehendak Nikah (${format.label}) tersimpan di Galeri (${saveResult.folderLabel}).")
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
                        imageVector = Icons.Filled.Campaign,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(11.dp)
                            .size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pengumuman Kehendak Nikah",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "PMA No. 30 Tahun 2024 Pasal 9 Ayat 2 • Poster satuan WA Catin & download 1 bulan langsung.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (sortedSchedules.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Belum ada jadwal nikah aktif untuk dibuatkan Pengumuman Kehendak Nikah. Tambahkan pendaftaran nikah terlebih dahulu.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                // Mode Switcher: Per Catin vs Download 1 Bulan
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val singleSelected = activeTab == KehendakNikahTabMode.SINGLE_COUPLE
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (singleSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable { activeTab = KehendakNikahTabMode.SINGLE_COUPLE }
                                .testTag("kehendak_tab_single")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Person,
                                    contentDescription = null,
                                    tint = if (singleSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Per Catin (WA)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (singleSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        val monthlySelected = activeTab == KehendakNikahTabMode.MONTHLY_BATCH
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (monthlySelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable { activeTab = KehendakNikahTabMode.MONTHLY_BATCH }
                                .testTag("kehendak_tab_monthly")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CalendarMonth,
                                    contentDescription = null,
                                    tint = if (monthlySelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Download 1 Bulan",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (monthlySelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (activeTab == KehendakNikahTabMode.MONTHLY_BATCH) {
                    KehendakNikahMonthlyTab(
                        schedules = schedules,
                        initialMonth = initialMonthYear.first,
                        initialYear = initialMonthYear.second,
                        onInspectCouple = { couple ->
                            selectedScheduleId = couple.id
                            activeTab = KehendakNikahTabMode.SINGLE_COUPLE
                        },
                        onPostMessage = onPostMessage
                    )
                } else {
                // Search & Schedule Selector
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it.take(60) },
                    label = { Text("Cari Catin / Desa / No. Daftar") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("kehendak_nikah_search_input")
                )

                Box(modifier = Modifier.fillMaxWidth()) {
                    val selectedDisplay = selectedSchedule?.let {
                        "${it.groomName} & ${it.brideName} (${formatIndonesianDate(it.weddingDate)})"
                    } ?: "Pilih Calon Pengantin"
                    OutlinedTextField(
                        value = selectedDisplay,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Pilih Data Pendaftaran Nikah") },
                        trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("kehendak_nikah_schedule_picker")
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable { dropdownExpanded = true }
                    )
                    DropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false }
                    ) {
                        if (filteredSchedules.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Tidak ada hasil pencarian") },
                                onClick = { dropdownExpanded = false }
                            )
                        } else {
                            filteredSchedules.take(30).forEach { item ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                text = "${item.groomName} & ${item.brideName}",
                                                fontWeight = FontWeight.SemiBold,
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
                                    },
                                    onClick = {
                                        selectedScheduleId = item.id
                                        dropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Quick selector for Groom WA / Bride WA + Editable WA Input
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val groomSelected = selectedWaTarget == "GROOM"
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (groomSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            border = BorderStroke(
                                width = if (groomSelected) 1.5.dp else 1.dp,
                                color = if (groomSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable {
                                    selectedWaTarget = "GROOM"
                                    catinWaInput = groomSavedWa
                                }
                                .testTag("kehendak_nikah_pick_groom_wa")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "WA Calon Suami",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (groomSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = groomSavedWa.ifBlank { "Belum diisi" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (groomSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        val brideSelected = selectedWaTarget == "BRIDE"
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (brideSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            border = BorderStroke(
                                width = if (brideSelected) 1.5.dp else 1.dp,
                                color = if (brideSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable {
                                    selectedWaTarget = "BRIDE"
                                    catinWaInput = brideSavedWa
                                }
                                .testTag("kehendak_nikah_pick_bride_wa")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "WA Calon Istri",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (brideSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = brideSavedWa.ifBlank { "Belum diisi" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (brideSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    val targetLabel = if (selectedWaTarget == "BRIDE") "Calon Istri" else "Calon Suami"
                    OutlinedTextField(
                        value = catinWaInput,
                        onValueChange = { catinWaInput = it.filter { c -> c.isDigit() || c == '+' || c == ' ' || c == '-' }.take(30) },
                        label = { Text("Nomor WhatsApp Tujuan ($targetLabel)") },
                        placeholder = { Text("Contoh: 081234567890") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("kehendak_nikah_wa_catin_input")
                    )
                    Text(
                        text = if (catinWaInput.isBlank()) {
                            "Nomor WA $targetLabel belum diisi di formulir pendaftaran. Pilih tab lain atau ketik langsung di sini."
                        } else {
                            "Siap kirim poster & pesan Pengumuman Kehendak Nikah ke WA $targetLabel ($catinWaInput)."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (catinWaInput.isBlank()) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }

                // Live Poster Preview
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Pratinjau Poster Resmi",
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
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        shadowElevation = 4.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1122f / 1402f)
                            .clickable { showZoomPreview = true }
                            .testTag("kehendak_nikah_live_preview")
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            val bmp = previewBitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Pratinjau Poster Pengumuman Kehendak Nikah KUA Donorojo",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.Black.copy(alpha = 0.58f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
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

                // Primary Action: Send Poster + Caption directly to WhatsApp Catin
                Button(
                    onClick = {
                        val target = selectedSchedule ?: return@Button
                        scope.launch {
                            isProcessing = true
                            val caption = KehendakNikahPosterGenerator.formatWhatsAppCaption(
                                schedule = target,
                                adminWhatsappNumber = adminWhatsappNumber
                            )
                            val fileName = KehendakNikahPosterGenerator.suggestedFileName(
                                schedule = target,
                                format = ExportImageFormat.JPG
                            )
                            val shareResult = withContext(Dispatchers.IO) {
                                runCatching {
                                    val bmp = KehendakNikahPosterGenerator.renderPosterBitmap(context, target)
                                    try {
                                        ImageExportHelper.shareImageToWhatsApp(
                                            context = context,
                                            bitmap = bmp,
                                            fileName = fileName,
                                            format = ExportImageFormat.JPG,
                                            caption = caption,
                                            rawPhone = catinWaInput,
                                            appPreference = appPreference
                                        ).getOrThrow()
                                    } finally {
                                        bmp.recycle()
                                    }
                                }
                            }
                            isProcessing = false
                            shareResult.fold(
                                onSuccess = { appName ->
                                    if (catinWaInput.isNotBlank()) {
                                        onPostMessage("Membuka $appName dengan poster Pengumuman Kehendak Nikah untuk WA Catin ($catinWaInput).")
                                    } else {
                                        onPostMessage("Membuka $appName dengan poster Pengumuman Kehendak Nikah. Pilih kontak Catin.")
                                    }
                                },
                                onFailure = { err ->
                                    onPostMessage("Gagal membagikan poster ke WA: ${err.localizedMessage ?: "terjadi kesalahan"}")
                                }
                            )
                        }
                    },
                    enabled = !isProcessing && selectedSchedule != null,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("kehendak_nikah_send_wa_poster_button")
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Menyiapkan Poster...")
                    } else {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Kirim Poster ke WA Catin", fontWeight = FontWeight.Bold)
                    }
                }

                // Direct WA Chat (wa.me) to Catin's exact phone number
                OutlinedButton(
                    onClick = {
                        val target = selectedSchedule ?: return@OutlinedButton
                        val caption = KehendakNikahPosterGenerator.formatWhatsAppCaption(
                            schedule = target,
                            adminWhatsappNumber = adminWhatsappNumber
                        )
                        val launched = SmartReminderManager.launchWhatsAppReminder(
                            context = context,
                            rawPhone = catinWaInput,
                            message = caption,
                            appPreference = appPreference
                        )
                        if (catinWaInput.isBlank()) {
                            onPostMessage("Membuka $launched untuk memilih kontak Catin secara manual.")
                        } else {
                            onPostMessage("Membuka chat $launched langsung ke WA Catin ($catinWaInput).")
                        }
                    },
                    enabled = !isProcessing && selectedSchedule != null,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("kehendak_nikah_open_wa_chat_button")
                ) {
                    Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Buka Chat WA Catin Langsung (Teks)", fontWeight = FontWeight.SemiBold)
                }

                // Download JPG & PNG Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { downloadPoster(ExportImageFormat.JPG) },
                        enabled = !isProcessing && selectedSchedule != null,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("kehendak_nikah_download_jpg_button")
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Download JPG", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    OutlinedButton(
                        onClick = { downloadPoster(ExportImageFormat.PNG) },
                        enabled = !isProcessing && selectedSchedule != null,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("kehendak_nikah_download_png_button")
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Download PNG", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }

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
                    contentDescription = "Pratinjau Penuh Pengumuman Kehendak Nikah",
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
                        modifier = Modifier.testTag("kehendak_nikah_close_zoom_button")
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
