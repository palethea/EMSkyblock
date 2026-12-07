package net.emskyblock.client.skyblock.price;

import java.util.List;
import net.emskyblock.client.debug.DevChecks;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import static net.emskyblock.client.debug.DevChecks.check;
import static net.emskyblock.client.debug.DevChecks.checkEquals;

/** Dev checks for item price tooltips, average BINs, estimated item value breakdowns, trade coins, and chest profit. */
public final class PriceChecks {
	private PriceChecks() {
	}

	public static void register() {
		if (!DevChecks.active()) {
			return;
		}
		DevChecks.add(new DevChecks.Step("price formatting, sack, trade & chest parsing", 0, client -> {
		}, client -> {
			checkEquals("1,250 coins", PriceTooltip.formatCoins(1250.0, false), "exact formatting");
			checkEquals("4.5 coins", PriceTooltip.formatCoins(4.5, false), "small fractional formatting");
			checkEquals("1.25M coins", PriceTooltip.formatCoins(1_250_000.0, true), "compact millions");
			checkEquals("510M coins", PriceTooltip.formatCoins(510_000_000.0, true), "compact whole hundreds of millions without trailing dot");
			checkEquals("+1.5M", PriceTooltip.formatSignedCompact(1_500_000.0), "positive signed compact");
			checkEquals("-250k", PriceTooltip.formatSignedCompact(-250_000.0), "negative signed compact");
			checkEquals("28,183", String.format(java.util.Locale.US, "%,d", PriceTooltip.parseSackCount(List.of("Mining Sack", "Stored: 28,183/60.5k"))), "standard sack stored count");
			checkEquals(5968L, PriceTooltip.parseSackCount(List.of("Gemstones", " Amount: 5,968")), "gemstone sack amount");
			checkEquals(60500L, PriceTooltip.parseAbbreviatedLong("60.5k"), "abbreviated k parsing");
			check(PriceTooltip.isSackContext("Mining Sack", List.of()), "sack screen detected by title");
			check(!PriceTooltip.isSackContext("Sack of Sacks", List.of("Click to open")), "Sack of Sacks is not a single item sack");

			ItemStack tradeCoins = new ItemStack(Items.PLAYER_HEAD);
			tradeCoins.set(DataComponents.LORE, new ItemLore(List.of(
				Component.literal("Lump-sum amount"),
				Component.literal("1,250,000")
			)));
			checkEquals(1_250_000.0, EstimatedValueOverlay.parseTradeCoins(tradeCoins), "trade lump-sum coin parsing");
			checkEquals("Gold Chest", EstimatedValueOverlay.normalizeChestTitle("Gold"), "bare Gold chest title normalizes");
			checkEquals("Diamond Chest", EstimatedValueOverlay.normalizeChestTitle("Diamond"), "bare Diamond chest title normalizes");
			checkEquals("Free Chest", EstimatedValueOverlay.normalizeChestTitle("Free Chest Chest"), "duplicate Kuudra Chest title normalizes");
		}));

		DevChecks.add(new DevChecks.Step("price tooltips and estimated item value", 0, 20 * 60, client -> Prices.bazaarCount() > 0 && Prices.lowestBinCount() > 0, client -> Prices.refresh(), client -> {
			ItemStack stack = skyblockStack(Items.DIAMOND, 32, "ENCHANTED_DIAMOND", List.of("UNCOMMON"));
			List<Component> single = PriceTooltip.buildLines(stack, List.of(), null, false, true, true, Prices.AvgBinMode.THREE_DAY, true, false);
			List<Component> shifted = PriceTooltip.buildLines(stack, List.of(), null, true, true, true, Prices.AvgBinMode.THREE_DAY, true, false);
			check(single.size() >= 4, "bazaar stack shows buy, sell, and shift hint");
			check(shifted.stream().anyMatch(line -> line.getString().contains("(x32)")), "holding Shift multiplies by stack size");

			ItemStack sackItem = skyblockStack(Items.DIAMOND, 1, "ENCHANTED_DIAMOND", List.of("Enchanted Mining Sack", "Stored: 1,500/20,160"));
			List<Component> sackPlain = PriceTooltip.buildLines(sackItem, List.of(), "Enchanted Mining Sack", false, true, true, Prices.AvgBinMode.THREE_DAY, true, false);
			List<Component> sackShift = PriceTooltip.buildLines(sackItem, List.of(), "Enchanted Mining Sack", true, true, true, Prices.AvgBinMode.THREE_DAY, true, false);
			check(sackPlain.stream().anyMatch(line -> line.getString().contains("1,500")), "sack item hints stored count when not holding Shift");
			check(sackShift.stream().anyMatch(line -> line.getString().contains("(x1,500)")), "holding Shift inside a sack multiplies by stored count");

			// Upgraded Hyperion with Wither Scrolls, Recombobulator, HPB+Fuming, Master Stars, Gemstones, and Enchantments.
			ItemStack hyperion = upgradedHyperion();
			EstimatedItemValue.Result estimate = EstimatedItemValue.evaluate(hyperion, false);
			check(estimate != null, "upgraded Hyperion evaluates to a non-null result");
			check(estimate != null && estimate.hasUpgrades(), "upgraded Hyperion reports upgrades");
			check(estimate != null && estimate.unitTotal() > estimate.basePrice(), "upgraded Hyperion total exceeds base price");
			check(estimate != null && estimate.entries().size() >= 5, "upgraded Hyperion lists multiple modifier entries");

			List<Component> hypeLines = PriceTooltip.buildLines(hyperion, List.of(), null, false, true, true, Prices.AvgBinMode.BOTH, true, true);
			check(hypeLines.stream().anyMatch(line -> line.getString().contains("Lowest BIN")), "auction item shows Lowest BIN");
			check(hypeLines.stream().anyMatch(line -> line.getString().contains("Est. Value")), "upgraded item shows Estimated Value line");

			// Dungeon Essence head with no SkyBlock ID still prices via Bazaar ESSENCE_UNDEAD x12.
			ItemStack undeadEssence = new ItemStack(Items.PLAYER_HEAD, 1);
			undeadEssence.set(DataComponents.CUSTOM_NAME, Component.literal("Undead Essence x12"));
			List<Component> essenceLines = PriceTooltip.buildLines(undeadEssence, List.of(), "Gold", false, true, true, Prices.AvgBinMode.THREE_DAY, true, false);
			check(essenceLines.stream().anyMatch(line -> line.getString().contains("Bazaar Buy (x12)")), "essence reward icon shows Bazaar Buy for full x12 bundle");
		}));
	}

