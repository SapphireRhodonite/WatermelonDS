package me.magnum.melonds.impl.layout

import android.app.Activity
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import android.view.Display
import android.view.View
import androidx.core.content.ContextCompat
import androidx.window.layout.WindowMetricsCalculator
import android.hardware.display.DisplayManager
import me.magnum.melonds.domain.repositories.SettingsRepository
import me.magnum.melonds.domain.model.ExternalDisplayMode
import me.magnum.melonds.impl.layout.devicemapper.isBuiltInPanel
import androidx.window.WindowSdkExtensions
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import me.magnum.melonds.domain.model.Rect
import me.magnum.melonds.domain.model.layout.ScreenFold
import me.magnum.melonds.domain.model.ui.Orientation

internal data class FoldWindow(val interiorDensity: Float?, val seams: List<ScreenFold>)

internal fun Activity.observeFoldWindow(view: View, settings: SettingsRepository, selector: SecondaryDisplaySelector): Flow<FoldWindow> {
    val tracker = WindowInfoTracker.getOrCreate(this)
    var foldable = supportsFoldedWindows(tracker)
    val viewBounds = callbackFlow {
        val origin = IntArray(2)
        fun updateBounds() {
            view.getLocationInWindow(origin)
            trySend(Rect(origin[0], origin[1], view.width, view.height))
        }
        val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateBounds() }
        view.addOnLayoutChangeListener(listener)
        updateBounds()
        val displays = getSystemService(DisplayManager::class.java)
        val displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = updateBounds()
            override fun onDisplayRemoved(displayId: Int) = updateBounds()
            override fun onDisplayChanged(displayId: Int) = updateBounds()
        }
        displays.registerDisplayListener(displayListener, null)
        awaitClose {
            view.removeOnLayoutChangeListener(listener)
            displays.unregisterDisplayListener(displayListener)
        }
    }
    return combine(tracker.windowLayoutInfo(this), viewBounds, settings.observeExternalDisplayMode()) { info, bounds, mode ->
        if (mode == ExternalDisplayMode.MIRROR && selector.getSecondaryDisplay(this) != null) {
            return@combine FoldWindow(null, emptyList())
        }
        val features = info.displayFeatures.filterIsInstance<FoldingFeature>()
        val display = ContextCompat.getDisplayOrDefault(this)
        val internal = display.displayId == Display.DEFAULT_DISPLAY || display.isBuiltInPanel()
        val density = view.resources.displayMetrics.density
        val crossing = features.filter { feature ->
            val rect = feature.bounds
            if (feature.orientation == FoldingFeature.Orientation.HORIZONTAL) {
                rect.width() > 0 && rect.top > bounds.y && rect.bottom < bounds.bottom && rect.left <= bounds.x && rect.right >= bounds.right
            } else {
                rect.height() > 0 && rect.left > bounds.x && rect.right < bounds.right && rect.top <= bounds.y && rect.bottom >= bounds.bottom
            }
        }
        foldable = foldable || (internal && crossing.isNotEmpty())
        val shortestDp = if (internal && foldable && features.isEmpty()) {
            val maximum = WindowMetricsCalculator.getOrCreate().computeMaximumWindowMetrics(this).bounds
            minOf(maximum.width(), maximum.height()) / density
        } else 0f
        if (!isFoldInterior(internal, crossing.isNotEmpty(), foldable, shortestDp)) {
            return@combine FoldWindow(null, emptyList())
        }
        val seams = crossing.mapNotNull { feature ->
            val fold = feature.bounds
            if (!feature.isSeparating && (feature.occlusionType != FoldingFeature.OcclusionType.FULL || fold.isEmpty)) return@mapNotNull null
            val orientation = if (feature.orientation == FoldingFeature.Orientation.HORIZONTAL) Orientation.LANDSCAPE else Orientation.PORTRAIT
            val localBounds = when (orientation) {
                Orientation.LANDSCAPE -> {
                    if (fold.left > bounds.x || fold.right < bounds.right || fold.top <= bounds.y || fold.bottom >= bounds.bottom) return@mapNotNull null
                    Rect(0, fold.top - bounds.y, bounds.width, fold.height())
                }
                Orientation.PORTRAIT -> {
                    if (fold.top > bounds.y || fold.bottom < bounds.bottom || fold.left <= bounds.x || fold.right >= bounds.right) return@mapNotNull null
                    Rect(fold.left - bounds.x, 0, fold.width(), bounds.height)
                }
            }
            ScreenFold(orientation, ScreenFold.FoldType.SEAMLESS, localBounds)
        }
        FoldWindow(density, seams)
    }.distinctUntilChanged()
}

@Suppress("RequiresWindowSdk")
private fun Activity.supportsFoldedWindows(tracker: WindowInfoTracker): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        (packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE) ||
            getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE) != null)
    ) return true
    if (WindowSdkExtensions.getInstance().extensionVersion >= 6) {
        return tracker.supportedPostures.isNotEmpty()
    }
    return false
}
