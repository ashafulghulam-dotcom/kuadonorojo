package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.TextPaint
import com.example.data.LocationType
import com.example.data.MarriageSchedule
import com.example.data.StaffAccount
import com.example.data.ValidationStatus
import com.example.data.WaliStatus
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.util.Calendar
import java.util.Locale
import kotlin.math.ceil

enum class CalendarEntryDisplayMode(val label: String) {
    MODIN_AND_VILLAGE("Modin & Desa (Standar KUA)"),
    COUPLE_AND_VILLAGE("Nama Catin & Desa")
}

data class MonthlyCalendarPrintConfig(
    val year: Int,
    val month: Int, // 1..12
    val penghuluAccountId: String? = null,
    val penghuluLabel: String = "Semua Penghulu",
    val displayMode: CalendarEntryDisplayMode = CalendarEntryDisplayMode.MODIN_AND_VILLAGE,
    val colorCodeByPenghulu: Boolean = true,
    val includeCancelled: Boolean = true
)

private data class PenghuluColorEntry(
    val key: String,
    val label: String,
    val colorInt: Int
)

private data class CalendarStyledSegment(
    val text: String,
    val colorInt: Int,
    val isBold: Boolean = false
)

object MonthlyCalendarA4LandscapePdfGenerator {
    // ISO A4 Horizontal (Landscape) in PostScript points (72 dpi): 297mm x 210mm
    const val A4_LANDSCAPE_WIDTH_PT = 842
    const val A4_LANDSCAPE_HEIGHT_PT = 595

    private const val MARGIN_X = 24f
    private const val MARGIN_TOP = 24f
    private const val MARGIN_BOTTOM = 22f
    private const val COLUMNS = 6

    private val INDONESIAN_DAY_NAMES = arrayOf(
        "AHAD",   // Calendar.SUNDAY = 1
        "SENIN",  // Calendar.MONDAY = 2
        "SELASA", // Calendar.TUESDAY = 3
        "RABU",   // Calendar.WEDNESDAY = 4
        "KAMIS",  // Calendar.THURSDAY = 5
        "JUMAT",  // Calendar.FRIDAY = 6
        "SABTU"   // Calendar.SATURDAY = 7
    )

    // Print-safe high-contrast Penghulu color palette matching official KUA calendar style
    private val PENGHULU_PALETTE = intArrayOf(
        Color.parseColor("#111111"), // Penghulu 1: Pekat Hitam
        Color.parseColor("#B0007A"), // Penghulu 2: Magenta / Ungu Tua (seperti contoh KUA)
        Color.parseColor("#1D4ED8"), // Penghulu 3: Biru Tua
        Color.parseColor("#047857"), // Penghulu 4: Hijau Zamrud
        Color.parseColor("#9A3412"), // Penghulu 5: Cokelat Marun
        Color.parseColor("#6D28D9")  // Penghulu 6: Ungu Indigo
    )

    private val COLOR_KUA_TAG = Color.parseColor("#B91C1C")
    private val COLOR_HAKIM_TAG = Color.parseColor("#B91C1C")
    private val COLOR_CANCELLED_BG = Color.parseColor("#FFF176")
    private val COLOR_CANCELLED_FG = Color.parseColor("#991B1B")
    private val COLOR_HEADER_CELL_BG = Color.parseColor("#D4CEBE")
    private val COLOR_BORDER = Color.parseColor("#1F2937")
    private val COLOR_UNASSIGNED = Color.parseColor("#4B5563")

    fun suggestedFileName(config: MonthlyCalendarPrintConfig): String {
        val period = MonthlyReportPdfGenerator.periodPrefix(config.year, config.month)
        val suffix = if (config.penghuluAccountId.isNullOrBlank()) {
            ""
        } else {
            "_" + config.penghuluLabel
                .trim()
                .replace(Regex("[^a-zA-Z0-9]+"), "_")
                .trim('_')
                .take(24)
        }
        return "Jadwal_Bulanan_A4_KUA_Donorojo_${period}${suffix}.pdf"
    }

    fun suggestedImageFileName(
        config: MonthlyCalendarPrintConfig,
        format: ExportImageFormat
    ): String {
        return suggestedFileName(config).removeSuffix(".pdf") + ".${format.extension}"
    }

