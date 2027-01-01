package com.schoolapp.android.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.Looper
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import com.schoolapp.android.data.StudentFeeLedgerItem
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.schoolapp.android.data.ClassNote
import com.schoolapp.android.data.DiscussionRepository
import com.schoolapp.android.data.SchoolClass
import com.schoolapp.android.data.StudentProfile
import com.schoolapp.android.ui.theme.GenesisColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.coroutines.resume

// ============================================================================
// 1. PHONE NATIVE SPEECH-TO-TEXT + DETERMINISTIC NON-AI TEXT REFINER
// ============================================================================

/**
 * Deterministically refines raw spoken voice text without using any AI API:
 * - Cleans filler words and duplicate spaces
 * - Converts spoken punctuation & common classroom math phrases into clean symbols
 * - Fixes sentence capitalization and appends '?' for spoken questions
 */
fun refineCapturedSpeech(raw: String, isAcademicText: Boolean = true): String {
    var text = raw.trim()
    if (text.isBlank()) return ""

    // Remove common leading spoken fillers
    text = text.replace(Regex("^(?i)(um+|uh+|er+|hmm+)\\s+"), "")

    // Convert spoken punctuation phrases
    text = text
        .replace(Regex("(?i)\\s*question mark\\b"), "?")
        .replace(Regex("(?i)\\s*full stop\\b"), ".")
        .replace(Regex("(?i)\\s*exclamation mark\\b"), "!")
        .replace(Regex("(?i)\\s*comma\\b"), ",")
        .replace(Regex("(?i)\\s*colon\\b"), ":")
        .replace(Regex("(?i)\\s*next line\\b"), "\n")

    if (isAcademicText) {
        // Convert spoken school math / science expressions cleanly
        text = text
            .replace(Regex("(?i)\\bx\\s+squared?\\b"), "x²")
            .replace(Regex("(?i)\\by\\s+squared?\\b"), "y²")
            .replace(Regex("(?i)\\ba\\s+squared?\\b"), "a²")
            .replace(Regex("(?i)\\bb\\s+squared?\\b"), "b²")
            .replace(Regex("(?i)\\bx\\s+cubed?\\b"), "x³")
            .replace(Regex("(?i)\\bsquare root of\\s+"), "√")
            .replace(Regex("(?i)\\broot\\s+(\\d+)\\b"), "√$1")
            .replace(Regex("(?i)\\bdivided by\\b"), "÷")
            .replace(Regex("(?i)\\bmultiplied by\\b"), "×")
            .replace(Regex("(?i)\\bis equal to\\b"), "=")
            .replace(Regex("(?i)\\bequals\\b"), "=")
            .replace(Regex("(?i)\\bdegree celsius\\b"), "°C")
    }

    // Normalize whitespace around punctuation
    text = text
        .replace(Regex("[ \\t]+"), " ")
        .replace(Regex("\\s+([?.!,;:])"), "$1")
        .replace(Regex("\\bi\\b"), "I")
        .trim()

    // Capitalize first letter of sentences
    val sb = StringBuilder(text.length)
    var capitalizeNext = true
    for (ch in text) {
        if (capitalizeNext && ch.isLetter()) {
            sb.append(ch.uppercaseChar())
            capitalizeNext = false
        } else {
            sb.append(ch)
            if (ch == '.' || ch == '?' || ch == '!' || ch == '\n') {
                capitalizeNext = true
            }
        }
    }
    var refined = sb.toString().trim()

    // Add trailing punctuation if missing
    val lastChar = refined.lastOrNull()
    if (lastChar != null && lastChar !in listOf('.', '?', '!', ':')) {
        val lower = refined.lowercase(Locale.getDefault())
        val questionStarters = listOf(
            "how ", "what ", "why ", "when ", "where ", "which ", "who ",
            "can ", "could ", "should ", "is ", "are ", "does ", "do "
        )
        refined += if (isAcademicText && questionStarters.any { lower.startsWith(it) }) "?" else "."
    }

    return refined
}

