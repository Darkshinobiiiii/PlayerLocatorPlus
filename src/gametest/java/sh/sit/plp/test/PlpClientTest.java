package sh.sit.plp.test;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import me.shedaniel.autoconfig.AutoConfigClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import sh.sit.plp.PlayerLocatorPlusClient;
import sh.sit.plp.config.ModConfig;

import java.util.UUID;

/** Adds a second player to a world and checks the bar, the Tab view and the gamerule. */
public class PlpClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("gamemode survival @p");
			world.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 0");
			context.waitTicks(10);

			// a stand-in second player, 20 blocks ahead
			world.getServer().runOnServer(server -> {
				ServerPlayer host = server.getPlayerList().getPlayers().get(0);
				CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "Friend"), false);
				ServerPlayer friend = new ServerPlayer(server, server.overworld(), cookie.gameProfile(), cookie.clientInformation());
				friend.setPos(host.getX(), host.getY(), host.getZ() + 20);
				Connection connection = new Connection(PacketFlow.SERVERBOUND);
				new EmbeddedChannel(connection);
				server.getPlayerList().placeNewPlayer(connection, friend, cookie);
			});
			world.getServer().runCommand("execute as @p[name=!Friend] at @s run tp Friend ~ ~ ~20");
			context.waitTicks(10);
			// nothing ticks a fake connection, and a player that never ticked is left off the locator bar
			world.getServer().runOnServer(server -> {
				ServerPlayer friend = server.getPlayerList().getPlayerByName("Friend");
				friend.doTick();
				server.overworld().getWaypointManager().trackWaypoint(friend);
			});
			context.waitTicks(60);
			assertBarVisible(context, true);
			context.takeScreenshot("locator");

			context.getInput().holdKey(options -> options.keyPlayerList);
			context.waitTicks(40);
			context.runOnClient(client -> {
				if (PlayerLocatorPlusClient.INSTANCE.getCurrentHudOffset() <= 0) {
					throw new AssertionError("no name shown while Tab is held");
				}
			});
			context.takeScreenshot("tab");
			context.getInput().releaseKey(options -> options.keyPlayerList);

			world.getServer().runCommand("gamerule locator_bar false");
			context.waitTicks(40);
			assertBarVisible(context, false);
			context.takeScreenshot("gamerule_off");

			// the config screen loads the Cloth Config mixin
			context.setScreen(() -> AutoConfigClient.getConfigScreen(ModConfig.class, null).get());
			context.waitTicks(10);
			context.takeScreenshot("config");
			context.setScreen(() -> null);

			world.getServer().runOnServer(server ->
					server.getPlayerList().remove(server.getPlayerList().getPlayerByName("Friend")));
		}
	}

	private static void assertBarVisible(ClientGameTestContext context, boolean expected) {
		context.runOnClient(client -> {
			if (PlayerLocatorPlusClient.INSTANCE.isBarVisible() != expected) {
				StringBuilder seen = new StringBuilder();
				client.getConnection().getWaypointManager().forEachWaypoint(client.getCameraEntity(), w -> seen.append(w.id()).append(' '));
				throw new AssertionError("expected locator bar visible = " + expected + ", client waypoints: " + seen);
			}
		});
	}
}
