package sh.sit.plp.mixin;

import me.shedaniel.autoconfig.gui.registry.ComposedGuiRegistryAccess;
import me.shedaniel.autoconfig.gui.registry.DefaultGuiRegistryAccess;
import me.shedaniel.autoconfig.gui.registry.GuiRegistry;
import me.shedaniel.autoconfig.gui.registry.api.GuiRegistryAccess;
import me.shedaniel.clothconfig2.api.AbstractConfigListEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Field;
import java.util.List;

@Mixin(value = {ComposedGuiRegistryAccess.class, DefaultGuiRegistryAccess.class, GuiRegistry.class}, remap = false)
public class AutoconfigGuiRegistryAccessMixin {
    // HEAD, so cloth config never gets far enough to log "No GUI provider registered"
    @Inject(method = "get", at = @At("HEAD"), cancellable = true)
    private void get(String i18n, Field field, Object config, Object defaults, GuiRegistryAccess registry, CallbackInfoReturnable<List<AbstractConfigListEntry>> cir) {
        // fields added by kotlinx.serialization, not options
        if (field.getName().equals("$childSerializers") || field.getName().equals("Companion")) {
            cir.setReturnValue(List.of());
        }
    }
}
