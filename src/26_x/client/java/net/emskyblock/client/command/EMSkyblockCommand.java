package net.emskyblock.client.command;

import com.mojang.brigadier.context.CommandContext;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.versioned.VersionedFabric;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;

/** {@code /emskyblock} and its short form {@code /emsb} open the settings screen. */
public final class EMSkyblockCommand {
	private static boolean openPending;

	private EMSkyblockCommand() {
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			dispatcher.register(VersionedFabric.literal("emskyblock").executes(EMSkyblockCommand::open));
			dispatcher.register(VersionedFabric.literal("emsb").executes(EMSkyblockCommand::open));
		});
	}

	/**
	 * Opens the settings on the next tick: the chat screen closes itself right after the command runs,
	 * which would close a screen opened straight away.
	 */
	private static int open(CommandContext<FabricClientCommandSource> context) {
		openPending = true;
		return 1;
	}

	public static void tick(Minecraft client) {
		if (openPending) {
			openPending = false;
			EMSkyblockClient.openSettings(client);
		}
	}
}
