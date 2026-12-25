package app.waraq.pdf.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.waraq.pdf.R
import app.waraq.pdf.platform.DocumentSession
import uniffi.waraq_core.PageDimensions

@Composable
fun OrganizeScreen(
    session: DocumentSession?,
    isTablet: Boolean,
    isBusy: Boolean,
    onOpenPdfClick: () -> Unit,
    onRotateSelected: (List<Int>) -> Unit,
    onDeleteSelected: (List<Int>) -> Unit,
    onMoveSelected: (List<Int>, Int) -> Unit,
    onInsertBlankPage: (Int) -> Unit,
    onExtractSelected: (List<Int>) -> Unit,
    onSaveAsClick: () -> Unit,
) {
    if (session == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesomeMosaic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(56.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.organize_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.organize_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = onOpenPdfClick) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.action_open_pdf))
            }
        }
        return
    }

    var selectedPages by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }
    val sortedSelected = selectedPages.sorted()
    val hasSelection = sortedSelected.isNotEmpty()
    val canDelete = hasSelection && sortedSelected.size < session.pageCount

    Column(modifier = Modifier.fillMaxSize()) {
        // Header + selection count
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = stringResource(R.string.organize_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = stringResource(R.string.organize_selected_count, selectedPages.size, session.pageCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = onSaveAsClick,
                enabled = !isBusy,
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.organize_save_as))
            }
        }

        // Page thumbnail grid
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (isTablet) 4 else 2),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(session.pages, key = { it.index.toInt() }) { page ->
                    val idx = page.index.toInt()
                    val isSelected = selectedPages.contains(idx)
                    OrganizePageTile(
                        session = session,
                        page = page,
                        selected = isSelected,
                        onClick = {
                            selectedPages = if (isSelected) selectedPages - idx else selectedPages + idx
                        },
                    )
                }
            }

            if (isBusy) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // Bottom Organize Action Bar (horizontally scrollable for small screens)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    enabled = hasSelection && !isBusy,
                    onClick = { onRotateSelected(sortedSelected) },
                ) {
                    Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.organize_rotate))
                }
                FilledTonalButton(
                    enabled = sortedSelected.size == 1 && sortedSelected.first() > 0 && !isBusy,
                    onClick = { onMoveSelected(sortedSelected, sortedSelected.first() - 1) },
                ) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.organize_move_prev))
                }
                FilledTonalButton(
                    enabled = sortedSelected.size == 1 && sortedSelected.first() < session.pageCount - 1 && !isBusy,
                    onClick = { onMoveSelected(sortedSelected, sortedSelected.first() + 1) },
                ) {
                    Icon(Icons.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.organize_move_next))
                }
                FilledTonalButton(
                    enabled = !isBusy,
                    onClick = {
                        val at = sortedSelected.firstOrNull()?.plus(1) ?: session.pageCount
                        onInsertBlankPage(at)
                    },
                ) {
                    Icon(Icons.Rounded.AddBox, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.organize_add_blank))
                }
                FilledTonalButton(
                    enabled = hasSelection && !isBusy,
                    onClick = { onExtractSelected(sortedSelected) },
                ) {
                    Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.organize_extract))
                }
                FilledTonalButton(
                    enabled = canDelete && !isBusy,
                    onClick = {
                        onDeleteSelected(sortedSelected)
                        selectedPages = emptySet()
                    },
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.organize_delete))
                }
            }
        }
    }
}

@Composable
private fun OrganizePageTile(
    session: DocumentSession,
    page: PageDimensions,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val pageIdx = page.index.toInt()
    val aspect = (page.widthPt / page.heightPt.coerceAtLeast(1f)).coerceIn(0.55f, 1.8f)
    var thumb by remember(session, pageIdx) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(session, pageIdx) {
        thumb = session.renderPageBitmap(pageIndex = pageIdx, scale = 0.45f, preview = true)
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspect),
                contentAlignment = Alignment.Center,
            ) {
                Surface(color = Color.White, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxSize()) {
                    val current = thumb
                    if (current != null && !current.isRecycled) {
                        Image(
                            bitmap = current.asImageBitmap(),
                            contentDescription = page.label,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        }
                    }
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = page.label, style = MaterialTheme.typography.labelLarge)
                if (page.rotation.toInt() != 0) {
                    Text(
                        text = "${page.rotation}°",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        }
    }
}
