package me.magnum.melonds.ui.layouts.ui

import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import android.app.Activity
import android.content.Intent
import android.hardware.display.DisplayManager
import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.AlertDialog
import androidx.compose.material.Button
import androidx.compose.material.ContentAlpha
import androidx.compose.material.Divider
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LocalContentAlpha
import androidx.compose.material.MaterialTheme
import androidx.compose.material.RadioButton
import androidx.compose.material.Scaffold
import androidx.compose.material.SnackbarHostState
import androidx.compose.material.SnackbarResult
import androidx.compose.material.Text
import androidx.compose.material.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.rememberScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusRequester.Companion.FocusRequesterFactory.component1
import androidx.compose.ui.focus.FocusRequester.Companion.FocusRequesterFactory.component2
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.core.content.getSystemService
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import me.magnum.melonds.R
import me.magnum.melonds.domain.model.ExternalDisplayMode
import me.magnum.melonds.domain.repositories.SettingsRepository
import me.magnum.melonds.impl.layout.SecondaryDisplaySelector
import me.magnum.melonds.ui.emulator.render.GamePanelActivity
import me.magnum.melonds.domain.model.layout.DuplicateLayoutNameException
import me.magnum.melonds.domain.model.layout.LayoutConfiguration
import me.magnum.melonds.ui.common.MelonPreviewSet
import me.magnum.melonds.ui.layouteditor.LayoutEditorActivity
import me.magnum.melonds.ui.layouts.viewmodel.BaseLayoutsViewModel
import me.magnum.melonds.ui.theme.MelonTheme
import java.util.UUID

@Composable
fun LayoutsScreen(
    viewModel: BaseLayoutsViewModel,
    panelMode: LayoutConfiguration.LayoutPanelMode,
    showActiveSelection: Boolean,
    onNavigateBack: () -> Unit,
) {
    val context = LocalContext.current

    val layouts by viewModel.layouts.collectAsStateWithLifecycle()
    val selectedLayout by viewModel.selectedLayoutId.collectAsStateWithLifecycle()
    val layoutEditorLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    val visible = layouts.orEmpty().filter { it.isAvailableIn(panelMode) }
    val selected = selectedLayout.layoutId
    LayoutsScreenContent(
        layouts = visible,
        selectedLayoutId = if (selected == null || visible.any { it.id == selected }) selected else LayoutConfiguration.DEFAULT_ID,
        showActiveSelection = showActiveSelection,
        onLayoutSelected = viewModel::setSelectedLayoutId,
        onCreateLayout = {
            val intent = Intent(context, LayoutEditorActivity::class.java)
            layoutEditorLauncher.launch(intent)
        },
        onEditLayout = { layoutId ->
            val intent = Intent(context, LayoutEditorActivity::class.java)
            intent.putExtra(LayoutEditorActivity.KEY_LAYOUT_ID, layoutId.toString())
            layoutEditorLauncher.launch(intent)
        },
        onDeleteLayout = viewModel::deleteLayout,
        onUndoDelete = viewModel::restoreDeletedLayout,
        onBackClick = onNavigateBack,
    )
}

