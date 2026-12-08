package com.personalvault.app.feature.documents

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personalvault.app.R
import com.personalvault.app.app.theme.VaultTheme
import com.personalvault.app.core.designsystem.LiquidFilterChip
import com.personalvault.app.core.designsystem.LiquidGlassCard
import com.personalvault.app.core.designsystem.LiquidGlassIconButton
import com.personalvault.app.core.designsystem.LiquidGlassScaffold
import com.personalvault.app.core.designsystem.LiquidOutlinedPillButton
import com.personalvault.app.core.designsystem.LiquidPillButton
import com.personalvault.app.core.designsystem.LiquidStatusPill
import com.personalvault.app.core.designsystem.LiquidTextField
import com.personalvault.app.core.designsystem.LiquidTopBar
import com.personalvault.app.domain.model.DocumentPreviewType
import com.personalvault.app.domain.model.VaultDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun DocumentVaultScreen(
    viewModel: DocumentVaultViewModel,
    onBack: () -> Unit,
    onOpenCategories: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val glass = VaultTheme.glass
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val categoryNames = uiState.categories.associate { it.id to it.name }

    var deletingDocument by remember { mutableStateOf<VaultDocument?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.closePreview()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val metadata = resolveUriMetadata(context, uri)
            val stream = context.contentResolver.openInputStream(uri)
            if (stream != null) {
                viewModel.importDocument(
                    displayName = metadata.first,
                    mimeType = metadata.second,
                    categoryId = uiState.selectedCategoryId,
                    inputStream = stream
                )
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri == null) {
            viewModel.cancelPendingExport()
            return@rememberLauncherForActivityResult
        }
        val stream = context.contentResolver.openOutputStream(uri)
        if (stream != null) {
            viewModel.completeExportToStream(stream)
        } else {
            viewModel.cancelPendingExport()
        }
    }

    LaunchedEffect(uiState.pendingExportDocument) {
        val docToExport = uiState.pendingExportDocument
        if (docToExport != null) {
            exportLauncher.launch(docToExport.displayName)
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    LiquidGlassScaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LiquidTopBar(
                title = stringResource(R.string.documents_title),
                onBack = onBack,
                actions = {
                    LiquidGlassIconButton(
                        icon = Icons.Outlined.Category,
                        contentDescription = stringResource(R.string.documents_cd_categories),
                        onClick = onOpenCategories
                    )
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (!uiState.isBusy) {
                        importLauncher.launch(arrayOf("*/*"))
                    }
                },
                shape = CircleShape,
                containerColor = glass.accent,
                contentColor = Color.White
            ) {
                Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.documents_cd_import))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = stringResource(R.string.documents_encryption_notice),
                style = MaterialTheme.typography.bodySmall,
                color = glass.textSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))

            LiquidTextField(
                value = uiState.searchQuery,
                onValueChange = { viewModel.onSearchQueryChanged(it) },
                label = stringResource(R.string.documents_search_label),
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = glass.textSecondary) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.common_clear),
                                tint = glass.textSecondary
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (uiState.categories.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiquidFilterChip(
                        selected = uiState.selectedCategoryId == null,
                        label = stringResource(R.string.common_all),
                        onClick = { viewModel.onCategorySelected(null) }
                    )
                    uiState.categories.forEach { category ->
                        LiquidFilterChip(
                            selected = uiState.selectedCategoryId == category.id,
                            label = category.name,
                            onClick = { viewModel.onCategorySelected(category.id) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            uiState.errorMessage?.let { error ->
                Text(text = error, color = glass.coral, style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (uiState.isBusy) {
                CircularProgressIndicator(
                    color = glass.accent,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            when {
                uiState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = glass.accent)
                    }
                }
                uiState.documents.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LiquidGlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = if (uiState.searchQuery.isBlank() && uiState.selectedCategoryId == null) {
                                    stringResource(R.string.documents_empty_initial)
                                } else {
                                    stringResource(R.string.documents_empty_filtered)
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = glass.textSecondary
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(uiState.documents, key = { it.id }) { doc ->
                            DocumentCard(
                                document = doc,
                                categoryName = doc.categoryId?.let { categoryNames[it] },
                                onPreview = { viewModel.requestOpenPreview(doc) },
                                onExport = { viewModel.requestExport(doc) },
                                onDelete = { deletingDocument = doc }
                            )
                        }
                        item { Spacer(modifier = Modifier.height(80.dp)) }
                    }
                }
            }
        }
    }

    uiState.activePreview?.let { preview ->
        DocumentPreviewDialog(
            preview = preview,
            onDismiss = { viewModel.closePreview() },
            onExport = {
                viewModel.closePreview()
                viewModel.requestExport(preview.document)
            }
        )
    }

    deletingDocument?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingDocument = null },
            containerColor = glass.glassSurfaceBottom,
            titleContentColor = glass.textPrimary,
            textContentColor = glass.textSecondary,
            shape = RoundedCornerShape(16.dp),
            title = { Text(stringResource(R.string.documents_delete_title)) },
            text = {
                Text(stringResource(R.string.documents_delete_message, target.displayName))
            },
            confirmButton = {
                LiquidPillButton(
                    text = stringResource(R.string.common_delete),
                    onClick = {
                        deletingDocument = null
                        viewModel.deleteDocument(target.id)
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { deletingDocument = null }) {
                    Text(stringResource(R.string.common_cancel), color = glass.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun DocumentCard(
    document: VaultDocument,
    categoryName: String?,
    onPreview: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    val glass = VaultTheme.glass
    val icon = when (document.previewType) {
        DocumentPreviewType.PDF -> Icons.Outlined.PictureAsPdf
        DocumentPreviewType.IMAGE -> Icons.Outlined.Image
        DocumentPreviewType.PLAIN_TEXT -> Icons.Outlined.Description
        DocumentPreviewType.UNSUPPORTED -> Icons.Outlined.InsertDriveFile
    }

    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(glass.accent.copy(alpha = 0.20f))
                    .border(1.dp, glass.specularBorderTop.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = glass.textPrimary)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = document.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = glass.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiquidStatusPill(
                        text = "${formatSize(document.sizeBytes)} • ${document.previewType.displayLabel}",
                        color = glass.accent
                    )
                    if (categoryName != null) {
                        LiquidStatusPill(text = categoryName, color = glass.textSecondary)
                    }
                }
            }
            LiquidGlassIconButton(
                icon = Icons.Outlined.Delete,
                contentDescription = stringResource(R.string.documents_cd_delete),
                tint = glass.coral,
                onClick = onDelete
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            LiquidOutlinedPillButton(
                text = stringResource(R.string.documents_action_preview),
                icon = Icons.Outlined.Visibility,
                onClick = onPreview,
                modifier = Modifier.weight(1f)
            )
            LiquidOutlinedPillButton(
                text = stringResource(R.string.documents_action_export),
                icon = Icons.Outlined.Download,
                onClick = onExport,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DocumentPreviewDialog(
    preview: ActiveDocumentPreview,
    onDismiss: () -> Unit,
    onExport: () -> Unit
) {
    val glass = VaultTheme.glass
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = glass.glassSurfaceBottom,
        titleContentColor = glass.textPrimary,
        textContentColor = glass.textSecondary,
        shape = RoundedCornerShape(16.dp),
        title = { Text(preview.document.displayName) },
        text = {
            when (preview.document.previewType) {
                DocumentPreviewType.IMAGE -> ImagePreviewContent(preview.decryptedTempFile)
                DocumentPreviewType.PLAIN_TEXT -> PlainTextPreviewContent(preview.decryptedTempFile)
                DocumentPreviewType.PDF -> PdfPreviewContent(preview.decryptedTempFile)
                DocumentPreviewType.UNSUPPORTED -> Text(
                    text = stringResource(
                        R.string.documents_unsupported_preview,
                        preview.document.mimeType ?: stringResource(R.string.documents_unknown_mime)
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            LiquidPillButton(text = stringResource(R.string.common_close), onClick = onDismiss)
        },
        dismissButton = {
            if (preview.document.previewType == DocumentPreviewType.UNSUPPORTED) {
                TextButton(onClick = onExport) {
                    Text(stringResource(R.string.documents_action_export), color = glass.accent)
                }
            }
        }
    )
}

@Composable
private fun ImagePreviewContent(file: File) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = file) {
        value = withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > 1080 || bounds.outHeight / sampleSize > 1080) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }
    }

    val loaded = bitmap
    if (loaded == null) {
        Text(stringResource(R.string.documents_loading_image), style = MaterialTheme.typography.bodyMedium)
    } else {
        Image(
            bitmap = loaded.asImageBitmap(),
            contentDescription = stringResource(R.string.documents_cd_image_preview),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
        )
    }
}

@Composable
private fun PlainTextPreviewContent(file: File) {
    val content by produceState<String?>(initialValue = null, key1 = file) {
        value = withContext(Dispatchers.IO) {
            val maxChars = 64 * 1024
            file.bufferedReader(Charsets.UTF_8).use { reader ->
                val buf = CharArray(maxChars)
                val read = reader.read(buf)
                if (read <= 0) "" else String(buf, 0, read)
            }
        }
    }

    val text = content
    if (text == null) {
        Text(stringResource(R.string.documents_loading_text), style = MaterialTheme.typography.bodyMedium)
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
            )
        }
    }
}

@Composable
private fun PdfPreviewContent(file: File) {
    var pageIndex by remember(file) { mutableIntStateOf(0) }
    var pageCount by remember(file) { mutableIntStateOf(0) }

    val pageBitmap by produceState<Bitmap?>(initialValue = null, key1 = file, key2 = pageIndex) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        pageCount = renderer.pageCount
                        if (renderer.pageCount == 0) return@use null
                        val clamped = pageIndex.coerceIn(0, renderer.pageCount - 1)
                        renderer.openPage(clamped).use { page ->
                            val bmp = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bmp
                        }
                    }
                }
            }.getOrNull()
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        val bmp = pageBitmap
        if (bmp == null) {
            Text(stringResource(R.string.documents_pdf_render_error), style = MaterialTheme.typography.bodyMedium)
        } else {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = stringResource(R.string.documents_cd_pdf_page, pageIndex + 1),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
            )
            if (pageCount > 1) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(enabled = pageIndex > 0, onClick = { pageIndex-- }) {
                        Text(stringResource(R.string.documents_pdf_previous))
                    }
                    Text(
                        stringResource(R.string.documents_pdf_page_indicator, pageIndex + 1, pageCount),
                        style = MaterialTheme.typography.labelMedium
                    )
                    TextButton(enabled = pageIndex < pageCount - 1, onClick = { pageIndex++ }) {
                        Text(stringResource(R.string.documents_pdf_next))
                    }
                }
            }
        }
    }
}

private fun resolveUriMetadata(context: Context, uri: Uri): Pair<String, String?> {
    val mimeType = context.contentResolver.getType(uri)
    var displayName: String? = null
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) {
                displayName = cursor.getString(idx)
            }
        }
    }
    return (displayName ?: context.getString(R.string.documents_default_name)) to mimeType
}

private fun formatSize(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> "${bytes / (1024L * 1024L)} MB"
}
