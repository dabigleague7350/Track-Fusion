package com.biasnil.audioforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biasnil.audioforge.R
import com.biasnil.audioforge.data.AppStore
import com.biasnil.audioforge.data.TAB_BAR_SIZE
import com.biasnil.audioforge.data.effectiveTabBar
import com.biasnil.audioforge.data.tabBarEditList
import com.biasnil.audioforge.data.tabBarFromEditList

/**
 * Settings -> Tab bar: one drag list of frosted pill cards. Tabs above the divider live in the
 * bottom dock (up to [TAB_BAR_SIZE], plus More); the rest appear in More with clean toggles.
 */
@Composable
fun TabBarSettings(modifier: Modifier = Modifier) {
    val store = LocalAppContainer.current.store
    val settings by store.settings.collectAsStateWithLifecycle()
    val all = remember { activeTabNames() }
    val hidden = hiddenTabNames(settings.hiddenTabs)
    val bar = effectiveTabBar(all, settings.tabBar, hidden)
    val list = tabBarEditList(all, settings.tabBar, hidden)

    val listState = rememberLazyListState()
    val reorder = remember(listState) { ReorderState<String?>(listState) { it ?: LINE_KEY } }
    LaunchedEffect(settings.tabBar, settings.hiddenTabs) { reorder.clear() }
    val latestList = rememberUpdatedState(list)
    val shown = reorder.order ?: list
    val lineIndex = shown.indexOf(null)
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accent = MaterialTheme.colorScheme.primary
    // This editor is a dense reorder/control list: opaque surfaces make each row readable
    // regardless of the live wallpaper underneath (the old frosted glass let scenery compete).
    val cardBg = if (dark) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface
    val cardBorder = if (dark) MaterialTheme.colorScheme.outline.copy(alpha = 0.32f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.70f)
    val ink = if (cardBg.luminance() < 0.45f) Color.White else Color(0xFF102033)

    SettingAnchor("tabs.bar") {
        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "intro") {
                SectionHeader(stringResource(R.string.tabbar_in_bar, TAB_BAR_SIZE))
            }
            items(shown, key = { it ?: LINE_KEY }) { name ->
                val key = name ?: LINE_KEY
                val dragging = reorder.draggedKey == key
                val rowModifier = Modifier.graphicsLayer {
                    if (dragging) {
                        translationY = reorder.offset
                        scaleX = 1.02f
                        scaleY = 1.02f
                    }
                }
                if (name == null) {
                    Row(
                        rowModifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionHeader(stringResource(R.string.tabbar_in_more))
                        HorizontalDivider(
                            Modifier.weight(1f).padding(end = 6.dp),
                            color = ink.copy(alpha = 0.16f),
                        )
                    }
                    return@items
                }
                val tab = LibraryTab.valueOf(name)
                val inBar = shown.indexOf(name) < lineIndex
                val visible = name !in hidden
                val cardShape = RoundedCornerShape(20.dp)
                Row(
                    modifier = rowModifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .clip(cardShape)
                        .background(
                            if (dragging) accent.copy(alpha = 0.24f)
                            else if (!inBar && tab.hideable && !visible) cardBg.copy(alpha = 0.34f)
                            else cardBg
                        )
                        .border(1.dp, if (dragging) accent.copy(alpha = 0.65f) else cardBorder, cardShape)
                        .padding(start = 4.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        AppIcons.DragHandle,
                        contentDescription = stringResource(R.string.tabbar_drag),
                        tint = ink.copy(alpha = 0.55f),
                        modifier = reorder.handleModifier(key, current = { latestList.value }) { moved ->
                            save(store, moved, bar)
                        }.padding(10.dp),
                    )
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                if (inBar) accent.copy(alpha = 0.20f)
                                else ink.copy(alpha = 0.08f)
                            )
                            .border(0.8.dp, if (inBar) accent.copy(alpha = 0.45f) else Color.Transparent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            tab.icon,
                            contentDescription = null,
                            tint = if (inBar) accent else if (visible || !tab.hideable) ink.copy(alpha = 0.85f) else ink.copy(alpha = 0.38f),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(tab.title),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (inBar) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (visible || inBar || !tab.hideable) ink else ink.copy(alpha = 0.45f),
                    )
                    if (!inBar && tab.hideable) {
                        Switch(
                            checked = visible,
                            onCheckedChange = { show ->
                                AeroSounds.playToggle(show)
                                store.update {
                                    it.copy(hiddenTabs = if (show) it.hiddenTabs - name else it.hiddenTabs + name)
                                }
                            },
                            modifier = Modifier.scale(0.82f),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = accent,
                                uncheckedThumbColor = ink.copy(alpha = 0.65f),
                                uncheckedTrackColor = ink.copy(alpha = 0.14f),
                                uncheckedBorderColor = ink.copy(alpha = 0.20f),
                            ),
                        )
                    }
                    if (inBar) {
                        IconButton(
                            onClick = {
                                AeroSounds.play(AeroSounds.Kind.Tap)
                                save(store, list.filter { it != name } + name, bar)
                            },
                            enabled = bar.size > 1,
                        ) {
                            Icon(AppIcons.Close, contentDescription = stringResource(R.string.tabbar_remove), tint = ink.copy(alpha = 0.72f))
                        }
                    } else {
                        IconButton(
                            onClick = {
                                AeroSounds.play(AeroSounds.Kind.Tap)
                                val rest = list.filter { it != name }
                                val at = rest.indexOf(null)
                                save(store, rest.take(at) + name + rest.drop(at), bar)
                            },
                            enabled = bar.size < TAB_BAR_SIZE,
                        ) {
                            Icon(
                                AppIcons.Add,
                                contentDescription = stringResource(R.string.tabbar_add),
                                tint = if (bar.size < TAB_BAR_SIZE) accent else ink.copy(alpha = 0.28f),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Saves the tab bar from a rearranged list; a tab moved into the bar is shown again if it was hidden. */
private fun save(store: AppStore, list: List<String?>, previous: List<String>) {
    val bar = tabBarFromEditList(list, previous)
    store.update { it.copy(tabBar = bar, hiddenTabs = it.hiddenTabs - bar.toSet()) }
}

private const val LINE_KEY = "tabbar-line"
