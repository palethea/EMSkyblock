package net.emskyblock.client.skyblock.price;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.config.EMSkyblockConfig;
import net.emskyblock.client.gui.ui.UiOpacity;
import net.emskyblock.client.gui.ui.UiShapes;
import net.emskyblock.client.gui.ui.UiText;
import net.emskyblock.client.gui.ui.UiTheme;
import net.emskyblock.client.skyblock.SkyblockLocation;
import net.emskyblock.client.skyblock.item.SkyblockItem;
import net.emskyblock.client.skyblock.repo.NeuRepo;
import net.emskyblock.client.skyblock.storage.StorageData;
import net.emskyblock.client.skyblock.storage.StorageOverlay;
import net.emskyblock.client.skyblock.storage.StorageScreens;
import net.emskyblock.client.skyblock.storage.StorageTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

// ----------
// Estimated value overlay panels
// Description: Draws sleek EMSkyblock-styled value cards alongside inventories and chests for Hovered Item Breakdowns, Open Chest/Storage Totals, Dungeon & Kuudra Chest Profit (including Croesus), and Player Trade Value comparisons.
// ----------
public final class EstimatedValueOverlay {
	private static final int MARGIN = 8;
	private static final int PAD_X = 10;
	private static final int PAD_Y = 9;
	private static final int ROW_H = 12;
	private static final int CHILD_ROW_H = 11;
	private static final int DIVIDER_GAP = 7;
	private static final int MIN_WIDTH = 152;
	private static final int MAX_WIDTH = 220;
	private static final int MAX_VISIBLE_ROWS = 14;
	private static final int MAX_CHILDREN_PER_GROUP = 4;

	/** Player trade menu title: "You     PlayerName" (5 spaces). */
	private static final Pattern TRADE_TITLE = Pattern.compile("^You {5}(.+)$");
	/** Coin amount in trade lump-sum lore or reward chest cost lore. */
	private static final Pattern COINS_AMOUNT = Pattern.compile("([0-9][0-9.,]*[kKmMbB]?)\\s+Coins?\\b", Pattern.CASE_INSENSITIVE);
	/** Standalone coin number on the last line of Hypixel's trade coin icon: "1,500,000" or "(1.5M)". */
	private static final Pattern TRADE_LUMP_NUMBER = Pattern.compile("([0-9][0-9.,]*[kKmMbB]?)");
	/** Dungeon / Kuudra essence reward icon: "Wither Essence x120". */
	private static final Pattern ESSENCE_REWARD = Pattern.compile("^([A-Za-z]+)\\s+Essence\\s+x([0-9,]+)$");
	/** Croesus / reward chest enchanted book lore: "Enchanted Book (Ultimate Wise I)". */
	private static final Pattern CROESUS_BOOK = Pattern.compile("^Enchanted Book\\s*\\((.+?)\\s+([IVX]+|\\d+)\\)$");

	private static final Set<String> REWARD_CHEST_TITLES = Set.of(
		"Wood Chest", "Gold Chest", "Diamond Chest", "Emerald Chest", "Obsidian Chest", "Bedrock Chest",
		"Free Chest", "Paid Chest", "Free Chest Chest", "Paid Chest Chest"
	);

	private static final Set<String> IGNORED_CHEST_CONTROLS = Set.of(
		"Open Reward Chest", "Close", "Go Back", "Reroll Chest", "Next Page", "Previous Page",
		"Search", "Sort", "Filter", "Confirm", "Cancel"
	);

	/** Non-storage Hypixel menus where showing a "Container Value" sum would just add up UI buttons/shop listings. */
	private static final Set<String> NON_STORAGE_MENU_PREFIXES = Set.of(
		"SkyBlock Menu", "Bazaar", "Auction", "Manage Auctions", "Create BIN", "Create Auction",
		"Co-op Auction", "Craft Item", "Reforge", "Anvil", "Enchant Item", "The Hex",
		"Calendar", "Collections", "Skills", "Recipes", "Quest Log", "Fast Travel",
		"Bank", "Personal Bank", "Shop", "Merchant", "NPC", "Trades", "Trade ",
		"Booster Cookie", "Bits Shop", "Elizabeth", "Community Shop", "Profile Management",
		"Settings", "Your SkyBlock", "Bestiary", "Heart of the Mountain", "Heart of the Forest",
		"Slayer", "Maddox", "Dungeon Hub", "Party Finder", "Catacombs", "Master Mode",
		"Kuudra", "Croesus", "Jacob", "Visitor", "Composter", "Desk", "Bazaar ➜", "Auctions"
	);

	/** One rendered line inside an overlay card. */
	private record CardRow(String left, String right, int leftColor, int rightColor, boolean child, boolean dividerBefore) {
	}

	/** Complete overlay card content ready to draw. */
	private record Card(
		String title,
		@Nullable String subtitle,
		String headerRight,
		int headerRightColor,
		List<CardRow> rows,
		boolean preferLeft
	) {
	}

