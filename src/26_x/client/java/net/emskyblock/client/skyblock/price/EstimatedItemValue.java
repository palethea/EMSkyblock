package net.emskyblock.client.skyblock.price;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.config.EMSkyblockConfig;
import net.emskyblock.client.skyblock.item.Rarity;
import net.emskyblock.client.skyblock.item.SkyblockItem;
import net.emskyblock.client.skyblock.repo.NeuItem;
import net.emskyblock.client.skyblock.repo.NeuRecipe;
import net.emskyblock.client.skyblock.repo.NeuRepo;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

// ----------
// Estimated item value calculator
// Description: Computes the total estimated coin value of any upgraded SkyBlock item by summing its base price with every applied modifier (scrolls, reforges, recombobulator, potato books, stars, master stars, gemstones, unlocked slots, enchantments, silex, drill/rod parts, pets, and cosmetics).
// ----------
public final class EstimatedItemValue {
	/** SkyBlock-styled ARGB palette for modifier rows (automatically adapted for light theme when rendered). */
	private static final int COLOR_GOLD = 0xFFFFAA00;
	private static final int COLOR_YELLOW = 0xFFFFDF5D;
	private static final int COLOR_LIGHT_PURPLE = 0xFFFF66FF;
	private static final int COLOR_PURPLE = 0xFFC084FC;
	private static final int COLOR_BLUE = 0xFF7BA7FF;
	private static final int COLOR_AQUA = 0xFF55FFFF;
	private static final int COLOR_GREEN = 0xFF55FF55;
	private static final int COLOR_RED = 0xFFFF5555;
	private static final int COLOR_PINK = 0xFFF472B6;
	private static final int COLOR_WHITE = 0xFFE9EEEA;
	private static final int COLOR_GRAY = 0xFFAAAAAA;

	/** One itemized line in a value breakdown, with an authentic SkyBlock ARGB color and optional child details. */
	public record Entry(String label, double value, int color, List<Entry> children) {
		public Entry(String label, double value, int color) {
			this(label, value, color, List.of());
		}

		public Entry(String label, double value) {
			this(label, value, COLOR_WHITE, List.of());
		}
	}

	/** Calculated valuation for one unit of an item (multiply by stack count when needed). */
	public record Result(
		String neuId,
		String displayName,
		Component styledName,
		@Nullable Rarity rarity,
		double unitTotal,
		double basePrice,
		boolean hasUpgrades,
		List<Entry> entries
	) {
		public double stackTotal(int count) {
			return unitTotal * Math.max(1, count);
		}
	}

	private record CachedResult(int generation, NeuRepo.State repoState, boolean ignoreCosmetics, @Nullable Result result) {
	}

	private record ReforgeStone(String internalName, String displayName, Map<Rarity, Double> applyCosts) {
	}

	private static final Set<String> GEMSTONE_TYPES = Set.of(
		"JADE", "AMBER", "TOPAZ", "SAPPHIRE", "AMETHYST", "JASPER",
		"RUBY", "OPAL", "ONYX", "AQUAMARINE", "CITRINE", "PERIDOT"
	);

	private static final Set<String> STACKING_ENCHANTS = Set.of(
		"compact", "cultivating", "expertise", "hecatomb", "champion",
		"toxophilite", "absorbent", "reflection"
	);

	private static final String[] MASTER_STAR_IDS = {
		"FIRST_MASTER_STAR",
		"SECOND_MASTER_STAR",
		"THIRD_MASTER_STAR",
		"FOURTH_MASTER_STAR",
		"FIFTH_MASTER_STAR"
	};

	private static final String[] ROD_PART_TAGS = {"hook", "line", "sinker"};
	private static final Pattern PET_LEVEL_PATTERN = Pattern.compile("\\[Lvl\\s+(\\d+)]");

	private static final Map<ItemStack, CachedResult> CACHE = new WeakHashMap<>();
	private static volatile @Nullable Map<String, ReforgeStone> reforgeStoneIndex;
	private static volatile @Nullable String reforgeRepoCommit;

	private EstimatedItemValue() {
	}

	/** Evaluates {@code stack} using the current config, returning null if the item has no computable SkyBlock value. */
	public static @Nullable Result evaluate(ItemStack stack) {
		EMSkyblockConfig config = EMSkyblockClient.config();
		boolean ignoreCosmetics = config != null && config.estValueIgnoreCosmetics();
		return evaluate(stack, ignoreCosmetics);
	}

	/** Evaluates {@code stack} with an explicit cosmetics toggle, using a lightweight per-stack cache. */
	public static @Nullable Result evaluate(ItemStack stack, boolean ignoreCosmetics) {
		if (stack.isEmpty() || !Prices.loaded()) {
			return null;
		}
		int gen = Prices.generation();
		NeuRepo.State repoState = NeuRepo.state();
		synchronized (CACHE) {
			CachedResult cached = CACHE.get(stack);
			if (cached != null
				&& cached.generation == gen
				&& cached.repoState == repoState
				&& cached.ignoreCosmetics == ignoreCosmetics) {
				return cached.result;
			}
		}
		Result computed = compute(stack, ignoreCosmetics);
		synchronized (CACHE) {
			CACHE.put(stack, new CachedResult(gen, repoState, ignoreCosmetics, computed));
		}
		return computed;
	}

	/** Clears the cached valuations (useful for dev checks or manual refreshes). */
	public static void clearCache() {
		synchronized (CACHE) {
			CACHE.clear();
		}
	}

