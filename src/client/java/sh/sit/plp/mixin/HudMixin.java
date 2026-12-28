package sh.sit.plp.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.contextualbar.ContextualBar;
import net.minecraft.client.gui.contextualbar.LocatorBar;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import sh.sit.plp.LocatorOverlay;

@Mixin(Hud.class)
public class HudMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Unique
	private LocatorBar plp$markers;

	/** the level number the game drew this frame, 0 if it drew none */
	@Unique
	private int plp$level;

	// keep the XP bar where vanilla would swap in the locator bar, or the jump bar while not jumping
	@Inject(method = "nextContextualInfoState", at = @At("RETURN"), cancellable = true)
	private void plp$keepExperienceBar(CallbackInfoReturnable<Hud.ContextualInfo> cir) {
		Hud.ContextualInfo info = cir.getReturnValue();
		boolean replaceable = info == Hud.ContextualInfo.LOCATOR
				|| (info == Hud.ContextualInfo.JUMPABLE_VEHICLE && !plp$jumping());
		if (replaceable && minecraft.gameMode.hasExperience()) {
			info = Hud.ContextualInfo.EXPERIENCE;
			cir.setReturnValue(info);
		}
		LocatorOverlay.experienceBar = info == Hud.ContextualInfo.EXPERIENCE;
	}

	@Unique
	private boolean plp$jumping() {
		if (minecraft.player.getJumpRidingScale() > 0) return true;
		var vehicle = minecraft.player.jumpableVehicle();
		return vehicle != null && vehicle.getJumpCooldown() > 0;
	}

	// move the rest of the HUD up while names are showing
	@Inject(method = {"extractPlayerHealth", "extractVehicleHealth", "extractSelectedItemName", "extractOverlayMessage", "extractChat"}, at = @At("HEAD"))
	private void plp$lift(CallbackInfo ci, @Local(argsOnly = true) GuiGraphicsExtractor graphics) {
		LocatorOverlay.push(graphics);
	}

	@Inject(method = {"extractPlayerHealth", "extractVehicleHealth", "extractSelectedItemName", "extractOverlayMessage", "extractChat"}, at = @At("RETURN"))
	private void plp$lower(CallbackInfo ci, @Local(argsOnly = true) GuiGraphicsExtractor graphics) {
		LocatorOverlay.pop(graphics);
	}

	// the game's own locator bar draws its icons after everything else in the bar, on a layer of their own,
	// so an XP bar drawn late by another mod cannot cover them
	@Inject(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V", shift = At.Shift.AFTER))
	private void plp$drawMarkers(CallbackInfo ci, @Local(argsOnly = true) GuiGraphicsExtractor graphics) {
		if (LocatorOverlay.experienceBar) {
			if (plp$markers == null) plp$markers = new LocatorBar(minecraft);
			graphics.nextStratum();
			plp$markers.extractRenderState(graphics, minecraft.getDeltaTracker());
			// the level number stays on top of the icons
			if (plp$level > 0) {
				graphics.nextStratum();
				LocatorOverlay.push(graphics);
				ContextualBar.extractExperienceLevel(graphics, minecraft.font, plp$level);
				LocatorOverlay.pop(graphics);
			}
		}
		plp$level = 0;
	}

	// wraps the draw call, not hasExperience(), which Better Mount HUD redirects
	@WrapOperation(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractExperienceLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;I)V"))
	private void plp$liftLevel(GuiGraphicsExtractor graphics, Font font, int level, Operation<Void> original) {
		plp$level = level;
		LocatorOverlay.push(graphics);
		original.call(graphics, font, level);
		LocatorOverlay.pop(graphics);
	}
}
