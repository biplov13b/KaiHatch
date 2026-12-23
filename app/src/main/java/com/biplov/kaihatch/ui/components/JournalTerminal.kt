package com.biplov.kaihatch.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biplov.kaihatch.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalTerminal(
    logs: List<String>,
    defaultExpanded: Boolean = true,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    onClearLogs: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val listState = rememberLazyListState()
    var isExpanded by remember(defaultExpanded) { mutableStateOf(defaultExpanded) }
    var lastAutoScrolledCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(logs.size, isExpanded) {
        if (isExpanded && logs.isNotEmpty() && logs.size != lastAutoScrolledCount) {
            lastAutoScrolledCount = logs.size
            listState.scrollToItem(logs.size - 1)
        } else if (logs.isEmpty()) {
            lastAutoScrolledCount = 0
        }
    }

    val chevronRotationState = animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = ExpressiveMotion.AccordionFloatSpring,
        label = "console_chevron_rotation"
    )

    val innerBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val errorColor = MaterialTheme.colorScheme.error
    val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant

    fun toggle() {
        HapticUtil.performUIHaptic(view)
        val next = !isExpanded
        isExpanded = next
        onExpandedChange?.invoke(next)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
    ) {
        // In a narrow dialog or with long words the buttons move below the title instead of squeezing it.
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = stringResource(R.string.journal_terminal_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (logs.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            HapticUtil.performUIHaptic(view)
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(
                                ClipData.newPlainText(
                                    context.getString(R.string.extract_error_clipboard_label),
                                    logs.joinToString(separator = "\n")
                                )
                            )
                            Toast.makeText(
                                context,
                                context.getString(R.string.extract_error_copied_toast),
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("console_copy_logs_button")
                    ) {
                        Text(stringResource(R.string.action_copy))
                    }
                    if (onClearLogs != null) {
                        TextButton(
                            onClick = {
                                HapticUtil.performUIHaptic(view)
                                onClearLogs()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("console_clear_logs_button")
                        ) {
                            Text(stringResource(R.string.compress_clear_chip))
                        }
                    }
                }
                IconButton(
                    onClick = ::toggle,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("console_expand_collapse_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = stringResource(
                            if (isExpanded) R.string.journal_terminal_collapse_cd else R.string.journal_terminal_expand_cd
                        ),
                        tint = onSurfaceVariantColor,
                        modifier = Modifier.graphicsLayer { rotationZ = chevronRotationState.value }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = ExpressiveMotion.AccordionEnterTransition,
            exit = ExpressiveMotion.AccordionExitTransition
        ) {
            Column(modifier = Modifier.padding(top = 4.dp, end = 8.dp, bottom = 8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(innerBg)
                ) {
                    if (logs.isEmpty()) {
                        Text(
                            text = stringResource(R.string.journal_terminal_empty),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = onSurfaceVariantColor,
                            modifier = Modifier.padding(12.dp)
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 96.dp, max = 180.dp)
                                .padding(12.dp)
                                .testTag("console_log_list"),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            itemsIndexed(
                                items = logs,
                                key = { index, _ -> index },
                                contentType = { _, _ -> "log_line" }
                            ) { _, line ->
                                val lineColor = when {
                                    line.contains("RENAMED: ") -> tertiaryColor
                                    line.contains("Truncated", ignoreCase = true) ||
                                        line.contains("Reclaimed", ignoreCase = true) ||
                                        line.contains("ftruncate", ignoreCase = true) -> primaryColor
                                    line.contains("CRC32 OK", ignoreCase = true) ||
                                        line.contains("CRC OK", ignoreCase = true) ||
                                        line.contains("Complete", ignoreCase = true) -> tertiaryColor
                                    line.contains("Error", ignoreCase = true) ||
                                        line.contains("Failed", ignoreCase = true) ||
                                        line.contains("Interrupt", ignoreCase = true) -> errorColor
                                    else -> onSurfaceVariantColor
                                }
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 11.5.sp,
                                        textDirection = TextDirection.Content
                                    ),
                                    fontFamily = FontFamily.Monospace,
                                    color = lineColor,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