	private static @Nullable Result compute(ItemStack stack, boolean ignoreCosmetics) {
		CompoundTag data = SkyblockItem.customData(stack);
		String rawId = data.getStringOr("id", "");
		if (rawId.isEmpty()) {
			return null;
		}
		String neuId = SkyblockItem.neuId(stack);
		if (neuId.isEmpty()) {
			return null;
		}
		List<String> lore = SkyblockItem.lore(stack);
		Rarity rarity = Rarity.fromLore(lore);
		int rarityColor = rarityColor(rarity);
		Component styledName = stack.getHoverName().copy();
		String cleanName = cleanName(styledName.getString(), neuId);

		List<Entry> entries = new ArrayList<>();
		double basePrice = 0.0;
		double upgradesTotal = 0.0;

		boolean isEnchantedBook = "ENCHANTED_BOOK".equals(rawId);
		boolean isPet = "PET".equals(rawId);
		CompoundTag enchantments = data.getCompoundOrEmpty("enchantments");
		boolean isSingleEnchantBook = isEnchantedBook && enchantments.keySet().size() == 1;

		// 1. Base item (and pet level / held item / skin).
		if (isPet) {
			PetValuation petVal = evaluatePet(stack, data, neuId, ignoreCosmetics);
			basePrice = petVal.basePrice;
			if (basePrice > 0.0) {
				entries.add(new Entry("Base Pet", basePrice, rarityColor));
			}
			for (Entry extra : petVal.extras) {
				entries.add(extra);
				upgradesTotal += extra.value();
			}
		} else if (isEnchantedBook && !isSingleEnchantBook) {
			// Multi-enchanted book: value comes purely from summing its enchantments below.
			basePrice = 0.0;
		} else {
			basePrice = baseItemPrice(neuId, new HashSet<>(), 0);
			if (basePrice > 0.0) {
				entries.add(new Entry("Base Item", basePrice, rarityColor));
			}
		}

		// 2. Ability scrolls (Implosion, Wither Shield, Shadow Warp, Ultimate Wither Scroll).
		Entry abilityScrolls = evaluateAbilityScrolls(data);
		if (abilityScrolls != null) {
			entries.add(abilityScrolls);
			upgradesTotal += abilityScrolls.value();
		}

		// 3. Power ability scroll (Ruby, Jasper, Sapphire, etc.).
		String powerScroll = data.getStringOr("power_ability_scroll", "");
		if (!powerScroll.isEmpty()) {
			double price = unitPrice(powerScroll);
			if (price > 0.0) {
				entries.add(new Entry(displayName(powerScroll), price, gemstoneColorForName(powerScroll)));
				upgradesTotal += price;
			}
		}

		// 4. Stars, essence upgrades, and Master Stars.
		int stars = readStars(data);
		if (stars > 0) {
			Entry starEntry = evaluateStars(rawId, stars, isDungeonItem(lore));
			if (starEntry != null) {
				entries.add(starEntry);
				upgradesTotal += starEntry.value();
			}
		}

		// 5. Gemstones applied & unlocked gemstone slots.
		Entry gemsEntry = evaluateGemstones(rawId, data);
		if (gemsEntry != null) {
			entries.add(gemsEntry);
			upgradesTotal += gemsEntry.value();
		}

		// 6. Enchantments + Silex.
		if (!isSingleEnchantBook && !enchantments.isEmpty()) {
			Entry silexEntry = evaluateSilex(rawId, enchantments);
			if (silexEntry != null) {
				entries.add(silexEntry);
				upgradesTotal += silexEntry.value();
			}
			Entry enchEntry = evaluateEnchantments(enchantments);
			if (enchEntry != null) {
				entries.add(enchEntry);
				if (isEnchantedBook) {
					basePrice = enchEntry.value();
				} else {
					upgradesTotal += enchEntry.value();
				}
			}
		}

		// 7. Recombobulator 3000.
		boolean recombobulated = data.getIntOr("rarity_upgrades", 0) > 0;
		if (recombobulated) {
			double price = unitPrice("RECOMBOBULATOR_3000");
			if (price > 0.0) {
				entries.add(new Entry("Recombobulator 3000", price, COLOR_GOLD));
				upgradesTotal += price;
			}
		}

		// 8. Reforge stone & apply cost.
		String modifier = data.getStringOr("modifier", "");
		if (!modifier.isEmpty()) {
			Entry reforgeEntry = evaluateReforge(modifier, rarity, recombobulated);
			if (reforgeEntry != null) {
				entries.add(reforgeEntry);
				upgradesTotal += reforgeEntry.value();
			}
		}

		// 9. Hot Potato Books & Fuming Potato Books.
		int hpbTotal = data.getIntOr("hot_potato_count", 0);
		if (hpbTotal > 0) {
			Entry hpbEntry = evaluatePotatoBooks(hpbTotal);
			if (hpbEntry != null) {
				entries.add(hpbEntry);
				upgradesTotal += hpbEntry.value();
			}
		}

		// 10. Etherwarp (Conduit + Merger).
		if (isTrue(data, "ethermerge")) {
			double conduit = unitPrice("ETHERWARP_CONDUIT");
			double merger = unitPrice("ETHERWARP_MERGER");
			double sum = conduit + merger;
			if (sum > 0.0) {
				entries.add(new Entry("Etherwarp", sum, COLOR_PURPLE));
				upgradesTotal += sum;
			}
		}

		// 11. Drill parts (upgrade module, engine, fuel tank).
		Entry drillParts = evaluateDrillParts(data);
		if (drillParts != null) {
			entries.add(drillParts);
			upgradesTotal += drillParts.value();
		}

		// 12. Fishing rod parts (hook, line, sinker).
		Entry rodParts = evaluateRodParts(data);
		if (rodParts != null) {
			entries.add(rodParts);
			upgradesTotal += rodParts.value();
		}

		// 13. Single-flag and countable gear upgrades.
		upgradesTotal += addCountable(entries, "Transmission Tuner", "TRANSMISSION_TUNER", Math.min(4, data.getIntOr("tuned_transmission", 0)), COLOR_PURPLE);
		upgradesTotal += addSingle(entries, "The Art of War", "THE_ART_OF_WAR", data.getIntOr("art_of_war_count", 0) > 0, COLOR_GOLD);
		upgradesTotal += addSingle(entries, "The Art of Peace", "THE_ART_OF_PEACE", isTrue(data, "artOfPeaceApplied"), COLOR_GOLD);
		upgradesTotal += addSingle(entries, "Wood Singularity", "WOOD_SINGULARITY", data.getIntOr("wood_singularity_count", 0) > 0, COLOR_PURPLE);
		upgradesTotal += addSingle(entries, "Jalapeno Book", "JALAPENO_BOOK", data.getIntOr("jalapeno_count", 0) > 0, COLOR_RED);
		upgradesTotal += addSingle(entries, "Book of Stats", "BOOK_OF_STATS", data.contains("stats_book"), COLOR_PURPLE);
		upgradesTotal += addSingle(entries, "Divan's Powder Coating", "DIVAN_POWDER_COATING", isTrue(data, "divan_powder_coating"), COLOR_GOLD);
		upgradesTotal += addSingle(entries, "Mithril Infusion", "MITHRIL_INFUSION", isTrue(data, "mithril_infusion"), COLOR_AQUA);
		upgradesTotal += addSingle(entries, "Free Will", "FREE_WILL", isTrue(data, "free_will"), COLOR_GOLD);
		upgradesTotal += addCountable(entries, "Mana Disintegrator", "MANA_DISINTEGRATOR", Math.min(10, data.getIntOr("mana_disintegrator_count", 0)), COLOR_AQUA);
		upgradesTotal += addCountable(entries, "Farming for Dummies", "FARMING_FOR_DUMMIES", Math.min(5, data.getIntOr("farming_for_dummies_count", 0)), COLOR_GREEN);
		upgradesTotal += addCountable(entries, "Wet Book", "WET_BOOK", Math.min(5, data.getIntOr("wet_book_count", 0)), COLOR_AQUA);
		upgradesTotal += addCountable(entries, "Polarvoid Book", "POLARVOID_BOOK", Math.min(5, data.getIntOr("polarvoid", 0)), COLOR_PURPLE);
		upgradesTotal += addCountable(entries, "Bookworm's Favorite Book", "BOOKWORM_BOOK", Math.min(5, data.getIntOr("bookworm_books", 0)), COLOR_YELLOW);
		upgradesTotal += addCountable(entries, "Overclocker 3000", "OVERCLOCKER_3000", Math.min(10, data.getIntOr("levelable_overclocks", 0)), COLOR_AQUA);
		upgradesTotal += addCountable(entries, "Pocket Sack-in-a-Sack", "POCKET_SACK_IN_A_SACK", Math.min(3, data.getIntOr("sack_pss", 0)), COLOR_PURPLE);

		// 14. Talisman enrichment.
		String enrichment = data.getStringOr("talisman_enrichment", "");
		if (!enrichment.isEmpty()) {
			String enrichId = "TALISMAN_ENRICHMENT_" + enrichment.toUpperCase(Locale.ROOT);
			double price = unitPrice(enrichId);
			if (price > 0.0) {
				entries.add(new Entry("Enrichment (" + prettyWord(enrichment) + ")", price, COLOR_GOLD));
				upgradesTotal += price;
			}
		}

		// 15. Attribute / stat boosters.
		ListTag boosters = data.getListOrEmpty("boosters");
		if (!boosters.isEmpty()) {
			double sum = 0.0;
			List<Entry> children = new ArrayList<>();
			for (int i = 0; i < boosters.size(); i++) {
				String b = boosters.getStringOr(i, "");
				if (!b.isEmpty()) {
					String id = b.toUpperCase(Locale.ROOT) + "_BOOSTER";
					double price = unitPrice(id);
					if (price > 0.0) {
						sum += price;
						children.add(new Entry(displayName(id), price, COLOR_AQUA));
					}
				}
			}
			if (sum > 0.0) {
				entries.add(new Entry("Boosters", sum, COLOR_AQUA, List.copyOf(children)));
				upgradesTotal += sum;
			}
		}

		// 16. Cosmetics (item skin, dye, applied rune).
		if (!ignoreCosmetics) {
			String skin = data.getStringOr("skin", "");
			if (!skin.isEmpty()) {
				double price = unitPrice(skin);
				if (price > 0.0) {
					entries.add(new Entry("Skin: " + displayName(skin), price, COLOR_PINK));
					upgradesTotal += price;
				}
			}
			String dye = data.getStringOr("dye_item", "");
			if (!dye.isEmpty()) {
				double price = unitPrice(dye);
				if (price > 0.0) {
					entries.add(new Entry("Dye: " + displayName(dye), price, COLOR_PINK));
					upgradesTotal += price;
				}
			}
			if (!"RUNE".equals(rawId) && !"UNIQUE_RUNE".equals(rawId)) {
				CompoundTag runes = data.getCompoundOrEmpty("runes");
				for (String key : runes.keySet()) {
					int tier = runes.getIntOr(key, 0);
					if (tier > 0) {
						String runeId = key.toUpperCase(Locale.ROOT) + "_RUNE;" + tier;
						double price = unitPrice(runeId);
						if (price > 0.0) {
							entries.add(new Entry("◆ " + prettyWord(key) + " Rune " + roman(tier), price, COLOR_PURPLE));
							upgradesTotal += price;
						}
					}
				}
			}
		}

		double total = isEnchantedBook && !isSingleEnchantBook ? basePrice : basePrice + upgradesTotal;
		if (total <= 0.0) {
			return null;
		}

		// Keep Base Item first, and sort upgrades by descending value so the biggest value drivers are always on top.
		List<Entry> sorted = new ArrayList<>(entries.size());
		if (!entries.isEmpty() && (entries.getFirst().label().equals("Base Item") || entries.getFirst().label().equals("Base Pet"))) {
			sorted.add(entries.getFirst());
			List<Entry> rest = new ArrayList<>(entries.subList(1, entries.size()));
			rest.sort(Comparator.comparingDouble(Entry::value).reversed());
			sorted.addAll(rest);
		} else {
			sorted.addAll(entries);
			sorted.sort(Comparator.comparingDouble(Entry::value).reversed());
		}

		boolean hasUpgrades = upgradesTotal > 0.0;
		return new Result(neuId, cleanName, styledName, rarity, total, basePrice, hasUpgrades, List.copyOf(sorted));
	}

