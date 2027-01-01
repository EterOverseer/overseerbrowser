package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.browser.MenuAnimationSpeed
import com.example.browser.MenuStyle
import com.example.browser.MenuVisibleCount

/** Menu style, visible icon count, animation speed and a live preview of the real menu. */
@Composable
fun MenuAppearancePanel(
    style: MenuStyle,
    visibleCount: Int,
    animationEnabled: Boolean,
    speed: MenuAnimationSpeed,
    menuActionIds: List<String>,
    menuLeftActionIds: List<String> = menuActionIds.take(2),
    menuRightActionIds: List<String> = menuActionIds.drop(2),
    rightVisibleCount: Int = MenuVisibleCount.DEFAULT_RIGHT_DOCK_VISIBLE_COUNT,
    onSelectRightVisibleCount: (Int) -> Unit = {},
    onSelectStyle: (MenuStyle) -> Unit,
    onSelectVisibleCount: (Int) -> Unit,
    onToggleAnimation: (Boolean) -> Unit,
    onSelectSpeed: (MenuAnimationSpeed) -> Unit,
) {
    var preview by rememberSaveable { mutableStateOf(false) }
    val countApplies = style != MenuStyle.CARD && style != MenuStyle.LIST
    val dynamic = visibleCount == MenuVisibleCount.DYNAMIC

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.settings_menu_style))
        MenuStyle.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { option ->
                    Choice(
                        label = stringResource(
                            when (option) {
                                MenuStyle.STACK -> R.string.settings_menu_style_stack
                                MenuStyle.CARDS -> R.string.settings_menu_style_cards
                                MenuStyle.SLIDE -> R.string.settings_menu_style_slide
                                MenuStyle.CARD -> R.string.settings_menu_style_card
                                MenuStyle.LIST -> R.string.settings_menu_style_list
                            },
                        ),
                        selected = option == style,
                        testTag = "settings_menu_style_${option.id}",
                        modifier = Modifier.weight(1f),
                    ) {
                        onSelectStyle(option)
                        preview = true
                    }
                }
                if (row.size == 1) Box(modifier = Modifier.weight(1f))
            }
        }

        if (countApplies) {
            Text(
                text = "ฝั่งซ้ายกำหนดไว้ 2 การ์ดขนาดใหญ่ ไม่สามารถเพิ่มหรือลดจำนวนได้",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (countApplies) {
            SectionTitle("จำนวนไอคอนฝั่งขวาที่แสดง")
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    enabled = rightVisibleCount > MenuVisibleCount.MIN,
                    onClick = { onSelectRightVisibleCount(rightVisibleCount - 1); preview = true },
                    modifier = Modifier.testTag("settings_menu_right_count_minus"),
                ) { Text("−") }
                Text(
                    text = "$rightVisibleCount",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    enabled = rightVisibleCount < MenuVisibleCount.MAX_RIGHT_DOCK_VISIBLE_COUNT,
                    onClick = { onSelectRightVisibleCount(rightVisibleCount + 1); preview = true },
                    modifier = Modifier.testTag("settings_menu_right_count_plus"),
                ) { Text("+") }
            }
            Text(
                text = "ไอคอนฝั่งขวาที่เกินจำนวนนี้จะเลื่อนดูได้",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(R.string.settings_menu_animation_enable),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = animationEnabled,
                onCheckedChange = onToggleAnimation,
                modifier = Modifier.testTag("settings_menu_animation_switch"),
            )
        }
        SectionTitle(stringResource(R.string.settings_menu_animation_speed))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            MenuAnimationSpeed.entries.forEach { option ->
                Choice(
                    label = stringResource(
                        when (option) {
                            MenuAnimationSpeed.SLOW -> R.string.settings_menu_animation_slow
                            MenuAnimationSpeed.NORMAL -> R.string.settings_menu_animation_normal
                            MenuAnimationSpeed.FAST -> R.string.settings_menu_animation_fast
                        },
                    ).substringBefore(" "),
                    selected = option == speed,
                    enabled = animationEnabled,
                    testTag = "settings_menu_animation_speed_${option.id}",
                    modifier = Modifier.weight(1f),
                ) {
                    onSelectSpeed(option)
                    preview = true
                }
            }
        }

        OutlinedButton(
            onClick = { preview = true },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_menu_preview_button"),
        ) { Text(stringResource(R.string.settings_menu_preview)) }
    }

    if (preview) {
        Dialog(
            onDismissRequest = { preview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                BrowserMenuSheet(
                    menuStyle = style,
                    menuVisibleCount = visibleCount,
                    menuAnimationEnabled = animationEnabled,
                    menuAnimationSpeed = speed,
                    menuActionIds = menuActionIds,
                    menuLeftActionIds = menuLeftActionIds,
                    menuRightActionIds = menuRightActionIds,
                    menuRightVisibleCount = rightVisibleCount,
                    currentUrl = "",
                    isBookmarked = false,
                    isDesktopMode = false,
                    isGlobalAdBlockEnabled = false,
                    isSiteAdBlockEnabled = false,
                    blockedAdsCount = 0,
                    blockedPopupsCount = 0,
                    mangaJobActive = false,
                    bottomBarOffsetDp = 56,
                    onExecuteAction = {},
                    onAddCurrentBookmark = {},
                    onToggleGlobalAdBlock = {},
                    onToggleSiteAdBlock = {},
                    onOpenShieldDetails = {},
                    onToggleDesktopMode = {},
                    onDismiss = { preview = false },
                )
                Text(
                    text = stringResource(R.string.settings_menu_preview_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun Choice(
    label: String,
    selected: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected && enabled) cs.primaryContainer else cs.surfaceVariant,
        border = BorderStroke(1.dp, if (selected && enabled) cs.primary else cs.outlineVariant),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                color = when {
                    !enabled -> cs.onSurfaceVariant.copy(alpha = 0.5f)
                    selected -> cs.onPrimaryContainer
                    else -> cs.onSurfaceVariant
                },
            )
        }
    }
}
