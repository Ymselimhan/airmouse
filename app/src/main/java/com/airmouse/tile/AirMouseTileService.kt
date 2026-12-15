package com.airmouse.tile

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.airmouse.MainActivity
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * Wear OS Tile Service — shows a quick-launch tile on the watch face.
 *
 * Displays a simple "AirMouse" tile with the mouse icon.
 * Tapping anywhere on it opens the main activity.
 */
class AirMouseTileService : TileService() {

    companion object {
        private const val RESOURCES_VERSION = "1"
    }

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setTileTimeline(
                TimelineBuilders.Timeline.Builder()
                    .addTimelineEntry(
                        TimelineBuilders.TimelineEntry.Builder()
                            .setLayout(
                                LayoutElementBuilders.Layout.Builder()
                                    .setRoot(createTileLayout())
                                    .build()
                            )
                            .build()
                    )
                    .build()
            )
            .build()

        return Futures.immediateFuture(tile)
    }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> {
        return Futures.immediateFuture(
            ResourceBuilders.Resources.Builder()
                .setVersion(RESOURCES_VERSION)
                .build()
        )
    }

    private fun createTileLayout(): LayoutElementBuilders.LayoutElement {
        // Launch intent for the main activity
        val launchAction = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName(MainActivity::class.java.name)
                    .build()
            )
            .build()

        val clickable = ModifiersBuilders.Clickable.Builder()
            .setOnClick(launchAction)
            .setId("open_airmouse")
            .build()

        val modifiers = ModifiersBuilders.Modifiers.Builder()
            .setClickable(clickable)
            .setBackground(
                ModifiersBuilders.Background.Builder()
                    .setColor(argb(0xFF0A1628.toInt()))
                    .setCorner(
                        ModifiersBuilders.Corner.Builder()
                            .setRadius(dp(999f))
                            .build()
                    )
                    .build()
            )
            .setPadding(
                ModifiersBuilders.Padding.Builder()
                    .setAll(dp(12f))
                    .build()
            )
            .build()

        // Mouse emoji
        val mouseIcon = LayoutElementBuilders.Text.Builder()
            .setText("🖱️")
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder()
                    .setSize(sp(32f))
                    .build()
            )
            .build()

        // App name
        val appName = LayoutElementBuilders.Text.Builder()
            .setText("AirMouse")
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder()
                    .setSize(sp(14f))
                    .setColor(argb(0xFF00D2FF.toInt()))
                    .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                    .build()
            )
            .build()

        // Subtitle
        val subtitle = LayoutElementBuilders.Text.Builder()
            .setText("Başlatmak için dokun")
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder()
                    .setSize(sp(10f))
                    .setColor(argb(0xFF6A7A8A.toInt()))
                    .build()
            )
            .build()

        // Spacers
        val spacer = LayoutElementBuilders.Spacer.Builder()
            .setHeight(dp(4f))
            .build()

        val smallSpacer = LayoutElementBuilders.Spacer.Builder()
            .setHeight(dp(2f))
            .build()

        // Column layout
        return LayoutElementBuilders.Box.Builder()
            .setWidth(dp(180f))
            .setHeight(dp(180f))
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(modifiers)
            .addContent(
                LayoutElementBuilders.Column.Builder()
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .addContent(mouseIcon)
                    .addContent(spacer)
                    .addContent(appName)
                    .addContent(smallSpacer)
                    .addContent(subtitle)
                    .build()
            )
            .build()
    }
}
