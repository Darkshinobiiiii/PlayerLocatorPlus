package sh.sit.plp

import com.mojang.datafixers.util.Either
import net.fabricmc.api.ClientModInitializer
import net.minecraft.client.DeltaTracker
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.PlayerFaceExtractor
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.client.renderer.entity.LivingEntityRenderer
import net.minecraft.resources.Identifier
import net.minecraft.util.profiling.Profiler
import net.minecraft.world.level.GameType
import net.minecraft.world.waypoints.PartialTickSupplier
import net.minecraft.world.waypoints.TrackedWaypoint
import sh.sit.plp.PlayerLocatorPlus.config
import sh.sit.plp.config.ConfigManager
import sh.sit.plp.config.ModConfig
import sh.sit.plp.util.Animatable
import sh.sit.plp.util.ColorUtils
import sh.sit.plp.util.MathUtils
import java.util.*
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * A restyle of the vanilla locator bar. Every marker comes from the data the server sends for that bar,
 * so nothing shows while the locator_bar gamerule is off.
 */
object PlayerLocatorPlusClient : ClientModInitializer {
    private val EXPERIENCE_BAR_BACKGROUND_TEXTURE = texture("hud/empty_bar")
    private val PLAYER_MARK_TEXTURE = texture("hud/player_mark")
    private val PLAYER_MARK_UP_TEXTURE = texture("hud/player_mark_up")
    private val PLAYER_MARK_DOWN_TEXTURE = texture("hud/player_mark_down")
    private val PLAYER_MARK_WHITE_OUTLINE_TEXTURE = texture("hud/player_mark_white_outline")
    private val PLAYER_MARK_TEXTURES = Array(7) { texture("hud/player_mark_$it") }

    private const val NAME_PLAQUE_PADDING_X = 4
    private const val NAME_PLAQUE_PADDING_Y = 2
    private const val NAME_PLAQUE_MARGIN = 2
    private const val NAME_PLAQUE_OVERLAP_THRESHOLD = 2

    private const val HUD_OFFSET_TOTAL = 16f
    private var hudOffset = Animatable(0f)

    // for mixin
    val currentHudOffset get() = hudOffset.currentValue

    private data class Marker(
        val playerUuid: UUID,
        /** degrees from where the camera looks, positive is to the right */
        val angle: Double,
        /** in blocks */
        val distance: Float,
        val color: Int,
        val height: TrackedWaypoint.PitchDirection,
    )

    private data class NamePlaque(
        val x: Int,
        val playerName: String,
        val progress: Double
    )

    private fun texture(path: String) = Identifier.fromNamespaceAndPath(PlayerLocatorPlus.MOD_ID, path)

    override fun onInitializeClient() {
        ConfigManager.init()
    }

    fun isBarVisible(): Boolean {
        val client = Minecraft.getInstance()

        val player = client.player ?: return false
        val interactionManager = client.gameMode ?: return false
        val hud = client.gui.hud

        // hide when disabled
        if (!config.visible) {
            return false
        }
        // hide in F1
        if (hud.isHidden) {
            return false
        }
        // same as vanilla: nothing on the locator bar, no bar
        if (!config.visibleEmpty && !hasLocatorData(client)) {
            return false
        }
        // hide in spectator mode when the spectator menu is not open
        if (
            interactionManager.playerMode == GameType.SPECTATOR &&
            !hud.spectatorGui.isMenuActive &&
            !config.alwaysVisibleInSpectator
        ) {
            return false
        }

        return true
    }

    private fun hasLocatorData(client: Minecraft): Boolean {
        val camera = client.cameraEntity ?: return false
        var found = false
        client.connection?.waypointManager?.forEachWaypoint(camera) {
            if (it.id().left().orElse(null) != camera.uuid) found = true
        }
        return found
    }

