package com.joe.yiayiasays.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joe.yiayiasays.mt.MarianTranslator
import com.joe.yiayiasays.mt.MtDirection
import dev.ffmpegkit.tesseract.TesseractOCR
import dev.ffmpegkit.tesseract.TesseractWord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** True if the text contains Greek script (Greek & Coptic / Greek Extended blocks). */
private fun containsGreek(text: String): Boolean =
    text.any { ch ->
        val cp = ch.code
        cp in 0x370..0x3FF || cp in 0x1F00..0x1FFF
    }

/** One recognized visual line: its merged bounding box + reading-order text. */
private data class OcrLine(val rect: Rect, val text: String)

/**
 * Fitted overlay layout for one translated line (all values in screen px):
 * an opaque panel covering the original text, plus the translation wrapped
 * and font-shrunk to fit inside it.
 */
private data class OverlayItem(
    val panelLeft: Float,
    val panelTop: Float,
    val panelW: Float,
    val panelH: Float,
    val textLeft: Float,
    val baseline0: Float,
    val lineHeightPx: Float,
    val fontSizePx: Float,
    val textLines: List<String>,
)

/**
 * Debug-hook sample asset (assets/debug_ocr_sample.png) + its canned OCR
 * result; the rects are the measured tight glyph boxes of the drawn lines.
 * Only used when launched with --ez debug_photo_ocr true (see DebugOcrHook).
 */
private const val DEBUG_SAMPLE_ASSET = "debug_ocr_sample.png"

private val DEBUG_SAMPLE_LINES = listOf(
    OcrLine(Rect(58, 109, 653, 173), "Γεια σου! Πώς είσαι;"),
    OcrLine(Rect(58, 345, 638, 399), "Ένας καφές, παρακαλώ."),
)

private val DEBUG_SAMPLE_TEXT = "Γεια σου! Πώς είσαι;\nΈνας καφές, παρακαλώ."

/**
 * Photo text translation: pick a picture from the gallery, read it with
 * on-device Tesseract OCR ("ell+eng" — no Google ML Kit, no camera, no
 * storage permissions; the system photo picker grants URI access), and
 * translate it with the on-device Opus-MT models IN THE DIRECTION SELECTED
 * ON THE TRANSLATE SCREEN (passed in as [direction]; no script detection).
 * Each recognized line is translated on its own and drawn IN PLACE over the
 * photo: an opaque panel covers the original text and carries the translation,
 * font-shrunk/wrapped to fit the line's box. The "Original" chip shows the
 * photo with highlight boxes instead; "Use text" hands the shown text back to
 * the Translate screen (handing back a translation flips the direction,
 * handing back the recognized original re-translates in the current one).
 *
 * The Tesseract AAR bundles arm64-v8a native libs ONLY, so on other ABIs (e.g.
 * the x86_64 emulator) the engine cannot load — we detect that up front and
 * show a friendly notice instead of crashing with UnsatisfiedLinkError. To
 * exercise the overlay pipeline on such devices, launch with the
 * debug_photo_ocr intent extra (see DebugOcrHook).
 */
