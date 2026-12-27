package sh.sit.plp.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.contextualbar.LocatorBar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sh.sit.plp.LocatorOverlay;

/** Creative has no XP bar, so the vanilla bar stays and only gets heads and names. */
@Mixin(LocatorBar.class)
public class LocatorBarMixin {
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void plp$drawHeadsAndNames(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
		LocatorOverlay.render(graphics, delta, false);
	}
}