	/** Analyzed player trade summary (exposed package-private for dev checks). */
	record TradeSummary(
		String otherPlayer,
		double yourTotal,
		double theirTotal,
		double yourCoins,
		double theirCoins,
		List<NamedValue> yourItems,
		List<NamedValue> theirItems
	) {
		double net() {
			return theirTotal - yourTotal;
		}
	}

	/** Analyzed Dungeon / Kuudra reward chest summary (exposed package-private for dev checks). */
	record ChestProfitSummary(
		String chestName,
		double lootValue,
		double openCost,
		boolean usesKey,
		List<NamedValue> lootItems
	) {
		double profit() {
			return lootValue - openCost;
		}
	}

	/** One chest option inside a Croesus chest selector menu. */
	record CroesusChest(String name, double lootValue, double openCost, boolean opened) {
		double profit() {
			return lootValue - openCost;
		}
	}

	record NamedValue(String name, double value) {
	}

	private EstimatedValueOverlay() {
	}

	/** Renders the active Estimated Value panel for {@code screen}, if enabled and applicable. */
	public static void render(
		AbstractContainerScreen<?> screen,
		GuiGraphicsExtractor context,
		int leftPos,
		int topPos,
		int imageWidth,
		@Nullable Slot hoveredSlot,
		int mouseX,
		int mouseY
	) {
		EMSkyblockConfig config = EMSkyblockClient.config();
		if (config == null || !config.estValueEnabled() || !SkyblockLocation.onSkyblock() || !Prices.loaded()) {
			return;
		}

		UiTheme theme = UiTheme.current();
		boolean compact = config.priceCompact();
		boolean storageActive = StorageOverlay.active(screen);
		String title = strip(screen.getTitle().getString()).strip();
		ChestMenu chestMenu = screen instanceof ContainerScreen cs ? cs.getMenu() : null;

		Card card = null;

		// Priority 1: Hypixel Player Trade menu.
		if (chestMenu != null && config.estValueTrade()) {
			Matcher tradeMatch = TRADE_TITLE.matcher(title);
			if (tradeMatch.matches()) {
				TradeSummary summary = analyzeTrade(chestMenu, tradeMatch.group(1).strip());
				card = buildTradeCard(summary, theme, compact);
			}
		}

		// Priority 2: Dungeon / Kuudra Reward Chest or Croesus selector.
		if (card == null && chestMenu != null && config.estValueChestProfit()) {
			if (REWARD_CHEST_TITLES.contains(title)) {
				ChestProfitSummary profit = analyzeRewardChest(chestMenu, title);
				if (profit != null) {
					card = buildChestProfitCard(profit, theme, compact);
				}
			} else if (isCroesusMenu(title)) {
				List<CroesusChest> chests = analyzeCroesusMenu(chestMenu);
				if (!chests.isEmpty()) {
					card = buildCroesusCard(title, chests, theme, compact);
				}
			}
		}

		// Priority 3: Hovered Item Value Breakdown (works in chests, player inventory, and Storage Overlay!).
		if (card == null && config.estValueBreakdown()) {
			ItemStack hovered = resolveHoveredItem(screen, hoveredSlot, storageActive);
			if (!hovered.isEmpty()) {
				EstimatedItemValue.Result result = EstimatedItemValue.evaluate(hovered);
				if (result != null && (result.hasUpgrades() || result.entries().size() > 1)) {
					card = buildBreakdownCard(result, hovered.getCount(), theme, compact);
				}
			}
		}

		// Priority 4: Open Chest / Storage Container Value when not hovering an upgraded item.
		if (card == null && chestMenu != null && config.estValueContainer()) {
			if (storageActive) {
				card = buildStorageCard(chestMenu, theme, compact);
			} else if (isValuableContainerTitle(title)) {
				card = buildContainerCard(chestMenu, title, theme, compact);
			}
		}

		if (card == null) {
			return;
		}

		drawCard(screen, context, card, theme, leftPos, topPos, imageWidth, storageActive, mouseX);
	}

	// ---- Card builders -------------------------------------------------------------------------

	private static Card buildBreakdownCard(EstimatedItemValue.Result result, int stackCount, UiTheme theme, boolean compact) {
		int count = Math.max(1, stackCount);
		double total = result.stackTotal(count);
		String subtitle = count > 1 ? "x" + count + " stack" : "Estimated Item Value";
		String headerRight = formatValue(total, compact);

		List<CardRow> rows = new ArrayList<>();
		int used = 0;
		for (EstimatedItemValue.Entry entry : result.entries()) {
			if (used >= MAX_VISIBLE_ROWS) {
				break;
			}
			double val = entry.value() * count;
			rows.add(new CardRow(entry.label(), formatValue(val, compact), theme.text(), coinColor(), false, false));
			used++;

			List<EstimatedItemValue.Entry> children = entry.children();
			if (!children.isEmpty() && used < MAX_VISIBLE_ROWS) {
				int limit = Math.min(children.size(), Math.min(MAX_CHILDREN_PER_GROUP, MAX_VISIBLE_ROWS - used));
				for (int i = 0; i < limit; i++) {
					EstimatedItemValue.Entry child = children.get(i);
					rows.add(new CardRow("  " + child.label(), formatValue(child.value() * count, compact), theme.textSecondary(), theme.muted(), true, false));
					used++;
				}
				int remaining = children.size() - limit;
				if (remaining > 0 && used < MAX_VISIBLE_ROWS) {
					rows.add(new CardRow("  +" + remaining + " more", "", theme.muted(), theme.muted(), true, false));
					used++;
				}
			}
		}

		return new Card(result.displayName(), subtitle, headerRight, coinColor(), rows, true);
	}