	// ---- Pet valuation -------------------------------------------------------------------------

	private record PetValuation(double basePrice, List<Entry> extras) {
	}

	private static PetValuation evaluatePet(ItemStack stack, CompoundTag data, String neuId, boolean ignoreCosmetics) {
		double basePrice = unitPrice(neuId);
		List<Entry> extras = new ArrayList<>();
		String petInfoRaw = data.getStringOr("petInfo", "");
		if (petInfoRaw.isEmpty()) {
			return new PetValuation(basePrice, extras);
		}
		try {
			JsonObject info = JsonParser.parseString(petInfoRaw).getAsJsonObject();
			// Interpolate pet level value if a level 100 or 200 average BIN price exists.
			int level = parsePetLevel(stack.getHoverName().getString());
			if (level > 1 && basePrice > 0.0) {
				int maxLevel = level > 100 ? 200 : 100;
				OptionalDouble maxPrice = Prices.avgBin3Day(neuId + ":LVL" + maxLevel);
				if (maxPrice.isEmpty()) {
					maxPrice = Prices.avgBin1Day(neuId + ":LVL" + maxLevel);
				}
				if (maxPrice.isPresent() && maxPrice.getAsDouble() > basePrice) {
					double progress = Math.clamp((level - 1.0) / (maxLevel - 1.0), 0.0, 1.0);
					// Pet XP curve is heavily weighted toward high levels, so use a cubic progression curve.
					double levelValue = (maxPrice.getAsDouble() - basePrice) * progress * progress * progress;
					if (levelValue >= 10_000.0) {
						extras.add(new Entry("Pet Level " + level, levelValue, COLOR_GREEN));
					}
				}
			}
			if (info.has("heldItem") && info.get("heldItem").isJsonPrimitive()) {
				String held = info.get("heldItem").getAsString();
				if (!held.isEmpty()) {
					double price = unitPrice(held);
					if (price > 0.0) {
						extras.add(new Entry("Pet Item: " + displayName(held), price, COLOR_GOLD));
					}
				}
			}
			if (!ignoreCosmetics && info.has("skin") && info.get("skin").isJsonPrimitive()) {
				String skin = info.get("skin").getAsString();
				if (!skin.isEmpty()) {
					String skinId = "PET_SKIN_" + skin.toUpperCase(Locale.ROOT);
					double price = unitPrice(skinId);
					if (price > 0.0) {
						extras.add(new Entry("Pet Skin: " + displayName(skinId), price, COLOR_PINK));
					}
				}
			}
		} catch (JsonParseException | IllegalStateException ignored) {
		}
		return new PetValuation(basePrice, extras);
	}

