package sh.sit.plp.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.contextualbar.ContextualBar;
import net.minecraft.client.gui.contextualbar.LocatorBar;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sh.sit.plp.TabOverlay;

/** The vanilla bar draws itself as usual, this only adds to it afterwards. */
@Mixin(LocatorBar.class)
public abstract class LocatorBarMixin implements ContextualBar {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void plp$drawHeadsAndNames(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
		TabOverlay.render(graphics, delta, top(minecraft.getWindow()));
	}
}