	private static Card buildTradeCard(TradeSummary summary, UiTheme theme, boolean compact) {
		double net = summary.net();
		String netText = Math.abs(net) < 1.0 ? "Even" : PriceTooltip.formatSignedCompact(net);
		int netColor = Math.abs(net) < 1.0 ? theme.muted() : net > 0.0 ? profitColor() : lossColor();

		List<CardRow> rows = new ArrayList<>();
		rows.add(new CardRow("You give", formatValue(summary.yourTotal(), compact), theme.text(), coinColor(), false, false));
		addTradeSideRows(rows, summary.yourCoins(), summary.yourItems(), theme, compact);

		rows.add(new CardRow("You get", formatValue(summary.theirTotal(), compact), theme.text(), coinColor(), false, true));
		addTradeSideRows(rows, summary.theirCoins(), summary.theirItems(), theme, compact);

		rows.add(new CardRow("Net Difference", netText, theme.text(), netColor, false, true));
		return new Card("Trade Value", "with " + summary.otherPlayer(), netText, netColor, rows, false);
	}

	private static void addTradeSideRows(List<CardRow> rows, double coins, List<NamedValue> items, UiTheme theme, boolean compact) {
		int shown = 0;
		if (coins > 0.0) {
			rows.add(new CardRow("  Coins", formatValue(coins, compact), theme.textSecondary(), theme.muted(), true, false));
			shown++;
		}
		int maxItems = 4 - shown;
		int count = Math.min(items.size(), Math.max(0, maxItems));
		for (int i = 0; i < count; i++) {
			NamedValue item = items.get(i);
			rows.add(new CardRow("  " + item.name(), formatValue(item.value(), compact), theme.textSecondary(), theme.muted(), true, false));
		}
		int extra = items.size() - count;
		if (extra > 0) {
			rows.add(new CardRow("  +" + extra + " more", "", theme.muted(), theme.muted(), true, false));
		}
	}

	private static Card buildChestProfitCard(ChestProfitSummary summary, UiTheme theme, boolean compact) {
		double profit = summary.profit();
		String profitText = PriceTooltip.formatSignedCompact(profit);
		int color = profit >= 0.0 ? profitColor() : lossColor();

		List<CardRow> rows = new ArrayList<>();
		int limit = Math.min(summary.lootItems().size(), 8);
		for (int i = 0; i < limit; i++) {
			NamedValue item = summary.lootItems().get(i);
			rows.add(new CardRow(item.name(), formatValue(item.value(), compact), theme.text(), coinColor(), false, false));
		}
		if (summary.lootItems().size() > limit) {
			rows.add(new CardRow("+" + (summary.lootItems().size() - limit) + " more items", "", theme.muted(), theme.muted(), true, false));
		}

		rows.add(new CardRow("Loot Total", formatValue(summary.lootValue(), compact), theme.textSecondary(), coinColor(), false, true));
		String costLabel = summary.usesKey() ? "Cost (incl. Key)" : "Chest Cost";
		String costVal = summary.openCost() <= 0.0 ? "FREE" : "-" + formatValue(summary.openCost(), compact);
		rows.add(new CardRow(costLabel, costVal, theme.textSecondary(), summary.openCost() <= 0.0 ? profitColor() : lossColor(), false, false));
		rows.add(new CardRow("Net Profit", profitText, theme.text(), color, false, true));

		return new Card(summary.chestName(), "Chest Profit", profitText, color, rows, false);
	}

	private static Card buildCroesusCard(String title, List<CroesusChest> chests, UiTheme theme, boolean compact) {
		CroesusChest best = null;
		for (CroesusChest chest : chests) {
			if (!chest.opened() && (best == null || chest.profit() > best.profit())) {
				best = chest;
			}
		}
		String headerRight = best == null ? "" : PriceTooltip.formatSignedCompact(best.profit());
		int headerColor = best == null ? theme.muted() : best.profit() >= 0.0 ? profitColor() : lossColor();

		List<CroesusChest> sorted = new ArrayList<>(chests);
		sorted.sort(Comparator.comparingDouble(CroesusChest::profit).reversed());

		List<CardRow> rows = new ArrayList<>();
		for (CroesusChest chest : sorted) {
			boolean isBest = chest == best && !chest.opened();
			String label = (isBest ? "★ " : "") + chest.name() + (chest.opened() ? " (Opened)" : "");
			String right = PriceTooltip.formatSignedCompact(chest.profit());
			int leftColor = chest.opened() ? theme.muted() : isBest ? theme.accent() : theme.text();
			int rightColor = chest.opened() ? theme.muted() : chest.profit() >= 0.0 ? profitColor() : lossColor();
			rows.add(new CardRow(label, right, leftColor, rightColor, false, false));
		}
		String subtitle = best != null ? "Best: " + best.name() : "Croesus Chests";
		return new Card(title, subtitle, headerRight, headerColor, rows, false);
	}