	private static int parsePetLevel(String hoverName) {
		String plain = ChatFormatting.stripFormatting(hoverName);
		if (plain == null) {
			return 1;
		}
		Matcher matcher = PET_LEVEL_PATTERN.matcher(plain);
		if (matcher.find()) {
			try {
				return Integer.parseInt(matcher.group(1));
			} catch (NumberFormatException ignored) {
			}
		}
		return 1;
	}

	// ---- Individual modifier evaluators --------------------------------------------------------

	private static @Nullable Entry evaluateAbilityScrolls(CompoundTag data) {
		ListTag list = data.getListOrEmpty("ability_scroll");
		if (list.isEmpty()) {
			return null;
		}
		Set<String> scrollIds = new LinkedHashSet<>();
		for (int i = 0; i < list.size(); i++) {
			String id = list.getStringOr(i, "");
			if ("ULTIMATE_WITHER_SCROLL".equals(id)) {
				scrollIds.add("IMPLOSION_SCROLL");
				scrollIds.add("WITHER_SHIELD_SCROLL");
				scrollIds.add("SHADOW_WARP_SCROLL");
			} else if (!id.isEmpty()) {
				scrollIds.add(id);
			}
		}
		if (scrollIds.isEmpty()) {
			return null;
		}
		double sum = 0.0;
		List<Entry> children = new ArrayList<>(scrollIds.size());
		for (String id : scrollIds) {
			double price = unitPrice(id);
			if (price > 0.0) {
				sum += price;
				children.add(new Entry(displayName(id), price, COLOR_PURPLE));
			}
		}
		if (sum <= 0.0) {
			return null;
		}
		if (children.size() == 1) {
			return new Entry(children.getFirst().label(), children.getFirst().value(), COLOR_GOLD);
		}
		return new Entry("Ability Scrolls (" + children.size() + ")", sum, COLOR_GOLD, List.copyOf(children));
	}

