package me.magnum.melonds.ui.layouts

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import me.magnum.melonds.ui.layouts.model.SelectedLayout
import me.magnum.melonds.domain.model.DualScreenPreset
import me.magnum.melonds.domain.model.layout.LayoutConfiguration
import me.magnum.melonds.domain.repositories.SettingsRepository
import me.magnum.melonds.impl.layout.SecondaryDisplaySelector
import me.magnum.melonds.impl.layout.SinglePanelPreset
import me.magnum.melonds.impl.layout.observeFoldWindow
import androidx.compose.runtime.remember
import me.magnum.melonds.impl.layout.SinglePanelPresetPreference
import me.magnum.melonds.ui.layouts.ui.LayoutsScreen
import me.magnum.melonds.ui.layouts.ui.rememberLayoutPanelMode
import javax.inject.Inject
import me.magnum.melonds.ui.layouts.viewmodel.LayoutSelectorViewModel
import me.magnum.melonds.ui.theme.MelonTheme

@AndroidEntryPoint
class LayoutSelectorActivity : AppCompatActivity() {
    companion object {
        const val KEY_SELECTED_LAYOUT_ID = "selected_layout_id"
    }

    private val viewModel by viewModels<LayoutSelectorViewModel>()
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var secondaryDisplaySelector: SecondaryDisplaySelector
    @Inject lateinit var singlePanelPresetPreference: SinglePanelPresetPreference

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        setContent {
            MelonTheme {
                val displayMode = rememberLayoutPanelMode(this, settingsRepository, secondaryDisplaySelector)
                val single by singlePanelPresetPreference.state.collectAsState()
                val dual by settingsRepository.observeDualScreenPreset().collectAsState(initial = settingsRepository.getDualScreenPreset())
                val foldWindow by remember { observeFoldWindow(window.decorView, settingsRepository, secondaryDisplaySelector) }.collectAsState(initial = null)
                val fold by remember { settingsRepository.observeFoldableLayoutSettings() }.collectAsState(initial = settingsRepository.getFoldableLayoutSettings())
                val window = foldWindow ?: return@MelonTheme
                val mode = LayoutConfiguration.LayoutPanelMode.forWindow(displayMode == LayoutConfiguration.LayoutPanelMode.DUAL, window.interiorDensity != null)
                val showSelection = when (mode) {
                    LayoutConfiguration.LayoutPanelMode.SINGLE -> single.selection == SinglePanelPreset.DISABLED
                    LayoutConfiguration.LayoutPanelMode.FOLD -> single.selection == SinglePanelPreset.DISABLED && fold.preset == DualScreenPreset.OFF
                    LayoutConfiguration.LayoutPanelMode.DUAL -> dual == DualScreenPreset.OFF
                }
                LayoutsScreen(
                    viewModel = viewModel,
                    panelMode = mode,
                    showActiveSelection = showSelection,
                    onNavigateBack = ::finish,
                )
            }
        }

        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.selectedLayoutId.collect {
                    val intent = Intent().apply {
                        putExtra(KEY_SELECTED_LAYOUT_ID, it.layoutId?.toString())
                    }
                    setResult(RESULT_OK, intent)

                    if (it.reason == SelectedLayout.SelectionReason.SELECTED_BY_USER) {
                        finish()
                    }
                }
            }
        }
    }
}