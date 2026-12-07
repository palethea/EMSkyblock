package net.emskyblock.client.command;

import com.mojang.brigadier.context.CommandContext;
import java.util.Locale;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.skyblock.SkyblockLocation;
import net.emskyblock.client.versioned.VersionedFabric;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * {@code /emskyblock} and its short form {@code /emsb} open the settings screen; {@code /emsb info} shows what
 * EMSkyblock knows about where the player is.
 */
public final class EMSkyblockCommand {
	private static boolean openPending;

	private EMSkyblockCommand() {
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			for (String name : new String[] {"emskyblock", "emsb"}) {
				dispatcher.register(VersionedFabric.literal(name)
					.executes(EMSkyblockCommand::open)
					.then(VersionedFabric.literal("info").executes(EMSkyblockCommand::info)));
			}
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

	private static int info(CommandContext<FabricClientCommandSource> context) {
		FabricClientCommandSource source = context.getSource();
		source.sendFeedback(Component.literal("EMSkyblock").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
		line(source, "On Hypixel", yesNo(SkyblockLocation.onHypixel()));
		line(source, "In SkyBlock", yesNo(SkyblockLocation.onSkyblock()));
		if (SkyblockLocation.onSkyblock()) {
			line(source, "Island", SkyblockLocation.island().displayName() + " (" + SkyblockLocation.mode() + ")");
			line(source, "Area", String.valueOf(SkyblockLocation.area()));
			line(source, "Purse", SkyblockLocation.purse().isPresent() ? String.format(Locale.ROOT, "%,.1f", SkyblockLocation.purse().getAsDouble()) : "-");
			line(source, "Bits", SkyblockLocation.bits().isPresent() ? String.format(Locale.ROOT, "%,d", SkyblockLocation.bits().getAsInt()) : "-");
		}
		if (SkyblockLocation.serverName() != null) {
			line(source, "Server", SkyblockLocation.serverName() + (SkyblockLocation.map() == null ? "" : ", map " + SkyblockLocation.map()));
		}
		return 1;
	}

	private static String yesNo(boolean value) {
		return value ? "yes" : "no";
	}

	private static void line(FabricClientCommandSource source, String label, String value) {
		source.sendFeedback(Component.literal(label + ": ").withStyle(ChatFormatting.GRAY).append(Component.literal(value).withStyle(ChatFormatting.WHITE)));
	}

	public static void tick(Minecraft client) {
		if (openPending) {
			openPending = false;
			EMSkyblockClient.openSettings(client);
		}
	}
}