    /** Everything the vanilla locator bar would show. */
    private fun getMarkers(client: Minecraft, tickCounter: DeltaTracker): List<Marker> {
        val level = client.level ?: return emptyList()
        val camera = client.cameraEntity ?: return emptyList()
        val connection = client.connection ?: return emptyList()
        val tickManager = level.tickRateManager()
        val partialTickSupplier = PartialTickSupplier { entity ->
            tickCounter.getGameTimeDeltaPartialTick(!tickManager.isEntityFrozen(entity))
        }

        val markers = mutableListOf<Marker>()
        connection.waypointManager.forEachWaypoint(camera) { waypoint ->
            val uuid = Either.unwrap(waypoint.id().mapRight {
                UUID.nameUUIDFromBytes("plp-marker:$it".toByteArray())
            })
            if (uuid == camera.uuid) return@forEachWaypoint

            val angle = waypoint.yawAngleToCamera(level, client.gameRenderer.mainCamera(), partialTickSupplier)
            val height = waypoint.pitchDirectionToCamera(level, client.gameRenderer, partialTickSupplier)

            var distanceSquared = waypoint.distanceSquared(camera)
            if (distanceSquared == Double.POSITIVE_INFINITY) {
                // vanilla thinks the distance is +infinity when the player is >322 blocks away
                // 110224 = 332^2
                distanceSquared = 110224.0
            }

            val iconColor = waypoint.icon().color
            val color = if (connection.getPlayerInfo(uuid) == null) {
                iconColor.orElse(config.constantColor)
            } else {
                when (config.colorMode) {
                    ModConfig.ColorMode.UUID -> ColorUtils.uuidToColor(uuid)
                    ModConfig.ColorMode.TEAM_COLOR -> iconColor.orElse(0xFFFFFF)
                    ModConfig.ColorMode.CONSTANT -> config.constantColor
                }
            }

            markers.add(Marker(uuid, angle.toDouble(), sqrt(distanceSquared).toFloat(), color, height))
        }
        return markers
    }

    fun render(context: GuiGraphicsExtractor, tickCounter: DeltaTracker) {
        val client = Minecraft.getInstance()
        if (!isBarVisible()) {
            // don't leave the HUD pushed up if the bar goes away while Tab is held
            hudOffset.targetValue = 0f
            hudOffset.updateValues(client.frameTimeNs / 1000000f)
            return
        }

        val player = client.player ?: return
        val interactionManager = client.gameMode ?: return

        Profiler.get().push("plp")

        val barWidth = 182
        val x = context.guiWidth() / 2 - 91
        val y = context.guiHeight() - 32 + 3

        val barRendered = player.jumpableVehicle() != null || interactionManager.hasExperience()
        if (!barRendered) {
            context.blitSprite(RenderPipelines.GUI_TEXTURED, EXPERIENCE_BAR_BACKGROUND_TEXTURE, x, y, barWidth, 5)
        }

        val namePlaques = mutableListOf<NamePlaque>()

        val isTabPressed = client.options.keyPlayerList.isDown

        val horizontalFov = MathUtils.calculateHorizontalFov(
            verticalFov = client.options.fov().get(),
            width = context.guiWidth(),
            height = context.guiHeight()
        )

        for (marker in getMarkers(client, tickCounter)) {
            val progress = (marker.angle + horizontalFov / 2) / horizontalFov
            if (progress !in 0.0..1.0) {
                continue
            }

            val markX = x + (progress * barWidth.toFloat()).roundToInt() - 4

            val showHeadIcon = config.alwaysShowHeads || (config.showHeadsOnTab && isTabPressed)

            val playerListEntry = client.connection?.getPlayerInfo(marker.playerUuid)

            val opacity = if (config.fadeMarkers) {
                val dist = marker.distance.coerceIn(config.fadeStart.toFloat(), config.fadeEnd.toFloat())
                val fadeProgress = 1 - (dist - config.fadeStart) / (config.fadeEnd - config.fadeStart)
                (((1 - config.fadeEndOpacity) * fadeProgress + config.fadeEndOpacity) * 255).roundToInt()
            } else {
                255
            }
            val color = (opacity shl 24) or (marker.color and 0xFFFFFF)

            // store marker information for name plaque rendering later
            if (playerListEntry != null && config.showNamesOnTab) {
                namePlaques.add(
                    NamePlaque(
                        x = markX,
                        playerName = playerListEntry.profile.name,
                        progress = progress
                    )
                )
            }

            if (playerListEntry == null || !showHeadIcon) {
                val markTexture = if (config.shrinkMarkers) {
                    val dist = marker.distance.coerceIn(config.shrinkStart.toFloat(), config.shrinkEnd.toFloat())
                    val shrinkProgress = (dist - config.shrinkStart) / (config.shrinkEnd - config.shrinkStart)
                    val textureIdx = (shrinkProgress * PLAYER_MARK_TEXTURES.size).toInt()
                        .coerceAtMost(PLAYER_MARK_TEXTURES.size - 1)
                    PLAYER_MARK_TEXTURES[textureIdx]
                } else {
                    PLAYER_MARK_TEXTURE
                }

                context.blitSprite(RenderPipelines.GUI_TEXTURED, markTexture, markX, y - 1, 7, 7, color)
            } else {
                context.blitSprite(RenderPipelines.GUI_TEXTURED, PLAYER_MARK_WHITE_OUTLINE_TEXTURE, markX, y - 1, 7, 7, color)

                PlayerFaceExtractor.extractRenderState(
                    /* graphics = */ context,
                    /* texture = */ playerListEntry.skin.body.texturePath(),
                    /* x = */ markX + 1,
                    /* y = */ y,
                    /* size = */ 5,
                    /* hat = */ playerListEntry.showHat(),
                    /* flip = */ LivingEntityRenderer.isUpsideDownName(playerListEntry.profile.name),
                    /* color = */ -1
                )
            }

            if (config.showHeight) {
                if (marker.height == TrackedWaypoint.PitchDirection.UP) {
                    context.blitSprite(RenderPipelines.GUI_TEXTURED, PLAYER_MARK_UP_TEXTURE, markX + 1, y - 5, 5, 4)
                } else if (marker.height == TrackedWaypoint.PitchDirection.DOWN) {
                    context.blitSprite(RenderPipelines.GUI_TEXTURED, PLAYER_MARK_DOWN_TEXTURE, markX + 1, y + 7, 5, 4)
                }
            }
        }

        hudOffset.targetValue = if (isTabPressed && config.showNamesOnTab && namePlaques.isNotEmpty()) {
            HUD_OFFSET_TOTAL
        } else {
            0f
        }
        hudOffset.updateValues(client.frameTimeNs / 1000000f)

        val fadeProgress = round(hudOffset.currentValue / HUD_OFFSET_TOTAL * 255f) / 255f

        if (namePlaques.isNotEmpty() && fadeProgress > 0) {
            Profiler.get().push("plp-names")
            renderPlayerNamePlaques(context, namePlaques, y, fadeProgress)
            Profiler.get().pop()
        }

        Profiler.get().pop()
    }

