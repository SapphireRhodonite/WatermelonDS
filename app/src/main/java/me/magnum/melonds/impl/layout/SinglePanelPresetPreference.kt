package me.magnum.melonds.impl.layout

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.magnum.melonds.domain.model.layout.LayoutConfiguration.LayoutPanelMode
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

internal data class SinglePanelPresetState(
    val selection: SinglePanelPreset = SinglePanelPreset.DISABLED,
    val options: SinglePanelPresetOptions = SinglePanelPresetOptions(keepRatio = false),
    val mainX: PresetAnchor = PresetAnchor.CENTER,
    val externalX: PresetAnchor = PresetAnchor.CENTER,
    val foldFirstX: PresetAnchor = PresetAnchor.CENTER,
    val foldSecondX: PresetAnchor = PresetAnchor.CENTER,
    val gapDp: Int? = null,
) {
    fun withPanelRatio(enabled: Boolean): SinglePanelPresetState = copy(options = options.copy(
        keepRatio = enabled, top = options.top.copy(fillWidth = false, fillHeight = false),
        bottom = options.bottom.copy(fillWidth = false, fillHeight = false),
    ))

    fun select(preset: SinglePanelPreset): SinglePanelPresetState =
        copy(selection = preset, options = options.onPresetSelected(preset))
}

internal class PanelRatioSession {
    data class Visit(val mode: LayoutPanelMode, val enabled: Boolean = true) {
        fun enabledFor(current: LayoutPanelMode) = current != mode || enabled
    }

    private val mutable = MutableStateFlow(Visit(LayoutPanelMode.SINGLE))
    val state = mutable.asStateFlow()

    @Synchronized
    fun enter(mode: LayoutPanelMode) {
        if (mutable.value.mode != mode) mutable.value = Visit(mode)
    }

    @Synchronized
    fun select(mode: LayoutPanelMode, enabled: Boolean) {
        if (mode.usesSessionRatio && mutable.value.mode == mode) mutable.value = Visit(mode, enabled)
    }
}

@Singleton
class SinglePanelPresetPreference @Inject constructor(
    private val preferences: SharedPreferences,
) : SharedPreferences.OnSharedPreferenceChangeListener {
    internal val panelRatio = PanelRatioSession()
    private val mutable = MutableStateFlow(read())
    internal val state = mutable.asStateFlow()

    init {
        preferences.registerOnSharedPreferenceChangeListener(this)
    }

    internal fun edit(update: (SinglePanelPresetState) -> SinglePanelPresetState) {
        synchronized(this) {
            val next = update(read())
            val encoded = JSONObject()
                .put("preset", next.selection.id)
                .put("keep", next.options.keepRatio)
                .put("integer", next.options.integerScale)
                .put("top", writeLcd(next.options.top))
                .put("bottom", writeLcd(next.options.bottom))
                .put("mainX", next.mainX.ordinal)
                .put("externalX", next.externalX.ordinal)
                .put("foldFirstX", next.foldFirstX.ordinal)
                .put("foldSecondX", next.foldSecondX.ordinal)
                .put("gap", next.gapDp ?: JSONObject.NULL)
            preferences.edit { putString(KEY, encoded.toString()) }
            mutable.value = next
        }
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
        if (key == KEY || key == null) synchronized(this) {
            mutable.value = read()
        }
    }

    private fun read(): SinglePanelPresetState {
        return runCatching {
            val stored = JSONObject(preferences.getString(KEY, "{}") ?: "{}")
            SinglePanelPresetState(
                selection = SinglePanelPreset.fromId(stored.optInt("preset", -1)),
                options = SinglePanelPresetOptions(
                    keepRatio = stored.optBoolean("keep", stored.optInt("preset", -1) in 0..2),
                    integerScale = stored.optBoolean("integer", false),
                    top = readLcd(stored.optJSONObject("top")),
                    bottom = readLcd(stored.optJSONObject("bottom")),
                ),
                mainX = PresetAnchor.entries.getOrNull(stored.optInt("mainX", 1)) ?: PresetAnchor.CENTER,
                externalX = PresetAnchor.entries.getOrNull(stored.optInt("externalX", 1)) ?: PresetAnchor.CENTER,
                foldFirstX = PresetAnchor.entries.getOrNull(stored.optInt("foldFirstX", 1)) ?: PresetAnchor.CENTER,
                foldSecondX = PresetAnchor.entries.getOrNull(stored.optInt("foldSecondX", 1)) ?: PresetAnchor.CENTER,
                gapDp = stored.optInt("gap", -1).takeIf { it in 0..24 },
            )
        }.getOrDefault(SinglePanelPresetState())
    }

    private fun readLcd(json: JSONObject?): SinglePanelLcdOptions = SinglePanelLcdOptions(
        fillWidth = json?.optBoolean("fillW") == true,
        fillHeight = json?.optBoolean("fillH") == true,
        vertical = PresetAnchor.entries.getOrNull(json?.optInt("vertical", 1) ?: 1),
        horizontal = PresetAnchor.entries.getOrNull(json?.optInt("horizontal", 1) ?: 1),
    )

    private fun writeLcd(value: SinglePanelLcdOptions) = JSONObject()
        .put("fillW", value.fillWidth)
        .put("fillH", value.fillHeight)
        .put("vertical", value.vertical?.ordinal ?: -1)
        .put("horizontal", value.horizontal?.ordinal ?: -1)

    private companion object {
        const val KEY = "single_panel_screen_preset_options"
    }
}