@Composable
private fun LayoutsScreenContent(
    layouts: List<LayoutConfiguration>,
    selectedLayoutId: UUID?,
    showActiveSelection: Boolean = true,
    onLayoutSelected: (UUID?) -> Unit,
    onCreateLayout: () -> Unit,
    onEditLayout: (UUID) -> Unit,
    onDeleteLayout: (LayoutConfiguration) -> Unit,
    onUndoDelete: suspend (LayoutConfiguration) -> Unit,
    onBackClick: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingDelete by remember { mutableStateOf<LayoutConfiguration?>(null) }
    val scaffoldState = rememberScaffoldState(snackbarHostState = snackbarHostState)
    val initialFocusRequester = remember { FocusRequester() }
    val deleteLayoutEvent = remember {
        MutableSharedFlow<LayoutConfiguration>(extraBufferCapacity = 10, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    }

    LaunchedEffect(Unit) {
        initialFocusRequester.requestFocus()
    }

    val colors = me.magnum.melonds.ui.theme.watermelon
    me.magnum.melonds.ui.common.WatermelonScreenScaffold(
        title = stringResource(R.string.layouts),
        onBack = onBackClick,
        scaffoldState = scaffoldState,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize()
                .focusRequester(initialFocusRequester)
                .consumeWindowInsets(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 12.dp,
                bottom = padding.calculateBottomPadding() + 12.dp,
            ),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        ) {
            if (!showActiveSelection) item(key = "inactive-layout-hint") {
                Text(stringResource(R.string.screen_presets_layout_inactive), color = colors.text)
            }
            item(key = "new-layout") {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onCreateLayout).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = colors.text)
                    Text(stringResource(R.string.action_layouts_new), modifier = Modifier.padding(start = 8.dp), color = colors.text)
                }
            }
            items(
                items = layouts,
                key = { it.id ?: UUID.randomUUID() },
            ) { layout ->
                LayoutItem(
                    layout = layout,
                    isSelected = showActiveSelection && layout.id == selectedLayoutId,
                    onLayoutSelected = { onLayoutSelected(layout.id) },
                    onEditLayout = { layout.id?.let(onEditLayout) },
                    onDeleteLayout = { pendingDelete = layout },
                )
            }
        }
    }

    pendingDelete?.let { layout ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.delete)) },
            text = { Text(layout.name.orEmpty()) },
            confirmButton = {
                Button(onClick = {
                    pendingDelete = null
                    deleteLayoutEvent.tryEmit(layout)
                    onDeleteLayout(layout)
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                Button(onClick = { pendingDelete = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    val resources = LocalResources.current
    LaunchedEffect(deleteLayoutEvent) {
        deleteLayoutEvent.collect { layout ->
            val result = snackbarHostState.showSnackbar(
                message = resources.getString(R.string.named_layout_deleted, layout.name),
                actionLabel = resources.getString(R.string.undo),
            )
            if (result == SnackbarResult.ActionPerformed) {
                try {
                    onUndoDelete(layout)
                } catch (_: DuplicateLayoutNameException) {
                    snackbarHostState.showSnackbar(resources.getString(R.string.duplicate_layout_name))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    snackbarHostState.showSnackbar(resources.getString(R.string.layout_save_error))
                }
            }
        }
    }
}

@Composable
private fun LayoutItem(
    layout: LayoutConfiguration,
    isSelected: Boolean,
    onLayoutSelected: () -> Unit,
    onEditLayout: () -> Unit,
    onDeleteLayout: () -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }
    val (mainFocusRequester, optionsFocusRequester) = remember { FocusRequester.createRefs() }
    val isCustomLayout = layout.type == LayoutConfiguration.LayoutType.CUSTOM
    val colors = me.magnum.melonds.ui.theme.watermelon
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(13.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) colors.surface3 else colors.surface2)
            .let { if (focused) it.border(2.dp, colors.red, shape) else it }
            .focusRequester(mainFocusRequester)
            .focusProperties {
                end = if (isCustomLayout) optionsFocusRequester else FocusRequester.Default
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onLayoutSelected)
            .onPreviewKeyEvent {
                if (!isCustomLayout || it.type != KeyEventType.KeyDown || it.nativeKeyEvent.repeatCount > 0) false
                else when (it.nativeKeyEvent.keyCode) {
                    AndroidKeyEvent.KEYCODE_BUTTON_X -> { onEditLayout(); true }
                    AndroidKeyEvent.KEYCODE_BUTTON_Y -> { onDeleteLayout(); true }
                    else -> false
                }
            }
            .onKeyEvent {
                if (isCustomLayout && it.type == KeyEventType.KeyDown && it.key == Key.Menu) {
                    showMenu = true
                    true
                } else {
                    false
                }
            }
            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp),
            text = layout.name.orEmpty(),
            color = colors.text,
            style = MaterialTheme.typography.body1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (isSelected) {
            Icon(
                imageVector = androidx.compose.material.icons.Icons.Filled.Check,
                contentDescription = null,
                tint = colors.green,
                modifier = Modifier.padding(horizontal = 6.dp).size(20.dp),
            )
        }

        if (isCustomLayout) {
            Box {
                IconButton(
                    modifier = Modifier
                        .focusRequester(optionsFocusRequester)
                        .focusProperties {
                            start = mainFocusRequester
                        },
                    onClick = { showMenu = true },
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.options),
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                ) {
                    DropdownMenuItem(
                        onClick = {
                            showMenu = false
                            onEditLayout()
                        },
                    ) {
                        Text(stringResource(R.string.edit))
                    }

                    DropdownMenuItem(
                        onClick = {
                            showMenu = false
                            onDeleteLayout()
                        },
                    ) {
                        Text(stringResource(R.string.delete))
                    }
                }
            }
        } else {
            // Placeholder box to ensure the UI has the same height for all items, even if they don't display the options dropdown. This height is equal to the minimum
            // interactive component size as defined by the minimumInteractiveComponentSize() modifier
            Box(Modifier.height(48.dp))
        }
    }
}

@MelonPreviewSet
@Composable
private fun PreviewLayoutsScreen() {
    MelonTheme {
        LayoutsScreenContent(
            layouts = listOf(
                LayoutConfiguration(
                    id = LayoutConfiguration.DEFAULT_ID,
                    name = "Default",
                    type = LayoutConfiguration.LayoutType.DEFAULT,
                    orientation = LayoutConfiguration.LayoutOrientation.FOLLOW_SYSTEM,
                    useCustomOpacity = false,
                    opacity = 50,
                    layoutVariants = emptyMap(),
                ),
                LayoutConfiguration(
                    id = UUID.randomUUID(),
                    name = "Custom Layout",
                    type = LayoutConfiguration.LayoutType.CUSTOM,
                    orientation = LayoutConfiguration.LayoutOrientation.FOLLOW_SYSTEM,
                    useCustomOpacity = false,
                    opacity = 50,
                    layoutVariants = emptyMap(),
                ),
            ),
            selectedLayoutId = LayoutConfiguration.DEFAULT_ID,
            onLayoutSelected = { },
            onCreateLayout = { },
            onEditLayout = { },
            onDeleteLayout = { },
            onUndoDelete = { },
            onBackClick = { }
        )
    }
}

@Composable
internal fun rememberLayoutPanelMode(
    activity: Activity,
    settingsRepository: SettingsRepository,
    selector: SecondaryDisplaySelector,
): LayoutConfiguration.LayoutPanelMode {
    fun current(): LayoutConfiguration.LayoutPanelMode =
        if (settingsRepository.getExternalDisplayMode() == ExternalDisplayMode.MELON_DUAL_DS &&
            selector.getSecondaryDisplay(activity) { GamePanelActivity.canOpen(activity, it) } != null
        ) LayoutConfiguration.LayoutPanelMode.DUAL else LayoutConfiguration.LayoutPanelMode.SINGLE
    var mode by remember(activity) { mutableStateOf(current()) }
    DisposableEffect(activity) {
        val displayManager = activity.getSystemService<DisplayManager>()
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) { mode = current() }
            override fun onDisplayRemoved(displayId: Int) { mode = current() }
            override fun onDisplayChanged(displayId: Int) { mode = current() }
        }
        displayManager?.registerDisplayListener(listener, null)
        onDispose { displayManager?.unregisterDisplayListener(listener) }
    }
    return mode
}
