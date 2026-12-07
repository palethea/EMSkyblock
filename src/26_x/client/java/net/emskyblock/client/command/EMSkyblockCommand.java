package net.emskyblock.client.command;

import com.mojang.brigadier.context.CommandContext;
import java.util.Locale;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.hud.HudLayout;
import net.emskyblock.client.skyblock.SkyblockLocation;
import net.emskyblock.client.skyblock.item.SkyblockItem;
import net.emskyblock.client.skyblock.price.Prices;
import net.emskyblock.client.skyblock.repo.NeuItem;
import net.emskyblock.client.skyblock.repo.NeuRepo;
import net.emskyblock.client.versioned.VersionedFabric;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * {@code /emskyblock} and its short form {@code /emsb} open the settings screen; {@code /emsb info} shows what
 * EMSkyblock knows about where the player is, and {@code /emsb hud} opens the HUD Layout editor.
 */
public final class EMSkyblockCommand {
	private static boolean openPending;
	private static boolean openHudPending;

	private EMSkyblockCommand() {
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			for (String name : new String[] {"emskyblock", "emsb"}) {
				dispatcher.register(VersionedFabric.literal(name)
					.executes(EMSkyblockCommand::open)
					.then(VersionedFabric.literal("info").executes(EMSkyblockCommand::info))
					.then(VersionedFabric.literal("hud").executes(context -> {
						openHudPending = true;
						return 1;
					})));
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
		ItemStack held = source.getPlayer().getMainHandItem();
		SkyblockItem item = SkyblockItem.of(held);
		if (item != null) {
			NeuItem neu = NeuRepo.item(item.neuId());
			line(source, "Held item", item.neuId() + (item.rarity() == null ? "" : ", " + item.rarity().label()) + (neu == null ? "" : " (" + neu.name() + ")"));
			Prices.BazaarPrice bazaar = Prices.bazaar(item.neuId());
			if (bazaar != null) {
				line(source, "Bazaar", coins(bazaar.buy()) + " buy, " + coins(bazaar.sell()) + " sell");
			} else if (Prices.lowestBin(item.neuId()).isPresent()) {
				line(source, "Lowest BIN", coins(Prices.lowestBin(item.neuId()).getAsDouble()));
			}
		}
		line(source, "Item repo", NeuRepo.state() == NeuRepo.State.READY ? NeuRepo.itemCount() + " items" : NeuRepo.state().name().toLowerCase(Locale.ROOT));
		line(source, "Prices", Prices.loaded() ? Prices.bazaarCount() + " bazaar, " + Prices.lowestBinCount() + " lowest BIN" : "not loaded");
		if (SkyblockLocation.serverName() != null) {
			line(source, "Server", SkyblockLocation.serverName() + (SkyblockLocation.map() == null ? "" : ", map " + SkyblockLocation.map()));
		}
		return 1;
	}

	private static String coins(double value) {
		return String.format(Locale.ROOT, "%,.1f", value);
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
		if (openHudPending) {
			openHudPending = false;
			HudLayout.openEditor(client);
		}
	}
}
