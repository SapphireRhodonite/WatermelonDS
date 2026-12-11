package me.magnum.melonds.impl.layout

import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import me.magnum.melonds.domain.model.layout.ScreenGap
import me.magnum.melonds.domain.model.Point
import me.magnum.melonds.domain.model.Rect
import me.magnum.melonds.domain.model.layout.Insets
import me.magnum.melonds.domain.model.layout.LayoutConfiguration
import me.magnum.melonds.domain.model.layout.LayoutDisplayPair
import me.magnum.melonds.domain.model.layout.ScreenFold
import me.magnum.melonds.domain.model.layout.ScreenLayout
import me.magnum.melonds.domain.model.layout.UILayout
import me.magnum.melonds.domain.model.layout.UILayoutVariant
import me.magnum.melonds.domain.model.ui.Orientation
import kotlin.time.Duration.Companion.milliseconds

@OptIn(FlowPreview::class)
class UILayoutProvider(private val defaultLayoutProvider: DefaultLayoutProvider) {

    private val currentUiSize = MutableStateFlow<Point?>(null)
    private val currentUiInsets = MutableStateFlow<Insets?>(null)
    private val currentOrientation = MutableStateFlow<Orientation?>(null)
    private val currentFolds = MutableStateFlow<FoldWindow?>(null)
    private val currentDisplays = MutableStateFlow<LayoutDisplayPair?>(null)

    private val currentLayoutVariant = combine(currentUiSize, currentUiInsets, currentOrientation, currentFolds, currentDisplays) { size, insets, orientation, folds, displays ->
        if (size == null || insets == null || orientation == null || folds == null || displays == null) {
            null
        } else {
            val usableFolds = folds.seams.filter { fold ->
                when (fold.orientation) {
                    Orientation.LANDSCAPE -> fold.foldBounds.y > insets.top && fold.foldBounds.bottom < size.y - insets.bottom
                    Orientation.PORTRAIT -> fold.foldBounds.x > insets.left && fold.foldBounds.right < size.x - insets.right
                }
            }
            UILayoutVariant(size, insets, orientation, usableFolds, displays, folds.interiorDensity != null && displays.secondaryScreenDisplay == null)
        }
    }.distinctUntilChanged().debounce(50.milliseconds)

    private val _currentLayoutConfiguration = MutableStateFlow<LayoutConfiguration?>(null)

    fun currentLayout(screenGap: Flow<ScreenGap> = flowOf(ScreenGap.OFF)) = combine(_currentLayoutConfiguration, currentLayoutVariant, screenGap) { layoutConfiguration, variant, gap ->
        if (layoutConfiguration == null || variant == null) {
            null
        } else {
            variant to getOptimalLayoutForVariant(layoutConfiguration, variant, gap)
        }
    }

    fun updateCurrentOrientation(orientation: Orientation) {
        currentOrientation.value = orientation
    }

    fun updateUiSize(width: Int, height: Int) {
        currentUiSize.value = Point(width, height)
    }

    fun updateUiInsets(insets: Insets) {
        currentUiInsets.value = insets
    }

    internal fun updateFolds(folds: FoldWindow) {
        currentFolds.value = folds
    }

    fun updateDisplays(displays: LayoutDisplayPair) {
        currentDisplays.value = displays
    }

    fun setCurrentLayoutConfiguration(layoutConfiguration: LayoutConfiguration) {
        _currentLayoutConfiguration.value = layoutConfiguration
    }

    private fun getOptimalLayoutForVariant(layoutConfiguration: LayoutConfiguration, variant: UILayoutVariant, gap: ScreenGap): UILayout {
        if (!layoutConfiguration.isAvailableIn(LayoutConfiguration.LayoutPanelMode.forVariant(variant))) {
            return defaultLayoutProvider.buildDefaultLayout(variant, gap)
        }
        val exactLayoutMatch = layoutConfiguration.layoutVariants[variant]
        if (exactLayoutMatch != null) {
            return populateLayoutIfRequired(exactLayoutMatch, variant)
        }

        val mode = LayoutConfiguration.LayoutPanelMode.forVariant(variant)
        val compatible = layoutConfiguration.layoutVariants.filterKeys { LayoutConfiguration.LayoutPanelMode.forVariant(it) == mode }
        val bestLayoutVariant = findSimilarLayoutVariant(layoutConfiguration.copy(layoutVariants = compatible), variant)
        if (bestLayoutVariant != null) {
            return populateLayoutIfRequired(bestLayoutVariant, variant)
        }

        val effectiveGap = if (variant.supportsScreenGap(layoutConfiguration.type)) gap else ScreenGap.OFF
        return defaultLayoutProvider.buildDefaultLayout(variant, effectiveGap)
    }

