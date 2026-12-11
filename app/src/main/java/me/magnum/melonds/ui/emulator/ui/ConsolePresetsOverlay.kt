package me.magnum.melonds.ui.emulator.ui

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import me.magnum.melonds.domain.model.FoldableLayoutSettings
import me.magnum.melonds.domain.model.defaultInternalAlignment
import me.magnum.melonds.domain.model.defaultExternalAlignment
import me.magnum.melonds.domain.repositories.SettingsRepository
import me.magnum.melonds.impl.layout.SinglePanelPresetPreference
import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AlertDialog
import androidx.compose.material.Button
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.IconButton
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.magnum.melonds.R
import me.magnum.melonds.domain.model.DualScreenPreset
import me.magnum.melonds.domain.model.ScreenAlignment
import me.magnum.melonds.domain.model.layout.LayoutConfiguration
import me.magnum.melonds.domain.model.layout.ScreenGap
import java.util.UUID
import me.magnum.melonds.impl.layout.PresetAnchor
import me.magnum.melonds.impl.layout.SinglePanelLcdOptions
import me.magnum.melonds.impl.layout.SinglePanelPreset
import me.magnum.melonds.ui.common.GamepadHint
import me.magnum.melonds.ui.common.GamepadHintsFooter
import me.magnum.melonds.ui.common.WatermelonSwitch
import me.magnum.melonds.ui.theme.SpaceGrotesk
import me.magnum.melonds.ui.theme.watermelon

private val PresetsScrim = Color(0xF3080709)

@Composable
private fun rememberFirstFocus(): FocusRequester {
    val fr = remember { FocusRequester() }
    me.magnum.melonds.ui.common.RequestInitialFocus(fr)
    return fr
}

@Composable
private fun ConsoleScaffold(
    title: String,
    onBack: () -> Unit,
    scrim: Color = PresetsScrim,
    subtitle: String? = null,
    editing: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scrim)
            .focusProperties { canFocus = false }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onBack() }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && (event.key == Key.ButtonB || event.key == Key.Back)) {
                    onBack(); true
                } else false
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .focusProperties { canFocus = false }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 22.dp, top = 8.dp, bottom = 8.dp),
            ) {
                Box(
                    modifier = Modifier.size(38.dp).clip(CircleShape).focusProperties { canFocus = false }.clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column {
                Text(
                    text = title,
                    color = Color.White,
                    fontFamily = SpaceGrotesk,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) Text(subtitle.uppercase(), fontSize = 11.sp, color = Color.LightGray)
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.09f)))
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 760.dp)
                    .align(Alignment.CenterHorizontally)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 12.dp),
            ) {
                content()
            }
            GamepadHintsFooter(
                hints = listOf(
                    GamepadHint(null, stringResource(R.string.pause_hint_navigate)),
                    GamepadHint("A", stringResource(R.string.pause_hint_accept)),
                    GamepadHint("B", stringResource(R.string.pause_hint_back)),
                ) + if (editing) listOf(GamepadHint("X", stringResource(R.string.edit)), GamepadHint("Y", stringResource(R.string.delete))) else emptyList(),
            )
        }
    }
}

@Composable
private fun ConsoleSectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        color = Color.White.copy(alpha = 0.45f),
        fontFamily = me.magnum.melonds.ui.theme.WatermelonMono,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 2.dp, top = 8.dp, bottom = 2.dp),
    )
}

@Composable
private fun ConsoleRow(
    label: String,
    selected: Boolean = false,
    focusRequester: FocusRequester? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    val colors = watermelon
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .alpha(if (enabled) 1f else 0.4f)
            .background(if (isFocused) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.045f))
            .let { if (isFocused) it.border(2.dp, colors.red, shape) else it }
            .let { if (focusRequester != null) it.focusRequester(focusRequester) else it }
            .onPreviewKeyEvent { event ->
                if (!enabled || event.type != KeyEventType.KeyDown || event.nativeKeyEvent.repeatCount > 0) false else {
                    val action = when (event.nativeKeyEvent.keyCode) {
                        AndroidKeyEvent.KEYCODE_BUTTON_A -> onClick
                        AndroidKeyEvent.KEYCODE_BUTTON_X -> onEdit
                        AndroidKeyEvent.KEYCODE_BUTTON_Y -> onDelete
                        else -> null
                    }
                    action?.invoke()
                    action != null
                }
            }
            .clickable(interactionSource = interactionSource, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.5.sp,
            lineHeight = 17.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
        trailing()
    }
}

