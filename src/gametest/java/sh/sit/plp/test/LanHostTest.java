package sh.sit.plp.test;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import sh.sit.plp.LocatorConfig;
import sh.sit.plp.LocatorOverlay;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Opens a world to LAN; a second client without the mod joins and does things while this one watches its bar. */
public class LanHostTest implements FabricClientGameTest {
	private ClientGameTestContext context;
	private TestSingleplayerContext world;
	private Path sync;
	private int sequence;
	private final List<String> failures = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		sync = Path.of(System.getProperty("plp.sync"));
		try (TestSingleplayerContext created = context.worldBuilder().create()) {
			world = created;
			world.getConnection().waitForChunksRender();
			run("gamemode survival Host");
			run("xp add Host 7 levels");
			look(0);
			world.getServer().runOnServer(server -> {
				server.setUsesAuthentication(false);
				if (!server.publishServer(MinecraftServer.MultiplayerScope.LAN, true, 25599)) {
					throw new AssertionError("could not open to LAN");
				}
			});

			guest("join");
			near();
			context.getInput().holdKey(options -> options.keyPlayerList);
			check("joined_without_the_mod", 1);
			guest("view");

			guest("sneak_on");
			check("crouching", 0);
			guest("sneak_off");
			check("stopped_crouching", 1);

			run("effect give Guest minecraft:invisibility 600 0 true");
			check("invisible", 0);
			run("effect clear Guest");
			check("visible_again", 1);

			run("item replace entity Guest armor.head with minecraft:carved_pumpkin");
			check("carved_pumpkin", 0);
			run("item replace entity Guest armor.head with minecraft:zombie_head");
			check("mob_head", 0);
			run("item replace entity Guest armor.head with minecraft:air");
			check("head_removed", 1);

			run("gamemode spectator Guest");
			check("guest_spectator", 0);
			run("gamemode survival Guest");
			near();
			check("guest_survival", 1);

			run("gamerule locator_bar false");
			check("gamerule_off", 0);
			run("gamerule locator_bar true");
			check("gamerule_on", 1);

			run("team add red");
			run("team modify red color red");
			run("team join red Guest");
			check("team_color_red", 1);
			run("team leave Guest");

			run("execute at Host run tp Guest ~ ~ ~500");
			check("far_500_blocks", 1);
			near();

			run("gamemode creative Guest");
			run("execute in minecraft:the_nether run tp Guest 0 80 0");
			check("guest_in_nether", 0);
			near();
			run("gamemode survival Guest");
			check("guest_back", 1);

			run("kill Guest");
			check("guest_dead", 0);
			guest("respawn");
			near();
			check("guest_respawned", 1);

			guest("leave");
			check("guest_left", 0);
			guest("join");
			near();
			check("guest_rejoined", 1);
			guest("leave");
			check("guest_left_again", 0);
			context.getInput().releaseKey(options -> options.keyPlayerList);

			// riding with nobody else online
			run("execute at Host run summon horse ~ ~ ~ {Tame:1b,NoAI:1b,Rotation:[0f,0f],equipment:{saddle:{id:\"minecraft:saddle\"}}}");
			run("ride Host mount @n[type=horse]");
			context.waitTicks(40);
			record("xp_bar_while_riding_alone", context.computeOnClient(client -> LocatorOverlay.experienceBar));
			context.getInput().holdKey(options -> options.keyJump);
			context.waitTicks(8);
			record("jump_bar_while_charging", !context.computeOnClient(client -> LocatorOverlay.experienceBar));
			context.getInput().releaseKey(options -> options.keyJump);
			context.waitTicks(40);
			run("ride Host dismount");
			run("kill @e[type=horse]");
			look(0);

			// three players whose UUIDs should give red, green and blue
			standIn("Red", "00000000-0000-0000-0000-000000ff0000", "^10 ^ ^20");
			standIn("Green", "00000000-0000-0000-0000-00000000ff00", "^ ^ ^20");
			standIn("Blue", "00000000-0000-0000-0000-0000000000ff", "^-10 ^ ^20");
			context.waitTicks(40);
			context.takeScreenshot("colors_icons");
			context.getInput().holdKey(options -> options.keyPlayerList);
			check("colors_heads", 3);

			setting(config -> config.showNamesOnTab = false);
			record("names_setting_off", context.computeOnClient(client -> LocatorOverlay.shown) == 0);
			context.takeScreenshot("names_setting_off");
			setting(config -> {
				config.showNamesOnTab = true;
				config.showHeadsOnTab = false;
			});
			context.takeScreenshot("heads_setting_off");
			context.getInput().releaseKey(options -> options.keyPlayerList);
			setting(config -> {
				config.showHeadsOnTab = true;
				config.alwaysShowHeads = true;
			});
			context.takeScreenshot("always_heads");
			setting(config -> config.alwaysShowHeads = false);
			context.takeScreenshot("tab_released");

			run("gamemode spectator Host");
			context.getInput().holdKey(options -> options.keyPlayerList);
			check("host_spectator", 3);
			context.getInput().releaseKey(options -> options.keyPlayerList);
			run("gamemode survival Host");

			guest("quit");
			for (String name : new String[]{"Red", "Green", "Blue"}) {
				world.getServer().runOnServer(server -> server.getPlayerList().remove(server.getPlayerList().getPlayerByName(name)));
			}
		}
		if (!failures.isEmpty()) throw new AssertionError(String.join("; ", failures));
	}

	private void run(String command) {
		world.getServer().runCommand(command);
		context.waitTicks(5);
	}

	private void look(int pitch) {
		run("execute as Host at @s run tp @s ~ ~ ~ 0 " + pitch);
	}

	private void near() {
		run("execute at Host run tp Guest ~ ~ ~20");
	}

	private void setting(java.util.function.Consumer<LocatorConfig> change) {
		context.runOnClient(client -> change.accept(LocatorConfig.get()));
		context.waitTicks(20);
	}

	private void standIn(String name, String uuid, String offset) {
		world.getServer().runOnServer(server -> {
			CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.fromString(uuid), name), false);
			ServerPlayer player = new ServerPlayer(server, server.overworld(), cookie.gameProfile(), cookie.clientInformation());
			Connection connection = new Connection(PacketFlow.SERVERBOUND);
			new EmbeddedChannel(connection);
			server.getPlayerList().placeNewPlayer(connection, player, cookie);
		});
		run("execute at Host run tp " + name + " " + offset);
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayerByName(name);
			player.doTick();
			server.overworld().getWaypointManager().trackWaypoint(player);
		});
	}

	/** waits for this many other players on the bar, with as many names */
	private void check(String label, int expected) {
		int icons = -1;
		int names = -1;
		for (int i = 0; i < 40 && !(icons == expected && names == expected); i++) {
			context.waitTicks(5);
			icons = context.computeOnClient(client -> {
				int[] count = {0};
				UUID self = client.getCameraEntity().getUUID();
				client.getConnection().getWaypointManager().forEachWaypoint(client.getCameraEntity(), waypoint -> {
					if (!waypoint.id().left().map(self::equals).orElse(false)) count[0]++;
				});
				return count[0];
			});
			names = context.computeOnClient(client -> LocatorOverlay.shown);
		}
		context.waitTicks(10);
		context.takeScreenshot(label);
		record(label + " (wanted " + expected + ", icons " + icons + ", names " + names + ")", icons == expected && names == expected);
	}

	private void record(String label, boolean passed) {
		System.out.println("PLPTEST " + (passed ? "PASS " : "FAIL ") + label);
		if (!passed) failures.add(label);
	}

	/** sends the other client a command and waits until it has done it */
	private void guest(String command) {
		sequence++;
		try {
			Path temporary = sync.resolve("cmd.tmp");
			Files.writeString(temporary, sequence + " " + command);
			Files.move(temporary, sync.resolve("cmd"), StandardCopyOption.ATOMIC_MOVE);
			Path ack = sync.resolve("ack");
			long deadline = System.currentTimeMillis() + 420_000;
			while (!(Files.exists(ack) && Files.readString(ack).equals(String.valueOf(sequence)))) {
				if (System.currentTimeMillis() > deadline) throw new AssertionError("the other client never did: " + command);
				context.waitTicks(2);
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		context.waitTicks(10);
	}
}
