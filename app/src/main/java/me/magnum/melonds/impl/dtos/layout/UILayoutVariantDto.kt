package me.magnum.melonds.impl.dtos.layout

import com.google.gson.annotations.SerializedName
import me.magnum.melonds.domain.model.layout.UILayoutVariant

data class UILayoutVariantDto(
    @SerializedName("uiSize")
    val uiSize: PointDto,
    @SerializedName("insets")
    val insets: InsetsDto,
    @SerializedName("orientation")
    val orientation: String,
    @SerializedName("folds")
    val folds: List<ScreenFoldDto>,
    @SerializedName("displays")
    val displays: LayoutDisplayPairDto,
    @SerializedName("foldInterior") val foldInterior: Boolean? = null,
) {

    fun toModel(): UILayoutVariant {
        return UILayoutVariant(
            uiSize.toModel(),
            insets.toModel(),
            enumValueOf(orientation),
            folds.map {
                it.toModel()
            },
            displays.toModel(),
            foldInterior == true,
        )
    }

    companion object {
        fun fromModel(uiLayoutVariant: UILayoutVariant): UILayoutVariantDto {
            return UILayoutVariantDto(
                PointDto.fromModel(uiLayoutVariant.uiSize),
                InsetsDto.fromModel(uiLayoutVariant.uiInsets),
                uiLayoutVariant.orientation.name,
                uiLayoutVariant.folds.map {
                    ScreenFoldDto.fromModel(it)
                },
                LayoutDisplayPairDto.fromModel(uiLayoutVariant.displays),
                true.takeIf { uiLayoutVariant.foldInterior },
            )
        }
    }
}