	private static @Nullable Card buildStorageCard(ChestMenu menu, UiTheme theme, boolean compact) {
		Minecraft client = Minecraft.getInstance();
		int currentPage = StorageOverlay.currentPage();
		StorageData.Profile profile = StorageData.current(client);

		// Sum the open storage page if one is loaded.
		double pageTotal = 0.0;
		Map<String, Double> grouped = new LinkedHashMap<>();
		Map<String, Integer> counts = new LinkedHashMap<>();
		if (currentPage >= 0 && StorageTracker.loaded(menu)) {
			int containerSize = menu.getContainer().getContainerSize();
			for (int i = 9; i < containerSize; i++) {
				pageTotal += accumulateSlotValue(menu.getSlot(i).getItem(), grouped, counts);
			}
		}

		// Sum all remembered storage pages for the grand total.
		double allStorageTotal = 0.0;
		int loadedPages = 0;
		if (profile != null) {
			for (int page = 0; page < StorageScreens.PAGES; page++) {
				if (page == currentPage && StorageTracker.loaded(menu)) {
					allStorageTotal += pageTotal;
					loadedPages++;
					continue;
				}
				StorageData.Page remembered = profile.page(page);
				if (remembered == null) {
					continue;
				}
				loadedPages++;
				for (ItemStack item : remembered.items()) {
					if (currentPage < 0) {
						allStorageTotal += accumulateSlotValue(item, grouped, counts);
					} else {
						allStorageTotal += stackValue(item);
					}
				}
			}
		}

		double displayTotal = currentPage >= 0 ? pageTotal : allStorageTotal;
		if (displayTotal <= 0.0 && allStorageTotal <= 0.0) {
			return null;
		}

		String title = currentPage >= 0
			? (StorageScreens.isEnderChest(currentPage)
				? "Ender Chest " + (currentPage + 1)
				: "Backpack " + (currentPage - StorageScreens.ENDER_CHEST_PAGES + 1))
			: "All Storage (" + loadedPages + " pages)";
		String subtitle = currentPage >= 0 && loadedPages > 1
			? "All Storage: " + formatValue(allStorageTotal, compact)
			: "Container Value";

		List<CardRow> rows = topGroupedRows(grouped, counts, theme, compact, 8);
		return new Card(title, subtitle, formatValue(displayTotal, compact), coinColor(), rows, false);
	}

	private static @Nullable Card buildContainerCard(ChestMenu menu, String title, UiTheme theme, boolean compact) {
		int containerSize = menu.getContainer().getContainerSize();
		double total = 0.0;
		Map<String, Double> grouped = new LinkedHashMap<>();
		Map<String, Integer> counts = new LinkedHashMap<>();

		for (int i = 0; i < containerSize; i++) {
			Slot slot = menu.getSlot(i);
			if (slot.container instanceof Inventory) {
				continue;
			}
			total += accumulateSlotValue(slot.getItem(), grouped, counts);
		}
		if (total <= 0.0 || grouped.isEmpty()) {
			return null;
		}
		List<CardRow> rows = topGroupedRows(grouped, counts, theme, compact, 8);
		return new Card(title.isEmpty() ? "Container" : title, "Container Value", formatValue(total, compact), coinColor(), rows, false);
	}

	private static List<CardRow> topGroupedRows(
		Map<String, Double> grouped,
		Map<String, Integer> counts,
		UiTheme theme,
		boolean compact,
		int maxItems
	) {
		List<Map.Entry<String, Double>> sorted = new ArrayList<>(grouped.entrySet());
		sorted.sort(Map.Entry.<String, Double>comparingByValue().reversed());
		List<CardRow> rows = new ArrayList<>();
		int limit = Math.min(sorted.size(), maxItems);
		for (int i = 0; i < limit; i++) {
			String name = sorted.get(i).getKey();
			double val = sorted.get(i).getValue();
			int qty = counts.getOrDefault(name, 1);
			String label = qty > 1 ? name + " ×" + qty : name;
			rows.add(new CardRow(label, formatValue(val, compact), theme.text(), coinColor(), false, false));
		}
		if (sorted.size() > limit) {
			rows.add(new CardRow("+" + (sorted.size() - limit) + " more items", "", theme.muted(), theme.muted(), true, false));
		}
		return rows;
	}

	// ---- Analyzers (package-private for dev checks) --------------------------------------------