@Composable
fun PhotoTranslateScreen(
    imageUri: Uri,
    translator: MarianTranslator,
    direction: MtDirection,
    onPickAnother: () -> Unit,
    onUseText: (text: String, showingTranslation: Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current

    // ----- Tesseract engine (Greek + English) -----
    val isArm64 = remember { Build.SUPPORTED_ABIS.any { it == "arm64-v8a" } }
    val tess = remember { TesseractOCR() }
    var engineReady by remember { mutableStateOf(false) }
    var engineError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (DebugOcrHook.enabled) return@LaunchedEffect // canned OCR: engine unused
        if (!isArm64) {
            engineError = "Photo OCR needs an ARM64 device — this device is " +
                Build.SUPPORTED_ABIS.joinToString()
            return@LaunchedEffect
        }
        // ell.traineddata ships in the app's assets/tessdata (merged with the
        // AAR's eng.traineddata); the library extracts both on initialize().
        runCatching { tess.initialize(context, "ell+eng") }
            .onSuccess { engineReady = true }
            .onFailure {
                // Fallback: Greek-only, in case the combined language string trips the engine.
                runCatching { tess.initialize(context, "ell") }
                    .onSuccess { engineReady = true }
                    .onFailure { e ->
                        engineError = if (e.hasNativeLoadFailure()) {
                            // arm64 reported in SUPPORTED_ABIS but the natives can't
                            // actually load (e.g. an ARM-translation emulator without
                            // translation enabled): tell the user the real reason.
                            "OCR engine not compatible with this device — 64-bit ARM (arm64) required."
                        } else {
                            "OCR engine failed to start: ${e.javaClass.name}: ${e.message ?: "(no message)"}"
                        }
                    }
            }
    }
    DisposableEffect(Unit) {
        onDispose {
            // Best-effort native cleanup; ignore any release error.
            try {
                tess.release()
            } catch (_: Exception) {
            }
        }
    }

    // ----- Per-photo pipeline state -----
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var ocrText by remember { mutableStateOf<String?>(null) }
    var ocrLines by remember { mutableStateOf<List<OcrLine>>(emptyList()) }
    var lineTranslations by remember { mutableStateOf<List<String?>>(emptyList()) }
    var busyMessage by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var translateError by remember { mutableStateOf<String?>(null) }
    var showOriginal by remember { mutableStateOf(false) }

    // Re-runs whenever a (new) photo is picked or the direction changes;
    // "Pick another" while this screen is open simply swaps imageUri.
    LaunchedEffect(imageUri, direction) {
        bitmap = null
        ocrText = null
        ocrLines = emptyList()
        lineTranslations = emptyList()
        translateError = null
        errorMsg = null
        showOriginal = false
        if (!isArm64 && !DebugOcrHook.enabled) return@LaunchedEffect // the notice card explains why

        // Decode (EXIF-rotated, longest side ≤ 2000 px) so display and OCR
        // share one pixel space — the bounding boxes line up with what's shown.
        busyMessage = "Opening photo…"
        val bmp = if (DebugOcrHook.enabled) {
            runCatching { decodeDebugSample(context) }
                .onFailure {
                    errorMsg = "Could not load the debug sample: ${it.message ?: it.javaClass.simpleName}"
                }
                .getOrNull()
        } else {
            runCatching { decodeScaledPhoto(context, imageUri, maxSide = 2000) }
                .onFailure {
                    errorMsg = "Could not open that photo: ${it.message ?: it.javaClass.simpleName}"
                }
                .getOrNull()
        }
        if (bmp == null) {
            busyMessage = null
            return@LaunchedEffect
        }
        bitmap = bmp

        if (DebugOcrHook.enabled) {
            // Canned OCR result (DebugOcrHook): exercises the overlay + MT
            // pipeline on devices without arm64 Tesseract natives. The real
            // translator still runs below, on the canned line texts.
            ocrText = DEBUG_SAMPLE_TEXT
            ocrLines = DEBUG_SAMPLE_LINES
            lineTranslations = List(DEBUG_SAMPLE_LINES.size) { null }
        } else {
            // The engine initializes asynchronously; wait for it (it's usually
            // ready by the time a photo is picked).
            while (!engineReady && engineError == null) delay(200)
            if (engineError != null || !engineReady) {
                busyMessage = null
                return@LaunchedEffect // the error card takes over
            }

            // OCR.
            busyMessage = "Reading text…"
            val result = runCatching { tess.recognize(bmp) }
                .onFailure {
                    errorMsg = "Reading failed: ${it.message ?: it.javaClass.simpleName}"
                    busyMessage = null
                }
                .getOrNull()
            if (result == null) return@LaunchedEffect
            if (result.text.isBlank()) {
                errorMsg = "No text found — try a closer, sharper photo in good light."
                busyMessage = null
                return@LaunchedEffect
            }
            ocrText = result.text
            val lines = withContext(Dispatchers.Default) { groupWordsIntoLines(result.words) }
            ocrLines = lines
            lineTranslations = List(lines.size) { null }
        }

        // Translate EACH recognized line in the direction selected on the
        // Translate screen (per-line so the translation can be drawn in place
        // over its own line). Results stream in line by line; lines whose
        // translation fails keep showing the highlight box + original text.
        busyMessage = "Translating…"
        withContext(Dispatchers.IO) {
            ocrLines.forEachIndexed { i, line ->
                val t = runCatching { translator.translate(line.text, direction, maxNew = 192) }
                    .getOrNull()?.trim().orEmpty()
                if (t.isNotBlank()) {
                    val updated = lineTranslations.toMutableList()
                    if (i < updated.size) updated[i] = t
                    lineTranslations = updated
                }
            }
        }
        busyMessage = null
        if (lineTranslations.all { it.isNullOrBlank() }) {
            translateError = "Translation failed — try again, or check the models in About."
        }
    }

    val hasTranslation = lineTranslations.any { !it.isNullOrBlank() }
    val showingTranslation = !showOriginal && hasTranslation
    // Text handed back via "Use text": the joined per-line translations while
    // showing the overlay, the recognized original while showing "Original".
    val textForUse = if (showingTranslation) {
        lineTranslations.filter { !it.isNullOrBlank() }.joinToString("\n")
    } else {
        ocrText.orEmpty()
    }

    val statusText = when {
        DebugOcrHook.enabled -> "Debug sample photo"
        !isArm64 -> "OCR not supported on this device"
        engineError != null -> "OCR engine not ready"
        busyMessage != null -> busyMessage.orEmpty()
        errorMsg != null -> "Couldn't read this photo"
        ocrText != null -> "Text recognized"
        else -> "Pick a photo with text"
    }

    // Gentle heads-up when the photo's script disagrees with the selected
    // direction: the translation still runs in the selected direction, but it
    // was probably meant for the other pair (the direction is picked on the
    // Translate screen, per Joe's v0.13.0 request).
    val looksGreek = ocrText?.let(::containsGreek)
    val directionNote = when {
        looksGreek == null -> null
        direction == MtDirection.EN_TO_EL && looksGreek ->
            "Heads-up: this photo looks like Greek text, but the selected direction is ${direction.label}."
        direction == MtDirection.EL_TO_EN && !looksGreek ->
            "Heads-up: this photo looks like English text, but the selected direction is ${direction.label}."
        else -> null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // ----- The picture + in-place translation overlay -----
        val bmp = bitmap
        if (bmp != null) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val boxW = constraints.maxWidth.toFloat()
                val boxH = constraints.maxHeight.toFloat()
                // ContentScale.Fit centers the image; replicate that mapping so
                // the OCR rectangles (bitmap pixels) land on the drawn pixels.
                val scale = minOf(boxW / bmp.width, boxH / bmp.height)
                val offX = (boxW - bmp.width * scale) / 2f
                val offY = (boxH - bmp.height * scale) / 2f
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Selected photo",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
                if (ocrLines.isNotEmpty()) {
                    val fill = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                    val border = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
                    // Fully opaque: a slightly translucent panel let the
                    // original text ghost through (emulator check, v0.13.0).
                    val panelColor = MaterialTheme.colorScheme.surface
                    val textColor = MaterialTheme.colorScheme.onSurface
                    val padPx = with(LocalDensity.current) { 5.dp.toPx() }
                    val minFontPx = with(LocalDensity.current) { 10.dp.toPx() }
                    val cornerPx = with(LocalDensity.current) { 6.dp.toPx() }
                    // Fitted overlay layout (panel + wrapped translation per
                    // line), rebuilt as translations stream in.
                    val overlayItems = remember(
                        ocrLines, lineTranslations, showOriginal, scale, offX, offY,
                    ) {
                        if (showOriginal) emptyList()
                        else buildOverlayItems(
                            ocrLines, lineTranslations, scale, offX, offY, padPx, minFontPx,
                        )
                    }
                    Canvas(Modifier.fillMaxSize()) {
                        // Highlight boxes for every line WITHOUT an overlay
                        // panel yet (original mode, or translation pending).
                        ocrLines.forEachIndexed { i, line ->
                            val covered = !showOriginal && !lineTranslations.getOrNull(i).isNullOrBlank()
                            if (!covered) {
                                val left = offX + line.rect.left * scale
                                val top = offY + line.rect.top * scale
                                val size = Size(line.rect.width() * scale, line.rect.height() * scale)
                                drawRect(color = fill, topLeft = Offset(left, top), size = size)
                                drawRect(
                                    color = border,
                                    topLeft = Offset(left, top),
                                    size = size,
                                    style = Stroke(width = 2.dp.toPx()),
                                )
                            }
                        }
                        // Translation panels: cover the original text, carry
                        // the fitted translation in place of it.
                        overlayItems.forEach { item ->
                            drawRoundRect(
                                color = panelColor,
                                topLeft = Offset(item.panelLeft, item.panelTop),
                                size = Size(item.panelW, item.panelH),
                                cornerRadius = CornerRadius(cornerPx),
                            )
                            drawIntoCanvas { canvas ->
                                val tp = android.graphics.Paint().apply {
                                    isAntiAlias = true
                                    color = textColor.toArgb()
                                    textSize = item.fontSizePx
                                    typeface = android.graphics.Typeface.DEFAULT
                                }
                                item.textLines.forEachIndexed { li, tl ->
                                    canvas.nativeCanvas.drawText(
                                        tl,
                                        item.textLeft,
                                        item.baseline0 + li * item.lineHeightPx,
                                        tp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Busy spinner (decode / OCR) over whatever is shown. Translation runs
        // with the photo visible (lines stream in), so it doesn't cover it.
        if (busyMessage != null && ocrText == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x55000000)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Color.White)
            }
        }

        // Top bar: close + status + pick-another
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(Color(0x66000000))
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close photo", tint = Color.White)
            }
            Text(
                statusText,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onPickAnother) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Pick another photo", tint = Color.White)
            }
        }

        // Error / unsupported card (nothing recognized yet).
        val message = engineError ?: errorMsg
        if (message != null && ocrText == null) {
            Card(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(message, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onClose) { Text("Close") }
                        if (isArm64 && engineError == null) {
                            OutlinedButton(onClick = onPickAnother) { Text("Pick another") }
                        }
                    }
                }
            }
        }

        // ----- Bottom bar: overlay/original toggle + hand-back -----
        if (ocrText != null) {
            Card(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                ),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = showingTranslation,
                            enabled = hasTranslation,
                            onClick = { showOriginal = false },
                            label = { Text(direction.targetLabel) },
                        )
                        FilterChip(
                            selected = showOriginal,
                            onClick = { showOriginal = true },
                            label = { Text("Original") },
                        )
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = { onUseText(textForUse, showingTranslation) },
                            enabled = textForUse.isNotBlank(),
                        ) { Text("Use text") }
                    }
                    if (directionNote != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            directionNote.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (translateError != null && !hasTranslation) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            translateError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Cluster recognized words into visual lines (vertical overlap + horizontal
 * proximity) so each line becomes ONE overlay unit: a merged bounding box
 * plus the line's words joined in reading order (left → right). Runs off the
 * main thread (quadratic in the word count).
 */
private fun groupWordsIntoLines(words: List<TesseractWord>): List<OcrLine> {
    val usable = words.filter { it.text.isNotBlank() && !it.boundingBox.isEmpty }
    if (usable.isEmpty()) return emptyList()
    val n = usable.size
    val parent = IntArray(n) { it }
    fun find(x: Int): Int {
        var r = x
        while (parent[r] != r) {
            parent[r] = parent[parent[r]]
            r = parent[r]
        }
        return r
    }
    for (i in 0 until n) {
        val a = usable[i].boundingBox
        for (j in i + 1 until n) {
            val b = usable[j].boundingBox
            val vOverlap = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
            val minH = minOf(a.height(), b.height())
            if (minH <= 0 || vOverlap <= minH / 2) continue // different rows
            // Same row, but only merge nearby words (keeps menu columns apart).
            val hGap = maxOf(a.left, b.left) - minOf(a.right, b.right)
            if (hGap <= maxOf(a.height(), b.height()) * 3) {
                val ra = find(i)
                val rb = find(j)
                if (ra != rb) parent[rb] = ra
            }
        }
    }
    val clusters = HashMap<Int, MutableList<TesseractWord>>()
    for (i in 0 until n) {
        clusters.getOrPut(find(i)) { mutableListOf() }.add(usable[i])
    }
    return clusters.values.map { ws ->
        val rect = Rect().apply { ws.forEach { w -> union(w.boundingBox) } }
        val text = ws.sortedBy { it.boundingBox.left }.joinToString(" ") { it.text.trim() }
        OcrLine(rect, text)
    }.sortedBy { it.rect.top }
}

/**
 * Build the fitted overlay layout for every translated line: panel covering
 * the line box (plus padding), translation wrapped to the box width and
 * font-shrunk until it fits the box height (a single word spilling past the
 * width also shrinks; at the floor the panel may grow a little downward
 * rather than clip). Screen-space px throughout.
 */
private fun buildOverlayItems(
    lines: List<OcrLine>,
    translations: List<String?>,
    scale: Float,
    offX: Float,
    offY: Float,
    padPx: Float,
    minFontPx: Float,
): List<OverlayItem> {
    val paint = android.graphics.Paint().apply {
        isAntiAlias = true
        typeface = android.graphics.Typeface.DEFAULT
    }
    return lines.mapIndexedNotNull { i, line ->
        val t = translations.getOrNull(i)
        if (t.isNullOrBlank()) return@mapIndexedNotNull null
        val boxLeft = offX + line.rect.left * scale
        val boxTop = offY + line.rect.top * scale
        val boxW = line.rect.width() * scale
        val boxH = line.rect.height() * scale
        val maxTextW = (boxW - 2 * padPx).coerceAtLeast(1f)
        // Start near the original text size; shrink until the translation fits.
        var fontSize = (boxH * 0.72f).coerceAtLeast(minFontPx)
        var wrapped = listOf(t)
        var guard = 0
        while (guard++ < 12) {
            paint.textSize = fontSize
            wrapped = wrapToWidth(t, paint, maxTextW)
            val textH = wrapped.size * fontSize * 1.28f
            val widest = wrapped.maxOfOrNull { paint.measureText(it) } ?: 0f
            if ((textH <= boxH && widest <= maxTextW) || fontSize <= minFontPx) break
            fontSize = (fontSize * 0.85f).coerceAtLeast(minFontPx)
        }
        val lineHeight = fontSize * 1.28f
        val textH = wrapped.size * lineHeight
        val panelH = maxOf(boxH + 2 * padPx, textH + 2 * padPx)
        val textTop = boxTop - padPx + (panelH - textH) / 2f
        val baseline0 = textTop - paint.fontMetrics.ascent + (lineHeight - fontSize) / 2f
        OverlayItem(
            panelLeft = boxLeft - padPx,
            panelTop = boxTop - padPx,
            panelW = boxW + 2 * padPx,
            panelH = panelH,
            textLeft = boxLeft,
            baseline0 = baseline0,
            lineHeightPx = lineHeight,
            fontSizePx = fontSize,
            textLines = wrapped,
        )
    }
}

/** Greedy word wrap to [maxWidth] px (a single over-long word stays on its own line). */
private fun wrapToWidth(text: String, paint: android.graphics.Paint, maxWidth: Float): List<String> {
    val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    val out = mutableListOf<String>()
    var cur = words[0]
    for (w in words.drop(1)) {
        val candidate = "$cur $w"
        if (paint.measureText(candidate) <= maxWidth) cur = candidate
        else {
            out.add(cur)
            cur = w
        }
    }
    out.add(cur)
    return out
}

private fun openStream(context: Context, uri: Uri) =
    context.contentResolver.openInputStream(uri)
        ?: throw IllegalStateException("Could not open the selected photo")

/** Debug hook: decode the bundled sample PNG (no URI involved). */
private suspend fun decodeDebugSample(context: Context): Bitmap = withContext(Dispatchers.IO) {
    context.assets.open(DEBUG_SAMPLE_ASSET).use { stream ->
        BitmapFactory.decodeStream(stream)
            ?: throw IllegalStateException("debug sample failed to decode")
    }
}

/**
 * Decode a gallery URI with inSampleSize so the longest side is ≤ [maxSide] px,
 * applying EXIF orientation (gallery photos are often stored rotated). Falls
 * back to the platform ImageDecoder for formats BitmapFactory can't sniff
 * (some HEIC/HEIF exports); API 28+ == minSdk, so no version gate needed.
 */
private suspend fun decodeScaledPhoto(context: Context, uri: Uri, maxSide: Int): Bitmap =
    withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStream(context, uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        val sampled: Bitmap? = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            var sample = 1
            val largest = maxOf(bounds.outWidth, bounds.outHeight)
            while (largest / sample > maxSide) sample *= 2
            openStream(context, uri).use { stream ->
                BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        } else {
            null
        }
        val raw = sampled ?: runCatching {
            // Formats BitmapFactory can't sniff (HEIC & co). runCatching also
            // catches NoClassDefFoundError on devices lacking the decoder.
            ImageDecoder.decodeBitmap(
                ImageDecoder.createSource(context.contentResolver, uri)
            )
        }.getOrElse { throw IllegalStateException("unsupported image format") }

        val rotation = openStream(context, uri).use { stream ->
            val exif = ExifInterface(stream)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f // incl. TRANSPOSE/FLIP variants (rare from phones)
            }
        }
        var result = raw
        if (result.width > maxSide || result.height > maxSide) {
            val s = maxSide.toFloat() / maxOf(result.width, result.height)
            result = Bitmap.createScaledBitmap(
                result,
                (result.width * s).toInt().coerceAtLeast(1),
                (result.height * s).toInt().coerceAtLeast(1),
                true,
            )
        }
        if (rotation != 0f) {
            val matrix = Matrix().apply { postRotate(rotation) }
            val rotated = Bitmap.createBitmap(result, 0, 0, result.width, result.height, matrix, true)
            if (rotated !== result) result.recycle()
            result = rotated
        }
        result
    }

/**
 * True when this throwable (or anything in its cause chain) is a symptom of a
 * native library that could not be loaded: UnsatisfiedLinkError directly, or
 * the NoClassDefFoundError / ExceptionInInitializerError that ART throws when
 * a class's static initializer (here: System.loadLibrary) already failed.
 */
private fun Throwable.hasNativeLoadFailure(): Boolean {
    var t: Throwable? = this
    while (t != null) {
        if (t is UnsatisfiedLinkError || t is NoClassDefFoundError || t is ExceptionInInitializerError) {
            return true
        }
        t = t.cause
    }
    return false
}