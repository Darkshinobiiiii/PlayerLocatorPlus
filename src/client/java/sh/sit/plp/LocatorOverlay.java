package sh.sit.plp;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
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

/** The parts added to the vanilla locator bar: heads and names on Tab, the HUD slide and the arrow rule. */
public final class LocatorOverlay {
	/** set by the HUD mixin: the XP bar is the bar being shown */
	public static boolean experienceBar;
	/** names drawn in the last frame, read by the client test */
	public static int shown;

	/** how far the HUD moves up, a little more when a name has to clear an up arrow */
	private static int lift = 16;
	private static float offset;
	private static long offsetAt;
	private static long namesDrawnAt;
	private static boolean pushed;

	private record Name(String text, double angle, int x, boolean arrowAbove) {}

	public static void push(GuiGraphicsExtractor graphics) {
		long now = System.nanoTime();
		float target = now - namesDrawnAt < 100_000_000L ? lift : 0;
		float seconds = Math.min((now - offsetAt) / 1.0E9F, 0.1F);
		offsetAt = now;
		int speed = LocatorConfig.get().hudAnimationSpeed;
		offset = speed <= 0 ? target : Mth.lerp(1.0F - (float) Math.exp(-speed * seconds), offset, target);
		if (Math.abs(target - offset) < 0.25F) offset = target;
		if (offset > 0) {
			graphics.pose().pushMatrix();
			graphics.pose().translate(0.0F, -offset);
			pushed = true;
		}
	}

	public static void pop(GuiGraphicsExtractor graphics) {
		if (pushed) {
			graphics.pose().popMatrix();
			pushed = false;
		}
	}

	public static boolean headsShowing() {
		LocatorConfig config = LocatorConfig.get();
		return config.alwaysShowHeads || (config.showHeadsOnTab && Minecraft.getInstance().options.keyPlayerList.isDown());
	}

	/** whether the game is drawing the big square icon for this player, which it only does up close */
	public static boolean isSquare(TrackedWaypoint waypoint, Entity camera) {
		var style = Minecraft.getInstance().gui.hud.getWaypointStyles().get(waypoint.icon().style);
		float distance = Mth.sqrt((float) waypoint.distanceSquared(camera));
		return style.sprite(distance).equals(style.sprite(0));
	}

	/** the marker color, made see-through for far players if fading is on */
	public static int fade(TrackedWaypoint waypoint, Entity camera, int color) {
		LocatorConfig config = LocatorConfig.get();
		if (!config.fadeMarkers) return ARGB.opaque(color);
		double distance = Math.sqrt(waypoint.distanceSquared(camera));
		double progress = Mth.clamp((distance - config.fadeStart) / Math.max(1, config.fadeEnd - config.fadeStart), 0.0, 1.0);
		double opacity = Mth.clamp(1.0 - progress * (1.0 - config.fadeEndOpacity), 0.0, 1.0);
		return ARGB.color((int) (opacity * 255), color);
	}

	/** a face with a small outline in the marker color, in place of the 9x9 icon at x, y */
	public static void drawHead(GuiGraphicsExtractor graphics, PlayerInfo info, int x, int y, int color) {
		String name = info.getProfile().name();
		graphics.fill(x + 2, y + 1, x + 7, y + 2, color);
		graphics.fill(x + 2, y + 7, x + 7, y + 8, color);
		graphics.fill(x + 1, y + 2, x + 2, y + 7, color);
		graphics.fill(x + 7, y + 2, x + 8, y + 7, color);
		PlayerFaceExtractor.extractRenderState(graphics, info.getSkin().body().texturePath(), x + 2, y + 2, 5,
				info.showHat(), name.equals("Dinnerbone") || name.equals("Grumm"), color | 0x00FFFFFF);
	}

	public static void renderNames(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		shown = 0;
		Minecraft client = Minecraft.getInstance();
		Entity camera = client.getCameraEntity();
		ClientPacketListener connection = client.getConnection();
		if (camera == null || connection == null) return;
		if (!LocatorConfig.get().showNamesOnTab || !client.options.keyPlayerList.isDown()) return;

		Level level = camera.level();
		PartialTickSupplier partial = entity -> delta.getGameTimeDeltaPartialTick(!level.tickRateManager().isEntityFrozen(entity));
		List<Name> plaques = new ArrayList<>();

		connection.getWaypointManager().forEachWaypoint(camera, waypoint -> {
			UUID uuid = waypoint.id().left().orElse(null);
			if (uuid == null || uuid.equals(camera.getUUID())) return;
			PlayerInfo info = connection.getPlayerInfo(uuid);
			if (info == null) return;
			double angle = waypoint.yawAngleToCamera(level, client.gameRenderer.mainCamera(), partial);
			if (angle <= -60.0 || angle > 60.0) return;
			int x = Mth.ceil((graphics.guiWidth() - 9) / 2.0F) + Mth.floor(angle * 173.0 / 2.0 / 60.0);
			boolean arrowAbove = LocatorConfig.get().showArrows && isSquare(waypoint, camera)
					&& waypoint.pitchDirectionToCamera(level, client.gameRenderer, partial) == TrackedWaypoint.PitchDirection.UP;
			plaques.add(new Name(info.getProfile().name(), angle, x, arrowAbove));
		});

		// the player closest to the crosshair gets their name first, overlapping names are skipped
		plaques.sort(Comparator.comparingDouble(plaque -> Math.abs(plaque.angle())));
		Font font = client.font;
		List<int[]> taken = new ArrayList<>();
		int y = graphics.guiHeight() - 31;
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