@Composable
fun VoiceMicIconButton(
    promptHint: String = "Speak clearly into your phone...",
    isAcademicText: Boolean = true,
    tint: Color = GenesisColors.Primary,
    onResultText: (String) -> Unit
) {
    val context = LocalContext.current
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val bestRaw = matches?.firstOrNull().orEmpty()
            val refined = refineCapturedSpeech(bestRaw, isAcademicText = isAcademicText)
            if (refined.isNotBlank()) {
                onResultText(refined)
                Toast.makeText(context, "Voice captured & refined", Toast.LENGTH_SHORT).show()
            }
        }
    }

    IconButton(
        onClick = {
            try {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    putExtra(RecognizerIntent.EXTRA_PROMPT, promptHint)
                }
                voiceLauncher.launch(intent)
            } catch (_: Exception) {
                Toast.makeText(
                    context,
                    "Phone voice input service is not available on this device.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        },
        modifier = Modifier.size(34.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Mic,
            contentDescription = "Voice Input",
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun VoiceCaptureChipButton(
    label: String = "Voice Type",
    promptHint: String = "Speak your question or note clearly...",
    isAcademicText: Boolean = true,
    onResultText: (String) -> Unit
) {
    val context = LocalContext.current
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val bestRaw = matches?.firstOrNull().orEmpty()
            val refined = refineCapturedSpeech(bestRaw, isAcademicText = isAcademicText)
            if (refined.isNotBlank()) {
                onResultText(refined)
                Toast.makeText(context, "Voice captured & refined!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Surface(
        color = Color(0xFFEFF6FF),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
        modifier = Modifier.clickable {
            try {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    putExtra(RecognizerIntent.EXTRA_PROMPT, promptHint)
                }
                voiceLauncher.launch(intent)
            } catch (_: Exception) {
                Toast.makeText(
                    context,
                    "Phone speech recognizer is not installed on this device.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .background(GenesisColors.Primary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = "Voice Dictation",
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = GenesisColors.Primary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

fun mergeVoiceText(existing: String, spoken: String): String {
    val cleanExisting = existing.trim()
    return if (cleanExisting.isEmpty()) spoken else "$cleanExisting $spoken"
}

// ============================================================================
// 2. REAL PDF GENERATOR, PUBLIC DOWNLOADS SAVER & NATIVE PDF VIEWER
// ============================================================================

data class SavedPdfResult(
    val fileName: String,
    val openableUri: Uri,
    val publicDownloadSaved: Boolean
)

/**
 * Generates a real, multi-line valid PDF file using Android's PdfDocument API,
 * writes it to the phone's public `Downloads/` folder AND `cacheDir` (via FileProvider)
 * so students can both test downloading AND open the PDF immediately in any PDF viewer.
 */
fun generateAndSaveSchoolPdf(
    context: Context,
    fileNameBase: String,
    documentCategory: String,
    documentTitle: String,
    subtitleLine: String,
    metaLines: List<String>,
    bodyLines: List<String>
): SavedPdfResult? {
    val safeName = fileNameBase.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(45)
    val finalFileName = "${safeName}.pdf"

    return try {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // Standard A4
        val page = pdfDocument.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val headerPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#0D0F14")
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, 595f, 105f, headerPaint)

        val schoolTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val dynamicSchoolName = DiscussionRepository.activeSchool.value.name.ifBlank { "CAMPUSLY" }.uppercase(Locale.getDefault())
        canvas.drawText(dynamicSchoolName, 36f, 46f, schoolTitlePaint)

        val categoryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#38BDF8")
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(documentCategory.uppercase(Locale.getDefault()), 36f, 72f, categoryPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#0F172A")
            textSize = 17f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(documentTitle.take(55), 36f, 145f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#2563EB")
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(subtitleLine.take(75), 36f, 168f, subPaint)

        val linePaint = Paint().apply {
            color = android.graphics.Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }
        canvas.drawLine(36f, 184f, 559f, 184f, linePaint)

        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#475569")
            textSize = 11f
        }
        var currentY = 208f
        metaLines.forEach { meta ->
            canvas.drawText(meta.take(85), 36f, currentY, metaPaint)
            currentY += 18f
        }

        currentY += 10f
        canvas.drawLine(36f, currentY, 559f, currentY, linePaint)
        currentY += 26f

        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#1E293B")
            textSize = 12f
        }

        bodyLines.forEach { rawLine ->
            val chunks = rawLine.chunked(78).ifEmpty { listOf("") }
            chunks.forEach { line ->
                if (currentY < 775f) {
                    canvas.drawText(line, 36f, currentY, bodyPaint)
                    currentY += 20f
                }
            }
        }

        // Footer verification stamp
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#16A34A")
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawLine(36f, 790f, 559f, 790f, linePaint)
        canvas.drawText("Verified Digital Academic Copy • Genesis School Official App", 36f, 812f, footerPaint)

        pdfDocument.finishPage(page)
        writePdfAndRegisterDownloads(context, pdfDocument, finalFileName)
    } catch (_: Exception) {
        null
    }
}

/**
 * Generates a royal ivory, navy & gold official Report Card PDF matching the school's dynamic branding.
 * Works for all students, any number of subjects, and any onboarded school.
 */
fun generateRoyalReportCardPdf(
    context: Context,
    fileNameBase: String,
    schoolName: String,
    examTitle: String,
    studentName: String,
    classAndSection: String,
    academicYear: String = "2026 – 2027",
    approvalStatus: String = "Approved & Published (Class Teacher)",
    subjectRows: List<Triple<String, Int, Int>>,
    totalObtained: Int,
    totalMax: Int,
    percentage: Double
): SavedPdfResult? {
    val safeName = fileNameBase.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(45)
    val finalFileName = "${safeName}.pdf"
    val resolvedSchool = schoolName.ifBlank {
        DiscussionRepository.activeSchool.value.name.ifBlank { "CAMPUSLY" }
    }.uppercase(Locale.getDefault())

    return try {
        val pdfDocument = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        // 1. Warm Ivory / Parchment Background
        val bgPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#FDFBF7")
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), bgPaint)

        // 2. Double Ornamental Outer Navy & Inner Gold Border
        val navyBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#143055")
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
        }
        val goldBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#C5A059")
            style = Paint.Style.STROKE
            strokeWidth = 1.4f
        }
        canvas.drawRect(24f, 24f, pageWidth - 24f, pageHeight - 24f, navyBorderPaint)
        canvas.drawRect(30f, 30f, pageWidth - 30f, pageHeight - 30f, goldBorderPaint)

        // 3. Full-Width Deep Navy Header Ribbon with Top & Bottom Gold Bands
        val goldBandPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#D4AF37")
            style = Paint.Style.FILL
        }
        val navyRibbonPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#122D4E")
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 76f, pageWidth.toFloat(), 84f, goldBandPaint)
        canvas.drawRect(0f, 84f, pageWidth.toFloat(), 176f, navyRibbonPaint)
        canvas.drawRect(0f, 176f, pageWidth.toFloat(), 184f, goldBandPaint)

        val schoolBannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#E6C57A")
            textSize = if (resolvedSchool.length > 28) 20f else 24f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(resolvedSchool, pageWidth / 2f, 138f, schoolBannerPaint)

        // 4. Centered Serif Exam Title + Decorative Diamond Divider
        val examTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#122D4E")
            textSize = 20f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(examTitle.uppercase(Locale.getDefault()).take(42), pageWidth / 2f, 236f, examTitlePaint)

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#143055")
            strokeWidth = 1.2f
        }
        canvas.drawLine(pageWidth / 2f - 90f, 250f, pageWidth / 2f - 10f, 250f, dividerPaint)
        canvas.drawLine(pageWidth / 2f + 10f, 250f, pageWidth / 2f + 90f, 250f, dividerPaint)
        val diamondPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#143055")
            style = Paint.Style.FILL
        }
        val diamondPath = android.graphics.Path().apply {
            moveTo(pageWidth / 2f, 245f)
            lineTo(pageWidth / 2f + 5f, 250f)
            lineTo(pageWidth / 2f, 255f)
            lineTo(pageWidth / 2f - 5f, 250f)
            close()
        }
        canvas.drawPath(diamondPath, diamondPaint)

        // 5. Rounded Double-Bordered Student Info Card
        val cardLeft = 56f
        val cardRight = pageWidth - 56f
        val cardTop = 276f
        val cardBottom = 408f
        val infoFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#FBF8F1")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(cardLeft, cardTop, cardRight, cardBottom, 12f, 12f, infoFillPaint)
        canvas.drawRoundRect(cardLeft, cardTop, cardRight, cardBottom, 12f, 12f, goldBorderPaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#475569")
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val valueBluePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#1D4ED8")
            textSize = 13.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valueDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#0F172A")
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rowDividerPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#E5E0D5")
            strokeWidth = 0.8f
        }

        val infoRows = listOf(
            "Student Name:" to studentName,
            "Class & Section:" to classAndSection,
            "Academic Year:" to academicYear,
            "Status:" to approvalStatus
        )
        var infoY = cardTop + 26f
        infoRows.forEachIndexed { idx, (lbl, v) ->
            canvas.drawText(lbl, cardLeft + 18f, infoY, labelPaint)
            canvas.drawText(v.take(44), cardLeft + 135f, infoY, if (idx == 0) valueBluePaint else valueDarkPaint)
            if (idx < infoRows.lastIndex) {
                canvas.drawLine(cardLeft + 16f, infoY + 10f, cardRight - 16f, infoY + 10f, rowDividerPaint)
            }
            infoY += 30f
        }

        // 6. Subject Marks Table (Navy Header + Gold Underline + Alternating Rows)
        val tableTop = 434f
        val tableHeaderH = 34f
        val col1X = cardLeft + 16f
        val col2CenterX = cardLeft + (cardRight - cardLeft) * 0.56f
        val col3CenterX = cardLeft + (cardRight - cardLeft) * 0.85f

        canvas.drawRoundRect(cardLeft, tableTop, cardRight, tableTop + tableHeaderH, 8f, 8f, navyRibbonPaint)
        canvas.drawRect(cardLeft, tableTop + tableHeaderH - 3f, cardRight, tableTop + tableHeaderH, goldBandPaint)

        val thLeftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val thCenterPaint = Paint(thLeftPaint).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText("SUBJECT", col1X, tableTop + 21f, thLeftPaint)
        canvas.drawText("MARKS OBTAINED", col2CenterX, tableTop + 21f, thCenterPaint)
        canvas.drawText("MAX MARKS", col3CenterX, tableTop + 21f, thCenterPaint)

        val rowHeight = if (subjectRows.size > 7) 26f else 32f
        val altRowPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#F1F5F9")
            style = Paint.Style.FILL
        }
        val cellLeftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#0F172A")
            textSize = 12f
        }
        val cellBoldCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#0F172A")
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val cellNormalCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#334155")
            textSize = 12f
            textAlign = Paint.Align.CENTER
        }

        var rowY = tableTop + tableHeaderH
        subjectRows.take(10).forEachIndexed { idx, (sub, obt, max) ->
            if (idx % 2 == 1) {
                canvas.drawRect(cardLeft, rowY, cardRight, rowY + rowHeight, altRowPaint)
            }
            val textY = rowY + (rowHeight * 0.65f)
            canvas.drawText(sub.take(30), col1X, textY, cellLeftPaint)
            canvas.drawText(obt.toString(), col2CenterX, textY, cellBoldCenter)
            canvas.drawText(max.toString(), col3CenterX, textY, cellNormalCenter)
            canvas.drawLine(cardLeft, rowY + rowHeight, cardRight, rowY + rowHeight, rowDividerPaint)
            rowY += rowHeight
        }

        // 7. Rounded Gold-Bordered Summary Bar (TOTAL & PERCENTAGE)
        val sumTop = (rowY + 22f).coerceAtMost(660f)
        val sumBottom = sumTop + 48f
        canvas.drawRoundRect(cardLeft, sumTop, cardRight, sumBottom, 12f, 12f, infoFillPaint)
        canvas.drawRoundRect(cardLeft, sumTop, cardRight, sumBottom, 12f, 12f, goldBorderPaint)

        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#F3E5AB")
            style = Paint.Style.FILL
        }
        val sumTextY = sumTop + 29f
        val sumLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#0F172A")
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("TOTAL:", cardLeft + 62f, sumTextY, sumLabelPaint)
        canvas.drawRoundRect(cardLeft + 114f, sumTop + 12f, cardLeft + 196f, sumBottom - 12f, 6f, 6f, pillPaint)
        canvas.drawText("$totalObtained / $totalMax", cardLeft + 155f, sumTextY, cellBoldCenter)

        canvas.drawLine(pageWidth / 2f + 2f, sumTop + 12f, pageWidth / 2f + 2f, sumBottom - 12f, rowDividerPaint)

        canvas.drawText("PERCENTAGE:", pageWidth / 2f + 22f, sumTextY, sumLabelPaint)
        canvas.drawRoundRect(pageWidth / 2f + 116f, sumTop + 12f, pageWidth / 2f + 186f, sumBottom - 12f, 6f, 6f, pillPaint)
        canvas.drawText("${"%.1f".format(Locale.US, percentage)}%", pageWidth / 2f + 151f, sumTextY, cellBoldCenter)

        // 8. Approval Status + Green Seal
        val statusY = (sumBottom + 36f).coerceAtMost(730f)
        val statusShort = if (approvalStatus.contains("Approved", true)) "Approved & Published" else approvalStatus
        canvas.drawText("Approval Status: ", cardLeft, statusY, labelPaint)
        canvas.drawText(statusShort, cardLeft + 94f, statusY, valueDarkPaint)
        val sealPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#16A34A")
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cardLeft + 235f, statusY - 4f, 8f, sealPaint)
        val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("✓", cardLeft + 235f, statusY - 0.5f, checkPaint)

        // 9. Official Signature Lines at Bottom
        val sigLineY = 780f
        val sigPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#64748B")
            strokeWidth = 1f
        }
        canvas.drawLine(cardLeft, sigLineY, cardLeft + 170f, sigLineY, sigPaint)
        canvas.drawLine(cardRight - 150f, sigLineY, cardRight, sigLineY, sigPaint)

        val sigLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#1E293B")
            textSize = 11f
        }
        canvas.drawText("Principal / Examination In-charge", cardLeft, sigLineY + 16f, sigLabelPaint)
        val sigRightPaint = Paint(sigLabelPaint).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText("Class Teacher", cardRight - 75f, sigLineY + 16f, sigRightPaint)

        pdfDocument.finishPage(page)
        writePdfAndRegisterDownloads(context, pdfDocument, finalFileName)
    } catch (_: Exception) {
        null
    }
}