	static TradeSummary analyzeTrade(ChestMenu menu, String otherPlayer) {
		int size = menu.getContainer().getContainerSize();
		double yourItemsTotal = 0.0;
		double theirItemsTotal = 0.0;
		double yourCoins = 0.0;
		double theirCoins = 0.0;
		List<NamedValue> yourItems = new ArrayList<>();
		List<NamedValue> theirItems = new ArrayList<>();

		for (int row = 0; row < 4; row++) {
			for (int col = 0; col < 4; col++) {
				int yourIndex = row * 9 + col;
				if (yourIndex < size) {
					ItemStack stack = menu.getSlot(yourIndex).getItem();
					double coins = parseTradeCoins(stack);
					if (coins > 0.0) {
						yourCoins += coins;
					} else {
						double val = stackValue(stack);
						if (val > 0.0) {
							yourItemsTotal += val;
							yourItems.add(new NamedValue(itemLabel(stack), val));
						}
					}
				}
				int theirIndex = row * 9 + (col + 5);
				if (theirIndex < size) {
					ItemStack stack = menu.getSlot(theirIndex).getItem();
					double coins = parseTradeCoins(stack);
					if (coins > 0.0) {
						theirCoins += coins;
					} else {
						double val = stackValue(stack);
						if (val > 0.0) {
							theirItemsTotal += val;
							theirItems.add(new NamedValue(itemLabel(stack), val));
						}
					}
				}
			}
		}

		yourItems.sort(Comparator.comparingDouble(NamedValue::value).reversed());
		theirItems.sort(Comparator.comparingDouble(NamedValue::value).reversed());
		return new TradeSummary(
			otherPlayer,
			yourItemsTotal + yourCoins,
			theirItemsTotal + theirCoins,
			yourCoins,
			theirCoins,
			List.copyOf(yourItems),
			List.copyOf(theirItems)
		);
	}

	static double parseTradeCoins(ItemStack stack) {
		if (stack.isEmpty()) {
			return 0.0;
		}
		List<String> lore = SkyblockItem.lore(stack);
		boolean hasLumpSum = false;
		for (String line : lore) {
			if (line.contains("Lump-sum amount")) {
				hasLumpSum = true;
				break;
			}
		}
		if (!hasLumpSum) {
			// Also support direct "X coins" icon name in trades.
			String name = strip(stack.getHoverName().getString()).strip();
			Matcher nameCoins = COINS_AMOUNT.matcher(name);
			if (nameCoins.find()) {
				return parseCoinsNumber(nameCoins.group(1));
			}
			return 0.0;
		}
		for (int i = lore.size() - 1; i >= 0; i--) {
			String line = lore.get(i).strip();
			if (line.isEmpty()) {
				continue;
			}
			Matcher matcher = TRADE_LUMP_NUMBER.matcher(line);
			if (matcher.find()) {
				return parseCoinsNumber(matcher.group(1));
			}
		}
		return 0.0;
	}

	static @Nullable ChestProfitSummary analyzeRewardChest(ChestMenu menu, String chestName) {
		int size = menu.getContainer().getContainerSize();
		double openCost = 0.0;
		boolean usesKey = false;
		double lootValue = 0.0;
		List<NamedValue> lootItems = new ArrayList<>();

		for (int i = 0; i < size; i++) {
			ItemStack stack = menu.getSlot(i).getItem();
			if (stack.isEmpty()) {
				continue;
			}
			String name = strip(stack.getHoverName().getString()).strip();
			if (name.isEmpty()) {
				continue;
			}
			if (name.contains("Open Reward Chest")) {
				CostInfo cost = parseChestCost(SkyblockItem.lore(stack));
				openCost = cost.totalCost;
				usesKey = cost.usesKey;
				continue;
			}
			if (IGNORED_CHEST_CONTROLS.contains(name)) {
				continue;
			}

			// Check Essence icons ("Wither Essence x45").
			Matcher essence = ESSENCE_REWARD.matcher(name);
			if (essence.matches()) {
				String type = essence.group(1).toUpperCase(Locale.ROOT);
				long count = parseLongPlain(essence.group(2));
				OptionalDouble unit = Prices.valuationPrice("ESSENCE_" + type);
				if (count > 0 && unit.isPresent() && unit.getAsDouble() > 0.0) {
					double val = unit.getAsDouble() * count;
					lootValue += val;
					lootItems.add(new NamedValue(name, val));
				}
				continue;
			}

			// Regular SkyBlock reward item (or display-only reward resolved by NEU name).
			double val = stackValue(stack);
			if (val <= 0.0) {
				val = priceByRewardLine(name);
			}
			if (val > 0.0) {
				lootValue += val;
				lootItems.add(new NamedValue(itemLabel(stack), val));
			}
		}

		if (lootItems.isEmpty() && openCost <= 0.0) {
			return null;
		}
		lootItems.sort(Comparator.comparingDouble(NamedValue::value).reversed());
		return new ChestProfitSummary(chestName, lootValue, openCost, usesKey, List.copyOf(lootItems));
	}

	static List<CroesusChest> analyzeCroesusMenu(ChestMenu menu) {
		int size = menu.getContainer().getContainerSize();
		List<CroesusChest> chests = new ArrayList<>();
		for (int i = 0; i < size; i++) {
			ItemStack stack = menu.getSlot(i).getItem();
			if (stack.isEmpty()) {
				continue;
			}
			String name = strip(stack.getHoverName().getString()).strip();
			if (!REWARD_CHEST_TITLES.contains(name)) {
				continue;
			}
			List<String> lore = SkyblockItem.lore(stack);
			CroesusChest parsed = parseCroesusChestLore(name, lore);
			if (parsed != null) {
				chests.add(parsed);
			}
		}
		return chests;
	}

