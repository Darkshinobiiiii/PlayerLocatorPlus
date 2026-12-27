package sh.sit.plp.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.contextualbar.LocatorBar;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.waypoints.PartialTickSupplier;
import net.minecraft.world.waypoints.TrackedWaypoint;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sh.sit.plp.LocatorOverlay;
import sh.sit.plp.LocatorConfig;

import java.util.UUID;

/** The game draws the bar; the lambda wrapped here draws one player's icon and arrow. */
@Mixin(LocatorBar.class)
public class LocatorBarMixin {
	// the icon stays the game's own, except when it turns into a head
	@WrapOperation(method = "lambda$extractRenderState$1", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"))
	private void plp$icon(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite, int x, int y, int width, int height,
			int color, Operation<Void> original, @Local(argsOnly = true) TrackedWaypoint waypoint) {
		Minecraft client = Minecraft.getInstance();
		UUID uuid = waypoint.id().left().orElse(null);
		PlayerInfo info = uuid == null || client.getConnection() == null ? null : client.getConnection().getPlayerInfo(uuid);
		int faded = LocatorOverlay.fade(waypoint, client.getCameraEntity(), color);
		if (info != null && LocatorOverlay.headsShowing()) {
			LocatorOverlay.drawHead(graphics, info, x, y, faded);
		} else {
			original.call(graphics, pipeline, sprite, x, y, width, height, faded);
		}
	}

	// an arrow only goes with the square icon, so it never shows for someone far away
	@WrapOperation(method = "lambda$extractRenderState$1", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/waypoints/TrackedWaypoint;pitchDirectionToCamera(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/waypoints/TrackedWaypoint$Projector;Lnet/minecraft/world/waypoints/PartialTickSupplier;)Lnet/minecraft/world/waypoints/TrackedWaypoint$PitchDirection;"))
	private TrackedWaypoint.PitchDirection plp$arrow(TrackedWaypoint waypoint, Level level, TrackedWaypoint.Projector projector,
			PartialTickSupplier partial, Operation<TrackedWaypoint.PitchDirection> original) {
		return LocatorConfig.get().showArrows && LocatorOverlay.isSquare(waypoint, Minecraft.getInstance().getCameraEntity())
				? original.call(waypoint, level, projector, partial)
				: TrackedWaypoint.PitchDirection.NONE;
	}

	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void plp$names(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
		LocatorOverlay.renderNames(graphics, delta);
	}
}
