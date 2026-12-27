package sh.sit.plp.test;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import sh.sit.plp.TabOverlay;

import java.util.UUID;

/** Adds a second player to a world and checks the Tab view with the gamerule on and off. */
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
			assertNames(context, 0);
			context.takeScreenshot("locator");

			context.getInput().holdKey(options -> options.keyPlayerList);
			context.waitTicks(20);
			assertNames(context, 1);
			context.takeScreenshot("tab");

			world.getServer().runCommand("gamerule locator_bar false");
			context.waitTicks(40);
			context.runOnClient(client -> TabOverlay.shown = 0);
			context.waitTicks(10);
			assertNames(context, 0);
			context.takeScreenshot("gamerule_off");
			context.getInput().releaseKey(options -> options.keyPlayerList);

			world.getServer().runOnServer(server ->
					server.getPlayerList().remove(server.getPlayerList().getPlayerByName("Friend")));
		}
	}

	private static void assertNames(ClientGameTestContext context, int expected) {
		context.runOnClient(client -> {
			if (TabOverlay.shown != expected) {
				throw new AssertionError("expected " + expected + " names, drew " + TabOverlay.shown);
			}
		});
	}
}