	static @Nullable CroesusChest parseCroesusChestLore(String chestName, List<String> lore) {
		boolean inCost = false;
		boolean opened = false;
		double loot = 0.0;
		List<String> costLines = new ArrayList<>();

		for (String raw : lore) {
			String line = raw.strip();
			if (line.isEmpty() || line.equals("Contents")) {
				continue;
			}
			if (line.equalsIgnoreCase("Cost")) {
				inCost = true;
				continue;
			}
			if (line.contains("Already opened") || line.contains("Chest already opened")) {
				opened = true;
				continue;
			}
			if (line.startsWith("Click to") || line.startsWith("Can't afford")) {
				continue;
			}
			if (inCost) {
				costLines.add(line);
			} else {
				loot += priceByRewardLine(line);
			}
		}
		if (loot <= 0.0 && costLines.isEmpty()) {
			return null;
		}
		CostInfo cost = parseChestCost(costLines);
		return new CroesusChest(chestName, loot, cost.totalCost, opened);
	}

	private record CostInfo(double totalCost, boolean usesKey) {
	}

	static CostInfo parseChestCost(List<String> lore) {
		double total = 0.0;
		boolean usesKey = false;
		for (String raw : lore) {
			String line = raw.strip();
			if (line.equalsIgnoreCase("FREE")) {
				continue;
			}
			Matcher coins = COINS_AMOUNT.matcher(line);
			if (coins.find()) {
				total += parseCoinsNumber(coins.group(1));
				continue;
			}
			if (line.contains("Dungeon Chest Key")) {
				usesKey = true;
				total += Prices.valuationPrice("DUNGEON_CHEST_KEY").orElse(0.0);
				continue;
			}
			if (line.contains("Kuudra Key")) {
				usesKey = true;
				String keyId = NeuRepo.idByName(line);
				if (keyId != null) {
					total += Prices.valuationPrice(keyId).orElse(0.0);
				}
			}
		}
		return new CostInfo(total, usesKey);
	}

	private static double priceByRewardLine(String line) {
		Matcher essence = ESSENCE_REWARD.matcher(line);
		if (essence.matches()) {
			String type = essence.group(1).toUpperCase(Locale.ROOT);
			long count = parseLongPlain(essence.group(2));
			return count > 0 ? Prices.valuationPrice("ESSENCE_" + type).orElse(0.0) * count : 0.0;
		}
		Matcher book = CROESUS_BOOK.matcher(line);
		if (book.matches()) {
			String ench = book.group(1).strip().toUpperCase(Locale.ROOT).replace(' ', '_');
			int level = parseRomanOrInt(book.group(2));
			if (level > 0) {
				double direct = Prices.valuationPrice(ench + ";" + level).orElse(0.0);
				if (direct > 0.0) {
					return direct;
				}
				return Prices.valuationPrice("ULTIMATE_" + ench + ";" + level).orElse(0.0);
			}
		}
		String id = NeuRepo.idByName(line);
		if (id != null) {
			return Prices.valuationPrice(id).orElse(0.0);
		}
		return 0.0;
	}

	// ---- Rendering & positioning ---------------------------------------------------------------