private fun writePdfAndRegisterDownloads(
    context: Context,
    pdfDocument: PdfDocument,
    finalFileName: String
): SavedPdfResult? {
    return try {
        val cachePdfFile = File(context.cacheDir, finalFileName)
        FileOutputStream(cachePdfFile).use { out ->
            pdfDocument.writeTo(out)
        }
        pdfDocument.close()

        val savedInDownloads = copyPdfToPublicDownloads(context, cachePdfFile, finalFileName)
        val providerUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            cachePdfFile
        )
        SavedPdfResult(
            fileName = finalFileName,
            openableUri = providerUri,
            publicDownloadSaved = savedInDownloads
        )
    } catch (_: Exception) {
        null
    }
}

private fun copyPdfToPublicDownloads(
    context: Context,
    sourcePdfFile: File,
    finalFileName: String
): Boolean {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val contentValues = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, finalFileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val downloadUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
            if (downloadUri != null) {
                resolver.openOutputStream(downloadUri)?.use { out ->
                    sourcePdfFile.inputStream().use { input -> input.copyTo(out) }
                }
                contentValues.clear()
                contentValues.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(downloadUri, contentValues, null, null)
                true
            } else {
                false
            }
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!downloadsDir.exists()) downloadsDir.mkdirs()
            val dest = File(downloadsDir, finalFileName)
            sourcePdfFile.copyTo(dest, overwrite = true)
            true
        }
    } catch (_: Exception) {
        false
    }
}

/**
 * Converts one or more teacher-captured photos (Camera / Gallery) into a clean,
 * multi-page A4 PDF stored in cache + public Downloads so students can download & read it.
 */
fun generatePdfFromImageUris(
    context: Context,
    imageUris: List<Uri>,
    fileNameBase: String,
    noteTitle: String,
    subject: String,
    chapter: String
): SavedPdfResult? {
    if (imageUris.isEmpty()) return null
    val safeName = fileNameBase.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "Class_Notes" }.take(45)
    val finalFileName = "${safeName}_${System.currentTimeMillis() % 10000}.pdf"

    return try {
        val pdfDocument = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842

        imageUris.forEachIndexed { idx, uri ->
            val bitmap = decodeScaledBitmapFromUri(context, uri, 1190, 1684) ?: return@forEachIndexed
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(android.graphics.Color.WHITE)

            var topOffset = 24f
            if (idx == 0) {
                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.parseColor("#1E40AF")
                    textSize = 14f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.parseColor("#475569")
                    textSize = 11f
                }
                canvas.drawText(noteTitle.ifBlank { "$subject Study Notes" }.take(52), 28f, 34f, titlePaint)
                canvas.drawText("$subject • ${chapter.ifBlank { "Classroom Notes" }} (${imageUris.size} page${if (imageUris.size > 1) "s" else ""})", 28f, 52f, subPaint)
                topOffset = 68f
            }

            val margin = 24f
            val availW = pageWidth - margin * 2f
            val availH = pageHeight - topOffset - 36f
            val scale = minOf(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
            val drawW = (bitmap.width * scale).toInt()
            val drawH = (bitmap.height * scale).toInt()
            val left = ((pageWidth - drawW) / 2)
            val top = topOffset.toInt() + ((availH - drawH) / 2).toInt()

            val srcRect = Rect(0, 0, bitmap.width, bitmap.height)
            val dstRect = Rect(left, top, left + drawW, top + drawH)
            canvas.drawBitmap(bitmap, srcRect, dstRect, null)
            bitmap.recycle()

            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#64748B")
                textSize = 9f
            }
            canvas.drawText("Page ${idx + 1} of ${imageUris.size} • Genesis School Notes", 28f, pageHeight - 16f, footerPaint)

            pdfDocument.finishPage(page)
        }

        if (pdfDocument.pages.isEmpty()) {
            pdfDocument.close()
            return null
        }

        writePdfAndRegisterDownloads(context, pdfDocument, finalFileName)
    } catch (_: Exception) {
        null
    }
}

