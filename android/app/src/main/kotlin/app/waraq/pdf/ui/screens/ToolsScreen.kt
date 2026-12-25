package app.waraq.pdf.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.waraq.pdf.R
import app.waraq.pdf.platform.DocumentSession

@Composable
fun ToolsScreen(
    session: DocumentSession?,
    isBusy: Boolean,
    onCombinePdfsClick: () -> Unit,
    onSplitPdfClick: (Int) -> Unit,
    onImagesToPdfClick: () -> Unit,
    onTextToPdfSubmit: (title: String, text: String) -> Unit,
    onExportPagePngClick: () -> Unit,
    onExportTextClick: () -> Unit,
    onUpdateMetadataSubmit: (title: String, author: String, subject: String, keywords: String) -> Unit,
) {
    var showSplitDialog by remember { mutableStateOf(false) }
    var showTextToPdfDialog by remember { mutableStateOf(false) }
    var showMetadataDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.tools_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = stringResource(R.string.tools_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isBusy) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        ToolActionCard(
            icon = Icons.Rounded.Layers,
            title = stringResource(R.string.tool_combine),
            description = stringResource(R.string.tool_combine_desc),
            enabled = !isBusy,
            onClick = onCombinePdfsClick,
        )
        ToolActionCard(
            icon = Icons.Rounded.CallSplit,
            title = stringResource(R.string.tool_split),
            description = stringResource(R.string.tool_split_desc),
            enabled = session != null && !isBusy,
            onClick = { showSplitDialog = true },
        )
        ToolActionCard(
            icon = Icons.Rounded.Image,
            title = stringResource(R.string.tool_images_to_pdf),
            description = stringResource(R.string.tool_images_to_pdf_desc),
            enabled = !isBusy,
            onClick = onImagesToPdfClick,
        )
        ToolActionCard(
            icon = Icons.Rounded.TextSnippet,
            title = stringResource(R.string.tool_text_to_pdf),
            description = stringResource(R.string.tool_text_to_pdf_desc),
            enabled = !isBusy,
            onClick = { showTextToPdfDialog = true },
        )
        ToolActionCard(
            icon = Icons.Rounded.Image,
            title = stringResource(R.string.tool_render),
            description = stringResource(R.string.tool_render_desc),
            enabled = session != null && !isBusy,
            onClick = onExportPagePngClick,
        )
        ToolActionCard(
            icon = Icons.AutoMirrored.Rounded.Article,
            title = stringResource(R.string.tool_extract_text),
            description = stringResource(R.string.tool_extract_text_desc),
            enabled = session != null && !isBusy,
            onClick = onExportTextClick,
        )
        ToolActionCard(
            icon = Icons.Rounded.EditNote,
            title = stringResource(R.string.tool_metadata),
            description = stringResource(R.string.tool_metadata_desc),
            enabled = session != null && !isBusy,
            onClick = { showMetadataDialog = true },
        )
        ToolActionCard(
            icon = Icons.Rounded.Info,
            title = stringResource(R.string.tool_convert),
            description = stringResource(R.string.tool_convert_desc),
            enabled = false,
            onClick = {},
        )
    }

    if (showSplitDialog) {
        var pagesText by remember { mutableStateOf("1") }
        AlertDialog(
            onDismissRequest = { showSplitDialog = false },
            title = { Text(stringResource(R.string.tool_split)) },
            text = {
                OutlinedTextField(
                    value = pagesText,
                    onValueChange = { pagesText = it.filter { ch -> ch.isDigit() } },
                    label = { Text(stringResource(R.string.tool_split_every_label)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = {
                    val count = pagesText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    showSplitDialog = false
                    onSplitPdfClick(count)
                }) {
                    Text(stringResource(R.string.action_run))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSplitDialog = false }) {
                    Text(stringResource(R.string.reader_cancel))
                }
            },
        )
    }

    if (showTextToPdfDialog) {
        var title by remember { mutableStateOf("New Document") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTextToPdfDialog = false },
            title = { Text(stringResource(R.string.tool_text_to_pdf)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(stringResource(R.string.meta_title)) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text(stringResource(R.string.tool_text_body_label)) },
                        minLines = 4,
                        maxLines = 8,
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = body.isNotBlank(),
                    onClick = {
                        showTextToPdfDialog = false
                        onTextToPdfSubmit(title.ifBlank { "Waraq Document" }, body)
                    },
                ) {
                    Text(stringResource(R.string.action_create))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTextToPdfDialog = false }) {
                    Text(stringResource(R.string.reader_cancel))
                }
            },
        )
    }

    if (showMetadataDialog && session != null) {
        var title by remember { mutableStateOf(session.metadata.title.orEmpty()) }
        var author by remember { mutableStateOf(session.metadata.author.orEmpty()) }
        var subject by remember { mutableStateOf("") }
        var keywords by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showMetadataDialog = false },
            title = { Text(stringResource(R.string.tool_metadata)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(stringResource(R.string.meta_title)) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = author,
                        onValueChange = { author = it },
                        label = { Text(stringResource(R.string.meta_author)) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text(stringResource(R.string.meta_subject)) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = keywords,
                        onValueChange = { keywords = it },
                        label = { Text(stringResource(R.string.meta_keywords)) },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showMetadataDialog = false
                    onUpdateMetadataSubmit(title, author, subject, keywords)
                }) {
                    Text(stringResource(R.string.organize_save_as))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMetadataDialog = false }) {
                    Text(stringResource(R.string.reader_cancel))
                }
            },
        )
    }
}

@Composable
private fun ToolActionCard(
    icon: ImageVector,
    title: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (enabled) 1f else 0.58f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = MaterialTheme.shapes.medium,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(24.dp),
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
