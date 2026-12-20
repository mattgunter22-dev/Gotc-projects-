package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.domain.TextStatParser
import com.example.model.MainTroop
import com.example.model.ParsedStatDraft
import com.example.model.StatScreenshotArea
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max

private const val TAG = "ScreenshotScanner"
private const val MAX_IMAGE_EDGE_PX = 1600

/**
 * 100% On-Device GoT:C Screenshot Scanner powered by Google ML Kit Text Recognition.
 *
 * Runs locally on the phone with ZERO Firebase App Check dependency, ZERO API keys,
 * and ZERO cloud round-trips — works identically on Play Store builds, debug builds,
 * and sideloaded GitHub APKs across all alliance members' devices.
 *
 * Uses bounding-box horizontal row clustering to pair left-hand GoT:C stat labels
 * with their right-hand +XX.XXX% / +XX,XXX values and merges wrapped 2-line labels.
 */
class ScreenshotScannerService {

    private data class OcrFragment(
        val text: String,
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int
    ) {
        val centerY: Float get() = (top + bottom) / 2f
        val height: Float get() = (bottom - top).coerceAtLeast(1).toFloat()
    }

    private data class ReconstructedRow(
        val text: String,
        val top: Int,
        val bottom: Int,
        val centerY: Float,
        val avgHeight: Float
    )

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    /**
     * Scans 1..3 screenshots for a single dedicated stat area (Capacities, Attack, or Defense)
     * completely on-device using ML Kit OCR + spatial row reconstruction + strict area filtering.
     */
    suspend fun scanAreaScreenshots(
        context: Context,
        area: StatScreenshotArea,
        uris: List<Uri>,
        preferredTroop: MainTroop
    ): ParsedStatDraft = withContext(Dispatchers.IO) {
        val bitmaps = uris.take(3).mapNotNull { loadScaledBitmap(context, it) }
        if (bitmaps.isEmpty()) {
            throw IllegalArgumentException("Could not load selected ${area.shortLabel} screenshots.")
        }

        try {
            var combined = ParsedStatDraft()
            for (bitmap in bitmaps) {
                val visionText = recognizeTextOnDevice(bitmap)
                val rows = reconstructHorizontalRows(visionText)
                val bannerDraft = extractHeaderBannerDraft(rows, bitmap.height)
                val mergedLines = mergeWrappedStatRows(rows)
                val bodyText = mergedLines.joinToString("\n")
                Log.d(TAG, "Area ${area.name} OCR reconstructed ${mergedLines.size} rows")

                val parsedBody = TextStatParser.parse(
                    rawText = bodyText,
                    preferredTroop = preferredTroop,
                    area = area
                )
                combined = TextStatParser.mergeDrafts(combined, bannerDraft)
                combined = TextStatParser.mergeDrafts(combined, parsedBody)
            }

            val scoped = TextStatParser.filterForArea(area, combined)
            val count = TextStatParser.countPopulatedFields(scoped)
            if (count == 0) {
                throw IllegalStateException(
                    "No ${area.shortLabel} stats were detected in those screenshots. Make sure the GoT:C stat labels and numbers are clearly visible."
                )
            }
            scoped.copy(fieldsExtractedCount = count)
        } finally {
            bitmaps.forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    /**
     * Parses pasted text on-device without any cloud or App Check dependency.
     */
    suspend fun parseUnstructuredTextWithAi(
        rawText: String,
        preferredTroop: MainTroop
    ): ParsedStatDraft = withContext(Dispatchers.Default) {
        val parsed = TextStatParser.parse(rawText, preferredTroop = preferredTroop, area = null)
        if (parsed.fieldsExtractedCount == 0) {
            throw IllegalStateException(
                "Could not find GoT:C stat rows in the pasted text. Include labels like 'Defender Attack +23.78%' or 'March Size +132,358'."
            )
        }
        parsed
    }

    private suspend fun recognizeTextOnDevice(bitmap: Bitmap): Text =
        suspendCancellableCoroutine { cont ->
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(inputImage)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { error ->
                    if (cont.isActive) cont.resumeWithException(error)
                }
        }

    /**
     * Clusters ML Kit text lines that sit on the same horizontal band (left label + right value)
     * into clean single rows ordered top-to-bottom, left-to-right.
     */
    private fun reconstructHorizontalRows(visionText: Text): List<ReconstructedRow> {
        val fragments = mutableListOf<OcrFragment>()
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val box = line.boundingBox ?: continue
                val text = line.text.trim()
                if (text.isNotEmpty()) {
                    fragments += OcrFragment(
                        text = text,
                        left = box.left,
                        top = box.top,
                        right = box.right,
                        bottom = box.bottom
                    )
                }
            }
        }
        if (fragments.isEmpty()) return emptyList()

        val sorted = fragments.sortedWith(compareBy<OcrFragment> { it.centerY }.thenBy { it.left })
        val clusters = mutableListOf<MutableList<OcrFragment>>()

        for (frag in sorted) {
            var matchedCluster: MutableList<OcrFragment>? = null
            var bestDist = Float.MAX_VALUE
            for (cluster in clusters) {
                val avgY = cluster.map { it.centerY }.average().toFloat()
                val avgH = cluster.map { it.height }.average().toFloat()
                val tolerance = max(max(avgH, frag.height) * 0.65f, 14f)
                val dist = abs(frag.centerY - avgY)
                if (dist <= tolerance && dist < bestDist) {
                    bestDist = dist
                    matchedCluster = cluster
                }
            }
            if (matchedCluster != null) {
                matchedCluster.add(frag)
            } else {
                clusters.add(mutableListOf(frag))
            }
        }

        return clusters
            .map { cluster ->
                val ordered = cluster.sortedBy { it.left }
                val combinedText = ordered.joinToString(" ") { it.text }.trim()
                val top = ordered.minOf { it.top }
                val bottom = ordered.maxOf { it.bottom }
                val avgY = ordered.map { it.centerY }.average().toFloat()
                val avgH = ordered.map { it.height }.average().toFloat()
                ReconstructedRow(
                    text = combinedText,
                    top = top,
                    bottom = bottom,
                    centerY = avgY,
                    avgHeight = avgH
                )
            }
            .sortedBy { it.centerY }
    }

