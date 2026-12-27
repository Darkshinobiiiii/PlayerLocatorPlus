package sh.sit.plp.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.contextualbar.LocatorBar;
import net.minecraft.world.level.Level;
import net.minecraft.world.waypoints.PartialTickSupplier;
import net.minecraft.world.waypoints.TrackedWaypoint;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sh.sit.plp.LocatorOverlay;

/** Creative has no XP bar, so the vanilla bar stays and only gets heads and names. */
@Mixin(LocatorBar.class)
public class LocatorBarMixin {
	// same arrow distance on the vanilla bar; the lambda draws one waypoint
	@WrapOperation(method = "lambda$extractRenderState$1", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/waypoints/TrackedWaypoint;pitchDirectionToCamera(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/waypoints/TrackedWaypoint$Projector;Lnet/minecraft/world/waypoints/PartialTickSupplier;)Lnet/minecraft/world/waypoints/TrackedWaypoint$PitchDirection;"))
	private TrackedWaypoint.PitchDirection plp$nearArrowsOnly(TrackedWaypoint waypoint, Level level, TrackedWaypoint.Projector projector,
			PartialTickSupplier partial, Operation<TrackedWaypoint.PitchDirection> original) {
		return LocatorOverlay.isNear(waypoint, Minecraft.getInstance().getCameraEntity())
				? original.call(waypoint, level, projector, partial)
				: TrackedWaypoint.PitchDirection.NONE;
	}

	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void plp$drawHeadsAndNames(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
		LocatorOverlay.render(graphics, delta, false);
	}
}