private fun decodeScaledBitmapFromUri(
    context: Context,
    uri: Uri,
    reqWidth: Int,
    reqHeight: Int
): Bitmap? {
    return try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var inSampleSize = 1
        val (w, h) = opts.outWidth to opts.outHeight
        if (h > reqHeight || w > reqWidth) {
            val halfH = h / 2
            val halfW = w / 2
            while ((halfH / inSampleSize) >= reqHeight && (halfW / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        val decodeOpts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
    } catch (_: Exception) {
        null
    }
}

fun getOfflineNoteFile(context: Context, note: ClassNote): File {
    val dir = File(context.filesDir, "offline_notes").apply { if (!exists()) mkdirs() }
    val rawKey = note.id.ifBlank { "${note.subject}_${note.title}" }
    val safeKey = rawKey.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)
    return File(dir, "note_${safeKey}.pdf")
}

fun isClassNoteSavedLocally(context: Context, note: ClassNote): Boolean {
    val file = getOfflineNoteFile(context, note)
    return file.exists() && file.length() > 0L
}

fun openOrDownloadClassNotePdfOffline(
    context: Context,
    note: ClassNote,
    classNameLabel: String,
    scope: kotlinx.coroutines.CoroutineScope,
    onDone: (Boolean) -> Unit = {}
) {
    val offlineFile = getOfflineNoteFile(context, note)

    // 1. ALREADY SAVED LOCALLY: Open directly from phone storage — ZERO API / ZERO Cloud Storage calls
    if (offlineFile.exists() && offlineFile.length() > 0L) {
        val providerUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            offlineFile
        )
        openPdfUri(context, providerUri)
        onDone(true)
        return
    }

    val rawUriStr = note.localPdfUri?.trim().orEmpty()
    val resolvedUrl = if (rawUriStr.isNotBlank() && !rawUriStr.startsWith("content://") && !rawUriStr.startsWith("file://")) {
        com.schoolapp.android.data.DiscussionRepository.resolveRenderableMediaUrl(rawUriStr) ?: rawUriStr
    } else rawUriStr

    // 2. REMOTE CLOUD URL: Download ONCE to local phone storage, then always reuse locally
    if (resolvedUrl.startsWith("http://", ignoreCase = true) || resolvedUrl.startsWith("https://", ignoreCase = true)) {
        Toast.makeText(context, "Downloading note for offline reading...", Toast.LENGTH_SHORT).show()
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            var success = false
            try {
                val conn = (java.net.URL(resolvedUrl).openConnection() as java.net.HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 20_000
                    instanceFollowRedirects = true
                }
                if (conn.responseCode in 200..299) {
                    val tempFile = File(offlineFile.parentFile, "${offlineFile.name}.tmp")
                    conn.inputStream.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                    if (tempFile.exists() && tempFile.length() > 0L) {
                        if (offlineFile.exists()) offlineFile.delete()
                        tempFile.renameTo(offlineFile)
                        success = true
                    } else {
                        tempFile.delete()
                    }
                }
            } catch (_: Exception) {
                success = false
            }

            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (success && offlineFile.exists() && offlineFile.length() > 0L) {
                    val providerUri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        offlineFile
                    )
                    Toast.makeText(context, "Saved offline on your phone!", Toast.LENGTH_SHORT).show()
                    openPdfUri(context, providerUri)
                    onDone(true)
                } else {
                    Toast.makeText(context, "Unable to download note. Please check your connection.", Toast.LENGTH_LONG).show()
                    onDone(false)
                }
            }
        }
        return
    }

    // 3. LOCAL CONTENT / FILE URI (e.g., freshly uploaded from this device): copy once to offline_notes
    if (rawUriStr.startsWith("content://", ignoreCase = true) || rawUriStr.startsWith("file://", ignoreCase = true)) {
        val copied = runCatching {
            val uri = Uri.parse(rawUriStr)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(offlineFile).use { output -> input.copyTo(output) }
            }
            offlineFile.exists() && offlineFile.length() > 0L
        }.getOrDefault(false)

        if (copied) {
            val providerUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                offlineFile
            )
            openPdfUri(context, providerUri)
            onDone(true)
            return
        }
    }

    // 4. FALLBACK: Generate local PDF once and store in offline_notes
    val generated = downloadAndOpenClassNotePdf(context, note, classNameLabel, autoOpen = false)
    if (generated != null) {
        runCatching {
            context.contentResolver.openInputStream(generated.openableUri)?.use { input ->
                FileOutputStream(offlineFile).use { output -> input.copyTo(output) }
            }
        }
        val uriToOpen = if (offlineFile.exists() && offlineFile.length() > 0L) {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", offlineFile)
        } else generated.openableUri
        openPdfUri(context, uriToOpen)
        onDone(true)
    } else {
        onDone(false)
    }
}

fun downloadAndOpenClassNotePdf(context: Context, note: ClassNote, classNameLabel: String, autoOpen: Boolean = true): SavedPdfResult? {
    if (!note.localPdfUri.isNullOrBlank()) {
        val localUri = runCatching { Uri.parse(note.localPdfUri) }.getOrNull()
        if (localUri != null) {
            val safeName = "Genesis_${note.subject}_${note.title}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(45) + ".pdf"
            Toast.makeText(context, "Opening $safeName", Toast.LENGTH_SHORT).show()
            if (autoOpen) {
                openPdfUri(context, localUri)
            }
            return SavedPdfResult(fileName = safeName, openableUri = localUri, publicDownloadSaved = true)
        }
    }

    val bodyContent = listOf(
        "1. CHAPTER OVERVIEW & CORE CONCEPTS",
        "   • Topic: ${note.title}",
        "   • Syllabus Unit: ${note.chapter}",
        "   • Prepared exclusively for $classNameLabel students.",
        "",
        "2. IMPORTANT FORMULAS & KEY DEFINITIONS",
        "   • Standard Quadratic Form: ax² + bx + c = 0  (where a ≠ 0)",
        "   • Discriminant (D) = b² - 4ac",
        "   • Roots Formula: x = [-b ± √(b² - 4ac)] / 2a",
        "   • Sum of Roots (α + β) = -b/a   |   Product of Roots (α·β) = c/a",
        "   • Snell's Law of Refraction: n₁ sin(θ₁) = n₂ sin(θ₂)",
        "   • Mirror & Lens Formula: 1/f = 1/v - 1/u",
        "",
        "3. EXAM PREPARATION CHECKLIST",
        "   • Write Given Data, Formula, Step-by-step substitution, and SI Units clearly.",
        "   • Practice all NCERT / Board exemplar numericals before the weekly test.",
        "   • Post any homework doubt in My Class -> Doubts with a notebook photo."
    )

    val result = generateAndSaveSchoolPdf(
        context = context,
        fileNameBase = "Genesis_${note.subject}_${note.title}",
        documentCategory = "Official Classroom Study Notes • ${note.subject}",
        documentTitle = note.title,
        subtitleLine = "${note.chapter}  |  $classNameLabel",
        metaLines = listOf(
            "Faculty: ${note.teacherName}   •   Uploaded: ${note.date}",
            "Document Format: Printable A4 Study Handout (PDF)"
        ),
        bodyLines = bodyContent
    )

    if (result != null) {
        Toast.makeText(
            context,
            "Saved to Downloads/${result.fileName}",
            Toast.LENGTH_LONG
        ).show()
        if (autoOpen) {
            openPdfUri(context, result.openableUri)
        }
    } else {
        Toast.makeText(context, "Unable to generate PDF on this device.", Toast.LENGTH_SHORT).show()
    }
    return result
}

fun downloadAndOpenFeeReceiptPdf(
    context: Context,
    student: StudentProfile,
    schoolName: String = "School Official Portal",
    record: StudentFeeLedgerItem? = null
) {
    val cleanSchool = schoolName.ifBlank { "Campusly School" }
    val receiptNo = record?.receiptNo?.ifBlank { null } ?: "RCP-2026-${student.studentCode.ifBlank { "001" }}"
    val termLabel = record?.termName?.ifBlank { null } ?: "Term 1"
    val ayLabel = record?.academicYear?.ifBlank { null } ?: "2026-27"
    val totalAmt = record?.totalAmount?.takeIf { it > 0 } ?: student.totalFeeInr
    val paidAmt = record?.paidAmount?.takeIf { it > 0 } ?: totalAmt
    val balanceAmt = (totalAmt - paidAmt).coerceAtLeast(0)
    val statusText = record?.status?.ifBlank { "PAID" } ?: "PAID"
    val modeText = record?.paymentMode?.ifBlank { "School Office" } ?: "School Office"

    val bodyLines = mutableListOf(
        "FEE RECEIPT DETAILS                                   AMOUNT (INR)",
        "------------------------------------------------------------------",
        "Term / Cycle                                          $termLabel",
        "Total Term Fee                                        Rs. $totalAmt",
        "Amount Received                                       Rs. $paidAmt"
    )
    if (balanceAmt > 0) {
        bodyLines.add("Balance Remaining                                     Rs. $balanceAmt")
    }
    bodyLines.add("------------------------------------------------------------------")
    bodyLines.add("Payment Status: $statusText   |   Mode: $modeText")
    if (!record?.notes.isNullOrBlank()) {
        bodyLines.add("Office Remarks: ${record?.notes}")
    }
    bodyLines.add("")
    bodyLines.add("Issued by: $cleanSchool Accounts Office")
    bodyLines.add("This is a computer-generated official school fee receipt.")

    val result = generateAndSaveSchoolPdf(
        context = context,
        fileNameBase = "Fee_Receipt_${student.studentCode.ifBlank { "Student" }}_${termLabel.replace(" ", "_")}",
        documentCategory = "$cleanSchool • Official Fee Receipt • AY $ayLabel",
        documentTitle = "Fee Receipt #$receiptNo",
        subtitleLine = "${student.fullName} (ID: ${student.studentCode})  •  ${student.classTitle}",
        metaLines = listOf(
            "Parent Contact: ${student.parentPhone}   •   Status: $statusText",
            "Verified By: ${record?.updatedBy?.ifBlank { "School Office" } ?: "School Office"}"
        ),
        bodyLines = bodyLines
    )
    if (result != null) {
        Toast.makeText(context, "Fee Receipt saved to Downloads/${result.fileName}", Toast.LENGTH_LONG).show()
        openPdfUri(context, result.openableUri)
    }
}

