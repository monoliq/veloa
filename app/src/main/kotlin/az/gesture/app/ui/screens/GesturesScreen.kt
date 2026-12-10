package az.gesture.app.ui.screens

import android.gesture.GestureOverlayView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import az.gesture.app.R
import az.gesture.app.data.Repo
import az.gesture.app.data.Shortcut
import az.gesture.app.service.GestureAccessibilityService
import az.gesture.app.ui.components.ScrollSafeGestureOverlayView
import az.gesture.app.ui.components.formatActionLabel
import kotlin.math.roundToInt

private enum class GestureSortMode {
    DEFAULT,
    MOST_USED,
    ALPHABETICAL
}

@Composable
fun GesturesScreen(
    repo: Repo,
    refreshKey: Int,
    onCreateShortcut: () -> Unit,
    onEditShortcut: (Shortcut) -> Unit,
    onChanged: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val settings = remember(refreshKey) { repo.getSettings() }
    val shortcuts = remember(refreshKey) { repo.getShortcuts() }
    val strokeColor = settings.gestureColor
    var showTestDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(GestureSortMode.DEFAULT) }

    val displayedShortcuts = remember(shortcuts, searchQuery, sortMode) {
        val filtered = if (searchQuery.isBlank()) {
            shortcuts
        } else {
            val q = searchQuery.trim()
            shortcuts.filter { sc ->
                sc.name.contains(q, ignoreCase = true) ||
                    sc.actions.any { act -> formatActionLabel(context, act).contains(q, ignoreCase = true) }
            }
        }
        when (sortMode) {
            GestureSortMode.DEFAULT -> filtered
            GestureSortMode.MOST_USED -> filtered.sortedWith(
                compareByDescending<Shortcut> { it.useCount }.thenByDescending { it.lastUsedAt }
            )
            GestureSortMode.ALPHABETICAL -> filtered.sortedBy { it.name.lowercase() }
        }
    }

    if (showTestDialog) {
        TestRecognitionDialog(
            repo = repo,
            strokeColor = strokeColor,
            multiStroke = settings.multiStroke,
            onDismiss = { showTestDialog = false }
        )
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.saved_gestures_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Normal
                )
                if (shortcuts.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = { showTestDialog = true },
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(stringResource(R.string.gestures_test_mode))
                    }
                }
            }
        }

        if (shortcuts.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_action_gesture_pad),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.gestures_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.gestures_empty_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            if (shortcuts.size >= 4) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_search),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_close),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            placeholder = { Text(stringResource(R.string.gestures_search_hint)) },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = sortMode == GestureSortMode.DEFAULT,
                                onClick = { sortMode = GestureSortMode.DEFAULT },
                                label = { Text(stringResource(R.string.gestures_sort_default)) }
                            )
                            FilterChip(
                                selected = sortMode == GestureSortMode.MOST_USED,
                                onClick = { sortMode = GestureSortMode.MOST_USED },
                                label = { Text(stringResource(R.string.gestures_sort_most_used)) }
                            )
                            FilterChip(
                                selected = sortMode == GestureSortMode.ALPHABETICAL,
                                onClick = { sortMode = GestureSortMode.ALPHABETICAL },
                                label = { Text(stringResource(R.string.gestures_sort_az)) }
                            )
                        }
                    }
                }
            }

            items(displayedShortcuts, key = { it.id }) { shortcut ->
                val thumb = remember(shortcut.id, refreshKey, strokeColor) {
                    repo.getGestureThumbnail(shortcut.id, 112, 112, strokeColor)?.asImageBitmap()
                }
                val actionText = remember(shortcut, refreshKey) {
                    shortcut.actions.joinToString(" → ") { formatActionLabel(context, it) }
                }

                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable { onEditShortcut(shortcut) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (thumb != null) {
                                    Image(
                                        bitmap = thumb,
                                        contentDescription = shortcut.name,
                                        modifier = Modifier.size(40.dp)
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_action_gesture_pad),
                                        contentDescription = null,
                                        tint = Color(strokeColor)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = shortcut.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (shortcut.useCount > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    ) {
                                        Text(
                                            text = "${shortcut.useCount}×",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            if (actionText.isNotEmpty()) {
                                Text(
                                    text = actionText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                repo.deleteShortcut(shortcut.id)
                                GestureAccessibilityService.instance?.refreshOverlays()
                                onChanged()
                            }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.editor_delete),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, bottom = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onCreateShortcut)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = stringResource(R.string.editor_title_new),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TestRecognitionDialog(
    repo: Repo,
    strokeColor: Int,
    multiStroke: Boolean,
    onDismiss: () -> Unit
) {
    val initialHint = stringResource(R.string.gestures_test_hint)
    var statusText by remember(initialHint) { mutableStateOf(initialHint) }
    var matchedColor by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.gestures_test_mode)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                ) {
                    val dotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f)
                    Box(modifier = Modifier.fillMaxSize()) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val spacing = 22.dp.toPx()
                            val r = 1.2.dp.toPx()
                            var x = spacing * 0.8f
                            while (x < size.width - spacing * 0.4f) {
                                var y = spacing * 0.8f
                                while (y < size.height - spacing * 0.4f) {
                                    drawCircle(color = dotColor, radius = r, center = Offset(x, y))
                                    y += spacing
                                }
                                x += spacing
                            }
                        }
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                            ScrollSafeGestureOverlayView(ctx).apply {
                                gestureStrokeType = if (multiStroke) {
                                    GestureOverlayView.GESTURE_STROKE_TYPE_MULTIPLE
                                } else {
                                    GestureOverlayView.GESTURE_STROKE_TYPE_SINGLE
                                }
                                fadeOffset = 500L
                                gestureStrokeWidth = 12f
                                orientation = GestureOverlayView.ORIENTATION_VERTICAL
                                gestureStrokeAngleThreshold = 95f
                                gestureStrokeSquarenessTreshold = 0f
                                gestureStrokeLengthThreshold = 20f
                                gestureColor = strokeColor
                                uncertainGestureColor = strokeColor
                                isEventsInterceptionEnabled = true
                                addOnGesturePerformedListener { _, gesture ->
                                    val result = repo.recognize(gesture)
                                    val scoreStr = "${(result.bestScore * 100.0).roundToInt()}%"
                                    if (result.shortcut != null) {
                                        matchedColor = true
                                        statusText = ctx.getString(
                                            R.string.gestures_test_matched,
                                            result.shortcut.name,
                                            scoreStr
                                        )
                                    } else {
                                        matchedColor = false
                                        statusText = ctx.getString(R.string.gestures_test_unmatched, scoreStr)
                                    }
                                }
                            }
                        }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (matchedColor) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.overlay_close))
            }
        }
    )
}
