package net.emskyblock.client.skyblock.item;

import java.util.Locale;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.debug.DevChecks;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.item.ItemStack;

import static net.emskyblock.client.debug.DevChecks.check;
import static net.emskyblock.client.debug.DevChecks.checkEquals;

/**
 * Dev checks for the rarity highlight: the player gets SkyBlock-like items of every rarity (a SkyBlock ID and a
 * rarity line in the lore), and the inventory and hotbar are photographed in each style.
 */
public final class RarityChecks {
	private static final String[] RARITY_LINES = {
		"COMMON", "UNCOMMON SWORD", "RARE BOW", "EPIC DUNGEON SWORD", "LEGENDARY SWORD", "MYTHIC ACCESSORY", "DIVINE DUNGEON AXE", "SPECIAL", "VERY SPECIAL HATCESSORY"
	};
	private static final String[] ITEMS = {
		"wooden_sword", "stone_sword", "bow", "iron_sword", "golden_sword", "diamond_sword", "netherite_axe", "cake", "player_head"
	};

	private RarityChecks() {
	}

	public static void register() {
		if (!DevChecks.active()) {
			return;
		}
		DevChecks.add(new DevChecks.Step("items of every rarity", 20, client -> {
			for (int i = 0; i < ITEMS.length; i++) {
				String item = ITEMS[i] + "[custom_data={id:\"TEST_" + i + "\"},lore=[\"Some description\",\"" + RARITY_LINES[i] + "\"]]";
				DevChecks.command(client, "item replace entity @s hotbar." + i + " with " + item);
				DevChecks.command(client, "item replace entity @s inventory." + i + " with " + item);
			}
			DevChecks.command(client, "item replace entity @s inventory.9 with diamond 12");
		}, client -> {
			ItemStack legendary = client.player.getInventory().getItem(4);
			checkEquals(Rarity.LEGENDARY, RarityHighlight.rarity(legendary), "a hotbar item's rarity from its lore");
			checkEquals(Rarity.VERY_SPECIAL, RarityHighlight.rarity(client.player.getInventory().getItem(8)), "very special");
			check(RarityHighlight.rarity(client.player.getInventory().getItem(18)) == null, "a vanilla item has none");
			check(RarityHighlight.enabled(RarityHighlight.Place.HOTBAR), "highlights are on in SkyBlock");
			EMSkyblockClient.config().setRarityHighlight(false);
			check(!RarityHighlight.enabled(RarityHighlight.Place.INVENTORY), "and off when the feature is");
			EMSkyblockClient.config().setRarityHighlight(true);
			EMSkyblockClient.config().setRarityInHotbar(false);
			check(!RarityHighlight.enabled(RarityHighlight.Place.HOTBAR) && RarityHighlight.enabled(RarityHighlight.Place.INVENTORY), "each place has its own switch");
			EMSkyblockClient.config().setRarityInHotbar(true);
		}));

		for (RarityHighlight.Style style : RarityHighlight.Style.values()) {
			DevChecks.add(new DevChecks.Step("rarity style " + style, 8, client -> {
				EMSkyblockClient.config().setRarityStyle(style);
				client.gui.setScreen(new InventoryScreen(client.player));
			}, client -> {
				DevChecks.screenshot(client, "rarity-" + style.name().toLowerCase(Locale.ROOT));
				client.gui.setScreen(null);
			}));
		}
		DevChecks.add(new DevChecks.Step("rarity on the hotbar", 5, client -> {
			EMSkyblockClient.config().resetRarity();
		}, client -> DevChecks.screenshot(client, "rarity-hotbar")));
	}
}
