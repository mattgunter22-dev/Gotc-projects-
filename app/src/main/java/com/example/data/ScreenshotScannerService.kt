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

    internal data class ReconstructedRow(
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
     * Merges wrapped GoT:C stat labels, including cases where the numeric value appears before a
     * final "Seat of Power" continuation line.
     */
    internal fun mergeWrappedStatRows(rows: List<ReconstructedRow>): List<String> {
        if (rows.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        var i = 0
        while (i < rows.size) {
            val current = rows[i]
            val currentHasNum = TextStatParser.extractLastNumber(current.text) != null
            val next = rows.getOrNull(i + 1)
            if (currentHasNum && next != null && TextStatParser.extractLastNumber(next.text) == null) {
                val gap = next.top - current.bottom
                val maxWrapGap = max(current.avgHeight, next.avgHeight) * 1.6f
                if (gap.toFloat() in -12f..maxWrapGap &&
                    isMarchingPlayerRowWithWrappedSop(current.text, next.text)
                ) {
                    result += "${current.text} ${next.text}"
                    i += 2
                    continue
                }
            }
            if (!currentHasNum && next != null) {
                val gap = next.top - current.bottom
                val maxWrapGap = max(current.avgHeight, next.avgHeight) * 1.6f
                val nextHasNum = TextStatParser.extractLastNumber(next.text) != null
                val currentLooksLikeLabel = current.text.any { it.isLetter() } &&
                    !current.text.contains("[") &&
                    current.text.length in 3..55
                if (currentLooksLikeLabel && nextHasNum && gap.toFloat() in -12f..maxWrapGap) {
                    result += "${current.text} ${next.text}"
                    i += 2
                    continue
                }
            }
            result += current.text
            i++
        }
        return result
    }

    private fun isMarchingPlayerRowWithWrappedSop(currentText: String, nextText: String): Boolean {
        val current = currentText.lowercase()
        val continuation = nextText.lowercase()
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim()
        val continuesAtSop = continuation in setOf(
            "seat of power",
            "seats of power",
            "a seat of power",
            "a seats of power"
        )
        val isMarchingPlayerStat = (current.contains("marcher") || current.contains("marching")) &&
            current.contains("player") &&
            current.contains(" at ") &&
            !current.contains("seat of power") &&
            !current.contains("seats of power") &&
            !Regex("""\bsop\b""").containsMatchIn(current)
        return isMarchingPlayerStat && continuesAtSop
    }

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