    private fun renderPlayerNamePlaques(
        context: GuiGraphicsExtractor,
        markers: List<NamePlaque>,
        barY: Int,
        fadeProgress: Float = 1f
    ) {
        val textRenderer = Minecraft.getInstance().font

        // sort markers by their distance from the center (closest first)
        val sortedMarkers = markers.sortedBy {
            abs(it.progress - 0.5)
        }

        // determine which markers should be visible
        val visibleMarkers = mutableListOf<Pair<NamePlaque, IntRange>>()

        for (marker in sortedMarkers) {
            val textWidth = textRenderer.width(marker.playerName)
            val plaqueWidth = textWidth + NAME_PLAQUE_PADDING_X * 2

            val plaqueX = marker.x - plaqueWidth / 2 + 4
            val plaqueXRange = plaqueX..(plaqueX + plaqueWidth)

            val overlap = visibleMarkers.any { (_, range) ->
                range.first - NAME_PLAQUE_OVERLAP_THRESHOLD <= plaqueXRange.last &&
                range.last + NAME_PLAQUE_OVERLAP_THRESHOLD >= plaqueXRange.first
            }

            if (!overlap) {
                visibleMarkers.add(marker to plaqueXRange)
            }
        }

        // render markers in visibleMarkers
        for ((marker, _) in visibleMarkers) {
            val textWidth = textRenderer.width(marker.playerName)
            val plaqueWidth = textWidth + NAME_PLAQUE_PADDING_X * 2
            val plaqueHeight = textRenderer.lineHeight + NAME_PLAQUE_PADDING_Y * 2

            val plaqueX = marker.x - plaqueWidth / 2 + 4
            val plaqueY = barY - plaqueHeight - NAME_PLAQUE_MARGIN

            val bgAlpha = (192 * fadeProgress).roundToInt()
            val textAlpha = (255 * fadeProgress).roundToInt()

            if (bgAlpha > 0) context.fill(
                plaqueX,
                plaqueY,
                plaqueX + plaqueWidth,
                plaqueY + plaqueHeight,
                (bgAlpha shl 24)
            )

            // for some reason, if the opacity is under 4, drawText just assumes the color does not include alpha
            if (textAlpha > 3) context.text(
                textRenderer,
                marker.playerName,
                plaqueX + NAME_PLAQUE_PADDING_X,
                plaqueY + NAME_PLAQUE_PADDING_Y,
                (textAlpha shl 24) or 0xFFFFFF,
                false
            )
        }
    }
}