    /**
     * Populates the given [layout] with default components if they were not placed by the user.
     */
    private fun populateLayoutIfRequired(layout: UILayout, variant: UILayoutVariant): UILayout {
        val mainScreenRequiresDefaultLayout = layout.mainScreenLayout.components == null
        val secondaryScreenRequiresDefaultLayout = layout.secondaryScreenLayout.components == null && variant.displays.secondaryScreenDisplay != null
        val requiresDefaultLayout = mainScreenRequiresDefaultLayout || secondaryScreenRequiresDefaultLayout

        return if (requiresDefaultLayout) {
            val defaultLayout = defaultLayoutProvider.buildDefaultLayout(variant)
            val mainScreenLayout = if (mainScreenRequiresDefaultLayout) {
                layout.mainScreenLayout.copy(components = defaultLayout.mainScreenLayout.components)
            } else {
                layout.mainScreenLayout
            }
            val secondaryScreenLayout = if (secondaryScreenRequiresDefaultLayout) {
                layout.secondaryScreenLayout.copy(components = defaultLayout.secondaryScreenLayout.components)
            } else {
                layout.secondaryScreenLayout
            }
            UILayout(mainScreenLayout, secondaryScreenLayout)
        } else {
            layout
        }
    }

    /**
     * Attempts to find a layout variant compatible with the given [variant]. If an exact match isn't available, this method falls back to any variant that shares the same orientation, ignoring size differences.
     */
    private fun findSimilarLayoutVariant(
        layoutConfiguration: LayoutConfiguration,
        variant: UILayoutVariant,
    ): UILayout? {
        if (variant.displays.secondaryScreenDisplay != null) {
            // The device has 2 displays. Try to find an equal layout with the screens swapped. Strip remaining variant information since it only refers to the main screen
            val swappedDisplayVariant = variant.copy(
                uiSize = Point(),
                orientation = Orientation.PORTRAIT,
                folds = emptyList(),
                displays = variant.displays.copy(
                    mainScreenDisplay = variant.displays.secondaryScreenDisplay,
                    secondaryScreenDisplay = variant.displays.mainScreenDisplay,
                ),
            )
            val swappedDisplaysLayoutConfigurationVariants = layoutConfiguration.layoutVariants.map {
                it.key.copy(uiSize = Point(), orientation = Orientation.PORTRAIT, folds = emptyList()) to it.value
            }.toMap()
            val swappedDisplayMatch = swappedDisplaysLayoutConfigurationVariants[swappedDisplayVariant]
            if (swappedDisplayMatch != null) {
                // Swap the layouts so that they match the original configuration
                return swappedDisplayMatch.copy(
                    mainScreenLayout = swappedDisplayMatch.secondaryScreenLayout,
                    secondaryScreenLayout = swappedDisplayMatch.mainScreenLayout,
                )
            }

            // Try to find a similar secondary display configuration (same display type and size). Strip identifying information to compare display specs
            val strippedDisplayInformation = variant.displays.copy(
                secondaryScreenDisplay = variant.displays.secondaryScreenDisplay.copy(id = -1),
            )
            val strippedLayoutConfigurationVariants = layoutConfiguration.layoutVariants.map {
                val strippedDisplays = it.key.displays.copy(
                    secondaryScreenDisplay = it.key.displays.secondaryScreenDisplay?.copy(id = -1),
                )
                it.key.copy(displays = strippedDisplays) to it.value
            }.toMap()

            val simplifiedVariant = variant.copy(displays = strippedDisplayInformation)
            val equivalentMatch = strippedLayoutConfigurationVariants[simplifiedVariant]
            if (equivalentMatch != null) {
                return equivalentMatch
            }

            // Find a layout without a secondary display but with a comparable main screen configuration. Reuse the main screen config, but adjust screen components to match
            // the default layout
            val noSecondaryDisplayVariant = variant.copy(displays = variant.displays.copy(secondaryScreenDisplay = null))
            val noSecondaryDisplayMatch = layoutConfiguration.layoutVariants[noSecondaryDisplayVariant]
            if (noSecondaryDisplayMatch != null) {
                // Copy screen layouts from the default layout
                val defaultLayout = defaultLayoutProvider.buildDefaultLayout(variant)
                val mainScreenLayoutComponents = noSecondaryDisplayMatch.mainScreenLayout.components.orEmpty().toMutableList().apply {
                    removeAll { it.isScreen() }
                    defaultLayout.mainScreenLayout.components?.filter { it.isScreen() }?.let {
                        addAll(0, it)
                    }
                }
                val mainScreenLayout = noSecondaryDisplayMatch.mainScreenLayout.copy(components = mainScreenLayoutComponents)
                return noSecondaryDisplayMatch.copy(
                    mainScreenLayout = mainScreenLayout,
                    secondaryScreenLayout = defaultLayout.secondaryScreenLayout,
                )
            }
        }

        val bestVariant = layoutConfiguration.layoutVariants.entries.firstOrNull {
            val stored = it.key
            val compatiblePosture = variant.displays.secondaryScreenDisplay != null ||
                (stored.displays.secondaryScreenDisplay == null && stored.folds.filter { fold -> fold.type == ScreenFold.FoldType.SEAMLESS } == variant.folds)
            compatiblePosture && stored.orientation == variant.orientation && stored.uiSize == variant.uiSize
        }
        if (bestVariant != null) {
            if (bestVariant.key.uiInsets == variant.uiInsets) {
                return bestVariant.value
            }

            // If insets don't match, check if they are rotated 180º
            val rotatedInsets = with(bestVariant.key.uiInsets) {
                Insets(left = right, top = bottom, right = left, bottom = top)
            }
            if (rotatedInsets == variant.uiInsets) {
                val layoutBounds = getLayoutBoundingRect(bestVariant.value.mainScreenLayout)
                if (layoutBounds == null) {
                    // Layout has no components. Use it just for the background
                    return bestVariant.value
                }

                val safeUiWidth = bestVariant.key.uiSize.x - (bestVariant.key.uiInsets.left + bestVariant.key.uiInsets.right)
                val safeUiHeight = bestVariant.key.uiSize.y - (bestVariant.key.uiInsets.top + bestVariant.key.uiInsets.bottom)
                val safeUiBounds = Rect(bestVariant.key.uiInsets.left, bestVariant.key.uiInsets.top, safeUiWidth, safeUiHeight)
                // Check if the layout fits inside the safe UI bounds
                if (safeUiBounds.contains(layoutBounds)) {
                    // Offset components to adjust to new UI insets
                    val offset = -bestVariant.key.uiInsets.left + bestVariant.key.uiInsets.right
                    val offsetComponents = bestVariant.value.mainScreenLayout.components?.map {
                        it.copy(rect = it.rect.copy(x = it.rect.x + offset))
                    }

                    return bestVariant.value.copy(mainScreenLayout = bestVariant.value.mainScreenLayout.copy(components = offsetComponents))
                } else {
                    // Layout components extend into the UI insets. Use it anyway as is since the customization could be important to the user
                    return bestVariant.value
                }
            }
        }

        return null
    }

    private fun getLayoutBoundingRect(layout: ScreenLayout): Rect? {
        if (layout.components.isNullOrEmpty()) {
            return null
        }

        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = 0
        var maxY = 0

        layout.components.forEach {
            minX = minOf(minX, it.rect.x)
            minY = minOf(minY, it.rect.y)
            maxX = maxOf(maxX, it.rect.right)
            maxY = maxOf(maxY, it.rect.bottom)
        }

        val boundsWidth = maxX - minX
        val boundsHeight = maxY - minY
        return Rect(minX, minY, boundsWidth, boundsHeight)
    }
}