fun openPdfUri(context: Context, uri: Uri) {
    try {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(viewIntent, "Open Downloaded PDF"))
    } catch (_: Exception) {
        Toast.makeText(
            context,
            "PDF saved in Downloads folder! Install any PDF viewer to preview.",
            Toast.LENGTH_LONG
        ).show()
    }
}

// ============================================================================
// 3. REAL PHONE GPS CURRENT LOCATION ADDRESS FETCHER
// ============================================================================

@SuppressLint("MissingPermission")
suspend fun obtainCurrentDeviceLocation(context: Context, preferFresh: Boolean = false): Location? {
    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER
    )

    // 1. Check cached location (freshness threshold is 15s for geofence checks, 15m for address autocomplete)
    var bestCached: Location? = null
    for (provider in providers) {
        val loc = runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
        if (loc != null) {
            if (bestCached == null || loc.accuracy < bestCached.accuracy) {
                bestCached = loc
            }
        }
    }
    val maxCacheAgeMs = if (preferFresh) 15_000L else 15 * 60 * 1000L
    val cacheAccurateEnough = !preferFresh || (bestCached != null && bestCached.accuracy <= 60f)
    if (bestCached != null && cacheAccurateEnough && (System.currentTimeMillis() - bestCached.time) < maxCacheAgeMs) {
        return bestCached
    }

    // 2. Request fresh live location update (prefer GPS first when testing 500 m geofence accuracy, otherwise Network/GPS)
    val enabledProviders = buildList {
        val gpsEnabled = runCatching { locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        val netEnabled = runCatching { locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
        if (preferFresh) {
            if (gpsEnabled) add(LocationManager.GPS_PROVIDER)
            if (netEnabled) add(LocationManager.NETWORK_PROVIDER)
        } else {
            if (netEnabled) add(LocationManager.NETWORK_PROVIDER)
            if (gpsEnabled) add(LocationManager.GPS_PROVIDER)
        }
    }
    if (enabledProviders.isEmpty()) return bestCached

    val fresh = withTimeoutOrNull(6000L) {
        suspendCancellableCoroutine<Location?> { cont ->
            val listeners = mutableListOf<LocationListener>()
            fun clearAll() {
                listeners.forEach { l -> runCatching { locationManager.removeUpdates(l) } }
            }
            enabledProviders.forEach { provider ->
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        clearAll()
                        if (cont.isActive) cont.resume(location)
                    }
                    @Deprecated("Deprecated in Android")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                    override fun onProviderEnabled(provider: String) {}
                    override fun onProviderDisabled(provider: String) {}
                }
                listeners.add(listener)
                runCatching {
                    locationManager.requestLocationUpdates(
                        provider,
                        0L,
                        0f,
                        listener,
                        Looper.getMainLooper()
                    )
                }
            }
            cont.invokeOnCancellation { clearAll() }
        }
    }

    return fresh ?: bestCached
}

private suspend fun reverseGeocodeLocation(context: Context, location: Location): String =
    withContext(Dispatchers.IO) {
        try {
            val geocoder = Geocoder(context, Locale.getDefault())
            @Suppress("DEPRECATION")
            val addresses = geocoder.getFromLocation(location.latitude, location.longitude, 1)
            val addr = addresses?.firstOrNull()
            if (addr != null) {
                val fullLine = addr.getAddressLine(0)
                if (!fullLine.isNullOrBlank()) {
                    return@withContext fullLine
                }
                val parts = listOfNotNull(
                    addr.featureName,
                    addr.subLocality,
                    addr.locality,
                    addr.adminArea,
                    addr.postalCode
                ).distinct()
                if (parts.isNotEmpty()) {
                    return@withContext parts.joinToString(", ")
                }
            }
        } catch (_: Exception) {
            // Fallback to coordinates if Geocoder network call is unavailable
        }
        "Lat %.5f, Lng %.5f (Verified GPS Location)".format(location.latitude, location.longitude)
    }

@Composable
fun FetchCurrentLocationButton(
    onAddressFetched: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isFetching by remember { mutableStateOf(false) }

    fun triggerLocationFetch() {
        isFetching = true
        scope.launch {
            val loc = obtainCurrentDeviceLocation(context)
            if (loc != null) {
                val formattedAddress = reverseGeocodeLocation(context, loc)
                onAddressFetched(formattedAddress)
                Toast.makeText(context, "Current location address fetched!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    context,
                    "Please turn ON phone GPS / Location services and try again.",
                    Toast.LENGTH_LONG
                ).show()
            }
            isFetching = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            triggerLocationFetch()
        } else {
            Toast.makeText(
                context,
                "Location permission is required to auto-fetch your current address.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    OutlinedButton(
        onClick = {
            if (isFetching) return@OutlinedButton
            val hasFine = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

            if (hasFine || hasCoarse) {
                triggerLocationFetch()
            } else {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        },
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, GenesisColors.Primary),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color(0xFFEFF6FF),
            contentColor = GenesisColors.Primary
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
    ) {
        if (isFetching) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = GenesisColors.Primary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Detecting GPS Location...",
                color = GenesisColors.Primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        } else {
            Icon(
                imageVector = Icons.Default.MyLocation,
                contentDescription = "Fetch Current Location",
                tint = GenesisColors.Primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Fetch My Current Location Address",
                color = GenesisColors.Primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

// ============================================================================
// 5. TEACHER ATTENDANCE: 500M SCHOOL GEOFENCE + FINGERPRINT BIOMETRIC CHECK
// ============================================================================

fun calculateDistanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Int {
    val results = FloatArray(1)
    Location.distanceBetween(lat1, lon1, lat2, lon2, results)
    return results[0].toInt().coerceAtLeast(0)
}

@Suppress("DEPRECATION")
fun verifyTeacherFingerprint(
    context: Context,
    subtitle: String,
    onSuccess: () -> Unit,
    onNoBiometricEnrolled: () -> Unit,
    onError: (String) -> Unit
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
        onNoBiometricEnrolled()
        return
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val biometricManager = context.getSystemService(BiometricManager::class.java)
        val canBiometric = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            biometricManager?.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
            ) ?: BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE
        } else {
            biometricManager?.canAuthenticate() ?: BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE
        }

        if (canBiometric == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ||
            canBiometric == BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ||
            canBiometric == BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE
        ) {
            // If no fingerprint enrolled on device, check if device PIN/pattern credential is available on Android 11+
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val canDeviceCred = biometricManager?.canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
                if (canDeviceCred == BiometricManager.BIOMETRIC_SUCCESS) {
                    val prompt = BiometricPrompt.Builder(context)
                        .setTitle("Teacher Attendance Verification")
                        .setSubtitle(subtitle)
                        .setAllowedAuthenticators(
                            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                                BiometricManager.Authenticators.DEVICE_CREDENTIAL
                        )
                        .build()
                    prompt.authenticate(
                        CancellationSignal(),
                        context.mainExecutor,
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                                onSuccess()
                            }
                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                                onError(errString?.toString().orEmpty().ifBlank { "Verification cancelled" })
                            }
                        }
                    )
                    return
                }
            }
            onNoBiometricEnrolled()
            return
        }
    }

    val builder = BiometricPrompt.Builder(context)
        .setTitle("Fingerprint Attendance")
        .setSubtitle(subtitle)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        builder.setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
    }
    builder.setNegativeButton("Cancel", context.mainExecutor) { _, _ ->
        onError("Fingerprint scan cancelled")
    }

    builder.build().authenticate(
        CancellationSignal(),
        context.mainExecutor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                onSuccess()
            }

            override fun onAuthenticationFailed() {
                Toast.makeText(context, "Fingerprint not recognized. Try again.", Toast.LENGTH_SHORT).show()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                onError(errString?.toString().orEmpty().ifBlank { "Authentication cancelled" })
            }
        }
    )
}