    /**
     * Merges wrapped 2-line and 3-line GoT:C stat labels into a single row regardless of
     * whether the right-hand +XX.XXX% value horizontally aligns with line 1, line 2, or line 3.
     *
     * Examples handled:
     * 1) Number on line 2:
     *    "Ranged Attack While Marching vs." / "Player at Seat of Power +6,069.733%"
     * 2) Number on line 1 + trailing continuation (common for "at Seat of Power"):
     *    "Ranged Attack vs. Player at +2,304.8%" / "Seat of Power"
     *    "Ranged Attack While Marching vs. Player +6,069.733%" / "at Seat of Power"
     * 3) 3-line wrap with number on line 2 or line 3:
     *    "Ranged Attack While" / "Marching vs. Player at +6,069.733%" / "Seat of Power"
     */
    private fun mergeWrappedStatRows(rows: List<ReconstructedRow>): List<String> {
        if (rows.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        var i = 0
        while (i < rows.size) {
            val current = rows[i]
            val currentHasNum = TextStatParser.extractLastNumber(current.text) != null
            var mergedText = current.text
            var lastRow = current
            var nextIdx = i + 1

            // Case A: Leading numberless label line(s) followed by the row carrying the value
            if (!currentHasNum && isLeadingLabelFragment(current.text)) {
                val next1 = rows.getOrNull(i + 1)
                if (next1 != null) {
                    val gap1 = (next1.top - current.bottom).toFloat()
                    val maxGap1 = max(current.avgHeight, next1.avgHeight) * 1.75f
                    val next1HasNum = TextStatParser.extractLastNumber(next1.text) != null
                    if (next1HasNum && gap1 in -12f..maxGap1) {
                        mergedText = "${current.text} ${next1.text}"
                        lastRow = next1
                        nextIdx = i + 2
                    } else if (!next1HasNum && gap1 in -12f..maxGap1 &&
                        !TextStatParser.isNewStatRowStart(next1.text, current.text)
                    ) {
                        val next2 = rows.getOrNull(i + 2)
                        if (next2 != null) {
                            val gap2 = (next2.top - next1.bottom).toFloat()
                            val maxGap2 = max(next1.avgHeight, next2.avgHeight) * 1.75f
                            val next2HasNum = TextStatParser.extractLastNumber(next2.text) != null
                            if (next2HasNum && gap2 in -12f..maxGap2) {
                                mergedText = "${current.text} ${next1.text} ${next2.text}"
                                lastRow = next2
                                nextIdx = i + 3
                            }
                        }
                    }
                }
            }

            // Case B: Merged/current row carries a number and is followed by 1..2 numberless
            // wrapped continuation lines (e.g. "Seat of Power", "at Seat of Power", "of Power").
            if (TextStatParser.extractLastNumber(mergedText) != null) {
                var absorbed = 0
                while (nextIdx < rows.size && absorbed < 2) {
                    val candidate = rows[nextIdx]
                    val gap = (candidate.top - lastRow.bottom).toFloat()
                    val maxGap = max(lastRow.avgHeight, candidate.avgHeight) * 1.75f
                    if (gap in -12f..maxGap &&
                        TextStatParser.isTrailingLabelContinuation(mergedText, candidate.text)
                    ) {
                        mergedText = TextStatParser.insertContinuationBeforeTrailingNumber(
                            mergedText,
                            candidate.text
                        )
                        lastRow = candidate
                        nextIdx++
                        absorbed++
                    } else {
                        break
                    }
                }
            }

            result += mergedText
            i = nextIdx
        }
        return result
    }

    private fun isLeadingLabelFragment(text: String): Boolean =
        text.any { it.isLetter() } && !text.contains("[") && text.length in 2..60

    /**
     * Inspects only the top header region of full GoT:C stat screenshots for
     * [TAG] PlayerName, Keep Level, and Total Account Power.
     */
    private fun extractHeaderBannerDraft(
        rows: List<ReconstructedRow>,
        imageHeight: Int
    ): ParsedStatDraft {
        // Cropped strips (like a 3-row Defender Attack/Def/HP crop) don't have a full profile banner
        if (imageHeight < 700 || rows.isEmpty()) return ParsedStatDraft()
        val bannerCutoffY = imageHeight * 0.22f
        val topRows = rows.filter { it.centerY <= bannerCutoffY }
        if (topRows.isEmpty()) return ParsedStatDraft()

        var tag: String? = null
        var name: String? = null
        var keepLevel: Int? = null
        var power: Long? = null

        val tagRegex = Regex("""\[([A-Za-z0-9]{2,10})]""")
        val bigIntRegex = Regex("""(?<!\.)\b(\d{1,3}(?:,\d{3}){2,})\b(?!%)""")
        val keepStandaloneRegex = Regex("""^\s*(\d{1,2})\s*$""")

        for (row in topRows) {
            val text = row.text
            if (tag == null) {
                tagRegex.find(text)?.let { m ->
                    tag = m.groupValues[1].uppercase().take(12)
                    val remainder = text.substring(m.range.last + 1)
                        .replace(bigIntRegex, "")
                        .trim()
                    if (name == null && remainder.length >= 2) {
                        name = remainder.take(60)
                    }
                }
            }
            if (power == null && !text.contains("%") && !text.lowercase().contains("march")) {
                bigIntRegex.find(text)?.let { m ->
                    val parsed = m.groupValues[1].replace(",", "").toLongOrNull()
                    if (parsed != null && parsed >= 100_000L) {
                        power = parsed
                    }
                }
            }
            if (keepLevel == null) {
                val keepMatch = Regex("""(?i)\b(?:keep|k)\s*(\d{1,2})\b""").find(text)
                    ?: keepStandaloneRegex.find(text)
                keepMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { lvl ->
                    if (lvl in 1..60) keepLevel = lvl
                }
            }
        }

        return ParsedStatDraft(
            playerName = name,
            allegianceTag = tag,
            keepLevel = keepLevel,
            accountPower = power
        )
    }

    private fun loadScaledBitmap(context: Context, uri: Uri): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        if (origW <= 0 || origH <= 0) return null

        var sampleSize = 1
        val maxEdge = max(origW, origH)
        while (maxEdge / (sampleSize * 2) >= MAX_IMAGE_EDGE_PX) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }
}
