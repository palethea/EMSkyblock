package net.emskyblock.client.skyblock.price;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.config.EMSkyblockConfig;
import net.emskyblock.client.skyblock.SkyblockLocation;
import net.emskyblock.client.skyblock.item.SkyblockItem;
import net.emskyblock.client.skyblock.repo.NeuRepo;
import net.emskyblock.client.util.EMSkyblockTexts;
import net.emskyblock.client.versioned.VersionedInput;
import net.emskyblock.client.versioned.VersionedScreens;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jspecify.annotations.Nullable;

// ----------
// Item price tooltips
// Description: Appends Bazaar (instant buy/sell) and Auction House (Lowest BIN) prices underneath SkyBlock item tooltips, scaling by stack count or stored sack count while holding Shift.
// ----------
public final class PriceTooltip {
	/** Normal and enchanted sack lore: "Stored: 28,183/60.5k" or "Stored: 12,345". */
	private static final Pattern SACK_STORED = Pattern.compile("\\bStored:\\s*([0-9.,]+[kKmMbB]?)(?:/\\S+)?");
	/** Filtered Gemstone Sack lore: " Amount: 5,968". */
	private static final Pattern GEMSTONE_AMOUNT = Pattern.compile("^\\s*Amount:\\s*([0-9.,]+[kKmMbB]?)\\b");
	/** Unfiltered Gemstone Sack group header: "Topaz Gemstones". */
	private static final Pattern GEMSTONE_GROUP = Pattern.compile("(?:^|\\s)([A-Za-z]+)\\s+Gemstones$");
	/** Unfiltered Gemstone Sack tier rows: " Rough: 78,999 (78,999)". */
	private static final Pattern GEMSTONE_TIER = Pattern.compile("^\\s*(Rough|Flawed|Fine):\\s*([0-9.,]+[kKmMbB]?)\\b");
	/** Dungeon / Kuudra Essence reward icons: "Undead Essence x15", "Wither Essence x8", or "Wither Essence". */
	private static final Pattern ESSENCE_ITEM = Pattern.compile("^([A-Za-z]+)\\s+Essence(?:\\s+x([0-9,]+))?$");

	private PriceTooltip() {
	}

	public static void register() {
		ItemTooltipCallback.EVENT.register(PriceTooltip::onTooltip);
	}