suspend fun captureStartingCampusGps(context: Context): Location? {
    val loc = obtainCurrentDeviceLocation(context, preferFresh = true) ?: return null
    val rawAddress = reverseGeocodeLocation(context, loc)
    val shortArea = if (!rawAddress.startsWith("Lat ")) {
        val parts = rawAddress.split(",").map { it.trim() }.filter { it.isNotBlank() }
        "Captured Start • " + parts.take(2).joinToString(", ")
    } else {
        "Captured Start (Live GPS)"
    }
    DiscussionRepository.updateSchoolCampusLocation(
        latitude = loc.latitude,
        longitude = loc.longitude,
        radiusMeters = 500,
        label = shortArea,
        context = context
    )
    return loc
}

/**
 * Reusable 2-step Teacher/Staff Attendance Check-In controller:
 * 1) Automatically captures starting GPS once if location permission is granted & not calibrated yet
 *    (default test baseline is Eden Garden, Viman Nagar, Pune).
 * 2) Checks live GPS is within 500 m of school/captured campus geofence, then launches Fingerprint
 *    verification and marks Present with exact check-in time.
 */
@Composable
fun rememberTeacherGeofenceFingerprintCheckIn(
    staffId: String
): Pair<Boolean, () -> Unit> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val geofence by DiscussionRepository.schoolCampusGeofence.collectAsState()

    var isCheckingLocation by remember { mutableStateOf(false) }
    var outsideRadiusMeters by remember { mutableStateOf<Int?>(null) }
    var pendingFallbackDistance by remember { mutableStateOf<Int?>(null) }

    // Capture starting location once on startup when location permission is already granted.
    LaunchedEffect(Unit) {
        if (!geofence.isCalibratedFromDevice) {
            val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (hasFine || hasCoarse) {
                val captured = captureStartingCampusGps(context)
                if (captured != null) {
                    Toast.makeText(
                        context,
                        "Starting location captured! Stay within 500 m for fingerprint check-in.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun markPresentWithDetails(distanceMeters: Int, methodLabel: String) {
        DiscussionRepository.staffCheckIn(
            staffId = staffId,
            distanceMeters = distanceMeters,
            verificationMethod = methodLabel
        )
        val timeNow = DiscussionRepository.staffAttendance.value
            .find { it.staffId == staffId && it.dateLabel == "Today" }
            ?.checkIn ?: "now"
        Toast.makeText(
            context,
            "Marked Present at $timeNow ($distanceMeters m from campus)",
            Toast.LENGTH_LONG
        ).show()
    }

    fun runLocationAndFingerprintCheck() {
        isCheckingLocation = true
        scope.launch {
            val loc = obtainCurrentDeviceLocation(context, preferFresh = true)
            isCheckingLocation = false
            if (loc == null) {
                Toast.makeText(
                    context,
                    "Turn ON GPS / Location Services to verify 500 m school campus radius.",
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }

            val distance = calculateDistanceMeters(
                loc.latitude,
                loc.longitude,
                geofence.latitude,
                geofence.longitude
            )

            if (distance > geofence.radiusMeters) {
                outsideRadiusMeters = distance
                return@launch
            }

            verifyTeacherFingerprint(
                context = context,
                subtitle = "Within ${geofence.radiusMeters} m ($distance m from start). Scan fingerprint.",
                onSuccess = {
                    markPresentWithDetails(distance, "Fingerprint • $distance m")
                },
                onNoBiometricEnrolled = {
                    pendingFallbackDistance = distance
                },
                onError = { msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            runLocationAndFingerprintCheck()
        } else {
            Toast.makeText(
                context,
                "Location permission is needed to check 500 m school radius.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // Dialog if teacher is > 500 meters away from School Campus
    outsideRadiusMeters?.let { dist ->
        Dialog(onDismissRequest = { outsideRadiusMeters = null }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .background(Color(0xFFFEE2E2), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.LocationOff, contentDescription = null, tint = GenesisColors.Emergency, modifier = Modifier.size(28.dp))
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Outside ${geofence.radiusMeters} m School Zone",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = GenesisColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Your current GPS is $dist m away from ${geofence.schoolName}. Check-in is allowed within ${geofence.radiusMeters} m of school.",
                        fontSize = 13.sp,
                        color = GenesisColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = Color(0xFFF8FAFC),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "You must be within ${geofence.radiusMeters} m of your captured start point or Eden Garden, Viman Nagar, Pune. Use 'Capture Start Here' on Attendance if starting at a new test spot.",
                            fontSize = 11.sp,
                            color = GenesisColors.Primary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { outsideRadiusMeters = null },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                    ) {
                        Text("OK", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Fallback dialog ONLY when test device/emulator has no fingerprint or screen lock enrolled
    pendingFallbackDistance?.let { dist ->
        Dialog(onDismissRequest = { pendingFallbackDistance = null }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .background(Color(0xFFEFF6FF), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(30.dp))
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("No Fingerprint Enrolled on Device", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = GenesisColors.TextPrimary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Your GPS is verified within 500 m ($dist m from school), but this device has no fingerprint or screen lock set in Android Settings.",
                        fontSize = 13.sp,
                        color = GenesisColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { pendingFallbackDistance = null }, modifier = Modifier.weight(1f)) {
                            Text("Cancel", color = GenesisColors.TextPrimary)
                        }
                        Button(
                            onClick = {
                                pendingFallbackDistance = null
                                markPresentWithDetails(dist, "GPS Verified • $dist m (No Sensor Lock)")
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Success)
                        ) {
                            Text("Mark Present", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    val trigger: () -> Unit = {
        if (!isCheckingLocation) {
            val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (hasFine || hasCoarse) {
                runLocationAndFingerprintCheck()
            } else {
                permissionLauncher.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                )
            }
        }
    }

    return isCheckingLocation to trigger
}

// ============================================================================
// 6. GLOBAL CLASS & SECTION DROPDOWN BUTTON COMPOSABLE
// ============================================================================

const val ALL_CLASSES_OPTION = "All Classes"
const val ALL_SECTIONS_OPTION = "All Sections"

fun resolveMatchingClasses(
    availableClasses: List<SchoolClass>,
    classFilter: String,
    sectionFilter: String
): List<SchoolClass> {
    val allCls = classFilter.equals(ALL_CLASSES_OPTION, ignoreCase = true)
    val allSec = sectionFilter.equals(ALL_SECTIONS_OPTION, ignoreCase = true)
    return availableClasses.filter { sc ->
        val cName = sc.className.ifBlank { sc.name.substringBefore("–").substringBefore("-").trim() }
        val sName = sc.section.ifBlank { sc.name.substringAfter("Section", "A").trim() }
        val matchClass = allCls || cName.equals(classFilter, ignoreCase = true)
        val matchSec = allSec || sName.equals(sectionFilter, ignoreCase = true)
        matchClass && matchSec
    }
}

@Composable
fun ClassSectionDropdownButton(
    selectedClass: SchoolClass,
    availableClasses: List<SchoolClass>,
    onClassSelected: (SchoolClass) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = "Select Class & Section",
    badgeText: String? = null,
    allowClassManagement: Boolean = true,
    allowAllOptions: Boolean = false,
    selectedClassFilter: String? = null,
    selectedSectionFilter: String? = null,
    onFilterChanged: ((className: String, sectionName: String, matchedClass: SchoolClass?) -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }

    var showCreateClassDialog by remember { mutableStateOf(false) }
    var newClassNameInput by remember { mutableStateOf("Class 10") }
    var newSectionInput by remember { mutableStateOf("A") }

    var showManageSubjectsDialog by remember { mutableStateOf(false) }
    val classSubjectsMap by DiscussionRepository.classSubjectsMap.collectAsState()
    val subjectsForSelected = classSubjectsMap[selectedClass.id]
        ?: DiscussionRepository.getSubjectsForClass(selectedClass.id)
    var newSubjectInput by remember { mutableStateOf("") }

    // --- Create New Class / Section Dialog ---
    if (showCreateClassDialog) {
        Dialog(onDismissRequest = { showCreateClassDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.School, contentDescription = null, tint = GenesisColors.Primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Create Class & Section",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = GenesisColors.TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Add a new class or section to your school roster.",
                        fontSize = 12.sp,
                        color = GenesisColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = newClassNameInput,
                        onValueChange = { newClassNameInput = it },
                        label = { Text("Class Name (e.g. Class 11, UKG)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Class 1", "Class 6", "Class 9", "Class 10", "Class 11").forEach { clsSuggestion ->
                            Surface(
                                color = Color(0xFFF1F5F9),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { newClassNameInput = clsSuggestion }
                            ) {
                                Text(
                                    text = clsSuggestion,
                                    fontSize = 10.sp,
                                    color = GenesisColors.Primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = newSectionInput,
                        onValueChange = { newSectionInput = it },
                        label = { Text("Section Name (e.g. A, Rose, IIT)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("A", "B", "C", "D", "Rose", "Lotus", "IIT").forEach { secSuggestion ->
                            Surface(
                                color = Color(0xFFF1F5F9),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { newSectionInput = secSuggestion }
                            ) {
                                Text(
                                    text = secSuggestion,
                                    fontSize = 10.sp,
                                    color = GenesisColors.Primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showCreateClassDialog = false },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Cancel", color = GenesisColors.TextPrimary)
                        }
                        Button(
                            onClick = {
                                val newCls = DiscussionRepository.createNewClassAndSection(
                                    classNameInput = newClassNameInput,
                                    sectionInput = newSectionInput,
                                    seatCapacity = 40,
                                    scope = coroutineScope
                                )
                                Toast.makeText(context, "Created ${newCls.name}", Toast.LENGTH_SHORT).show()
                                onClassSelected(newCls)
                                showCreateClassDialog = false
                            },
                            enabled = newClassNameInput.isNotBlank() && newSectionInput.isNotBlank(),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                        ) {
                            Text("Create", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // --- Manage Class Subjects Dialog ---
    if (showManageSubjectsDialog) {
        Dialog(onDismissRequest = { showManageSubjectsDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MenuBook, contentDescription = null, tint = GenesisColors.Primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Subjects in ${selectedClass.name}",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = GenesisColors.TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newSubjectInput,
                            onValueChange = { newSubjectInput = it },
                            label = { Text("Add Subject (e.g. Sanskrit, AI)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        Button(
                            onClick = {
                                val clean = newSubjectInput.trim()
                                if (clean.isNotBlank()) {
                                    val added = DiscussionRepository.addSubjectToClass(selectedClass.id, clean)
                                    if (added) {
                                        Toast.makeText(context, "Added $clean to ${selectedClass.name}", Toast.LENGTH_SHORT).show()
                                        newSubjectInput = ""
                                    } else {
                                        Toast.makeText(context, "$clean already exists", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                        ) {
                            Text("Add", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Computer", "Hindi", "Sanskrit", "AI").forEach { subjSuggestion ->
                            Surface(
                                color = Color(0xFFF1F5F9),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { newSubjectInput = subjSuggestion }
                            ) {
                                Text(
                                    text = subjSuggestion,
                                    fontSize = 10.sp,
                                    color = GenesisColors.Primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Active Subjects (${subjectsForSelected.size}):",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = GenesisColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        subjectsForSelected.forEach { subj ->
                            Surface(
                                color = Color(0xFFF8FAFC),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, GenesisColors.Border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(subj, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = GenesisColors.TextPrimary)
                                    IconButton(
                                        onClick = {
                                            DiscussionRepository.removeSubjectFromClass(selectedClass.id, subj)
                                            Toast.makeText(context, "Removed $subj", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = "Delete",
                                            tint = GenesisColors.Emergency,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { showManageSubjectsDialog = false },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                    ) {
                        Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Group availableClasses cleanly by Class Name -> list of SchoolClass (sections)
    val groupedByClass = remember(availableClasses) {
        val map = linkedMapOf<String, MutableList<SchoolClass>>()
        availableClasses.forEach { sc ->
            val cName = sc.className.ifBlank { sc.name.substringBefore("–").trim() }
            map.getOrPut(cName) { mutableListOf() }.add(sc)
        }
        map
    }
    val currentClassName = selectedClass.className.ifBlank { selectedClass.name.substringBefore("–").substringBefore("-").trim() }
    val currentSectionName = selectedClass.section.ifBlank { selectedClass.name.substringAfter("Section", "A").trim() }
    val activeClassDisplay = if (allowAllOptions && !selectedClassFilter.isNullOrBlank()) selectedClassFilter else currentClassName
    val activeSectionRaw = if (allowAllOptions && !selectedSectionFilter.isNullOrBlank()) selectedSectionFilter else currentSectionName
    val isAllClassesSelected = allowAllOptions && activeClassDisplay.equals(ALL_CLASSES_OPTION, ignoreCase = true)
    val isAllSectionsSelected = allowAllOptions && activeSectionRaw.equals(ALL_SECTIONS_OPTION, ignoreCase = true)
    val sectionsForClass = groupedByClass[activeClassDisplay].orEmpty()
    val allDistinctSections = remember(availableClasses) {
        availableClasses.map { it.section.ifBlank { it.name.substringAfter("Section", "A").trim() } }
            .filter { it.isNotBlank() }
            .distinct()
    }

    var classMenuExpanded by remember { mutableStateOf(false) }
    var sectionMenuExpanded by remember { mutableStateOf(false) }
    val activeRole by DiscussionRepository.currentRole.collectAsState()

    Column(modifier = modifier) {
        if (!label.isNullOrBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = GenesisColors.TextSecondary
                )
                if (!badgeText.isNullOrBlank()) {
                    Surface(color = Color(0xFFF59E0B), shape = RoundedCornerShape(999.dp)) {
                        Text(
                            text = badgeText,
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        // Clean 2-Dropdown Row: Dropdown 1 = Class, Dropdown 2 = Section
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Dropdown 1: Class
            Box(modifier = Modifier.weight(1.25f)) {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { classMenuExpanded = true }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.School,
                            contentDescription = null,
                            tint = Color(0xFF1E3A8A),
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Class", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = GenesisColors.TextSecondary)
                            Text(
                                text = activeClassDisplay,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = if (isAllClassesSelected) GenesisColors.Primary else GenesisColors.TextPrimary,
                                maxLines = 1
                            )
                        }
                        Icon(
                            imageVector = if (classMenuExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = "Select Class",
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = classMenuExpanded,
                    onDismissRequest = { classMenuExpanded = false },
                    modifier = Modifier.background(Color.White)
                ) {
                    Text(
                        text = "SELECT CLASS",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = GenesisColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                    HorizontalDivider(color = GenesisColors.Border, thickness = 0.5.dp)
                    if (allowAllOptions) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = ALL_CLASSES_OPTION,
                                    fontWeight = if (isAllClassesSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isAllClassesSelected) GenesisColors.Primary else GenesisColors.TextPrimary,
                                    fontSize = 14.sp
                                )
                            },
                            trailingIcon = if (isAllClassesSelected) {
                                { Icon(Icons.Default.Check, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(16.dp)) }
                            } else null,
                            onClick = {
                                classMenuExpanded = false
                                onFilterChanged?.invoke(ALL_CLASSES_OPTION, ALL_SECTIONS_OPTION, null)
                            }
                        )
                        HorizontalDivider(color = GenesisColors.Border, thickness = 0.5.dp)
                    }
                    groupedByClass.keys.forEach { clsName ->
                        val isSel = !isAllClassesSelected && clsName.equals(activeClassDisplay, ignoreCase = true)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = clsName,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) GenesisColors.Primary else GenesisColors.TextPrimary,
                                    fontSize = 14.sp
                                )
                            },
                            trailingIcon = if (isSel) {
                                { Icon(Icons.Default.Check, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(16.dp)) }
                            } else null,
                            onClick = {
                                classMenuExpanded = false
                                val list = groupedByClass[clsName].orEmpty()
                                if (allowAllOptions && isAllSectionsSelected) {
                                    val first = list.firstOrNull()
                                    if (first != null) onClassSelected(first)
                                    onFilterChanged?.invoke(clsName, ALL_SECTIONS_OPTION, first)
                                } else {
                                    val match = list.find { it.section.equals(activeSectionRaw, ignoreCase = true) } ?: list.firstOrNull()
                                    val resolvedSec = match?.section?.ifBlank { match.name.substringAfter("Section", "A").trim() } ?: ALL_SECTIONS_OPTION
                                    if (match != null) onClassSelected(match)
                                    onFilterChanged?.invoke(clsName, resolvedSec, match)
                                }
                            }
                        )
                    }
                }
            }

            // Dropdown 2: Section
            Box(modifier = Modifier.weight(1f)) {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { sectionMenuExpanded = true }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Groups,
                            contentDescription = null,
                            tint = Color(0xFF1E3A8A),
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Section", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = GenesisColors.TextSecondary)
                            Text(
                                text = if (isAllSectionsSelected) ALL_SECTIONS_OPTION else "Sec $activeSectionRaw",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = if (isAllSectionsSelected) GenesisColors.Primary else GenesisColors.TextPrimary,
                                maxLines = 1
                            )
                        }
                        Icon(
                            imageVector = if (sectionMenuExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = "Select Section",
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = sectionMenuExpanded,
                    onDismissRequest = { sectionMenuExpanded = false },
                    modifier = Modifier.background(Color.White)
                ) {
                    Text(
                        text = "SELECT SECTION",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = GenesisColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                    HorizontalDivider(color = GenesisColors.Border, thickness = 0.5.dp)
                    if (allowAllOptions) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = ALL_SECTIONS_OPTION,
                                    fontWeight = if (isAllSectionsSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isAllSectionsSelected) GenesisColors.Teal else GenesisColors.TextPrimary,
                                    fontSize = 14.sp
                                )
                            },
                            trailingIcon = if (isAllSectionsSelected) {
                                { Icon(Icons.Default.Check, contentDescription = null, tint = GenesisColors.Teal, modifier = Modifier.size(16.dp)) }
                            } else null,
                            onClick = {
                                sectionMenuExpanded = false
                                onFilterChanged?.invoke(activeClassDisplay, ALL_SECTIONS_OPTION, null)
                            }
                        )
                        HorizontalDivider(color = GenesisColors.Border, thickness = 0.5.dp)
                    }
                    if (isAllClassesSelected) {
                        allDistinctSections.forEach { secLabel ->
                            val isSel = !isAllSectionsSelected && secLabel.equals(activeSectionRaw, ignoreCase = true)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Section $secLabel",
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSel) GenesisColors.Teal else GenesisColors.TextPrimary,
                                        fontSize = 14.sp
                                    )
                                },
                                trailingIcon = if (isSel) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = GenesisColors.Teal, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    sectionMenuExpanded = false
                                    onFilterChanged?.invoke(ALL_CLASSES_OPTION, secLabel, null)
                                }
                            )
                        }
                    } else {
                        sectionsForClass.forEach { sc ->
                            val secLabel = sc.section.ifBlank { sc.name.substringAfter("Section", "A").trim() }
                            val isSel = !isAllSectionsSelected && sc.id == selectedClass.id
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Section $secLabel",
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSel) GenesisColors.Teal else GenesisColors.TextPrimary,
                                            fontSize = 14.sp
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${sc.studentCount}",
                                            fontSize = 11.sp,
                                            color = GenesisColors.TextSecondary
                                        )
                                    }
                                },
                                trailingIcon = if (isSel) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = GenesisColors.Teal, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    sectionMenuExpanded = false
                                    onClassSelected(sc)
                                    onFilterChanged?.invoke(activeClassDisplay, secLabel, sc)
                                }
                            )
                        }
                    }
                }
            }
        }

        if (allowClassManagement) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (activeRole == com.schoolapp.android.data.AppRole.ADMIN) {
                    TextButton(
                        onClick = {
                            newClassNameInput = "Class 10"
                            newSectionInput = "A"
                            showCreateClassDialog = true
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New Class/Section", color = GenesisColors.Primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                TextButton(
                    onClick = {
                        newSubjectInput = ""
                        showManageSubjectsDialog = true
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Default.MenuBook, contentDescription = null, tint = GenesisColors.Teal, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Subjects", color = GenesisColors.Teal, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Pins a native Android Home Screen shortcut branded with the active school's downloaded logo
 * and official school name (Android 8+ ShortcutManagerCompat).
 */
fun pinSchoolHomeScreenShortcut(
    context: Context,
    school: com.schoolapp.android.data.SchoolBranding,
    scope: kotlinx.coroutines.CoroutineScope
) {
    if (!androidx.core.content.pm.ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
        Toast.makeText(
            context,
            "Your launcher does not support pinning Home Screen shortcuts.",
            Toast.LENGTH_LONG
        ).show()
        return
    }
    val schoolName = school.name.trim().ifBlank { "Campusly" }
    val isGenesis = school.schoolCode.trim().equals("GENESIS", ignoreCase = true)
    val shortLabel = if (isGenesis) "Genesis School" else schoolName.take(25)
    val shortcutId = "school_shortcut_${school.schoolCode.trim().lowercase().ifBlank { "campusly" }}"

    scope.launch(kotlinx.coroutines.Dispatchers.IO) {
        val logoBitmap: Bitmap? = if (school.logoUrl.isNotBlank()) {
            runCatching {
                val conn = java.net.URL(school.logoUrl).openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 5000
                conn.readTimeout = 5000
                conn.inputStream.use { stream ->
                    val raw = BitmapFactory.decodeStream(stream)
                    if (raw != null) Bitmap.createScaledBitmap(raw, 192, 192, true) else null
                }
            }.getOrNull()
        } else null

        val iconCompat = when {
            logoBitmap != null -> androidx.core.graphics.drawable.IconCompat.createWithBitmap(logoBitmap)
            isGenesis -> {
                val localBmp = BitmapFactory.decodeResource(context.resources, com.schoolapp.android.R.drawable.genesis_school_logo)
                if (localBmp != null) {
                    androidx.core.graphics.drawable.IconCompat.createWithBitmap(Bitmap.createScaledBitmap(localBmp, 192, 192, true))
                } else {
                    androidx.core.graphics.drawable.IconCompat.createWithResource(context, com.schoolapp.android.R.drawable.genesis_school_logo)
                }
            }
            else -> androidx.core.graphics.drawable.IconCompat.createWithResource(context, com.schoolapp.android.R.drawable.campusly_logo)
        }

        val launchIntent = Intent(context, com.schoolapp.android.MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("pinned_school_code", school.schoolCode)
        }

        val shortcutInfo = androidx.core.content.pm.ShortcutInfoCompat.Builder(context, shortcutId)
            .setShortLabel(shortLabel)
            .setLongLabel(schoolName)
            .setIcon(iconCompat)
            .setIntent(launchIntent)
            .build()

        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            val requested = androidx.core.content.pm.ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null)
            if (requested) {
                Toast.makeText(
                    context,
                    "Tap 'Add' to pin $schoolName to your Home Screen!",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                Toast.makeText(
                    context,
                    "Could not create Home Screen shortcut on this device.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}