@Composable
private fun ConsoleToggleRow(
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    firstFocus: Boolean = false,
    enabled: Boolean = true,
) {
    val fr = if (firstFocus) rememberFirstFocus() else null
    ConsoleRow(label = label, focusRequester = fr, enabled = enabled, onClick = { onToggle(!checked) }) {
        Box(Modifier.focusProperties { canFocus = false }) { WatermelonSwitch(checked = checked, onCheckedChange = onToggle, enabled = enabled) }
    }
}

private enum class PanelPage { MAIN, FILL, VERTICAL, HORIZONTAL }

private fun SettingsRepository.physicalOptions() = FoldableLayoutSettings(
    getDualScreenPreset(), isSameScreenSizeEnabled(), isDualScreenIntegerScaleEnabled(),
    isExternalDisplayKeepAspectRationEnabled(), isDualScreenInternalFillHeightEnabled(),
    isDualScreenInternalFillWidthEnabled(), isDualScreenExternalFillHeightEnabled(),
    isDualScreenExternalFillWidthEnabled(), getDualScreenInternalVerticalAlignmentOverride(),
    getDualScreenExternalVerticalAlignmentOverride(),
)

private fun SettingsRepository.writePhysical(old: FoldableLayoutSettings, next: FoldableLayoutSettings) {
    if (old.preset != next.preset) setDualScreenPreset(next.preset)
    if (old.sameSize != next.sameSize) setSameScreenSizeEnabled(next.sameSize)
    if (old.integerScale != next.integerScale) setDualScreenIntegerScaleEnabled(next.integerScale)
    if (old.keepAspectRatio != next.keepAspectRatio) setExternalDisplayKeepAspectRatioEnabled(next.keepAspectRatio)
    if (old.firstFillHeight != next.firstFillHeight) setDualScreenInternalFillHeightEnabled(next.firstFillHeight)
    if (old.firstFillWidth != next.firstFillWidth) setDualScreenInternalFillWidthEnabled(next.firstFillWidth)
    if (old.secondFillHeight != next.secondFillHeight) setDualScreenExternalFillHeightEnabled(next.secondFillHeight)
    if (old.secondFillWidth != next.secondFillWidth) setDualScreenExternalFillWidthEnabled(next.secondFillWidth)
    if (old.firstAlignment != next.firstAlignment) setDualScreenInternalVerticalAlignmentOverride(next.firstAlignment)
    if (old.secondAlignment != next.secondAlignment) setDualScreenExternalVerticalAlignmentOverride(next.secondAlignment)
}

