package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.text.TextPaint
import com.example.R
import com.example.data.LocationType
import com.example.data.MarriageSchedule
import com.example.data.ValidationStatus
import com.example.data.WaliStatus
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

sealed interface MonthlyGallerySaveResult {
    data class Completed(
        val savedCount: Int,
        val failedCount: Int,
        val folderLabel: String
    ) : MonthlyGallerySaveResult

    data object RequiresZipFallback : MonthlyGallerySaveResult
    data class Failure(val message: String) : MonthlyGallerySaveResult
}

object KehendakNikahPosterGenerator {
    val INDONESIAN_MONTHS: List<String> = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember"
    )
    // Official template native resolution: 1122 x 1402 px
    // Measured inner white box inside gold double border: left=121, top=813, right=999, bottom=1208
    // Normalized safe inset coordinates (leaving crisp breathing room inside the rounded gold frame)
    private const val BOX_LEFT_RATIO = 0.134f
    private const val BOX_TOP_RATIO = 0.588f
    private const val BOX_RIGHT_RATIO = 0.866f
    private const val BOX_BOTTOM_RATIO = 0.852f

    private val COLOR_PRIMARY_GREEN = Color.parseColor("#0F4C29")
    private val COLOR_ACCENT_GOLD = Color.parseColor("#B6861E")
    private val COLOR_LABEL = Color.parseColor("#1B4332")
    private val COLOR_VALUE = Color.parseColor("#111827")
    private val COLOR_MUTED = Color.parseColor("#4B5563")
    private val COLOR_WALI_HAKIM = Color.parseColor("#B91C1C")
    private val COLOR_DIVIDER = Color.parseColor("#E5D5A8")

    private data class PosterFieldRow(
        val label: String,
        val value: String,
        val subValue: String = "",
        val highlightRed: Boolean = false
    )

    fun suggestedFileName(
        schedule: MarriageSchedule,
        format: ExportImageFormat
    ): String {
        val safeCouple = "${schedule.groomName}_${schedule.brideName}"
            .trim()
            .replace(Regex("[^a-zA-Z0-9]+"), "_")
            .trim('_')
            .take(36)
            .ifBlank { "Catin" }
        val safeDate = schedule.weddingDate.replace(Regex("[^0-9-]"), "").take(10)
        return "Kehendak_Nikah_KUA_Donorojo_${safeCouple}_${safeDate}.${format.extension}"
    }

    fun monthName(month: Int): String =
        INDONESIAN_MONTHS.getOrElse((month - 1).coerceIn(0, 11)) { "Bulan" }

    fun filterSchedulesForMonth(
        schedules: List<MarriageSchedule>,
        month: Int,
        year: Int
    ): List<MarriageSchedule> {
        val prefix = String.format(Locale.US, "%04d-%02d-", year, month)
        return schedules
            .filter {
                it.resolvedStatus() != ValidationStatus.DIBATALKAN &&
                    it.weddingDate.startsWith(prefix)
            }
            .sortedWith(
                compareBy<MarriageSchedule> { it.weddingDate }
                    .thenBy { it.weddingTime }
                    .thenBy { it.registrationNumber }
            )
    }

    fun suggestedMonthlyPdfFileName(month: Int, year: Int): String =
        "Kehendak_Nikah_KUA_Donorojo_${monthName(month)}_$year.pdf"

    fun suggestedMonthlyZipFileName(month: Int, year: Int): String =
        "Kehendak_Nikah_KUA_Donorojo_${monthName(month)}_$year.zip"

    fun monthlyGallerySubFolder(month: Int, year: Int): String =
        "KUA Donorojo/Kehendak Nikah ${monthName(month)} $year"

    fun formatFullIndonesianDate(isoDate: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val parsed = parser.parse(isoDate) ?: return isoDate
            val formatter = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale("id", "ID"))
            formatter.format(parsed)
        } catch (_: Exception) {
            isoDate
        }
    }

    fun formatGroomDisplay(schedule: MarriageSchedule): String {
        val name = schedule.groomName.trim()
        val bin = schedule.groomBin.trim()
        return if (bin.isNotBlank()) "$name bin $bin" else name
    }

    fun formatBrideDisplay(schedule: MarriageSchedule): String {
        val name = schedule.brideName.trim()
        val binti = schedule.brideBinti.trim()
        return if (binti.isNotBlank()) "$name binti $binti" else name
    }

    fun formatVenueDisplay(schedule: MarriageSchedule): String {
        return when (schedule.resolvedLocationType()) {
            LocationType.KUA -> "Balai Nikah KUA Donorojo"
            LocationType.LUAR_KUA -> schedule.locationAddress.trim().ifBlank { schedule.villageName }
        }
    }

    fun formatWhatsAppCaption(
        schedule: MarriageSchedule,
        adminWhatsappNumber: String = ""
    ): String {
        val groomFull = formatGroomDisplay(schedule)
        val brideFull = formatBrideDisplay(schedule)
        val dateFull = formatFullIndonesianDate(schedule.weddingDate)
        val timeText = schedule.weddingTime.replace(":", ".").ifBlank { "-" }
        val venue = formatVenueDisplay(schedule)
        val waliText = schedule.waliSummaryText().ifBlank { schedule.resolvedWaliStatus().label }
        val penghuluText = schedule.penghuluName.trim().ifBlank { "Penghulu KUA Donorojo" }

        return buildString {
            append("*PENGUMUMAN KEHENDAK NIKAH*\n")
            append("_KUA Donorojo Kabupaten Jepara_\n")
            append("_(PMA No. 30 Tahun 2024 Pasal 9 Ayat 2)_\n\n")
            append("Assalamu'alaikum Wr. Wb.\n")
            append("Berikut kami sampaikan Pengumuman Kehendak Nikah atas pendaftaran:\n\n")
            append("• *No. Pendaftaran:* ${schedule.registrationNumber}\n")
            append("• *Calon Suami:* $groomFull\n")
            if (schedule.groomAddress.isNotBlank()) {
                append("  Alamat: ${schedule.groomAddress.trim()}\n")
            }
            if (schedule.groomFatherAddress.isNotBlank() &&
                !schedule.groomFatherAddress.trim().equals(schedule.groomAddress.trim(), ignoreCase = true)
            ) {
                append("  Alamat Ayah: ${schedule.groomFatherAddress.trim()}\n")
            }
            append("• *Calon Istri:* $brideFull\n")
            if (schedule.brideAddress.isNotBlank()) {
                append("  Alamat: ${schedule.brideAddress.trim()}\n")
            }
            if (schedule.brideFatherAddress.isNotBlank() &&
                !schedule.brideFatherAddress.trim().equals(schedule.brideAddress.trim(), ignoreCase = true)
            ) {
                append("  Alamat Ayah: ${schedule.brideFatherAddress.trim()}\n")
            }
            append("• *Hari / Tanggal:* $dateFull\n")
            append("• *Waktu:* Pukul $timeText WIB\n")
            append("• *Tempat Akad:* $venue\n")
            append("• *Wali Nikah:* $waliText\n")
            append("• *Penghulu:* $penghuluText\n\n")
            append("Mohon memeriksa kesesuaian data di atas. Apabila terdapat perbaikan data atau halangan/keberatan nikah, silakan segera menghubungi KUA Donorojo sebelum pelaksanaan akad nikah.\n\n")
            append("Wassalamu'alaikum Wr. Wb.\n")
            append("— *KUA Donorojo Kabupaten Jepara*")
            if (adminWhatsappNumber.isNotBlank()) {
                append("\nWA Layanan KUA: ${adminWhatsappNumber.trim()}")
            }
        }
    }

    private fun decodeBaseTemplate(
        context: Context,
        targetWidthPx: Int? = null
    ): Bitmap {
        val options = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeResource(
            context.resources,
            R.drawable.bg_pengumuman_kehendak_nikah,
            options
        )
        return if (decoded != null) {
            if (targetWidthPx != null && targetWidthPx > 0 && targetWidthPx < decoded.width) {
                val aspect = decoded.height.toFloat() / decoded.width.toFloat()
                val targetHeight = (targetWidthPx * aspect).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(decoded, targetWidthPx, targetHeight, true)
                if (scaled !== decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }
        } else {
            val w = targetWidthPx ?: 1122
            val h = (w * 1.25f).toInt()
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.WHITE)
            }
        }
    }

    private fun renderPosterFromTemplate(
        baseTemplate: Bitmap,
        schedule: MarriageSchedule
    ): Bitmap {
        val mutableBitmap = baseTemplate.copy(Bitmap.Config.ARGB_8888, true)
            ?: Bitmap.createBitmap(baseTemplate.width, baseTemplate.height, Bitmap.Config.ARGB_8888).also {
                Canvas(it).drawBitmap(baseTemplate, 0f, 0f, null)
            }
        drawAnnouncementContent(Canvas(mutableBitmap), mutableBitmap.width, mutableBitmap.height, schedule)
        return mutableBitmap
    }

    fun renderPosterBitmap(
        context: Context,
        schedule: MarriageSchedule,
        targetWidthPx: Int? = null
    ): Bitmap {
        val baseTemplate = decodeBaseTemplate(context, targetWidthPx)
        return try {
            renderPosterFromTemplate(baseTemplate, schedule)
        } finally {
            baseTemplate.recycle()
        }
    }

    fun saveMonthlyPostersToGallery(
        context: Context,
        schedules: List<MarriageSchedule>,
        month: Int,
        year: Int,
        format: ExportImageFormat = ExportImageFormat.JPG,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): MonthlyGallerySaveResult {
        if (schedules.isEmpty()) {
            return MonthlyGallerySaveResult.Failure(
                "Tidak ada jadwal nikah aktif pada bulan ${monthName(month)} $year."
            )
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return MonthlyGallerySaveResult.RequiresZipFallback
        }
        val subFolder = monthlyGallerySubFolder(month, year)
        val baseTemplate = decodeBaseTemplate(context)
        var saved = 0
        var failed = 0
        return try {
            val total = schedules.size
            schedules.forEachIndexed { idx, schedule ->
                val indexPrefix = (idx + 1).toString().padStart(2, '0')
                val fileName = "${indexPrefix}_${suggestedFileName(schedule, format)}"
                val poster = renderPosterFromTemplate(baseTemplate, schedule)
                try {
                    when (
                        ImageExportHelper.saveImageToGallery(
                            context = context,
                            bitmap = poster,
                            fileName = fileName,
                            format = format,
                            subFolder = subFolder
                        )
                    ) {
                        is ImageSaveResult.SavedToGallery -> saved++
                        else -> failed++
                    }
                } finally {
                    poster.recycle()
                }
                onProgress(idx + 1, total)
            }
            if (saved == 0) {
                MonthlyGallerySaveResult.Failure("Gagal menyimpan poster ke Galeri.")
            } else {
                MonthlyGallerySaveResult.Completed(
                    savedCount = saved,
                    failedCount = failed,
                    folderLabel = "Pictures/$subFolder"
                )
            }
        } catch (e: Exception) {
            MonthlyGallerySaveResult.Failure(e.localizedMessage ?: "Gagal menyimpan poster bulanan.")
        } finally {
            baseTemplate.recycle()
        }
    }

    fun writeMonthlyZipToStream(
        context: Context,
        schedules: List<MarriageSchedule>,
        format: ExportImageFormat = ExportImageFormat.JPG,
        outputStream: OutputStream,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ) {
        require(schedules.isNotEmpty()) { "Tidak ada jadwal nikah aktif untuk diekspor." }
        val baseTemplate = decodeBaseTemplate(context)
        try {
            val total = schedules.size
            ZipOutputStream(outputStream).use { zip ->
                schedules.forEachIndexed { idx, schedule ->
                    val indexPrefix = (idx + 1).toString().padStart(2, '0')
                    val entryName = "${indexPrefix}_${suggestedFileName(schedule, format)}"
                    val poster = renderPosterFromTemplate(baseTemplate, schedule)
                    val bytes = try {
                        ImageExportHelper.bitmapToBytes(poster, format)
                    } finally {
                        poster.recycle()
                    }
                    zip.putNextEntry(ZipEntry(entryName))
                    zip.write(bytes)
                    zip.closeEntry()
                    onProgress(idx + 1, total)
                }
                zip.finish()
            }
        } finally {
            baseTemplate.recycle()
        }
    }

    fun writeMonthlyPdfToStream(
        context: Context,
        schedules: List<MarriageSchedule>,
        month: Int,
        year: Int,
        outputStream: OutputStream,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ) {
        require(schedules.isNotEmpty()) { "Tidak ada jadwal nikah aktif untuk diekspor." }
        val pageWidth = 595
        val pageHeight = 842
        val marginX = 24f
        val footerSpace = 26f
        val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val monthLabel = "${monthName(month)} $year"
        val baseTemplate = decodeBaseTemplate(context)
        val pdfDocument = PdfDocument()
        try {
            val total = schedules.size
            schedules.forEachIndexed { idx, schedule ->
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                val poster = renderPosterFromTemplate(baseTemplate, schedule)
                try {
                    val availW = pageWidth - marginX * 2f
                    val availH = pageHeight - marginX * 2f - footerSpace
                    val aspect = poster.height.toFloat() / poster.width.toFloat()
                    var dstW = availW
                    var dstH = dstW * aspect
                    if (dstH > availH) {
                        dstH = availH
                        dstW = dstH / aspect
                    }
                    val left = (pageWidth - dstW) / 2f
                    val top = marginX + (availH - dstH) / 2f
                    val srcRect = Rect(0, 0, poster.width, poster.height)
                    val dstRect = RectF(left, top, left + dstW, top + dstH)
                    canvas.drawBitmap(poster, srcRect, dstRect, drawPaint)
                } finally {
                    poster.recycle()
                }

                canvas.drawText(
                    "KUA Donorojo Kab. Jepara • Pengumuman Kehendak Nikah $monthLabel • Halaman ${idx + 1} dari $total",
                    pageWidth / 2f,
                    pageHeight - 16f,
                    footerPaint
                )
                pdfDocument.finishPage(page)
                onProgress(idx + 1, total)
            }
            pdfDocument.writeTo(outputStream)
            outputStream.flush()
        } finally {
            pdfDocument.close()
            baseTemplate.recycle()
        }
    }

    private fun drawAnnouncementContent(
        canvas: Canvas,
        width: Int,
        height: Int,
        schedule: MarriageSchedule
    ) {
        val boxLeft = width * BOX_LEFT_RATIO
        val boxTop = height * BOX_TOP_RATIO
        val boxRight = width * BOX_RIGHT_RATIO
        val boxBottom = height * BOX_BOTTOM_RATIO
        val boxWidth = boxRight - boxLeft
        val boxHeight = boxBottom - boxTop
        val scale = width / 1122f

        val rows = buildList {
            add(
                PosterFieldRow(
                    label = "Calon Suami",
                    value = formatGroomDisplay(schedule),
                    subValue = schedule.groomAddress.trim().takeIf { it.isNotBlank() }?.let { "Alamat: $it" } ?: ""
                )
            )
            add(
                PosterFieldRow(
                    label = "Calon Istri",
                    value = formatBrideDisplay(schedule),
                    subValue = schedule.brideAddress.trim().takeIf { it.isNotBlank() }?.let { "Alamat: $it" } ?: ""
                )
            )
            val timeFormatted = schedule.weddingTime.replace(":", ".").ifBlank { "-" }
            add(
                PosterFieldRow(
                    label = "Hari / Tanggal",
                    value = "${formatFullIndonesianDate(schedule.weddingDate)} • Pukul $timeFormatted WIB"
                )
            )
            add(
                PosterFieldRow(
                    label = "Tempat Akad",
                    value = formatVenueDisplay(schedule)
                )
            )
            val waliText = schedule.waliSummaryText().ifBlank { schedule.resolvedWaliStatus().label }
            add(
                PosterFieldRow(
                    label = "Wali Nikah",
                    value = waliText,
                    highlightRed = schedule.resolvedWaliStatus() == WaliStatus.WALI_HAKIM
                )
            )
            if (schedule.penghuluName.isNotBlank()) {
                add(
                    PosterFieldRow(
                        label = "Penghulu",
                        value = schedule.penghuluName.trim()
                    )
                )
            }
        }

        // Adapt font size downward if couple names/addresses wrap to multiple lines
        var fontScale = 1.0f
        var measured = measureLayout(rows, boxWidth, scale, fontScale, schedule.registrationNumber)
        while (measured.totalHeight > boxHeight && fontScale > 0.66f) {
            fontScale -= 0.04f
            measured = measureLayout(rows, boxWidth, scale, fontScale, schedule.registrationNumber)
        }

        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRIMARY_GREEN
            textSize = 19f * scale * fontScale
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_DIVIDER
            strokeWidth = (1.6f * scale).coerceAtLeast(1f)
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_LABEL
            textSize = 21f * scale * fontScale
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_VALUE
            textSize = 21.5f * scale * fontScale
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val subValuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 17.5f * scale * fontScale
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_ACCENT_GOLD
            textSize = 15.5f * scale * fontScale
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
            textAlign = Paint.Align.CENTER
        }

        // Vertically center the content block inside the gold frame
        val extraSpace = (boxHeight - measured.totalHeight).coerceAtLeast(0f)
        var cursorY = boxTop + extraSpace * 0.46f

        // Top registration header line
        val regText = "NOMOR PENDAFTARAN : ${schedule.registrationNumber.trim().ifBlank { "-" }}"
        cursorY += headerPaint.textSize
        canvas.drawText(regText, (boxLeft + boxRight) / 2f, cursorY, headerPaint)
        cursorY += 10f * scale * fontScale
        canvas.drawLine(boxLeft + 18f * scale, cursorY, boxRight - 18f * scale, cursorY, dividerPaint)
        cursorY += 14f * scale * fontScale

        val labelColW = boxWidth * 0.255f
        val colonX = boxLeft + labelColW
        val valueX = colonX + 18f * scale * fontScale
        val valueMaxW = (boxRight - valueX).coerceAtLeast(100f)
        val lineHeight = 25.5f * scale * fontScale
        val subLineHeight = 21f * scale * fontScale
        val rowGap = 7.5f * scale * fontScale

        rows.forEach { row ->
            val valueLines = wrapText(row.value.ifBlank { "-" }, valuePaint, valueMaxW).take(2)
            val subLines = if (row.subValue.isNotBlank()) {
                wrapText(row.subValue, subValuePaint, valueMaxW).take(2)
            } else {
                emptyList()
            }

            val firstBaseline = cursorY + valuePaint.textSize
            canvas.drawText(row.label, boxLeft, firstBaseline, labelPaint)
            canvas.drawText(":", colonX, firstBaseline, labelPaint)

            valuePaint.color = if (row.highlightRed) COLOR_WALI_HAKIM else COLOR_VALUE
            var lineY = firstBaseline
            valueLines.forEachIndexed { idx, line ->
                if (idx > 0) lineY += lineHeight
                canvas.drawText(line, valueX, lineY, valuePaint)
            }

            subLines.forEach { subLine ->
                lineY += subLineHeight
                canvas.drawText(subLine, valueX, lineY, subValuePaint)
            }

            cursorY = lineY + rowGap
        }

        // Footer notice inside bottom of gold box
        cursorY += 4f * scale * fontScale
        canvas.drawLine(boxLeft + 44f * scale, cursorY, boxRight - 44f * scale, cursorY, dividerPaint)
        cursorY += 16f * scale * fontScale
        val notice = "Apabila terdapat keberatan/halangan nikah, harap disampaikan ke KUA Donorojo sebelum akad."
        val noticeLines = wrapText(notice, footerPaint, boxWidth - 16f * scale).take(2)
        noticeLines.forEachIndexed { idx, line ->
            val ny = cursorY + idx * (19f * scale * fontScale)
            if (ny <= boxBottom) {
                canvas.drawText(line, (boxLeft + boxRight) / 2f, ny, footerPaint)
            }
        }
    }

    private data class LayoutMeasurement(val totalHeight: Float)

    private fun measureLayout(
        rows: List<PosterFieldRow>,
        boxWidth: Float,
        scale: Float,
        fontScale: Float,
        regNumber: String
    ): LayoutMeasurement {
        val headerSize = 19f * scale * fontScale
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 21.5f * scale * fontScale
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val subValuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 17.5f * scale * fontScale
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 15.5f * scale * fontScale
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        }

        val labelColW = boxWidth * 0.255f
        val valueMaxW = (boxWidth - labelColW - 18f * scale * fontScale).coerceAtLeast(100f)
        val lineHeight = 25.5f * scale * fontScale
        val subLineHeight = 21f * scale * fontScale
        val rowGap = 7.5f * scale * fontScale

        var totalH = headerSize + (24f * scale * fontScale)
        if (regNumber.isBlank()) totalH += 0f

        rows.forEach { row ->
            val valueLines = wrapText(row.value.ifBlank { "-" }, valuePaint, valueMaxW).take(2)
            val subLines = if (row.subValue.isNotBlank()) {
                wrapText(row.subValue, subValuePaint, valueMaxW).take(2)
            } else {
                emptyList()
            }
            totalH += valuePaint.textSize +
                (valueLines.size - 1).coerceAtLeast(0) * lineHeight +
                subLines.size * subLineHeight +
                rowGap
        }

        val notice = "Apabila terdapat keberatan/halangan nikah, harap disampaikan ke KUA Donorojo sebelum akad."
        val noticeLines = wrapText(notice, footerPaint, boxWidth - 16f * scale).take(2)
        totalH += (20f * scale * fontScale) + noticeLines.size * (19f * scale * fontScale)

        return LayoutMeasurement(totalH)
    }

    private fun wrapText(text: String, paint: TextPaint, maxWidth: Float): List<String> {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        val words = cleaned.split(Regex("\\s+"))
        var current = StringBuilder()
        words.forEach { word ->
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) lines.add(current.toString())
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }
}