	private static int readStars(CompoundTag data) {
		int upgrade = data.getIntOr("upgrade_level", 0);
		if (upgrade > 0) {
			return upgrade;
		}
		return Math.max(0, data.getIntOr("dungeon_item_level", 0));
	}

	private static boolean isDungeonItem(List<String> lore) {
		for (int i = lore.size() - 1; i >= Math.max(0, lore.size() - 3); i--) {
			if (lore.get(i).contains("DUNGEON ")) {
				return true;
			}
		}
		return false;
	}

	private static @Nullable Entry evaluateStars(String rawId, int stars, boolean dungeonItem) {
		double essenceValue = 0.0;
		double masterStarValue = 0.0;
		List<Entry> children = new ArrayList<>();

		// Essence + star item costs from NEU constants/essencecosts.json.
		int regularStars = dungeonItem ? Math.min(stars, 5) : Math.min(stars, 15);
		JsonElement root = NeuRepo.constants("essencecosts");
		if (root instanceof JsonObject allCosts && allCosts.get(rawId) instanceof JsonObject itemCost) {
			String type = itemCost.has("type") && itemCost.get("type").isJsonPrimitive()
				? itemCost.get("type").getAsString().toUpperCase(Locale.ROOT)
				: "";
			String essenceId = type.isEmpty() ? "" : "ESSENCE_" + type;
			double essenceUnit = essenceId.isEmpty() ? 0.0 : unitPrice(essenceId);
			long totalEssence = 0L;
			double extraItemsCost = 0.0;

			JsonObject itemsObj = itemCost.get("items") instanceof JsonObject obj ? obj : null;
			for (int s = 1; s <= regularStars; s++) {
				String key = String.valueOf(s);
				if (itemCost.has(key) && itemCost.get(key).isJsonPrimitive()) {
					totalEssence += itemCost.get(key).getAsLong();
				}
				if (itemsObj != null && itemsObj.get(key) instanceof JsonArray reqs) {
					extraItemsCost += costOfItemList(reqs);
				}
			}
			essenceValue = totalEssence * essenceUnit + extraItemsCost;
			if (essenceValue > 0.0) {
				String label = totalEssence > 0 && !type.isEmpty()
					? String.format(Locale.US, "%,d %s Essence", totalEssence, prettyWord(type))
					: regularStars + "✪ Upgrade Cost";
				children.add(new Entry(label, essenceValue, COLOR_YELLOW));
			}
		}

		// Master stars (stars 6–10 on Dungeon items).
		if (dungeonItem && stars > 5) {
			int masterCount = Math.min(stars - 5, MASTER_STAR_IDS.length);
			for (int i = 0; i < masterCount; i++) {
				String id = MASTER_STAR_IDS[i];
				double price = unitPrice(id);
				if (price > 0.0) {
					masterStarValue += price;
					children.add(new Entry(displayName(id), price, COLOR_RED));
				}
			}
		}

		double total = essenceValue + masterStarValue;
		if (total <= 0.0) {
			return null;
		}
		boolean hasMaster = dungeonItem && stars > 5;
		String title = hasMaster
			? "Stars (" + "✪".repeat(5) + " +" + Math.min(stars - 5, 5) + " Master)"
			: "Stars (" + "✪".repeat(Math.min(stars, 5)) + (stars > 5 ? " " + stars : "") + ")";
		return new Entry(title, total, hasMaster ? COLOR_RED : COLOR_GOLD, List.copyOf(children));
	}

	private static @Nullable Entry evaluateGemstones(String rawId, CompoundTag data) {
		CompoundTag gems = data.getCompoundOrEmpty("gems");
		if (gems.isEmpty()) {
			return null;
		}
		double total = 0.0;
		List<Entry> children = new ArrayList<>();

		// Applied gemstones.
		for (String key : gems.keySet()) {
			if ("unlocked_slots".equals(key) || key.endsWith("_gem")) {
				continue;
			}
			String quality = readGemQuality(gems, key);
			if (quality.isEmpty()) {
				continue;
			}
			String type = readGemType(gems, key);
			if (type.isEmpty()) {
				continue;
			}
			String gemId = quality.toUpperCase(Locale.ROOT) + "_" + type.toUpperCase(Locale.ROOT) + "_GEM";
			double price = unitPrice(gemId);
			if (price > 0.0) {
				total += price;
				children.add(new Entry(prettyWord(quality) + " " + prettyWord(type), price, gemstoneColor(type)));
			}
		}

		// Unlocked gemstone slots cost from NEU constants/gemstonecosts.json.
		ListTag unlocked = gems.getListOrEmpty("unlocked_slots");
		if (!unlocked.isEmpty() && NeuRepo.constants("gemstonecosts") instanceof JsonObject allGemCosts
			&& allGemCosts.get(rawId) instanceof JsonObject itemGemCosts) {
			double unlockCost = 0.0;
			int unlockedCount = 0;
			for (int i = 0; i < unlocked.size(); i++) {
				String slotKey = unlocked.getStringOr(i, "");
				if (!slotKey.isEmpty() && itemGemCosts.get(slotKey) instanceof JsonArray reqs) {
					double slotPrice = costOfItemList(reqs);
					if (slotPrice > 0.0) {
						unlockCost += slotPrice;
						unlockedCount++;
					}
				}
			}
			if (unlockCost > 0.0) {
				total += unlockCost;
				children.add(new Entry("Unlocked Slots (" + unlockedCount + ")", unlockCost, COLOR_GRAY));
			}
		}

		if (total <= 0.0) {
			return null;
		}
		children.sort(Comparator.comparingDouble(Entry::value).reversed());
		return new Entry("Gemstones", total, COLOR_AQUA, List.copyOf(children));
	}

