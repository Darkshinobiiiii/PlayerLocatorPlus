package sh.sit.plp;

import me.shedaniel.autoconfig.AutoConfig;
import me.shedaniel.autoconfig.ConfigData;
import me.shedaniel.autoconfig.annotation.Config;
import me.shedaniel.autoconfig.serializer.GsonConfigSerializer;
import net.fabricmc.api.ClientModInitializer;

@Config(name = "shinobi-locator")
public class LocatorConfig implements ConfigData {
	public boolean showHeadsOnTab = true;
	public boolean showNamesOnTab = true;
	public boolean alwaysShowHeads = false;
	public boolean showArrows = true;
	public int hudAnimationSpeed = 15;
	public boolean fadeMarkers = false;
	public int fadeStart = 100;
	public int fadeEnd = 1000;
	public float fadeEndOpacity = 0.3F;

	public static LocatorConfig get() {
		return AutoConfig.getConfigHolder(LocatorConfig.class).getConfig();
	}

	public static final class Init implements ClientModInitializer {
		@Override
		public void onInitializeClient() {
			AutoConfig.register(LocatorConfig.class, GsonConfigSerializer::new);
		}
	}
}
