package sh.sit.plp;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.waypoints.PartialTickSupplier;
import net.minecraft.world.waypoints.TrackedWaypoint;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Vanilla locator markers on the XP bar, and heads and names while the player list key is held. */
public final class LocatorOverlay {
	private static final Identifier ARROW_UP = Identifier.withDefaultNamespace("hud/locator_bar_arrow_up");
	private static final Identifier ARROW_DOWN = Identifier.withDefaultNamespace("hud/locator_bar_arrow_down");
	/** how far the HUD moves up, a little more when a name has to clear an up arrow */
	private static int lift = 16;

	/** set by the HUD mixin: the XP bar is the bar being shown */
	public static boolean experienceBar;
	/** names drawn in the last frame, read by the client test */
	public static int shown;
	private static long namesDrawnAt;
	private static boolean lifted;

	private record Name(String text, double angle, int x, boolean arrowAbove) {}

	public static void push(GuiGraphicsExtractor graphics) {
		if (System.nanoTime() - namesDrawnAt < 100_000_000L) {
			graphics.pose().pushMatrix();
			graphics.pose().translate(0.0F, -lift);
			lifted = true;
		}
	}

	public static void pop(GuiGraphicsExtractor graphics) {
		if (lifted) {
			graphics.pose().popMatrix();
			lifted = false;
		}
	}

	/** arrows are only for players close by; far ones have no exact position, so their distance is infinite */
	public static boolean isNear(TrackedWaypoint waypoint, Entity camera) {
		double limit = LocatorConfig.get().arrowDistance;
		return waypoint.distanceSquared(camera) <= limit * limit;
	}

	/** @param drawDots false when the vanilla locator bar has already drawn its own markers */
	public static void render(GuiGraphicsExtractor graphics, DeltaTracker delta, boolean drawDots) {
		shown = 0;
		Minecraft client = Minecraft.getInstance();
		Entity camera = client.getCameraEntity();
		ClientPacketListener connection = client.getConnection();
		if (camera == null || connection == null) return;

		LocatorConfig config = LocatorConfig.get();
		boolean tab = client.options.keyPlayerList.isDown();
		boolean heads = config.alwaysShowHeads || (tab && config.showHeadsOnTab);
		boolean names = tab && config.showNamesOnTab;
		if (!drawDots && !heads && !names) return;

		Level level = camera.level();
		PartialTickSupplier partial = entity -> delta.getGameTimeDeltaPartialTick(!level.tickRateManager().isEntityFrozen(entity));
		int y = graphics.guiHeight() - 31;
		List<Name> plaques = new ArrayList<>();

		connection.getWaypointManager().forEachWaypoint(camera, waypoint -> {
			UUID uuid = waypoint.id().left().orElse(null);
			if (camera.getUUID().equals(uuid)) return;
			double angle = waypoint.yawAngleToCamera(level, client.gameRenderer.mainCamera(), partial);
			if (angle <= -60.0 || angle > 60.0) return;
			// same position, sprite and color as the vanilla bar
			int x = Mth.ceil((graphics.guiWidth() - 9) / 2.0F) + Mth.floor(angle * 173.0 / 2.0 / 60.0);
			int color = waypoint.icon().color.orElseGet(() -> waypoint.id().map(
					id -> ARGB.setBrightness(ARGB.color(255, id.hashCode()), 0.9F),
					text -> ARGB.setBrightness(ARGB.color(255, text.hashCode()), 0.9F)));
			PlayerInfo info = uuid == null ? null : connection.getPlayerInfo(uuid);

			if (info != null && heads) {
				String name = info.getProfile().name();
				// small outline in the marker color around the face
				int outline = ARGB.opaque(color);
				graphics.fill(x + 2, y + 1, x + 7, y + 2, outline);
				graphics.fill(x + 2, y + 7, x + 7, y + 8, outline);
				graphics.fill(x + 1, y + 2, x + 2, y + 7, outline);
				graphics.fill(x + 7, y + 2, x + 8, y + 7, outline);
				PlayerFaceExtractor.extractRenderState(graphics, info.getSkin().body().texturePath(), x + 2, y + 2, 5,
						info.showHat(), name.equals("Dinnerbone") || name.equals("Grumm"), -1);
			} else if (drawDots) {
				float distance = Mth.sqrt((float) waypoint.distanceSquared(camera));
				graphics.blitSprite(RenderPipelines.GUI_TEXTURED,
						client.gui.hud.getWaypointStyles().get(waypoint.icon().style).sprite(distance), x, y, 9, 9, color);
			}

			TrackedWaypoint.PitchDirection pitch = isNear(waypoint, camera)
					? waypoint.pitchDirectionToCamera(level, client.gameRenderer, partial)
					: TrackedWaypoint.PitchDirection.NONE;
			if (drawDots && pitch != TrackedWaypoint.PitchDirection.NONE) {
				boolean down = pitch == TrackedWaypoint.PitchDirection.DOWN;
				graphics.blitSprite(RenderPipelines.GUI_TEXTURED, down ? ARROW_DOWN : ARROW_UP, x + 1, y + (down ? 6 : -6), 7, 5);
			}

			if (info != null && names) {
				plaques.add(new Name(info.getProfile().name(), angle, x, pitch == TrackedWaypoint.PitchDirection.UP));
			}
		});

		// the player closest to the crosshair gets their name first, overlapping names are skipped
		plaques.sort(Comparator.comparingDouble(plaque -> Math.abs(plaque.angle())));
		Font font = client.font;
		List<int[]> taken = new ArrayList<>();
		int newLift = 16;
		for (Name plaque : plaques) {
			int width = font.width(plaque.text()) + 8;
			int left = plaque.x() + 4 - width / 2;
			if (taken.stream().anyMatch(range -> left <= range[1] + 2 && left + width >= range[0] - 2)) continue;
			taken.add(new int[]{left, left + width});
			// right above the bar, raised if this player has an up arrow
			int nameY = y - (plaque.arrowAbove() ? 19 : 13);
			if (plaque.arrowAbove()) newLift = 22;
			graphics.fill(left, nameY, left + width, nameY + 13, 0xC0000000);
			graphics.text(font, plaque.text(), left + 4, nameY + 2, 0xFFFFFFFF, false);
			shown++;
		}
		if (shown > 0) {
			lift = newLift;
			namesDrawnAt = System.nanoTime();
		}
	}
}