	private static ItemStack upgradedHyperion() {
		ItemStack stack = new ItemStack(Items.IRON_SWORD, 1);
		CompoundTag tag = new CompoundTag();
		tag.putString("id", "HYPERION");
		tag.putInt("rarity_upgrades", 1);
		tag.putInt("hot_potato_count", 15);
		tag.putInt("upgrade_level", 7);

		ListTag scrolls = new ListTag();
		scrolls.add(StringTag.valueOf("IMPLOSION_SCROLL"));
		scrolls.add(StringTag.valueOf("WITHER_SHIELD_SCROLL"));
		scrolls.add(StringTag.valueOf("SHADOW_WARP_SCROLL"));
		tag.put("ability_scroll", scrolls);

		CompoundTag ench = new CompoundTag();
		ench.putInt("ultimate_wither_impact", 1);
		ench.putInt("smite", 7);
		ench.putInt("ultimate_wise", 5);
		tag.put("enchantments", ench);

		CompoundTag gems = new CompoundTag();
		gems.putString("SAPPHIRE_0", "PERFECT");
		tag.put("gems", gems);

		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		stack.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("MYTHIC DUNGEON SWORD"))));
		return stack;
	}

	private static ItemStack skyblockStack(net.minecraft.world.item.Item item, int count, String id, List<String> loreLines) {
		ItemStack stack = new ItemStack(item, count);
		CompoundTag tag = new CompoundTag();
		tag.putString("id", id);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		stack.set(DataComponents.LORE, new ItemLore(loreLines.stream().<Component>map(Component::literal).toList()));
		return stack;
	}
}
