package `in`.campusone.app.ui.screens

import `in`.campusone.app.R
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

private class NoticePdfDocument(
    val file: File,
    val descriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    private val unavailableMessage: String,
    private val noPagesMessage: String
) : AutoCloseable {
    private val rendererLock = Any()
    @Volatile private var closed = false
    // Read once while the renderer is known to be open. UI recomposition must
    // never call PdfRenderer.pageCount after disposal.
    private val cachedPageCount = renderer.pageCount

    val pageCount: Int
        get() = cachedPageCount

    fun renderPage(index: Int): Pair<Bitmap, Int> = synchronized(rendererLock) {
        check(!closed) { unavailableMessage }
        val count = cachedPageCount
        if (count <= 0) throw IllegalStateException(noPagesMessage)
        val safeIndex = index.coerceIn(0, count - 1)
        val output = renderer.openPage(safeIndex).use { page ->
            // Render a little above screen resolution so zoomed text remains readable,
            // while keeping a hard bitmap-size ceiling to protect older devices.
            val scale = minOf(2.75f, 2800f / maxOf(page.width, page.height).toFloat())
            Bitmap.createBitmap(
                (page.width * scale).toInt().coerceAtLeast(1),
                (page.height * scale).toInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888
            ).also { bitmap ->
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
        }
        output to count
    }

    override fun close() {
        synchronized(rendererLock) {
            if (closed) return
            closed = true
            runCatching { renderer.close() }
            runCatching { descriptor.close() }
            runCatching { file.delete() }
        }
    }
}

@Composable
fun NoticePdfViewerDialog(
    bytes: ByteArray,
    title: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var document by remember(bytes) { mutableStateOf<NoticePdfDocument?>(null) }
    var pageIndex by rememberSaveable(bytes.size) { mutableIntStateOf(0) }
    // Never show the previous page under the new page number while rendering.
    var bitmap by remember(document, pageIndex) { mutableStateOf<Bitmap?>(null) }
    var pageError by remember(document, pageIndex) { mutableStateOf<String?>(null) }
    var error by remember(bytes) { mutableStateOf<String?>(null) }
    var loading by remember(bytes) { mutableStateOf(true) }
    val pageCount = document?.pageCount ?: 0
    var zoom by remember(bytes) { mutableFloatStateOf(1f) }
    var panOffset by remember(bytes) { mutableStateOf(Offset.Zero) }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: throw IllegalStateException("Unable to open the selected destination")
            }
        }
    }

    LaunchedEffect(bytes) {
        loading = true
        error = null
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest(bytes)
                    .take(8)
                    .joinToString("") { "%02x".format(it) }
                val file = File(context.cacheDir, "notice_$digest.pdf")
                file.writeBytes(bytes)
                val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                NoticePdfDocument(
                    file,
                    descriptor,
                    PdfRenderer(descriptor),
                    context.getString(R.string.pdf_error_unavailable),
                    context.getString(R.string.pdf_error_no_pages)
                )
            }
        }
        val current = opened.getOrNull()
        if (current != null) {
            pageIndex = pageIndex.coerceIn(0, (current.pageCount - 1).coerceAtLeast(0))
        } else {
            error = context.getString(R.string.pdf_error_unavailable)
        }
        document = current
        loading = false
    }

    // Capture the document instance for this effect. Reading the delegated
    // state inside onDispose would read the *new* document when the key changes,
    // causing the initial null-key effect to close the freshly opened renderer.
    val documentForDisposal = document
    DisposableEffect(documentForDisposal) {
        onDispose { documentForDisposal?.close() }
    }

    LaunchedEffect(bytes, pageIndex) {
        // A different page starts fitted to the available screen area.
        zoom = 1f
        panOffset = Offset.Zero
    }

    LaunchedEffect(document, pageIndex) {
        val current = document ?: return@LaunchedEffect
        if (current.pageCount == 0) return@LaunchedEffect
        val requestedPage = pageIndex
        val rendered = withContext(Dispatchers.IO) {
            runCatching { current.renderPage(requestedPage).first }
        }
        bitmap = rendered.getOrNull()
        if (rendered.isFailure) pageError = context.getString(R.string.pdf_error_unavailable)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.pdf_close))
                    }
                    Text(
                        text = title,
                        modifier = Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2
                    )
                    IconButton(onClick = { saveLauncher.launch(title.replace(Regex("[^A-Za-z0-9 _-]"), "_").take(70).trim().ifBlank { "HNBGU_notice" } + ".pdf") }) {
                        Icon(Icons.Default.Download, contentDescription = stringResource(R.string.pdf_download))
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    when {
                        loading || (pageCount > 0 && bitmap == null && pageError == null) -> CircularProgressIndicator()
                        error != null || pageError != null -> Text(
                            text = stringResource(R.string.pdf_open_error, (pageError ?: error).orEmpty()),
                            modifier = Modifier.padding(24.dp),
                            color = MaterialTheme.colorScheme.error
                        )
                        bitmap != null -> {
                            val pageBitmap = bitmap!!
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp)
                                    .clipToBounds()
                                    .pointerInput(pageIndex, pageBitmap) {
                                        detectTransformGestures { centroid, pan, zoomChange, _ ->
                                            val oldScale = zoom
                                            val newScale = (oldScale * zoomChange).coerceIn(1f, 5f)
                                            val appliedZoom = newScale / oldScale
                                            val center = Offset(size.width / 2f, size.height / 2f)
                                            val focusFromCenter = centroid - center
                                            val proposedOffset =
                                                (panOffset + focusFromCenter) * appliedZoom -
                                                    focusFromCenter + pan

                                            // Clamp panning to the actual fitted page bounds, not
                                            // the blank letterbox area around portrait/landscape PDFs.
                                            val pageAspect = pageBitmap.width.toFloat() / pageBitmap.height.toFloat()
                                            val viewportAspect = size.width.toFloat() / size.height.toFloat()
                                            val fittedWidth = if (pageAspect > viewportAspect) {
                                                size.width.toFloat()
                                            } else {
                                                size.height.toFloat() * pageAspect
                                            }
                                            val fittedHeight = if (pageAspect > viewportAspect) {
                                                size.width.toFloat() / pageAspect
                                            } else {
                                                size.height.toFloat()
                                            }
                                            val maxX = ((fittedWidth * newScale - size.width) / 2f).coerceAtLeast(0f)
                                            val maxY = ((fittedHeight * newScale - size.height) / 2f).coerceAtLeast(0f)

                                            zoom = newScale
                                            panOffset = if (newScale <= 1.001f) {
                                                Offset.Zero
                                            } else {
                                                Offset(
                                                    x = proposedOffset.x.coerceIn(-maxX, maxX),
                                                    y = proposedOffset.y.coerceIn(-maxY, maxY)
                                                )
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = pageBitmap.asImageBitmap(),
                                    contentDescription = stringResource(R.string.pdf_page_content_description, pageIndex + 1),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            scaleX = zoom
                                            scaleY = zoom
                                            translationX = panOffset.x
                                            translationY = panOffset.y
                                            transformOrigin = TransformOrigin.Center
                                        },
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                        else -> Text(stringResource(R.string.pdf_no_pages))
                    }
                }

                if (pageCount > 0) {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                        val narrowControls = maxWidth < 560.dp || LocalDensity.current.fontScale >= 1.25f
                        val currentPageDescription = stringResource(R.string.pdf_page_content_description, pageIndex + 1)
                        val pageStatus: @Composable () -> Unit = {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    stringResource(R.string.pdf_page_of, pageIndex + 1, pageCount),
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.semantics { stateDescription = currentPageDescription }
                                )
                                Text(
                                    stringResource(R.string.pdf_pinch_zoom, String.format(java.util.Locale.US, "%.1f", zoom)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        val pageControls: @Composable () -> Unit = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = if (narrowControls) Arrangement.SpaceEvenly else Arrangement.End,
                                modifier = if (narrowControls) Modifier.fillMaxWidth() else Modifier
                            ) {
                                androidx.compose.material3.TextButton(
                                    onClick = { zoom = 1f; panOffset = Offset.Zero },
                                    enabled = zoom > 1f
                                ) { Text(stringResource(R.string.pdf_fit)) }
                                IconButton(
                                    onClick = { pageIndex = (pageIndex - 1).coerceAtLeast(0) },
                                    enabled = pageIndex > 0
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.pdf_previous_page))
                                }
                                IconButton(
                                    onClick = { pageIndex = (pageIndex + 1).coerceAtMost(pageCount - 1) },
                                    enabled = pageIndex < pageCount - 1
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = stringResource(R.string.pdf_next_page))
                                }
                            }
                        }
                        if (narrowControls) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                pageStatus()
                                pageControls()
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                pageStatus()
                                pageControls()
                            }
                        }
                    }
                }
            }
        }
    }
}