	private static void onTooltip(ItemStack stack, Item.TooltipContext context, TooltipFlag flag, List<Component> lines) {
		EMSkyblockConfig config = EMSkyblockClient.config();
		if (stack.isEmpty() || config == null || !config.priceTooltips() || !SkyblockLocation.onSkyblock() || !Prices.loaded()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		boolean shift = VersionedInput.isShiftDown(client);
		String screenTitle = currentContainerTitle(client);
		List<Component> additions = buildLines(
			stack,
			lines,
			screenTitle,
			shift,
			config.priceBazaar(),
			config.priceAuction(),
			config.priceAvgBin(),
			config.priceEstimatedValue(),
			config.priceCompact()
		);
		if (additions.isEmpty()) {
			return;
		}
		int insertAt = insertionIndex(stack, flag, lines);
		lines.addAll(insertAt, additions);
	}

	/** Builds the tooltip lines to insert for {@code stack}, or an empty list when no price applies. */
	static List<Component> buildLines(
		ItemStack stack,
		List<Component> existingLines,
		@Nullable String screenTitle,
		boolean shift,
		boolean showBazaar,
		boolean showAuction,
		Prices.AvgBinMode avgBinMode,
		boolean showEstimatedValue,
		boolean compact
	) {
		List<String> lore = SkyblockItem.lore(stack);
		boolean inSack = isSackContext(screenTitle, lore);
		String neuId = resolveNeuId(stack, inSack);
		long essenceCount = -1L;
		if (neuId.isEmpty()) {
			String hover = strip(stack.getHoverName().getString()).strip();
			Matcher essence = ESSENCE_ITEM.matcher(hover);
			if (essence.matches()) {
				neuId = "ESSENCE_" + essence.group(1).toUpperCase(Locale.ROOT);
				String qty = essence.group(2);
				essenceCount = qty == null ? 1L : Math.max(1L, parseAbbreviatedLong(qty));
			}
		}

		// Unfiltered Gemstone Sack slots group Rough, Flawed, and Fine into one icon without a single item ID.
		if (neuId.isEmpty() && inSack && showBazaar) {
			return buildGemstoneGroupLines(stack, lore, shift, compact);
		}
		if (neuId.isEmpty()) {
			return List.of();
		}

		Prices.BazaarPrice bz = showBazaar ? Prices.bazaar(neuId) : null;
		boolean hasBazaar = bz != null && (bz.buy() > 0.0 || bz.sell() > 0.0);
		OptionalDouble lbin = !hasBazaar && showAuction ? Prices.lowestBin(neuId) : OptionalDouble.empty();
		boolean hasAuction = lbin.isPresent() && lbin.getAsDouble() > 0.0;

		// 1-day and 3-day average BIN sell prices for auctionable items.
		OptionalDouble avg1 = !hasBazaar && (avgBinMode == Prices.AvgBinMode.ONE_DAY || avgBinMode == Prices.AvgBinMode.BOTH)
			? Prices.avgBin1Day(neuId)
			: OptionalDouble.empty();
		OptionalDouble avg3 = !hasBazaar && (avgBinMode == Prices.AvgBinMode.THREE_DAY || avgBinMode == Prices.AvgBinMode.BOTH)
			? Prices.avgBin3Day(neuId)
			: OptionalDouble.empty();
		boolean hasAvg1 = avg1.isPresent() && avg1.getAsDouble() > 0.0;
		boolean hasAvg3 = avg3.isPresent() && avg3.getAsDouble() > 0.0;

		EstimatedItemValue.Result estimate = showEstimatedValue && !inSack ? EstimatedItemValue.evaluate(stack) : null;
		boolean showEstimate = estimate != null
			&& estimate.unitTotal() > 0.0
			&& (estimate.hasUpgrades() || (!hasBazaar && !hasAuction && !hasAvg1 && !hasAvg3));

		if (!hasBazaar && !hasAuction && !hasAvg1 && !hasAvg3 && !showEstimate) {
			return List.of();
		}

		long sackCount = inSack ? parseSackCount(lore) : -1L;
		long stackCount = Math.max(1, stack.getCount());
		boolean isEssenceBundle = essenceCount > 1L;
		boolean multiplied = isEssenceBundle || (shift && (sackCount >= 0L || stackCount > 1L));
		long multiplier = isEssenceBundle ? essenceCount : multiplied ? (sackCount >= 0L ? sackCount : stackCount) : 1L;
		String countTag = multiplied ? " (x" + formatCount(multiplier) + ")" : "";

		List<Component> out = new ArrayList<>(6);
		out.add(Component.empty());
		if (hasBazaar) {
			out.add(priceLine(EMSkyblockTexts.PRICE_BAZAAR_BUY, countTag, bz.buy(), multiplier, compact));
			out.add(priceLine(EMSkyblockTexts.PRICE_BAZAAR_SELL, countTag, bz.sell(), multiplier, compact));
		} else {
			if (hasAuction) {
				out.add(priceLine(EMSkyblockTexts.PRICE_LOWEST_BIN, countTag, lbin.getAsDouble(), multiplier, compact));
			}
			if (hasAvg1) {
				out.add(priceLine(EMSkyblockTexts.PRICE_AVG_BIN_1D, countTag, avg1.getAsDouble(), multiplier, compact));
			}
			if (hasAvg3) {
				out.add(priceLine(EMSkyblockTexts.PRICE_AVG_BIN_3D, countTag, avg3.getAsDouble(), multiplier, compact));
			}
		}
		if (showEstimate) {
			out.add(estimateLine(countTag, estimate.unitTotal(), multiplier, compact));
		}

		if (!shift) {
			if (sackCount >= 0L) {
				out.add(Component.translatable(EMSkyblockTexts.PRICE_SHIFT_SACK, formatCount(sackCount))
					.withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
			} else if (stackCount > 1L) {
				out.add(Component.translatable(EMSkyblockTexts.PRICE_SHIFT_STACK, formatCount(stackCount))
					.withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
			}
		}
		return out;
	}

	/** Handles unfiltered Gemstone Sack items (e.g. "Topaz Gemstones") summing Rough, Flawed, and Fine tiers. */
	private static List<Component> buildGemstoneGroupLines(ItemStack stack, List<String> lore, boolean shift, boolean compact) {
		String name = strip(stack.getHoverName().getString());
		Matcher group = GEMSTONE_GROUP.matcher(name);
		if (!group.find()) {
			return List.of();
		}
		String gem = group.group(1).toUpperCase(Locale.ROOT);
		double totalBuy = 0.0;
		double totalSell = 0.0;
		long totalItems = 0L;
		boolean foundPrice = false;

		for (String line : lore) {
			Matcher tier = GEMSTONE_TIER.matcher(line);
			if (!tier.find()) {
				continue;
			}
			String tierId = tier.group(1).toUpperCase(Locale.ROOT) + "_" + gem + "_GEM";
			Prices.BazaarPrice bz = Prices.bazaar(tierId);
			if (bz == null || (bz.buy() <= 0.0 && bz.sell() <= 0.0)) {
				continue;
			}
			long count = parseAbbreviatedLong(tier.group(2));
			if (count < 0L) {
				continue;
			}
			foundPrice = true;
			totalItems += count;
			if (bz.buy() > 0.0) {
				totalBuy += bz.buy() * count;
			}
			if (bz.sell() > 0.0) {
				totalSell += bz.sell() * count;
			}
		}
		if (!foundPrice) {
			return List.of();
		}

		List<Component> out = new ArrayList<>(4);
		out.add(Component.empty());
		if (shift) {
			String tag = " (" + formatCount(totalItems) + ")";
			out.add(totalPriceLine(EMSkyblockTexts.PRICE_BAZAAR_BUY, tag, totalBuy, totalItems == 0L, compact));
			out.add(totalPriceLine(EMSkyblockTexts.PRICE_BAZAAR_SELL, tag, totalSell, totalItems == 0L, compact));
		} else {
			Prices.BazaarPrice rough = Prices.bazaar("ROUGH_" + gem + "_GEM");
			if (rough != null && (rough.buy() > 0.0 || rough.sell() > 0.0)) {
				out.add(priceLine(EMSkyblockTexts.PRICE_BAZAAR_BUY, "", rough.buy(), 1L, compact));
				out.add(priceLine(EMSkyblockTexts.PRICE_BAZAAR_SELL, "", rough.sell(), 1L, compact));
			}
			out.add(Component.translatable(EMSkyblockTexts.PRICE_SHIFT_SACK, formatCount(totalItems))
				.withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
		}
		return out;
	}

	private static MutableComponent estimateLine(String countTag, double unitValue, long multiplier, boolean compact) {
		MutableComponent label = Component.translatable(EMSkyblockTexts.PRICE_ESTIMATED_VALUE).withStyle(ChatFormatting.AQUA);
		if (!countTag.isEmpty()) {
			label.append(Component.literal(countTag).withStyle(ChatFormatting.GRAY));
		}
		label.append(Component.literal(": ").withStyle(ChatFormatting.AQUA));
		return label.append(Component.literal(formatCoins(unitValue * multiplier, compact)).withStyle(ChatFormatting.YELLOW));
	}

	private static MutableComponent priceLine(String labelKey, String countTag, double unitPrice, long multiplier, boolean compact) {
		MutableComponent label = Component.translatable(labelKey).withStyle(ChatFormatting.GOLD);
		if (!countTag.isEmpty()) {
			label.append(Component.literal(countTag).withStyle(ChatFormatting.GRAY));
		}
		label.append(Component.literal(": ").withStyle(ChatFormatting.GOLD));
		if (unitPrice <= 0.0) {
			return label.append(Component.translatable(EMSkyblockTexts.PRICE_NO_OFFERS).withStyle(ChatFormatting.RED));
		}
		double total = unitPrice * multiplier;
		return label.append(Component.literal(formatCoins(total, compact)).withStyle(ChatFormatting.YELLOW));
	}

	private static MutableComponent totalPriceLine(String labelKey, String countTag, double total, boolean zeroStored, boolean compact) {
		MutableComponent label = Component.translatable(labelKey).withStyle(ChatFormatting.GOLD);
		if (!countTag.isEmpty()) {
			label.append(Component.literal(countTag).withStyle(ChatFormatting.GRAY));
		}
		label.append(Component.literal(": ").withStyle(ChatFormatting.GOLD));
		if (total <= 0.0 && !zeroStored) {
			return label.append(Component.translatable(EMSkyblockTexts.PRICE_NO_OFFERS).withStyle(ChatFormatting.RED));
		}
		return label.append(Component.literal(formatCoins(total, compact)).withStyle(ChatFormatting.YELLOW));
	}

	private static String resolveNeuId(ItemStack stack, boolean inSack) {
		String id = SkyblockItem.neuId(stack);
		if (!id.isEmpty()) {
			return id;
		}
		if (!inSack) {
			return "";
		}
		String cleanName = cleanDisplayName(stack.getHoverName().getString());
		if (cleanName.isEmpty()) {
			return "";
		}
		String byName = NeuRepo.idByName(cleanName);
		return byName == null ? "" : byName;
	}

	static boolean isSackContext(@Nullable String screenTitle, List<String> lore) {
		if (screenTitle != null) {
			String trimmed = screenTitle.strip();
			if (trimmed.endsWith("Sack") && !trimmed.equals("Sack of Sacks")) {
				return true;
			}
		}
		if (!lore.isEmpty()) {
			String first = lore.getFirst().strip();
			if (first.endsWith("Sack") || first.endsWith("Gemstones")) {
				return true;
			}
		}
		return false;
	}

	/** Reads the stored item count from a sack item's lore, or -1 if none is present. */
	static long parseSackCount(List<String> lore) {
		for (String line : lore) {
			Matcher amount = GEMSTONE_AMOUNT.matcher(line);
			if (amount.find()) {
				return parseAbbreviatedLong(amount.group(1));
			}
			Matcher stored = SACK_STORED.matcher(line);
			if (stored.find()) {
				return parseAbbreviatedLong(stored.group(1));
			}
		}
		return -1L;
	}

	/** Parses SkyBlock numbers like "28,183", "60.5k", "1.2M", or "0". Returns -1 on invalid input. */
	static long parseAbbreviatedLong(String raw) {
		if (raw == null || raw.isEmpty()) {
			return -1L;
		}
		String cleaned = raw.replace(",", "").strip();
		if (cleaned.isEmpty()) {
			return -1L;
		}
		char last = Character.toLowerCase(cleaned.charAt(cleaned.length() - 1));
		double scale = 1.0;
		if (last == 'k') {
			scale = 1_000.0;
			cleaned = cleaned.substring(0, cleaned.length() - 1);
		} else if (last == 'm') {
			scale = 1_000_000.0;
			cleaned = cleaned.substring(0, cleaned.length() - 1);
		} else if (last == 'b') {
			scale = 1_000_000_000.0;
			cleaned = cleaned.substring(0, cleaned.length() - 1);
		}
		try {
			if (scale == 1.0 && cleaned.indexOf('.') < 0) {
				return Long.parseLong(cleaned);
			}
			return Math.round(Double.parseDouble(cleaned) * scale);
		} catch (NumberFormatException exception) {
			return -1L;
		}
	}

	/** Formats a signed coin delta like "+1.25M" or "-500k" (always compact for overlay readability). */
	public static String formatSignedCompact(double coins) {
		if (Math.abs(coins) < 0.5) {
			return "0";
		}
		String prefix = coins > 0.0 ? "+" : "-";
		return prefix + formatShortNumber(Math.abs(coins));
	}

	/** Formats a coin value in compact form without the "coins" word, e.g. "1.25M" or "850k". */
	public static String formatShortNumber(double coins) {
		if (coins <= 0.0) {
			return "0";
		}
		if (coins >= 1_000_000_000.0) {
			return formatCompact(coins / 1_000_000_000.0, "B");
		}
		if (coins >= 1_000_000.0) {
			return formatCompact(coins / 1_000_000.0, "M");
		}
		if (coins >= 1_000.0) {
			return formatCompact(coins / 1_000.0, "k");
		}
		return formatSmall(coins);
	}

	/** Formats a coin value as either exact comma-separated ("1,234,567 coins") or compact ("1.23M coins"). */
	public static String formatCoins(double coins, boolean compact) {
		if (coins <= 0.0) {
			return "0 coins";
		}
		String number;
		if (compact) {
			if (coins >= 1_000_000_000.0) {
				number = formatCompact(coins / 1_000_000_000.0, "B");
			} else if (coins >= 1_000_000.0) {
				number = formatCompact(coins / 1_000_000.0, "M");
			} else if (coins >= 1_000.0) {
				number = formatCompact(coins / 1_000.0, "k");
			} else {
				number = formatSmall(coins);
			}
		} else {
			number = formatSmall(coins);
		}
		return number + (number.equals("1") ? " coin" : " coins");
	}

	private static String formatSmall(double coins) {
		if (coins >= 100.0 || Math.abs(coins - Math.rint(coins)) < 0.05) {
			return String.format(Locale.US, "%,d", Math.round(coins));
		}
		return String.format(Locale.US, "%,.1f", coins);
	}

	private static String formatCompact(double value, String suffix) {
		String formatted = value >= 100.0
			? String.format(Locale.US, "%.1f", value)
			: String.format(Locale.US, "%.2f", value);
		if (formatted.endsWith(".00")) {
			formatted = formatted.substring(0, formatted.length() - 3);
		} else if (formatted.endsWith(".0")) {
			formatted = formatted.substring(0, formatted.length() - 2);
		} else if (formatted.endsWith("0") && formatted.indexOf('.') >= 0) {
			formatted = formatted.substring(0, formatted.length() - 1);
		}
		return formatted + suffix;
	}

	private static String formatCount(long count) {
		return String.format(Locale.US, "%,d", count);
	}

	private static int insertionIndex(ItemStack stack, TooltipFlag flag, List<Component> lines) {
		if (!flag.isAdvanced() || lines.isEmpty()) {
			return lines.size();
		}
		String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		for (int i = lines.size() - 1; i >= Math.max(0, lines.size() - 4); i--) {
			if (itemId.equals(strip(lines.get(i).getString()))) {
				return i;
			}
		}
		return lines.size();
	}

	private static @Nullable String currentContainerTitle(Minecraft client) {
		if (VersionedScreens.screen(client) instanceof ContainerScreen container) {
			return strip(container.getTitle().getString());
		}
		return null;
	}

	private static String cleanDisplayName(String raw) {
		String plain = strip(raw).strip();
		int start = 0;
		while (start < plain.length()) {
			char c = plain.charAt(start);
			if (Character.isLetterOrDigit(c)) {
				break;
			}
			start++;
		}
		return plain.substring(start).strip();
	}

	private static String strip(String text) {
		String plain = ChatFormatting.stripFormatting(text);
		return plain == null ? "" : plain;
	}
}
