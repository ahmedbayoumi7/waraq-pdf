package app.waraq.pdf.ui.screens

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.waraq.pdf.R
import app.waraq.pdf.platform.AndroidActions
import app.waraq.pdf.platform.DocumentSession
import kotlinx.coroutines.launch
import uniffi.waraq_core.PageDimensions
import uniffi.waraq_core.SearchHit
import kotlin.math.abs
import kotlin.math.roundToInt

/** UI state for the real PDF reader screen. */
data class ReaderUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val needsPassword: Boolean = false,
    val wrongPassword: Boolean = false,
    val session: DocumentSession? = null,
)

private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 5f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    uiState: ReaderUiState,
    isTablet: Boolean,
    onOpenPdfClick: () -> Unit,
    onSubmitPassword: (String) -> Unit,
    onDismissPassword: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    if (uiState.needsPassword) {
        PasswordDialog(
            wrongPassword = uiState.wrongPassword,
            onSubmit = onSubmitPassword,
            onDismiss = onDismissPassword,
        )
    }

    val session = uiState.session
    if (uiState.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = stringResource(R.string.reader_loading))
            }
        }
        return
    }

    if (session == null) {
        EmptyReaderView(
            errorMessage = uiState.errorMessage,
            onOpenPdfClick = onOpenPdfClick,
        )
        return
    }

    val listState = rememberLazyListState()
    val currentPageIndex by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex.coerceIn(0, (session.pageCount - 1).coerceAtLeast(0))
        }
    }

    var zoom by remember { mutableFloatStateOf(MIN_ZOOM) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchHits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var showBookmarks by remember { mutableStateOf(false) }

    val renderScale by remember {
        derivedStateOf {
            when {
                zoom <= 1.25f -> 1.5f
                zoom <= 2.25f -> 2.0f
                else -> 2.75f
            }
        }
    }

    val copiedToast = stringResource(R.string.reader_text_copied)

    fun clampPan(rawX: Float, rawY: Float, currentZoom: Float, widthPx: Float, heightPx: Float): Pair<Float, Float> {
        if (currentZoom <= MIN_ZOOM + 0.01f) return 0f to 0f
        val maxX = ((currentZoom - 1f) * widthPx) / 2f
        val maxY = ((currentZoom - 1f) * heightPx) / 2f
        return rawX.coerceIn(-maxX, maxX) to rawY.coerceIn(-maxY, maxY)
    }

    fun resetZoom() {
        zoom = MIN_ZOOM
        panX = 0f
        panY = 0f
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Compact reader action bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(
                        R.string.reader_page_counter,
                        (currentPageIndex + 1).coerceAtLeast(1),
                        session.pageCount,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(start = 8.dp),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    IconButton(onClick = {
                        val next = (zoom - 0.5f).coerceIn(MIN_ZOOM, MAX_ZOOM)
                        zoom = next
                        if (next <= MIN_ZOOM + 0.01f) {
                            panX = 0f
                            panY = 0f
                        }
                    }) {
                        Icon(Icons.Rounded.ZoomOut, contentDescription = null)
                    }
                    Text(
                        text = stringResource(R.string.reader_zoom_label, (zoom * 100f).roundToInt()),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { resetZoom() }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                    IconButton(onClick = {
                        zoom = (zoom + 0.5f).coerceIn(MIN_ZOOM, MAX_ZOOM)
                    }) {
                        Icon(Icons.Rounded.ZoomIn, contentDescription = null)
                    }
                    IconButton(onClick = { showSearch = !showSearch }) {
                        Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.reader_search_hint))
                    }
                    IconButton(onClick = { showBookmarks = true }) {
                        Icon(Icons.Rounded.Bookmark, contentDescription = stringResource(R.string.reader_bookmarks))
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                val text = session.extractPageText(currentPageIndex)
                                if (AndroidActions.copyTextToClipboard(context, session.displayName, text)) {
                                    Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.reader_copy_text))
                    }
                    IconButton(
                        onClick = { AndroidActions.printPdfUri(context, session.uri, session.displayName) },
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = stringResource(R.string.reader_print))
                    }
                    IconButton(
                        onClick = { AndroidActions.sharePdfUri(context, session.uri, session.displayName) },
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.reader_share))
                    }
                }
            }
        }

        // Collapsible search panel
        if (showSearch) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.reader_search_hint)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    searchHits = session.search(searchQuery)
                                }
                            },
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { showSearch = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = null)
                        }
                    }

                    if (searchHits.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.reader_search_results, searchHits.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            searchHits.take(6).forEach { hit ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            resetZoom()
                                            scope.launch {
                                                listState.animateScrollToItem(hit.pageIndex.toInt())
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = hit.pageLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.width(36.dp),
                                    )
                                    Text(
                                        text = hit.snippet,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            HorizontalDivider()
        }

        // Main Reader Body: Optional Tablet Pages Sidebar + Free Zoom/Pan PDF Canvas
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (isTablet) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .width(120.dp)
                        .fillMaxHeight(),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Text(
                            text = stringResource(R.string.reader_pages_sidebar),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp),
                        )
                        HorizontalDivider()
                        LazyColumn(
                            contentPadding = PaddingValues(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(session.pages, key = { "thumb-${it.index.toInt()}" }) { page ->
                                val selected = page.index.toInt() == currentPageIndex
                                Surface(
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.background
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .clickable {
                                            resetZoom()
                                            scope.launch {
                                                listState.animateScrollToItem(page.index.toInt())
                                            }
                                        }
                                        .padding(vertical = 10.dp, horizontal = 8.dp),
                                ) {
                                    Text(
                                        text = page.label,
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clipToBounds()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
            ) {
                val density = LocalDensity.current
                val viewportWidthPx = with(density) { maxWidth.toPx() }
                val viewportHeightPx = with(density) { maxHeight.toPx() }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        // Double-tap anywhere to zoom straight into that point (or reset to 1x)
                        .pointerInput(viewportWidthPx, viewportHeightPx) {
                            detectTapGestures(
                                onDoubleTap = { tapOffset ->
                                    if (zoom > MIN_ZOOM + 0.1f) {
                                        resetZoom()
                                    } else {
                                        val targetZoom = 2.5f
                                        val centerX = viewportWidthPx / 2f
                                        val centerY = viewportHeightPx / 2f
                                        val rawPanX = (centerX - tapOffset.x) * (targetZoom - 1f)
                                        val rawPanY = (centerY - tapOffset.y) * (targetZoom - 1f)
                                        val (cx, cy) = clampPan(
                                            rawPanX,
                                            rawPanY,
                                            targetZoom,
                                            viewportWidthPx,
                                            viewportHeightPx,
                                        )
                                        zoom = targetZoom
                                        panX = cx
                                        panY = cy
                                    }
                                },
                            )
                        }
                        // Free 2-finger focal-point pinch zoom + 1-finger pan when zoomed in
                        .pointerInput(viewportWidthPx, viewportHeightPx) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var pastTouchSlop = false
                                val touchSlop = viewConfiguration.touchSlop
                                var zoomChangeAccum = 1f
                                var panXAccum = 0f
                                var panYAccum = 0f

                                do {
                                    val event = awaitPointerEvent()
                                    val activePointers = event.changes.count { it.pressed }
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()

                                    // Multi-touch pinch zoom OR 1-finger panning while zoomed in
                                    if (activePointers >= 2 || zoom > MIN_ZOOM + 0.01f) {
                                        if (!pastTouchSlop) {
                                            zoomChangeAccum *= zoomChange
                                            panXAccum += panChange.x
                                            panYAccum += panChange.y
                                            val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                            val zoomMotion = abs(1f - zoomChangeAccum) * centroidSize
                                            val panMotion = kotlin.math.hypot(panXAccum, panYAccum)
                                            if (zoomMotion > touchSlop || panMotion > touchSlop) {
                                                pastTouchSlop = true
                                            }
                                        }

                                        if (pastTouchSlop) {
                                            val oldZoom = zoom
                                            val newZoom = (oldZoom * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
                                            val zoomRatio = newZoom / oldZoom

                                            // Focal point relative to viewport center so zoom happens where fingers are
                                            val centroid = event.calculateCentroid(useCurrent = true)
                                            val centerX = viewportWidthPx / 2f
                                            val centerY = viewportHeightPx / 2f
                                            val focusX = centroid.x - centerX
                                            val focusY = centroid.y - centerY

                                            val rawNewPanX = if (activePointers >= 2) {
                                                (panX - focusX) * zoomRatio + focusX + panChange.x
                                            } else {
                                                panX + panChange.x
                                            }
                                            val rawNewPanY = if (activePointers >= 2) {
                                                (panY - focusY) * zoomRatio + focusY + panChange.y
                                            } else {
                                                panY + panChange.y
                                            }

                                            val (clampedX, clampedY) = clampPan(
                                                rawNewPanX,
                                                rawNewPanY,
                                                newZoom,
                                                viewportWidthPx,
                                                viewportHeightPx,
                                            )

                                            zoom = newZoom
                                            panX = clampedX
                                            panY = clampedY

                                            // Consume gesture so LazyColumn doesn't steal pinch/pan
                                            if (activePointers >= 2 || oldZoom > MIN_ZOOM + 0.01f) {
                                                event.changes.forEach { change ->
                                                    if (change.positionChanged()) {
                                                        change.consume()
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        },
                ) {
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = zoom <= MIN_ZOOM + 0.01f,
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                                translationX = panX
                                translationY = panY
                            },
                    ) {
                        items(session.pages, key = { it.index.toInt() }) { page ->
                            PdfPageCard(
                                session = session,
                                page = page,
                                renderScale = renderScale,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showBookmarks) {
        ModalBottomSheet(onDismissRequest = { showBookmarks = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(
                    text = stringResource(R.string.reader_bookmarks),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (session.bookmarks.isEmpty()) {
                    Text(
                        text = stringResource(R.string.reader_no_bookmarks),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 24.dp),
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = 28.dp),
                    ) {
                        items(session.bookmarks) { bm ->
                            val indent = (bm.depth.toInt().coerceAtMost(5) * 14).dp
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = bm.pageIndex != null) {
                                        bm.pageIndex?.let { idx ->
                                            showBookmarks = false
                                            resetZoom()
                                            scope.launch {
                                                listState.animateScrollToItem(idx.toInt())
                                            }
                                        }
                                    }
                                    .padding(start = indent, top = 8.dp, bottom = 8.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = bm.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                bm.pageIndex?.let { idx ->
                                    Text(
                                        text = "${idx.toInt() + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPageCard(
    session: DocumentSession,
    page: PageDimensions,
    renderScale: Float,
) {
    val pageIdx = page.index.toInt()
    val aspect = (page.widthPt / page.heightPt.coerceAtLeast(1f)).coerceIn(0.4f, 2.5f)
    var bitmap by remember(session, pageIdx) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(session, pageIdx, renderScale) {
        bitmap = session.renderPageBitmap(
            pageIndex = pageIdx,
            scale = renderScale,
            preview = false,
        )
    }

    Surface(
        color = Color.White,
        shadowElevation = 3.dp,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect),
    ) {
        val currentBitmap = bitmap
        if (currentBitmap != null && !currentBitmap.isRecycled) {
            Image(
                bitmap = currentBitmap.asImageBitmap(),
                contentDescription = page.label,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun EmptyReaderView(
    errorMessage: String?,
    onOpenPdfClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.reader_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (errorMessage != null) {
                "${stringResource(R.string.reader_error_prefix)} $errorMessage"
            } else {
                stringResource(R.string.reader_empty)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (errorMessage != null) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(onClick = onOpenPdfClick) {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.action_open_pdf))
        }
    }
}

@Composable
private fun PasswordDialog(
    wrongPassword: Boolean,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reader_password_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    placeholder = { Text(stringResource(R.string.reader_password_hint)) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                )
                if (wrongPassword) {
                    Text(
                        text = stringResource(R.string.reader_password_wrong),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSubmit(password) }) {
                Text(stringResource(R.string.reader_unlock))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.reader_cancel))
            }
        },
    )
}