	private static void drawCard(
		AbstractContainerScreen<?> screen,
		GuiGraphicsExtractor context,
		Card card,
		UiTheme theme,
		int leftPos,
		int topPos,
		int imageWidth,
		boolean storageActive,
		int mouseX
	) {
		Minecraft client = Minecraft.getInstance();
		Font font = client.font;
		UiOpacity.reset();

		// Measure ideal width clamped to available margin.
		int headerW = UiText.width(font, Component.literal(card.title()), UiText.Size.BOLD)
			+ (card.headerRight().isEmpty() ? 0 : 12 + UiText.width(font, Component.literal(card.headerRight()), UiText.Size.BOLD));
		int neededW = headerW;
		for (CardRow row : card.rows()) {
			UiText.Size size = row.child() ? UiText.Size.SMALL : UiText.Size.BODY;
			int lw = UiText.width(font, Component.literal(row.left()), size);
			int rw = row.right().isEmpty() ? 0 : 10 + UiText.width(font, Component.literal(row.right()), size);
			neededW = Math.max(neededW, lw + rw);
		}
		int desiredWidth = Math.clamp(neededW + PAD_X * 2, MIN_WIDTH, MAX_WIDTH);

		// Determine screen X/Y without colliding with the chest or Storage Overlay.
		int panelX;
		int panelY;
		int panelWidth = desiredWidth;

		if (storageActive) {
			int leftEdge = StorageOverlay.leftEdge();
			int rightEdge = StorageOverlay.rightEdge();
			int leftSpace = leftEdge - MARGIN * 2;
			int rightSpace = screen.width - rightEdge - MARGIN * 2;

			if (card.preferLeft() && leftSpace >= 136) {
				panelWidth = Math.min(desiredWidth, leftSpace);
				panelX = leftEdge - MARGIN - panelWidth;
			} else if (!card.preferLeft() && rightSpace >= 136) {
				panelWidth = Math.min(desiredWidth, rightSpace);
				panelX = rightEdge + MARGIN;
			} else if (leftSpace >= 136) {
				panelWidth = Math.min(desiredWidth, leftSpace);
				panelX = leftEdge - MARGIN - panelWidth;
			} else if (rightSpace >= 136) {
				panelWidth = Math.min(desiredWidth, rightSpace);
				panelX = rightEdge + MARGIN;
			} else {
				// Storage Overlay fills the full window width; skip passive Container Value so slots stay unobstructed.
				if (!card.preferLeft()) {
					return;
				}
				panelWidth = Math.min(desiredWidth, Math.max(140, screen.width / 3));
				panelX = mouseX > screen.width / 2 ? MARGIN : screen.width - MARGIN - panelWidth;
			}
			panelY = MARGIN + 26;
		} else {
			int leftSpace = leftPos - MARGIN * 2;
			int rightStart = leftPos + imageWidth + MARGIN;
			int rightSpace = screen.width - rightStart - MARGIN;

			if (card.preferLeft() && leftSpace >= MIN_WIDTH) {
				panelWidth = Math.min(desiredWidth, leftSpace);
				panelX = leftPos - MARGIN - panelWidth;
			} else if (!card.preferLeft() && rightSpace >= MIN_WIDTH) {
				panelWidth = Math.min(desiredWidth, rightSpace);
				panelX = rightStart;
			} else if (rightSpace >= leftSpace && rightSpace >= 130) {
				panelWidth = Math.min(desiredWidth, rightSpace);
				panelX = rightStart;
			} else if (leftSpace >= 130) {
				panelWidth = Math.min(desiredWidth, leftSpace);
				panelX = leftPos - MARGIN - panelWidth;
			} else {
				return;
			}
			panelY = topPos;
		}

		// Compute card height from header + subtitle + rows.
		int headerHeight = 13 + (card.subtitle() != null ? 10 : 0);
		int rowsHeight = card.rows().isEmpty() ? 0 : DIVIDER_GAP;
		for (CardRow row : card.rows()) {
			if (row.dividerBefore()) {
				rowsHeight += DIVIDER_GAP;
			}
			rowsHeight += row.child() ? CHILD_ROW_H : ROW_H;
		}
		int panelHeight = PAD_Y * 2 + headerHeight + rowsHeight;
		panelY = Math.clamp(panelY, MARGIN, Math.max(MARGIN, screen.height - panelHeight - MARGIN));

		// Draw card on a fresh stratum so it renders crisply above slots without O(N^2) render state overlap.
		context.nextStratum();
		UiShapes.shadow(context, panelX, panelY, panelWidth, panelHeight, 10, 10, theme.shadow());
		UiShapes.borderedRect(context, panelX, panelY, panelWidth, panelHeight, 10, theme.panel(), theme.border());

		int innerLeft = panelX + PAD_X;
		int innerRight = panelX + panelWidth - PAD_X;
		int innerWidth = innerRight - innerLeft;
		int y = panelY + PAD_Y;

		// Header: Title on left, total/profit on right.
		int rightW = 0;
		if (!card.headerRight().isEmpty()) {
			Component rightComp = Component.literal(card.headerRight());
			rightW = UiText.width(font, rightComp, UiText.Size.BOLD);
			UiText.drawCentered(context, font, rightComp, UiText.Size.BOLD, innerRight - rightW, y + 6, card.headerRightColor());
		}
		String fittedTitle = ellipsize(font, card.title(), UiText.Size.BOLD, Math.max(24, innerWidth - rightW - (rightW > 0 ? 8 : 0)));
		UiText.drawCentered(context, font, Component.literal(fittedTitle), UiText.Size.BOLD, innerLeft, y + 6, theme.text());
		y += 13;

		if (card.subtitle() != null) {
			String fittedSub = ellipsize(font, card.subtitle(), UiText.Size.SMALL, innerWidth);
			UiText.drawCentered(context, font, Component.literal(fittedSub), UiText.Size.SMALL, innerLeft, y + 4, theme.muted());
			y += 10;
		}

		if (!card.rows().isEmpty()) {
			y += 3;
			context.fill(innerLeft, y, innerRight, y + 1, theme.line());
			y += DIVIDER_GAP - 3;

			for (CardRow row : card.rows()) {
				if (row.dividerBefore()) {
					y += 3;
					context.fill(innerLeft, y, innerRight, y + 1, theme.line());
					y += DIVIDER_GAP - 3;
				}
				UiText.Size size = row.child() ? UiText.Size.SMALL : UiText.Size.BODY;
				int rowH = row.child() ? CHILD_ROW_H : ROW_H;
				int rw = 0;
				if (!row.right().isEmpty()) {
					Component rc = Component.literal(row.right());
					rw = UiText.width(font, rc, size);
					UiText.drawCentered(context, font, rc, size, innerRight - rw, y + rowH / 2, row.rightColor());
				}
				String fittedLeft = ellipsize(font, row.left(), size, Math.max(20, innerWidth - rw - (rw > 0 ? 8 : 0)));
				UiText.drawCentered(context, font, Component.literal(fittedLeft), size, innerLeft, y + rowH / 2, row.leftColor());
				y += rowH;
			}
		}
	}

