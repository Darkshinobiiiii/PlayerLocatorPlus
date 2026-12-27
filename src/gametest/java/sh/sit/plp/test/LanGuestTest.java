package sh.sit.plp.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** The friend: no locator mod installed, does what the host asks. */
public class LanGuestTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Path sync = Path.of(System.getProperty("plp.sync"));
		if (FabricLoader.getInstance().isModLoaded("shinobi-locator")) {
			throw new AssertionError("the guest must not have the mod");
		}
		System.out.println("PLPTEST PASS guest runs without the mod");

		int done = 0;
		long deadline = System.currentTimeMillis() + 600_000;
		while (System.currentTimeMillis() < deadline) {
			context.waitTicks(2);
			String[] command;
			try {
				if (!Files.exists(sync.resolve("cmd"))) continue;
				command = Files.readString(sync.resolve("cmd")).split(" ");
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
			int sequence = Integer.parseInt(command[0]);
			if (sequence <= done) continue;
			done = sequence;
			System.out.println("PLPTEST guest doing " + command[1]);

			switch (command[1]) {
				case "join" -> {
					context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client,
							ServerAddress.parseString("127.0.0.1:25599"),
							new ServerData("lan", "127.0.0.1:25599", ServerData.Type.LAN), false, null));
					context.waitFor(client -> client.player != null && client.level != null, 2400);
					context.waitTicks(40);
				}
				case "leave", "quit" -> {
					context.runOnClient(client -> {
						if (client.level != null) client.disconnectFromWorld(Component.literal("leaving"));
					});
					context.waitFor(client -> client.level == null, 600);
					// leaving lands on the server list, the test framework wants the title screen at the end
					context.setScreen(() -> new TitleScreen());
				}
				case "sneak_on" -> context.getInput().holdKey(options -> options.keyShift);
				case "sneak_off" -> context.getInput().releaseKey(options -> options.keyShift);
				case "respawn" -> {
					context.waitTicks(20);
					context.runOnClient(client -> client.player.respawn());
					context.waitTicks(40);
				}
				case "view" -> {
					context.getInput().holdKey(options -> options.keyPlayerList);
					context.waitTicks(40);
					context.takeScreenshot("view_without_the_mod");
					context.getInput().releaseKey(options -> options.keyPlayerList);
				}
				default -> throw new AssertionError("unknown command " + command[1]);
			}

			try {
				Files.writeString(sync.resolve("ack"), String.valueOf(sequence));
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
			if (command[1].equals("quit")) return;
		}
		throw new AssertionError("the host never said quit");
	}
}
