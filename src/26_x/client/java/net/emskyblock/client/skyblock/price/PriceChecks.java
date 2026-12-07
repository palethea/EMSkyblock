package net.emskyblock.client.skyblock.price;

import java.util.List;
import net.emskyblock.client.debug.DevChecks;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import static net.emskyblock.client.debug.DevChecks.check;
import static net.emskyblock.client.debug.DevChecks.checkEquals;

/** Dev checks for item price tooltips, sack stored count parsing, and Shift stack/sack totals. */
public final class PriceChecks {
	private PriceChecks() {
	}

	public static void register() {
		if (!DevChecks.active()) {
			return;
		}
		DevChecks.add(new DevChecks.Step("price formatting and sack parsing", 0, client -> {
		}, client -> {
			checkEquals("1,250 coins", PriceTooltip.formatCoins(1250.0, false), "exact formatting");
			checkEquals("4.5 coins", PriceTooltip.formatCoins(4.5, false), "small fractional formatting");
			checkEquals("1.25M coins", PriceTooltip.formatCoins(1_250_000.0, true), "compact millions");
			checkEquals("28,183", String.format(java.util.Locale.US, "%,d", PriceTooltip.parseSackCount(List.of("Mining Sack", "Stored: 28,183/60.5k"))), "standard sack stored count");
			checkEquals(5968L, PriceTooltip.parseSackCount(List.of("Gemstones", " Amount: 5,968")), "gemstone sack amount");
			checkEquals(60500L, PriceTooltip.parseAbbreviatedLong("60.5k"), "abbreviated k parsing");
			check(PriceTooltip.isSackContext("Mining Sack", List.of()), "sack screen detected by title");
			check(!PriceTooltip.isSackContext("Sack of Sacks", List.of("Click to open")), "Sack of Sacks is not a single item sack");
		}));

		DevChecks.add(new DevChecks.Step("price tooltip lines", 0, 20 * 60, client -> Prices.bazaarCount() > 0 && Prices.lowestBinCount() > 0, client -> Prices.refresh(), client -> {
			ItemStack stack = skyblockStack(Items.DIAMOND, 32, "ENCHANTED_DIAMOND", List.of("UNCOMMON"));
			List<Component> single = PriceTooltip.buildLines(stack, List.of(), null, false, true, true, false);
			List<Component> shifted = PriceTooltip.buildLines(stack, List.of(), null, true, true, true, false);
			check(single.size() >= 4, "bazaar stack shows buy, sell, and shift hint");
			check(shifted.stream().anyMatch(line -> line.getString().contains("(x32)")), "holding Shift multiplies by stack size");

			ItemStack sackItem = skyblockStack(Items.DIAMOND, 1, "ENCHANTED_DIAMOND", List.of("Enchanted Mining Sack", "Stored: 1,500/20,160"));
			List<Component> sackPlain = PriceTooltip.buildLines(sackItem, List.of(), "Enchanted Mining Sack", false, true, true, false);
			List<Component> sackShift = PriceTooltip.buildLines(sackItem, List.of(), "Enchanted Mining Sack", true, true, true, false);
			check(sackPlain.stream().anyMatch(line -> line.getString().contains("1,500")), "sack item hints stored count when not holding Shift");
			check(sackShift.stream().anyMatch(line -> line.getString().contains("(x1,500)")), "holding Shift inside a sack multiplies by stored count");

			ItemStack sword = skyblockStack(Items.IRON_SWORD, 1, "HYPERION", List.of("MYTHIC DUNGEON SWORD"));
			List<Component> lbin = PriceTooltip.buildLines(sword, List.of(), null, false, true, true, false);
			check(lbin.stream().anyMatch(line -> line.getString().contains("Lowest BIN")), "auction item shows Lowest BIN");
		}));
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