	private static String readGemQuality(CompoundTag gems, String key) {
		String direct = gems.getStringOr(key, "");
		if (!direct.isEmpty()) {
			return direct;
		}
		CompoundTag nested = gems.getCompoundOrEmpty(key);
		return nested.getStringOr("quality", "");
	}

	private static String readGemType(CompoundTag gems, String key) {
		int underscore = key.indexOf('_');
		String prefix = (underscore > 0 ? key.substring(0, underscore) : key).toUpperCase(Locale.ROOT);
		if (GEMSTONE_TYPES.contains(prefix)) {
			return prefix;
		}
		return gems.getStringOr(key + "_gem", "");
	}

	private static @Nullable Entry evaluateSilex(String rawId, CompoundTag enchantments) {
		int eff = enchantments.getIntOr("efficiency", 0);
		if (eff <= 5) {
			return null;
		}
		int baseFree = switch (rawId) {
			case "STONK_PICKAXE" -> 1;
			case "PROMISING_SPADE" -> 5;
			default -> 0;
		};
		int silex = eff - 5 - baseFree;
		if (silex <= 0) {
			return null;
		}
		double price = unitPrice("SIL_EX") * silex;
		return price > 0.0 ? new Entry("Silex ×" + silex, price, COLOR_PURPLE) : null;
	}

	private static @Nullable Entry evaluateEnchantments(CompoundTag enchantments) {
		double total = 0.0;
		List<Entry> list = new ArrayList<>();
		for (String name : enchantments.keySet()) {
			if ("efficiency".equals(name)) {
				continue;
			}
			int level = enchantments.getIntOr(name, 0);
			if (level <= 0) {
				continue;
			}
			double price = enchantmentPrice(name, level);
			if (price > 0.0) {
				total += price;
				boolean isUltimate = name.startsWith("ultimate_");
				int color = isUltimate ? COLOR_LIGHT_PURPLE : level >= 7 ? COLOR_GOLD : COLOR_BLUE;
				list.add(new Entry(prettyEnchantName(name) + " " + roman(level), price, color));
			}
		}
		if (total <= 0.0) {
			return null;
		}
		list.sort(Comparator.comparingDouble(Entry::value).reversed());
		return new Entry("Enchantments (" + list.size() + ")", total, COLOR_BLUE, List.copyOf(list));
	}

	private static double enchantmentPrice(String lowerName, int level) {
		String upper = lowerName.toUpperCase(Locale.ROOT);
		if (STACKING_ENCHANTS.contains(lowerName)) {
			return unitPrice(upper + ";1");
		}
		double direct = unitPrice(upper + ";" + level);
		if (direct > 0.0) {
			return direct;
		}
		// Combined books (e.g. Chimera V, Legion V, Fatal Tempo V) when only tier 1 is listed.
		if (level > 1 && level <= 5) {
			double tierOne = unitPrice(upper + ";1");
			if (tierOne > 0.0) {
				return tierOne * (1 << (level - 1));
			}
		}
		return 0.0;
	}

	private static @Nullable Entry evaluateReforge(String modifier, @Nullable Rarity rarity, boolean recombobulated) {
		ReforgeStone stone = reforgeStones().get(modifier.toLowerCase(Locale.ROOT));
		if (stone == null) {
			return null;
		}
		double stonePrice = unitPrice(stone.internalName());
		Rarity effective = rarity == null ? Rarity.LEGENDARY : rarity;
		if (recombobulated && effective.ordinal() > 0 && effective.ordinal() <= Rarity.DIVINE.ordinal()) {
			effective = Rarity.values()[effective.ordinal() - 1];
		}
		if (effective.ordinal() > Rarity.DIVINE.ordinal()) {
			effective = Rarity.LEGENDARY;
		}
		double applyCost = stone.applyCosts().getOrDefault(effective, 0.0);
		double total = stonePrice + applyCost;
		if (total <= 0.0) {
			return null;
		}
		List<Entry> children = new ArrayList<>(2);
		if (stonePrice > 0.0) {
			children.add(new Entry(displayName(stone.internalName()), stonePrice, COLOR_BLUE));
		}
		if (applyCost > 0.0) {
			children.add(new Entry("Apply Cost", applyCost, COLOR_GRAY));
		}
		return new Entry("Reforge: " + stone.displayName(), total, COLOR_BLUE, List.copyOf(children));
	}