    fun filterSchedules(
        allSchedules: List<MarriageSchedule>,
        config: MonthlyCalendarPrintConfig
    ): List<MarriageSchedule> {
        val prefix = MonthlyReportPdfGenerator.periodPrefix(config.year, config.month)
        return allSchedules.filter { item ->
            val matchesMonth = item.weddingDate.startsWith(prefix)
            val matchesCancelled = config.includeCancelled || item.resolvedStatus() != ValidationStatus.DIBATALKAN
            val matchesPenghulu = if (config.penghuluAccountId.isNullOrBlank()) {
                true
            } else {
                item.penghuluAccountId == config.penghuluAccountId ||
                    item.waliHakimAccountId == config.penghuluAccountId ||
                    (item.penghuluAccountId.isBlank() &&
                        item.penghuluName.isNotBlank() &&
                        item.penghuluName.equals(config.penghuluLabel, ignoreCase = true))
            }
            matchesMonth && matchesCancelled && matchesPenghulu
        }.sortedWith(
            compareBy<MarriageSchedule> { it.weddingDate }
                .thenBy { it.weddingTime }
                .thenBy { it.registrationNumber }
        )
    }

    fun buildPdfBytes(
        config: MonthlyCalendarPrintConfig,
        allSchedules: List<MarriageSchedule>,
        penghuluAccounts: List<StaffAccount>
    ): ByteArray {
        val document = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(
                A4_LANDSCAPE_WIDTH_PT,
                A4_LANDSCAPE_HEIGHT_PT,
                1
            ).create()
            val page = document.startPage(pageInfo)
            drawCalendarSheet(
                canvas = page.canvas,
                config = config,
                allSchedules = allSchedules,
                penghuluAccounts = penghuluAccounts
            )
            document.finishPage(page)

            val out = ByteArrayOutputStream()
            document.writeTo(out)
            return out.toByteArray()
        } finally {
            document.close()
        }
    }

    fun renderPreviewBitmap(
        config: MonthlyCalendarPrintConfig,
        allSchedules: List<MarriageSchedule>,
        penghuluAccounts: List<StaffAccount>,
        targetWidthPx: Int = 1263
    ): Bitmap {
        val scale = targetWidthPx.toFloat() / A4_LANDSCAPE_WIDTH_PT.toFloat()
        val targetHeightPx = (A4_LANDSCAPE_HEIGHT_PT * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(targetWidthPx, targetHeightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.save()
        canvas.scale(scale, scale)
        drawCalendarSheet(
            canvas = canvas,
            config = config,
            allSchedules = allSchedules,
            penghuluAccounts = penghuluAccounts
        )
        canvas.restore()
        return bitmap
    }

    fun renderHighResBitmap(
        config: MonthlyCalendarPrintConfig,
        allSchedules: List<MarriageSchedule>,
        penghuluAccounts: List<StaffAccount>,
        targetWidthPx: Int = 2480
    ): Bitmap {
        return renderPreviewBitmap(
            config = config,
            allSchedules = allSchedules,
            penghuluAccounts = penghuluAccounts,
            targetWidthPx = targetWidthPx
        )
    }

    fun launchA4LandscapePrintJob(
        context: Context,
        config: MonthlyCalendarPrintConfig,
        allSchedules: List<MarriageSchedule>,
        penghuluAccounts: List<StaffAccount>
    ): Result<Unit> {
        return runCatching {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                ?: error("Layanan cetak Android tidak tersedia di perangkat ini.")

            val fileName = suggestedFileName(config)
            val jobName = fileName.removeSuffix(".pdf")
            val printAttributes = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4.asLandscape())
                .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()

            val adapter = object : PrintDocumentAdapter() {
                private var cachedPdfBytes: ByteArray? = null

                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes?,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback,
                    extras: Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onLayoutCancelled()
                        return
                    }
                    try {
                        cachedPdfBytes = buildPdfBytes(
                            config = config,
                            allSchedules = allSchedules,
                            penghuluAccounts = penghuluAccounts
                        )
                        val info = PrintDocumentInfo.Builder(fileName)
                            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                            .setPageCount(1)
                            .build()
                        callback.onLayoutFinished(info, true)
                    } catch (e: Exception) {
                        callback.onLayoutFailed(e.localizedMessage ?: "Gagal menyiapkan Jadwal Bulanan A4.")
                    }
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onWriteCancelled()
                        return
                    }
                    try {
                        val bytes = cachedPdfBytes ?: buildPdfBytes(
                            config = config,
                            allSchedules = allSchedules,
                            penghuluAccounts = penghuluAccounts
                        )
                        FileOutputStream(destination.fileDescriptor).use { fos ->
                            fos.write(bytes)
                            fos.flush()
                        }
                        callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        callback.onWriteFailed(e.localizedMessage ?: "Gagal menulis dokumen cetak A4.")
                    }
                }
            }

            printManager.print(jobName, adapter, printAttributes)
        }
    }

    private fun drawCalendarSheet(
        canvas: Canvas,
        config: MonthlyCalendarPrintConfig,
        allSchedules: List<MarriageSchedule>,
        penghuluAccounts: List<StaffAccount>
    ) {
        val pageW = A4_LANDSCAPE_WIDTH_PT.toFloat()
        val pageH = A4_LANDSCAPE_HEIGHT_PT.toFloat()

        // Crisp white A4 paper background
        canvas.drawColor(Color.WHITE)

        val filtered = filterSchedules(allSchedules, config)
        val schedulesByDay = groupSchedulesByDayOfMonth(filtered)
        val colorLegend = buildPenghuluColorMap(penghuluAccounts, filtered)

        val monthUpper = MonthlyReportPdfGenerator.monthName(config.month).uppercase(Locale("id", "ID"))

        // 1. Official Centered Header (matching reference layout)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textSize = 14.5f
            textAlign = Paint.Align.CENTER
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textSize = 13.0f
            textAlign = Paint.Align.CENTER
        }
        val filterNotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#374151")
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textSize = 9.0f
            textAlign = Paint.Align.CENTER
        }

        var cursorY = MARGIN_TOP + 13f
        canvas.drawText("JADWAL NIKAH KUA DONOROJO", pageW / 2f, cursorY, titlePaint)
        cursorY += 16f
        canvas.drawText("BULAN $monthUpper TAHUN ${config.year}", pageW / 2f, cursorY, subtitlePaint)
        if (!config.penghuluAccountId.isNullOrBlank()) {
            cursorY += 12f
            canvas.drawText(
                "PENGHULU: ${config.penghuluLabel.uppercase(Locale("id", "ID"))}",
                pageW / 2f,
                cursorY,
                filterNotePaint
            )
        }

        val gridTop = cursorY + 10f
        val footerAreaHeight = 20f
        val gridBottom = pageH - MARGIN_BOTTOM - footerAreaHeight
        val gridLeft = MARGIN_X
        val gridRight = pageW - MARGIN_X
        val gridWidth = gridRight - gridLeft
        val gridHeight = gridBottom - gridTop

        val cal = Calendar.getInstance(Locale("id", "ID")).apply {
            set(Calendar.YEAR, config.year)
            set(Calendar.MONTH, (config.month - 1).coerceIn(0, 11))
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK) // 1 = SUNDAY (AHAD) .. 7 = SATURDAY

        val rowCount = ceil(daysInMonth.toDouble() / COLUMNS.toDouble()).toInt().coerceAtLeast(5)
        val colWidth = gridWidth / COLUMNS.toFloat()
        val rowHeight = gridHeight / rowCount.toFloat()
        val cellHeaderHeight = if (rowCount >= 6) 14.5f else 16f

        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_HEADER_CELL_BG
            style = Paint.Style.FILL
        }
        val emptyCellBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FAF9F6")
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
        }
        val outerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 1.25f
        }
        val dayHeaderTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textSize = if (rowCount >= 6) 8.4f else 9.0f
            textAlign = Paint.Align.CENTER
        }

        // 2. Render 6-column continuous sequential day cells (exact KUA wall-schedule layout)
        for (row in 0 until rowCount) {
            val cellTop = gridTop + (row * rowHeight)
            val cellBottom = cellTop + rowHeight
            for (col in 0 until COLUMNS) {
                val dayNumber = (row * COLUMNS) + col + 1
                val cellLeft = gridLeft + (col * colWidth)
                val cellRight = cellLeft + colWidth

                if (dayNumber <= daysInMonth) {
                    // Header bar (e.g., AHAD 1, SENIN 2, SELASA 3)
                    canvas.drawRect(cellLeft, cellTop, cellRight, cellTop + cellHeaderHeight, headerBgPaint)
                    canvas.drawLine(cellLeft, cellTop + cellHeaderHeight, cellRight, cellTop + cellHeaderHeight, borderPaint)

                    val dayOfWeekIdx = ((firstDayOfWeek - 1) + (dayNumber - 1)) % 7
                    val dayHeaderLabel = "${INDONESIAN_DAY_NAMES[dayOfWeekIdx]} $dayNumber"
                    val headerTextY = cellTop + (cellHeaderHeight / 2f) -
                        ((dayHeaderTextPaint.descent() + dayHeaderTextPaint.ascent()) / 2f)
                    canvas.drawText(dayHeaderLabel, (cellLeft + cellRight) / 2f, headerTextY, dayHeaderTextPaint)

                    // Draw schedules inside this day cell
                    val daySchedules = schedulesByDay[dayNumber].orEmpty()
                    if (daySchedules.isNotEmpty()) {
                        drawDayEntries(
                            canvas = canvas,
                            entries = daySchedules,
                            contentRect = RectF(
                                cellLeft + 3.5f,
                                cellTop + cellHeaderHeight + 2.5f,
                                cellRight - 3.5f,
                                cellBottom - 2.5f
                            ),
                            config = config,
                            colorMap = colorLegend
                        )
                    }
                } else {
                    // Trailing unused cell (for 31-day months on row 6 cols 2..6)
                    canvas.drawRect(cellLeft, cellTop, cellRight, cellBottom, emptyCellBgPaint)
                }

                // Cell border
                canvas.drawRect(cellLeft, cellTop, cellRight, cellBottom, borderPaint)
            }
        }

        // Crisp outer frame
        canvas.drawRect(gridLeft, gridTop, gridRight, gridBottom, outerBorderPaint)

        // 3. Footer Legend & Print Metadata
        drawFooterLegend(
            canvas = canvas,
            left = gridLeft,
            right = gridRight,
            baselineY = pageH - MARGIN_BOTTOM - 3f,
            config = config,
            colorLegend = colorLegend,
            totalSchedules = filtered.size
        )
    }

    private fun drawDayEntries(
        canvas: Canvas,
        entries: List<MarriageSchedule>,
        contentRect: RectF,
        config: MonthlyCalendarPrintConfig,
        colorMap: Map<String, PenghuluColorEntry>
    ) {
        val availWidth = (contentRect.width()).coerceAtLeast(20f)
        val availHeight = (contentRect.height()).coerceAtLeast(12f)

        // Adaptive font size so dense days (7-12 weddings) never clip outside the A4 cell
        val candidateSizes = floatArrayOf(7.8f, 7.2f, 6.6f, 6.0f, 5.4f)
        var chosenSize = candidateSizes.last()
        var chosenLines: List<Pair<List<CalendarStyledSegment>, Boolean>> = emptyList()

        for (fontSize in candidateSizes) {
            val lineHeight = fontSize * 1.24f
            val builtLines = buildWrappedCellLines(
                entries = entries,
                maxWidth = availWidth,
                fontSize = fontSize,
                config = config,
                colorMap = colorMap
            )
            val totalHeight = builtLines.size * lineHeight
            chosenSize = fontSize
            chosenLines = builtLines
            if (totalHeight <= availHeight) {
                break
            }
        }

        val lineHeight = chosenSize * 1.24f
        val normalPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textSize = chosenSize
        }
        val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_CANCELLED_BG
            style = Paint.Style.FILL
        }

        canvas.save()
        canvas.clipRect(contentRect)

        var y = contentRect.top - normalPaint.ascent()
        for ((segments, isCancelled) in chosenLines) {
            if (y - normalPaint.descent() > contentRect.bottom + 1f) break

            if (isCancelled) {
                val totalLineWidth = segments.sumOf { seg ->
                    normalPaint.measureText(seg.text).toDouble()
                }.toFloat().coerceAtMost(availWidth)
                canvas.drawRect(
                    contentRect.left - 1f,
                    y + normalPaint.ascent() - 0.5f,
                    contentRect.left + totalLineWidth + 1f,
                    y + normalPaint.descent() + 0.5f,
                    highlightPaint
                )
            }

            var x = contentRect.left
            for (seg in segments) {
                normalPaint.color = if (isCancelled) COLOR_CANCELLED_FG else seg.colorInt
                normalPaint.isStrikeThruText = isCancelled
                canvas.drawText(seg.text, x, y, normalPaint)
                x += normalPaint.measureText(seg.text)
            }
            y += lineHeight
        }

        canvas.restore()
    }

    private fun buildWrappedCellLines(
        entries: List<MarriageSchedule>,
        maxWidth: Float,
        fontSize: Float,
        config: MonthlyCalendarPrintConfig,
        colorMap: Map<String, PenghuluColorEntry>
    ): List<Pair<List<CalendarStyledSegment>, Boolean>> {
        val measurePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textSize = fontSize
        }
        val result = mutableListOf<Pair<List<CalendarStyledSegment>, Boolean>>()

        entries.forEach { schedule ->
            val isCancelled = schedule.resolvedStatus() == ValidationStatus.DIBATALKAN
            val baseColor = resolveScheduleBaseColor(schedule, config, colorMap)
            val tokens = buildEntryTokens(schedule, config.displayMode, baseColor)

            val currentLine = mutableListOf<CalendarStyledSegment>()
            var currentWidth = 0f

            for (token in tokens) {
                val tokenText = if (currentLine.isEmpty()) token.text else " ${token.text}"
                val tokenWidth = measurePaint.measureText(tokenText)

                if (currentLine.isNotEmpty() && currentWidth + tokenWidth > maxWidth) {
                    result.add(currentLine.toList() to isCancelled)
                    currentLine.clear()
                    currentLine.add(token)
                    currentWidth = measurePaint.measureText(token.text)
                } else {
                    currentLine.add(token.copy(text = tokenText))
                    currentWidth += tokenWidth
                }
            }
            if (currentLine.isNotEmpty()) {
                result.add(currentLine.toList() to isCancelled)
            }
        }
        return result
    }

    private fun buildEntryTokens(
        schedule: MarriageSchedule,
        displayMode: CalendarEntryDisplayMode,
        baseColor: Int
    ): List<CalendarStyledSegment> {
        val tokens = mutableListOf<CalendarStyledSegment>()

        // Time formatted with dot like "09.00", "10.30" (exact KUA convention)
        val dotTime = schedule.weddingTime.trim().replace(":", ".").ifBlank { "09.00" }
        tokens.add(CalendarStyledSegment(dotTime, baseColor, isBold = true))

        val cleanVillage = schedule.villageName
            .trim()
            .removePrefix("Desa ")
            .removePrefix("desa ")
            .trim()

        val primaryText = when (displayMode) {
            CalendarEntryDisplayMode.MODIN_AND_VILLAGE -> {
                val modinShort = shortenOfficerName(schedule.modinName)
                if (modinShort.isNotBlank()) {
                    modinShort
                } else {
                    shortCoupleName(schedule.groomName, schedule.brideName)
                }
            }
            CalendarEntryDisplayMode.COUPLE_AND_VILLAGE -> {
                shortCoupleName(schedule.groomName, schedule.brideName)
            }
        }

        primaryText.split(Regex("\\s+")).filter { it.isNotBlank() }.forEach { word ->
            tokens.add(CalendarStyledSegment(word, baseColor, isBold = true))
        }

        if (cleanVillage.isNotBlank()) {
            cleanVillage.split(Regex("\\s+")).filter { it.isNotBlank() }.forEach { word ->
                tokens.add(CalendarStyledSegment(word, baseColor, isBold = true))
            }
        }

        if (schedule.resolvedLocationType() == LocationType.KUA) {
            tokens.add(CalendarStyledSegment("KUA", COLOR_KUA_TAG, isBold = true))
        }

        if (schedule.resolvedWaliStatus() == WaliStatus.WALI_HAKIM) {
            tokens.add(CalendarStyledSegment("(HAKIM)", COLOR_HAKIM_TAG, isBold = true))
        }

        return tokens
    }

    private fun shortenOfficerName(rawName: String): String {
        val cleaned = rawName.trim()
            .replace(Regex("^(Bpk\\.?|Bapak|H\\.?|KH\\.?|Ust\\.?|Modin)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleaned.isBlank()) return ""
        val words = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
        return if (words.size <= 2) words.joinToString(" ") else words.take(2).joinToString(" ")
    }

    private fun shortCoupleName(groom: String, bride: String): String {
        val g = groom.trim().substringBefore(" ").take(12)
        val b = bride.trim().substringBefore(" ").take(12)
        return listOf(g, b).filter { it.isNotBlank() }.joinToString("&")
    }

    private fun buildPenghuluColorMap(
        penghuluAccounts: List<StaffAccount>,
        schedules: List<MarriageSchedule>
    ): Map<String, PenghuluColorEntry> {
        val ordered = linkedMapOf<String, PenghuluColorEntry>()
        var idx = 0

        penghuluAccounts.forEach { acc ->
            val key = acc.id
            if (!ordered.containsKey(key)) {
                val color = PENGHULU_PALETTE[idx % PENGHULU_PALETTE.size]
                ordered[key] = PenghuluColorEntry(
                    key = key,
                    label = acc.officerName.trim().ifBlank { acc.username },
                    colorInt = color
                )
                idx++
            }
        }

        schedules.forEach { s ->
            val key = schedulePenghuluKey(s)
            if (key.isNotBlank() && !ordered.containsKey(key)) {
                val color = PENGHULU_PALETTE[idx % PENGHULU_PALETTE.size]
                ordered[key] = PenghuluColorEntry(
                    key = key,
                    label = s.penghuluName.trim().ifBlank { "Penghulu" },
                    colorInt = color
                )
                idx++
            }
        }

        return ordered
    }

    private fun schedulePenghuluKey(schedule: MarriageSchedule): String {
        if (schedule.penghuluAccountId.isNotBlank()) return schedule.penghuluAccountId
        if (schedule.waliHakimAccountId.isNotBlank()) return schedule.waliHakimAccountId
        val name = schedule.penghuluName.trim().lowercase(Locale.ROOT)
        return if (name.isNotBlank()) "name:$name" else ""
    }

    private fun resolveScheduleBaseColor(
        schedule: MarriageSchedule,
        config: MonthlyCalendarPrintConfig,
        colorMap: Map<String, PenghuluColorEntry>
    ): Int {
        if (!config.colorCodeByPenghulu) return Color.BLACK
        val key = schedulePenghuluKey(schedule)
        return colorMap[key]?.colorInt ?: COLOR_UNASSIGNED
    }

    private fun groupSchedulesByDayOfMonth(schedules: List<MarriageSchedule>): Map<Int, List<MarriageSchedule>> {
        val grouped = linkedMapOf<Int, MutableList<MarriageSchedule>>()
        schedules.forEach { s ->
            val day = s.weddingDate.takeLast(2).toIntOrNull()
            if (day != null && day in 1..31) {
                grouped.getOrPut(day) { mutableListOf() }.add(s)
            }
        }
        return grouped
    }

    private fun drawFooterLegend(
        canvas: Canvas,
        left: Float,
        right: Float,
        baselineY: Float,
        config: MonthlyCalendarPrintConfig,
        colorLegend: Map<String, PenghuluColorEntry>,
        totalSchedules: Int
    ) {
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#374151")
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textSize = 7.4f
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        var x = left
        if (config.colorCodeByPenghulu && colorLegend.isNotEmpty()) {
            val labelPrefix = "Penghulu: "
            textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(labelPrefix, x, baselineY, textPaint)
            x += textPaint.measureText(labelPrefix)

            textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            colorLegend.values.take(6).forEach { entry ->
                val shortName = entry.label.take(22)
                val needed = 14f + textPaint.measureText(shortName)
                if (x + needed < right - 260f) {
                    dotPaint.color = entry.colorInt
                    canvas.drawCircle(x + 3f, baselineY - 2.4f, 2.8f, dotPaint)
                    x += 8f
                    textPaint.color = entry.colorInt
                    canvas.drawText(shortName, x, baselineY, textPaint)
                    x += textPaint.measureText(shortName) + 8f
                }
            }
        }

        val rightSummary = "Total: $totalSchedules akad  •  KUA = Balai KUA  •  (HAKIM) = Wali Hakim  •  Coret Kuning = Batal"
        textPaint.color = Color.parseColor("#4B5563")
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(rightSummary, right, baselineY, textPaint)
    }
}
