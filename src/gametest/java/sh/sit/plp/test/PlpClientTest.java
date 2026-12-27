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
import sh.sit.plp.LocatorConfig;
import sh.sit.plp.LocatorOverlay;

import java.util.UUID;

/** Adds a second player and checks Tab near and far, mounted, in creative and with the gamerule off. */
public class PlpClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("gamemode survival @p");
			world.getServer().runCommand("xp add @p 7 levels");
			world.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 0");
			context.waitTicks(10);

			// a stand-in second player
			world.getServer().runOnServer(server -> {
				ServerPlayer host = server.getPlayerList().getPlayers().get(0);
				CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "Friend"), false);
				ServerPlayer friend = new ServerPlayer(server, server.overworld(), cookie.gameProfile(), cookie.clientInformation());
				friend.setPos(host.getX(), host.getY(), host.getZ() + 20);
				Connection connection = new Connection(PacketFlow.SERVERBOUND);
				new EmbeddedChannel(connection);
				server.getPlayerList().placeNewPlayer(connection, friend, cookie);
			});
			moveFriend(context, world, 20);
			assertNames(context, 0);
			context.takeScreenshot("on_foot");

			context.getInput().holdKey(options -> options.keyPlayerList);
			context.waitTicks(20);
			assertNames(context, 1);
			context.takeScreenshot("on_foot_tab");

			// near: looking up gives a down arrow and looking down an up arrow
			look(context, world, -70, "near_arrow_down");
			look(context, world, 70, "near_arrow_up");
			look(context, world, 0, "near_level");

			// far: a small icon and no arrow
			moveFriend(context, world, 200);
			assertNames(context, 1);
			look(context, world, 70, "far_no_arrow");
			context.runOnClient(client -> {
				LocatorConfig.get().fadeMarkers = true;
				LocatorConfig.get().fadeEnd = 200;
			});
			look(context, world, 0, "far_faded");
			context.runOnClient(client -> LocatorConfig.get().fadeMarkers = false);
			moveFriend(context, world, 20);

			world.getServer().runCommand("execute at @p[name=!Friend] run summon horse ~ ~ ~ {Tame:1b,NoAI:1b,Rotation:[0f,0f],equipment:{saddle:{id:\"minecraft:saddle\"}}}");
			world.getServer().runCommand("ride @p[name=!Friend] mount @n[type=horse]");
			context.waitTicks(40);
			assertNames(context, 1);
			context.takeScreenshot("mounted_tab");
			world.getServer().runCommand("ride @p[name=!Friend] dismount");
			world.getServer().runCommand("kill @e[type=horse]");

			world.getServer().runCommand("gamemode creative @p[name=!Friend]");
			context.waitTicks(40);
			assertNames(context, 1);
			context.takeScreenshot("creative_tab");

			world.getServer().runCommand("gamemode survival @p[name=!Friend]");
			world.getServer().runCommand("gamerule locator_bar false");
			context.waitTicks(40);
			context.runOnClient(client -> LocatorOverlay.shown = 0);
			context.waitTicks(10);
			assertNames(context, 0);
			context.takeScreenshot("gamerule_off");
			context.getInput().releaseKey(options -> options.keyPlayerList);

			context.setScreen(() -> AutoConfigClient.getConfigScreen(LocatorConfig.class, null).get());
			context.waitTicks(10);
			context.takeScreenshot("config");
			context.setScreen(() -> null);

			world.getServer().runOnServer(server ->
					server.getPlayerList().remove(server.getPlayerList().getPlayerByName("Friend")));
		}
	}

	private static void moveFriend(ClientGameTestContext context, TestSingleplayerContext world, int blocks) {
		world.getServer().runCommand("execute as @p[name=!Friend] at @s run tp Friend ~ ~ ~" + blocks);
		context.waitTicks(10);
		// nothing ticks a fake connection, and a player that never ticked is left off the locator bar
		world.getServer().runOnServer(server -> {
			ServerPlayer friend = server.getPlayerList().getPlayerByName("Friend");
			friend.doTick();
			server.overworld().getWaypointManager().trackWaypoint(friend);
		});
		context.waitTicks(60);
	}

	private static void look(ClientGameTestContext context, TestSingleplayerContext world, int pitch, String screenshot) {
		world.getServer().runCommand("execute as @p[name=!Friend] at @s run tp @s ~ ~ ~ 0 " + pitch);
		context.waitTicks(20);
		context.takeScreenshot(screenshot);
	}

	private static void assertNames(ClientGameTestContext context, int expected) {
		context.runOnClient(client -> {
			if (LocatorOverlay.shown != expected) {
				throw new AssertionError("expected " + expected + " names, drew " + LocatorOverlay.shown);
			}
		});
	}
}
