package sh.sit.plp;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Heads and names above the vanilla locator bar markers while the player list key is held. */
public final class TabOverlay {
	/** names drawn in the last frame, read by the client test */
	public static int shown;

	private record Face(PlayerInfo info, double angle, int x) {}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker delta, int barTop) {
		shown = 0;
		Minecraft client = Minecraft.getInstance();
		Entity camera = client.getCameraEntity();
		ClientPacketListener connection = client.getConnection();
		if (!client.options.keyPlayerList.isDown() || camera == null || connection == null) {
			return;
		}

		Level level = camera.level();
		List<Face> faces = new ArrayList<>();
		connection.getWaypointManager().forEachWaypoint(camera, waypoint -> {
			UUID uuid = waypoint.id().left().orElse(null);
			if (uuid == null || uuid.equals(camera.getUUID())) return;
			PlayerInfo info = connection.getPlayerInfo(uuid);
			if (info == null) return;
			double angle = waypoint.yawAngleToCamera(level, client.gameRenderer.mainCamera(),
					entity -> delta.getGameTimeDeltaPartialTick(!level.tickRateManager().isEntityFrozen(entity)));
			if (angle < -60 || angle > 60) return;
			// same position as the vanilla marker
			int x = Mth.ceil((graphics.guiWidth() - 9) / 2.0F) + Mth.floor(angle * 173.0 / 2.0 / 60.0);
			faces.add(new Face(info, angle, x));
		});

		// the player closest to the crosshair gets their name first, overlapping names are skipped
		faces.sort(Comparator.comparingDouble(face -> Math.abs(face.angle())));
		Font font = client.font;
		List<int[]> taken = new ArrayList<>();
		// clear of the vanilla marker and its up arrow
		int headY = barTop - 17;
		int nameY = headY - 13;
		for (Face face : faces) {
			String name = face.info().getProfile().name();
			PlayerFaceExtractor.extractRenderState(graphics, face.info().getSkin().body().texturePath(), face.x(), headY, 8,
					face.info().showHat(), LivingEntityRenderer.isUpsideDownName(name), -1);

			int width = font.width(name) + 8;
			int left = face.x() + 4 - width / 2;
			if (taken.stream().anyMatch(range -> left <= range[1] + 2 && left + width >= range[0] - 2)) continue;
			taken.add(new int[]{left, left + width});
			graphics.fill(left, nameY, left + width, nameY + 12, 0xC0000000);
			graphics.text(font, name, left + 4, nameY + 2, 0xFFFFFFFF, false);
			shown++;
		}
	}
}