	private static @Nullable Entry evaluatePotatoBooks(int count) {
		int hpb = Math.min(count, 10);
		int fuming = Math.max(0, Math.min(count - 10, 5));
		double hpbPrice = hpb * unitPrice("HOT_POTATO_BOOK");
		double fumingPrice = fuming * unitPrice("FUMING_POTATO_BOOK");
		double total = hpbPrice + fumingPrice;
		if (total <= 0.0) {
			return null;
		}
		List<Entry> children = new ArrayList<>(2);
		if (hpbPrice > 0.0) {
			children.add(new Entry("Hot Potato Book ×" + hpb, hpbPrice, COLOR_YELLOW));
		}
		if (fumingPrice > 0.0) {
			children.add(new Entry("Fuming Potato Book ×" + fuming, fumingPrice, COLOR_GOLD));
		}
		String label = fuming > 0 ? "Potato Books (" + hpb + " + " + fuming + " Fuming)" : "Hot Potato Books ×" + hpb;
		return new Entry(label, total, COLOR_YELLOW, List.copyOf(children));
	}

	private static @Nullable Entry evaluateDrillParts(CompoundTag data) {
		String[] keys = {"drill_part_upgrade_module", "drill_part_engine", "drill_part_fuel_tank"};
		double sum = 0.0;
		List<Entry> children = new ArrayList<>(3);
		for (String key : keys) {
			String part = data.getStringOr(key, "");
			if (!part.isEmpty()) {
				String id = part.toUpperCase(Locale.ROOT);
				double price = unitPrice(id);
				if (price > 0.0) {
					sum += price;
					children.add(new Entry(displayName(id), price, COLOR_AQUA));
				}
			}
		}
		if (sum <= 0.0) {
			return null;
		}
		return children.size() == 1 ? children.getFirst() : new Entry("Drill Parts", sum, COLOR_AQUA, List.copyOf(children));
	}

	private static @Nullable Entry evaluateRodParts(CompoundTag data) {
		double sum = 0.0;
		List<Entry> children = new ArrayList<>(3);
		for (String tag : ROD_PART_TAGS) {
			CompoundTag compound = data.getCompoundOrEmpty(tag);
			String part = compound.getStringOr("part", "");
			if (!part.isEmpty()) {
				String id = part.toUpperCase(Locale.ROOT);
				double price = unitPrice(id);
				if (price > 0.0) {
					sum += price;
					children.add(new Entry(displayName(id), price, COLOR_AQUA));
				}
			}
		}
		if (sum <= 0.0) {
			return null;
		}
		return children.size() == 1 ? children.getFirst() : new Entry("Rod Parts", sum, COLOR_AQUA, List.copyOf(children));
	}

	// ---- Helpers & NEU Repo lookups ------------------------------------------------------------

	private static double addSingle(List<Entry> entries, String label, String itemId, boolean present, int color) {
		if (!present) {
			return 0.0;
		}
		double price = unitPrice(itemId);
		if (price > 0.0) {
			entries.add(new Entry(label, price, color));
			return price;
		}
		return 0.0;
	}

	private static double addCountable(List<Entry> entries, String label, String itemId, int count, int color) {
		if (count <= 0) {
			return 0.0;
		}
		double price = unitPrice(itemId) * count;
		if (price > 0.0) {
			entries.add(new Entry(count == 1 ? label : label + " ×" + count, price, color));
			return price;
		}
		return 0.0;
	}

	private static int rarityColor(@Nullable Rarity rarity) {
		if (rarity == null) {
			return COLOR_WHITE;
		}
		return switch (rarity) {
			case RARE -> COLOR_BLUE;
			case EPIC -> COLOR_PURPLE;
			default -> rarity.color();
		};
	}

	private static int gemstoneColor(String type) {
		return switch (type.toUpperCase(Locale.ROOT)) {
			case "SAPPHIRE" -> COLOR_AQUA;
			case "JASPER" -> COLOR_LIGHT_PURPLE;
			case "RUBY" -> COLOR_RED;
			case "JADE" -> COLOR_GREEN;
			case "AMBER" -> COLOR_GOLD;
			case "TOPAZ" -> COLOR_YELLOW;
			case "AMETHYST" -> COLOR_PURPLE;
			case "OPAL" -> COLOR_WHITE;
			case "ONYX" -> COLOR_GRAY;
			case "AQUAMARINE" -> 0xFF38BDF8;
			case "CITRINE" -> 0xFFDC6B4A;
			case "PERIDOT" -> 0xFF4ADE80;
			default -> COLOR_AQUA;
		};
	}

	private static int gemstoneColorForName(String itemId) {
		String upper = itemId.toUpperCase(Locale.ROOT);
		for (String type : GEMSTONE_TYPES) {
			if (upper.contains(type)) {
				return gemstoneColor(type);
			}
		}
		return COLOR_GOLD;
	}