	// ---- Utility helpers -----------------------------------------------------------------------

	private static ItemStack resolveHoveredItem(AbstractContainerScreen<?> screen, @Nullable Slot hoveredSlot, boolean storageActive) {
		if (storageActive) {
			ItemStack cached = StorageOverlay.hoveredItem();
			if (!cached.isEmpty()) {
				return cached;
			}
		}
		if (hoveredSlot != null && hoveredSlot.hasItem()) {
			return hoveredSlot.getItem();
		}
		return ItemStack.EMPTY;
	}

	private static double accumulateSlotValue(ItemStack stack, Map<String, Double> grouped, Map<String, Integer> counts) {
		double val = stackValue(stack);
		if (val <= 0.0) {
			return 0.0;
		}
		String label = itemLabel(stack);
		grouped.merge(label, val, Double::sum);
		counts.merge(label, Math.max(1, stack.getCount()), Integer::sum);
		return val;
	}

	private static double stackValue(ItemStack stack) {
		if (stack.isEmpty()) {
			return 0.0;
		}
		EstimatedItemValue.Result est = EstimatedItemValue.evaluate(stack);
		if (est != null && est.unitTotal() > 0.0) {
			return est.stackTotal(stack.getCount());
		}
		String neuId = SkyblockItem.neuId(stack);
		if (neuId.isEmpty()) {
			return 0.0;
		}
		return Prices.valuationPrice(neuId).orElse(0.0) * Math.max(1, stack.getCount());
	}

	private static boolean isCroesusMenu(String title) {
		return title.contains("Croesus")
			|| title.startsWith("The Catacombs - ")
			|| title.startsWith("Master Mode Catacombs - ")
			|| title.startsWith("Kuudra - ");
	}

	private static boolean isValuableContainerTitle(String title) {
		if (title.isEmpty()) {
			return true;
		}
		if (REWARD_CHEST_TITLES.contains(title) || TRADE_TITLE.matcher(title).matches() || isCroesusMenu(title)) {
			return false;
		}
		for (String prefix : NON_STORAGE_MENU_PREFIXES) {
			if (title.startsWith(prefix)) {
				return false;
			}
		}
		return true;
	}

	private static String itemLabel(ItemStack stack) {
		String raw = strip(stack.getHoverName().getString()).strip();
		return raw.isEmpty() ? SkyblockItem.neuId(stack) : raw;
	}

	private static String formatValue(double coins, boolean compact) {
		if (compact) {
			return PriceTooltip.formatShortNumber(coins);
		}
		// Inside compact side cards, use compact format above 1M when exact numbers would crowd labels.
		if (coins >= 1_000_000.0) {
			return PriceTooltip.formatShortNumber(coins);
		}
		return String.format(Locale.US, "%,d", Math.round(coins));
	}

	private static double parseCoinsNumber(String raw) {
		long parsed = PriceTooltip.parseAbbreviatedLong(raw);
		return parsed > 0L ? parsed : 0.0;
	}

	private static long parseLongPlain(String raw) {
		try {
			return Long.parseLong(raw.replace(",", "").strip());
		} catch (NumberFormatException ignored) {
			return 0L;
		}
	}

	private static int parseRomanOrInt(String text) {
		return switch (text.toUpperCase(Locale.ROOT)) {
			case "I" -> 1;
			case "II" -> 2;
			case "III" -> 3;
			case "IV" -> 4;
			case "V" -> 5;
			case "VI" -> 6;
			case "VII" -> 7;
			case "VIII" -> 8;
			case "IX" -> 9;
			case "X" -> 10;
			default -> {
				try {
					yield Integer.parseInt(text);
				} catch (NumberFormatException ignored) {
					yield 0;
				}
			}
		};
	}

	private static String ellipsize(Font font, String text, UiText.Size size, int maxWidth) {
		if (UiText.width(font, Component.literal(text), size) <= maxWidth) {
			return text;
		}
		String ellipsis = "…";
		int low = 0;
		int high = text.length();
		while (low < high) {
			int mid = (low + high + 1) >>> 1;
			if (UiText.width(font, Component.literal(text.substring(0, mid) + ellipsis), size) <= maxWidth) {
				low = mid;
			} else {
				high = mid - 1;
			}
		}
		return low <= 0 ? ellipsis : text.substring(0, low) + ellipsis;
	}

	private static int coinColor() {
		return UiTheme.dark() ? 0xFFFFD166 : 0xFFB45309;
	}

	private static int profitColor() {
		return UiTheme.dark() ? 0xFF55FF88 : 0xFF15803D;
	}

	private static int lossColor() {
		return UiTheme.dark() ? 0xFFFF6B6B : 0xFFC81E1E;
	}

	private static String strip(String text) {
		String plain = ChatFormatting.stripFormatting(text);
		return plain == null ? "" : plain;
	}
}
