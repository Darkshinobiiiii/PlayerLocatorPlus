package sh.sit.plp.test;

import me.shedaniel.autoconfig.AutoConfigClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import sh.sit.plp.PlayerLocatorPlusClient;
import sh.sit.plp.config.ModConfig;

/** Joins a world, puts a vanilla waypoint in front of the player and checks that the bar draws. */
public class PlpClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("gamemode survival @p");
			world.getServer().runCommand("execute at @p run summon minecraft:armor_stand ^ ^ ^12 "
					+ "{NoGravity:1b,attributes:[{id:\"minecraft:waypoint_transmit_range\",base:1000.0d}]}");
			context.waitTicks(60);

			context.runOnClient(client -> {
				if (!PlayerLocatorPlusClient.INSTANCE.isBarVisible()) {
					throw new AssertionError("the locator bar is not visible with a waypoint present");
				}
			});
			context.takeScreenshot("locator");

			// the config screen loads the Cloth Config mixin
			context.setScreen(() -> AutoConfigClient.getConfigScreen(ModConfig.class, null).get());
			context.waitTicks(10);
			context.takeScreenshot("config");
			context.setScreen(() -> null);
		}
	}
}