@Composable
internal fun ScreenPresetsOverlay(
    repo: SettingsRepository,
    preference: SinglePanelPresetPreference,
    physical: Boolean,
    foldInterior: Boolean,
    inGame: Boolean,
    custom: Boolean,
    onLayoutMenu: (() -> Unit)?,
    onBack: () -> Unit,
    onGap: (ScreenGap) -> Unit = { gap ->
        repo.setScreenGap(gap)
        preference.edit { it.copy(gapDp = gap.dp) }
    },
) {
    val single by preference.state.collectAsState()
    var panels by remember(physical, foldInterior) { mutableStateOf(if (physical) repo.physicalOptions() else repo.getFoldableLayoutSettings()) }
    val foldActive = !physical && foldInterior && panels.preset != DualScreenPreset.OFF
    val paired = physical || foldActive
    val mode = LayoutConfiguration.LayoutPanelMode.forWindow(physical, foldInterior)
    val visit by preference.panelRatio.state.collectAsState()
    val enabled = if (paired) panels.preset != DualScreenPreset.OFF else single.selection != SinglePanelPreset.DISABLED
    val manual = custom && !enabled
    var page by remember(physical, foldInterior) { mutableStateOf(PanelPage.MAIN) }
    val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    var lastPage by rememberSaveable(physical, foldInterior) { mutableStateOf(PanelPage.MAIN) }
    fun change(next: FoldableLayoutSettings) {
        if (physical) repo.writePhysical(panels, next) else repo.setFoldableLayoutSettings(next)
        panels = next
    }
    fun selectPreset(preset: SinglePanelPreset) {
        if (foldActive) change(panels.copy(preset = DualScreenPreset.OFF))
        preference.edit { stored ->
            val next = stored.select(preset)
            if (mode.usesSessionRatio) next.copy(options = next.options.copy(keepRatio = stored.options.keepRatio, top = stored.options.top, bottom = stored.options.bottom)) else next
        }
    }
    fun back() { if (page == PanelPage.MAIN) onBack() else page = PanelPage.MAIN }
    BackHandler { back() }
    holder.SaveableStateProvider(page.name) {
        ConsoleScaffold(
            title = stringResource(when (page) {
                PanelPage.MAIN -> if (inGame) R.string.screen_presets_and_layout else R.string.screen_presets_title
                PanelPage.FILL -> R.string.dual_screen_fill_area_title
                PanelPage.VERTICAL -> R.string.dual_screen_vertical_alignment_title
                PanelPage.HORIZONTAL -> R.string.screen_presets_horizontal_alignment
            }),
            subtitle = if (page == PanelPage.MAIN) stringResource(if (enabled) R.string.panel_active else R.string.panel_disabled) else null,
            onBack = ::back, scrim = if (inGame) Color(0xBB08070A) else PresetsScrim,
        ) {
            if (page == PanelPage.MAIN) {
                val layoutsFirst = onLayoutMenu != null && (inGame || !enabled)
                if (layoutsFirst && !foldInterior) LinkRow(R.string.layouts, lastPage == PanelPage.MAIN) { lastPage = PanelPage.MAIN; onLayoutMenu?.invoke() }
                if (physical || foldInterior) {
                    ConsoleSectionLabel(stringResource(if (physical) R.string.panel_preset else R.string.foldable_layout_title))
                    DualScreenPreset.entries.filter { physical || it != DualScreenPreset.OFF }.forEachIndexed { index, preset ->
                        val label = when (preset) {
                            DualScreenPreset.OFF -> R.string.dual_screen_preset_off
                            DualScreenPreset.INTERNAL_TOP_EXTERNAL_BOTTOM -> if (physical) R.string.dual_screen_preset_internal_top_external_bottom else R.string.foldable_layout_first_top
                            DualScreenPreset.INTERNAL_BOTTOM_EXTERNAL_TOP -> if (physical) R.string.dual_screen_preset_internal_bottom_external_top else R.string.foldable_layout_first_bottom
                        }
                        ChoiceRow(label, preset == panels.preset, index == 0 && (foldInterior || !layoutsFirst) && lastPage == PanelPage.MAIN) {
                            change(panels.copy(preset = preset))
                        }
                    }
                }
                if (foldInterior && onLayoutMenu != null) {
                    LinkRow(R.string.layouts, false) { lastPage = PanelPage.MAIN; onLayoutMenu() }
                }
                if (!physical) {
                    ConsoleSectionLabel(stringResource(R.string.panel_preset))
                    SinglePanelPreset.entries.forEachIndexed { index, preset ->
                        ChoiceRow(preset.labelRes(), !foldActive && preset == single.selection, index == 0 && !foldInterior && !layoutsFirst && lastPage == PanelPage.MAIN) {
                            selectPreset(preset)
                        }
                    }
                }
                ConsoleSectionLabel(stringResource(R.string.panel_scaling))
                ConsoleToggleRow(stringResource(R.string.keep_ds_ratio), if (mode.usesSessionRatio) visit.enabledFor(mode) else single.options.keepRatio, { v ->
                    if (mode.usesSessionRatio) preference.panelRatio.select(mode, v)
                    else preference.edit { it.copy(options = it.options.copy(keepRatio = v)) }
                })
                if (physical) ConsoleToggleRow(stringResource(R.string.same_screen_size), panels.sameSize, { change(panels.copy(sameSize = it)) })
                ConsoleToggleRow(stringResource(R.string.dual_screen_integer_scale), if (paired) panels.integerScale else single.options.integerScale, { v ->
                    if (paired) change(panels.copy(integerScale = v)) else preference.edit { it.copy(options = it.options.copy(integerScale = v)) }
                })
                if (!manual) {
                    if (!paired && single.selection.id !in 4..6) {
                        val gap = ScreenGap.entries.firstOrNull { it.dp == single.gapDp } ?: repo.getScreenGap()
                        ConsoleRow(stringResource(R.string.screen_gap), onClick = {
                            val next = ScreenGap.entries[(gap.ordinal + 1) % ScreenGap.entries.size]
                            onGap(next)
                        }) { Text(stringArrayResource(R.array.screen_gap_options)[gap.ordinal], color = Color.White) }
                    }
                    for ((target, label) in listOf(PanelPage.FILL to R.string.dual_screen_fill_area_title, PanelPage.VERTICAL to R.string.dual_screen_vertical_alignment_title, PanelPage.HORIZONTAL to R.string.screen_presets_horizontal_alignment)) {
                        LinkRow(label, lastPage == target, enabled = target != PanelPage.FILL || !mode.usesSessionRatio) { lastPage = target; page = target }
                    }
                }
            } else {
                listOf(true, false).forEach { first ->
                    ConsoleSectionLabel(stringResource(when {
                        physical -> if (first) R.string.dual_screen_fill_section_internal else R.string.dual_screen_fill_section_external
                        foldActive -> if (first) R.string.foldable_layout_first_region else R.string.foldable_layout_second_region
                        else -> if (first) R.string.top_screen else R.string.bottom_screen
                    }))
                    val lcd = if (first) single.options.top else single.options.bottom
                    fun edit(block: (SinglePanelLcdOptions) -> SinglePanelLcdOptions) = preference.edit {
                        val o = it.options
                        it.copy(options = if (first) o.copy(top = block(o.top)) else o.copy(bottom = block(o.bottom)))
                    }
                    if (page == PanelPage.FILL) {
                        val width = if (!paired) lcd.fillWidth else if (first) panels.firstFillWidth else panels.secondFillWidth
                        val height = if (!paired) lcd.fillHeight else if (first) panels.firstFillHeight else panels.secondFillHeight
                        ConsoleToggleRow(stringResource(R.string.dual_screen_fill_width_label), width, { value ->
                            if (!paired) edit { it.copy(fillWidth = value) } else change(if (first) panels.copy(firstFillWidth = value) else panels.copy(secondFillWidth = value))
                        }, firstFocus = first)
                        ConsoleToggleRow(stringResource(R.string.dual_screen_fill_height_label), height, { value ->
                            if (!paired) edit { it.copy(fillHeight = value) } else change(if (first) panels.copy(firstFillHeight = value) else panels.copy(secondFillHeight = value))
                        })
                    } else {
                        val vertical = page == PanelPage.VERTICAL
                        val alignment = if (first) panels.firstAlignment ?: panels.preset.defaultInternalAlignment() else panels.secondAlignment ?: panels.preset.defaultExternalAlignment()
                        val selected = when {
                            !paired -> if (vertical) lcd.vertical else lcd.horizontal
                            vertical -> PresetAnchor.entries[alignment.ordinal]
                            physical -> if (first) single.mainX else single.externalX
                            else -> if (first) single.foldFirstX else single.foldSecondX
                        } ?: PresetAnchor.CENTER
                        PresetAnchor.entries.forEach { anchor ->
                            ChoiceRow(anchor.labelRes(vertical), selected == anchor, first && anchor == PresetAnchor.START) {
                                when {
                                    !paired -> edit { if (vertical) it.copy(vertical = anchor) else it.copy(horizontal = anchor) }
                                    vertical -> change(if (first) panels.copy(firstAlignment = ScreenAlignment.entries[anchor.ordinal]) else panels.copy(secondAlignment = ScreenAlignment.entries[anchor.ordinal]))
                                    physical -> preference.edit { if (first) it.copy(mainX = anchor) else it.copy(externalX = anchor) }
                                    else -> preference.edit { if (first) it.copy(foldFirstX = anchor) else it.copy(foldSecondX = anchor) }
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
private fun LinkRow(label: Int, focus: Boolean, enabled: Boolean = true, action: () -> Unit) {
    ConsoleRow(stringResource(label), enabled = enabled, focusRequester = if (focus) rememberFirstFocus() else null, onClick = action) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White)
    }
}

@Composable
private fun ChoiceRow(label: Int, checked: Boolean, focus: Boolean, action: () -> Unit) {
    ConsoleRow(stringResource(label), selected = checked, focusRequester = if (focus) rememberFirstFocus() else null, onClick = action) {
        if (checked) Icon(Icons.Filled.Check, null, tint = watermelon.green, modifier = Modifier.size(20.dp))
    }
}

internal fun SinglePanelPreset.labelRes(): Int = when (this) {
    SinglePanelPreset.DISABLED -> R.string.dual_screen_preset_off
    SinglePanelPreset.LANDSCAPE_EQUAL -> R.string.screen_presets_landscape_equal
    SinglePanelPreset.LANDSCAPE_WEIGHTED -> R.string.screen_presets_landscape_weighted
    SinglePanelPreset.VERTICAL -> R.string.screen_presets_vertical
    SinglePanelPreset.FULL_SCREEN -> R.string.screen_presets_full_screen
    SinglePanelPreset.TOUCH_HYBRID -> R.string.screen_presets_touch_hybrid
    SinglePanelPreset.VERTICAL_GAP -> R.string.screen_presets_vertical_gap
}

private fun PresetAnchor.labelRes(vertical: Boolean): Int = when (this) {
    PresetAnchor.START -> if (vertical) R.string.dual_screen_vertical_alignment_option_top else R.string.screen_presets_left
    PresetAnchor.CENTER -> R.string.dual_screen_vertical_alignment_option_center
    PresetAnchor.END -> if (vertical) R.string.dual_screen_vertical_alignment_option_bottom else R.string.screen_presets_right
}

@Composable
internal fun LayoutPresetsOverlay(
    layouts: List<LayoutConfiguration>,
    selectedId: UUID?,
    onSelect: (UUID?) -> Unit,
    onCreate: () -> Unit,
    onEdit: (UUID) -> Unit,
    onDelete: (LayoutConfiguration) -> Unit,
    onBack: () -> Unit,
) {
    var candidate by remember { mutableStateOf<LayoutConfiguration?>(null) }
    val initialId = remember { selectedId ?: LayoutConfiguration.DEFAULT_ID }
    BackHandler(onBack = onBack)
    ConsoleScaffold(title = stringResource(R.string.layouts), scrim = Color(0xBB08070A), editing = true, onBack = onBack) {
        layouts.firstOrNull { it.id == LayoutConfiguration.DEFAULT_ID }?.let { system ->
            ConsoleRow(system.name.orEmpty(), focusRequester = if (initialId == system.id) rememberFirstFocus() else null, onClick = { onSelect(system.id) }) {
                if (selectedId == system.id) Icon(Icons.Filled.Check, null, tint = watermelon.green)
            }
        }
        ConsoleRow(stringResource(R.string.action_layouts_new), onClick = onCreate)
        layouts.filter { it.id != LayoutConfiguration.DEFAULT_ID }.forEach { layout ->
            key(layout.id) {
                val id = layout.id
                val editable = id != null && layout.type == LayoutConfiguration.LayoutType.CUSTOM
                val selected = id == selectedId
                ConsoleRow(
                    label = layout.name.orEmpty(),
                    selected = selected,
                    focusRequester = if (id == initialId) rememberFirstFocus() else null,
                    onClick = { onSelect(id) },
                    onEdit = id?.takeIf { editable }?.let { { onEdit(it) } },
                    onDelete = if (editable) ({ candidate = layout }) else null,
                ) {
                    if (selected) Icon(Icons.Filled.Check, null, tint = watermelon.green, modifier = Modifier.size(20.dp))
                    if (editable) {
                        var showActions by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { showActions = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.options), tint = Color.White)
                            }
                            DropdownMenu(expanded = showActions, onDismissRequest = { showActions = false }) {
                                DropdownMenuItem(onClick = { showActions = false; id?.let(onEdit) }) { Text(stringResource(R.string.edit)) }
                                DropdownMenuItem(onClick = { showActions = false; candidate = layout }) { Text(stringResource(R.string.delete)) }
                            }
                        }
                    }
                }
            }
        }
    }
    candidate?.let { layout ->
        AlertDialog(
            onDismissRequest = { candidate = null },
            title = { Text(stringResource(R.string.delete)) },
            text = { Text(layout.name.orEmpty()) },
            confirmButton = { Button(onClick = { candidate = null; onDelete(layout) }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { Button(onClick = { candidate = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