	private static double baseItemPrice(String neuId, Set<String> visited, int depth) {
		double direct = unitPrice(neuId);
		if (direct > 0.0) {
			return direct;
		}
		// Fallback for starred/variant IDs (e.g. STARRED_SHADOW_FURY -> SHADOW_FURY) or unauctioned craftable items.
		if (neuId.startsWith("STARRED_")) {
			double unstarred = unitPrice(neuId.substring("STARRED_".length()));
			if (unstarred > 0.0) {
				return unstarred;
			}
		}
		if (depth >= 3 || !visited.add(neuId)) {
			return 0.0;
		}
		NeuItem item = NeuRepo.item(neuId);
		if (item == null || item.recipes().isEmpty()) {
			return 0.0;
		}
		double cheapest = Double.POSITIVE_INFINITY;
		for (NeuRecipe recipe : item.recipes()) {
			double craftCost = 0.0;
			boolean valid = true;
			for (Map.Entry<String, Integer> ingredient : recipe.totals().entrySet()) {
				double partPrice = baseItemPrice(ingredient.getKey(), visited, depth + 1);
				if (partPrice <= 0.0) {
					valid = false;
					break;
				}
				craftCost += partPrice * ingredient.getValue();
			}
			if (valid && craftCost > 0.0) {
				cheapest = Math.min(cheapest, craftCost / Math.max(1, recipe.outputCount()));
			}
		}
		visited.remove(neuId);
		return Double.isFinite(cheapest) ? cheapest : 0.0;
	}

	private static double costOfItemList(JsonArray reqs) {
		double sum = 0.0;
		for (JsonElement el : reqs) {
			if (!el.isJsonPrimitive()) {
				continue;
			}
			String raw = el.getAsString();
			int colon = raw.lastIndexOf(':');
			if (colon <= 0) {
				sum += unitPrice(raw);
				continue;
			}
			String id = raw.substring(0, colon);
			double qty;
			try {
				qty = Double.parseDouble(raw.substring(colon + 1));
			} catch (NumberFormatException ignored) {
				continue;
			}
			if ("SKYBLOCK_COIN".equals(id)) {
				sum += qty;
			} else {
				sum += unitPrice(id) * qty;
			}
		}
		return sum;
	}

	private static Map<String, ReforgeStone> reforgeStones() {
		String commit = NeuRepo.commit();
		Map<String, ReforgeStone> cached = reforgeStoneIndex;
		if (cached != null && java.util.Objects.equals(commit, reforgeRepoCommit)) {
			return cached;
		}
		Map<String, ReforgeStone> built = new HashMap<>();
		JsonElement element = NeuRepo.constants("reforgestones");
		if (element instanceof JsonObject root) {
			for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
				if (!(entry.getValue() instanceof JsonObject obj)) {
					continue;
				}
				String internalName = obj.has("internalName") && obj.get("internalName").isJsonPrimitive()
					? obj.get("internalName").getAsString()
					: entry.getKey();
				String reforgeName = obj.has("reforgeName") && obj.get("reforgeName").isJsonPrimitive()
					? obj.get("reforgeName").getAsString()
					: prettyWord(internalName);
				String nbtModifier = obj.has("nbtModifier") && obj.get("nbtModifier").isJsonPrimitive()
					? obj.get("nbtModifier").getAsString().toLowerCase(Locale.ROOT)
					: reforgeName.toLowerCase(Locale.ROOT);
				Map<Rarity, Double> costs = new LinkedHashMap<>();
				if (obj.get("reforgeCosts") instanceof JsonObject costsObj) {
					for (Map.Entry<String, JsonElement> c : costsObj.entrySet()) {
						Rarity r = Rarity.fromLabel(c.getKey());
						if (r != null && c.getValue().isJsonPrimitive()) {
							costs.put(r, c.getValue().getAsDouble());
						}
					}
				}
				built.put(nbtModifier, new ReforgeStone(internalName, reforgeName, Map.copyOf(costs)));
			}
		}
		reforgeStoneIndex = Map.copyOf(built);
		reforgeRepoCommit = commit;
		return reforgeStoneIndex;
	}

	private static boolean isTrue(CompoundTag data, String key) {
		return data.getByteOr(key, (byte) 0) != 0 || data.getIntOr(key, 0) != 0 || data.getBooleanOr(key, false);
	}

	private static double unitPrice(String neuId) {
		OptionalDouble price = Prices.valuationPrice(neuId);
		return price.isPresent() ? Math.max(0.0, price.getAsDouble()) : 0.0;
	}

	private static String displayName(String neuId) {
		NeuItem item = NeuRepo.item(neuId);
		if (item != null && !item.name().isBlank()) {
			return item.name();
		}
		return prettyWord(neuId);
	}

	private static String cleanName(String raw, String fallbackId) {
		String stripped = ChatFormatting.stripFormatting(raw);
		if (stripped == null || stripped.isBlank()) {
			return displayName(fallbackId);
		}
		return stripped.strip();
	}

	private static String prettyEnchantName(String lowerName) {
		if (lowerName.startsWith("ultimate_")) {
			return prettyWord(lowerName.substring("ultimate_".length()));
		}
		return prettyWord(lowerName);
	}

	private static String prettyWord(String raw) {
		String[] parts = raw.toLowerCase(Locale.ROOT).split("_");
		StringBuilder sb = new StringBuilder(raw.length());
		for (String part : parts) {
			if (part.isEmpty()) {
				continue;
			}
			if (!sb.isEmpty()) {
				sb.append(' ');
			}
			sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
		}
		return sb.toString();
	}

	private static String roman(int n) {
		return switch (n) {
			case 1 -> "I";
			case 2 -> "II";
			case 3 -> "III";
			case 4 -> "IV";
			case 5 -> "V";
			case 6 -> "VI";
			case 7 -> "VII";
			case 8 -> "VIII";
			case 9 -> "IX";
			case 10 -> "X";
			default -> String.valueOf(n);
		};
	}
}
