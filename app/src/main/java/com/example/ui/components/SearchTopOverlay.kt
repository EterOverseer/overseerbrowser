package com.example.ui.components

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.ui.design.LocalReducedMotion
import kotlinx.coroutines.launch

private val SearchMoveEasing = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1.04f)
private const val SEARCH_MOVE_DURATION_MS = 420

/**
 * Full-screen search overlay (panel 3) that animates the search bar to 12dp from the top.
 * Clipboard is read ONLY when the user explicitly taps "วางจาก Clipboard" or "วางแล้วเปิดเลย".
 */
@Composable
fun SearchTopOverlay(
    initialQuery: String,
    originOffsetYDp: Float = 160f,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()

    var value by remember(initialQuery) {
        mutableStateOf(
            TextFieldValue(
                text = initialQuery,
                selection = TextRange(0, initialQuery.length),
            ),
        )
    }

    val progress = remember { Animatable(if (reducedMotion) 1f else 0f) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            progress.snapTo(1f)
        } else {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = SEARCH_MOVE_DURATION_MS,
                    easing = SearchMoveEasing,
                ),
            )
        }
        runCatching { focusRequester.requestFocus() }
        keyboardController?.show()
    }

    fun dismissWithMotion() {
        keyboardController?.hide()
        if (reducedMotion) {
            onDismiss()
        } else {
            scope.launch {
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = 260,
                        easing = CubicBezierEasing(0.4f, 0f, 0.8f, 0.2f),
                    ),
                )
                onDismiss()
            }
        }
    }

    fun readClipboardText(): String? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount <= 0) return null
        return clip.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun submitValue(text: String) {
        val clean = text.trim()
        if (clean.isNotEmpty()) {
            keyboardController?.hide()
            onSubmit(clean)
        }
    }

    fun appendChip(chip: String) {
        val current = value.text
        val next = when {
            chip == "https://" -> {
                if (current.startsWith("http://") || current.startsWith("https://")) current else "$chip$current"
            }
            chip == "www." -> {
                if (current.startsWith("https://") && !current.startsWith("https://www.")) {
                    "https://www.${current.removePrefix("https://")}"
                } else if (current.startsWith("http://") && !current.startsWith("http://www.")) {
                    "http://www.${current.removePrefix("http://")}"
                } else if (!current.startsWith("www.")) {
                    "www.$current"
                } else {
                    current
                }
            }
            else -> {
                if (current.endsWith(chip)) current else "$current$chip"
            }
        }
        value = TextFieldValue(text = next, selection = TextRange(next.length))
    }

    BackHandler(onBack = ::dismissWithMotion)

    val p = progress.value
    val fieldTopDp = 12f + (1f - p) * originOffsetYDp.coerceIn(0f, 360f)
    val searchFieldShape = RoundedCornerShape(
        topStart = 22.dp,
        topEnd = 6.dp,
        bottomEnd = 22.dp,
        bottomStart = 6.dp,
    )
    val cardShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 4.dp,
        bottomEnd = 18.dp,
        bottomStart = 4.dp,
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(50f)
            .background(MaterialTheme.colorScheme.background.copy(alpha = (p * 0.98f).coerceIn(0f, 1f)))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = ::dismissWithMotion,
            )
            .statusBarsPadding()
            .testTag("search_top_overlay"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .offset(y = fieldTopDp.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Surface(
                shape = searchFieldShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = ::dismissWithMotion,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("search_overlay_back"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "กลับ",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    BasicTextField(
                        value = value,
                        onValueChange = { value = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go,
                        ),
                        keyboardActions = KeyboardActions(
                            onGo = { submitValue(value.text) },
                            onSearch = { submitValue(value.text) },
                            onDone = { submitValue(value.text) },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                            .testTag("search_overlay_input"),
                        decorationBox = { innerTextField ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (value.text.isEmpty()) {
                                    Text(
                                        text = "ค้นหาหรือป้อนที่อยู่เว็บ...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                innerTextField()
                            }
                        },
                    )

                    if (value.text.isNotEmpty()) {
                        IconButton(
                            onClick = { value = TextFieldValue("") },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "ล้าง",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 6.dp, bottomEnd = 18.dp, bottomStart = 6.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable { submitValue(value.text) }
                            .padding(horizontal = 20.dp)
                            .testTag("search_overlay_go"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "ไป",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(p.coerceIn(0f, 1f)),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = cardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(cardShape)
                        .clickable {
                            readClipboardText()?.let { pasted ->
                                value = TextFieldValue(pasted, TextRange(pasted.length))
                            }
                        }
                        .testTag("search_overlay_paste"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "วางจาก Clipboard",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Surface(
                    shape = cardShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(cardShape)
                        .clickable {
                            val pasted = readClipboardText() ?: value.text.trim()
                            if (pasted.isNotEmpty()) {
                                submitValue(pasted)
                            }
                        }
                        .testTag("search_overlay_paste_and_go"),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "วางแล้วเปิดเลย",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("https://", "www.", ".com").forEach { chip ->
                        Surface(
                            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 4.dp, bottomEnd = 12.dp, bottomStart = 4.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 4.dp, bottomEnd = 12.dp, bottomStart = 4.dp))
                                .clickable { appendChip(chip) }
                                .testTag("search_overlay_chip_$chip"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = chip,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
