package net.emskyblock.client.skyblock.price;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.skyblock.SkyblockEvents;
import net.emskyblock.client.skyblock.SkyblockLocation;
import net.emskyblock.client.skyblock.item.Rarity;
import net.emskyblock.client.util.Http;
import org.jspecify.annotations.Nullable;

/**
 * Item prices by NEU ID: the bazaar from Hypixel's public API, the lowest BIN (buy it now) auction price, and
 * 1-day / 3-day average BIN sell prices. Lowest BIN comes from Coflnet's public price list with lb.tricked.dev
 * as a fallback, and average BINs come from Skyblocker's public hysky.de API.
 *
 * <p>Prices are fetched in the background on joining SkyBlock and every few minutes while there; until the first
 * fetch finishes, there are none.
 */
public final class Prices {
	// ----------
	// Average BIN display modes
	// Description: Controls whether 1-day, 3-day, both, or no average BIN auction sell prices are shown on tooltips.
	// ----------
	public enum AvgBinMode {
		OFF,
		ONE_DAY,
		THREE_DAY,
		BOTH;

		public String labelKey() {
			return "emskyblock.option.prices.avg_bin." + name().toLowerCase(Locale.ROOT);
		}

		public static AvgBinMode byName(@Nullable String name) {
			for (AvgBinMode mode : values()) {
				if (mode.name().equals(name)) {
					return mode;
				}
			}
			return THREE_DAY;
		}
	}

	private static final URI BAZAAR = URI.create("https://api.hypixel.net/v2/skyblock/bazaar");
	private static final List<URI> LOWEST_BIN = List.of(
		URI.create("https://sky.coflnet.com/api/prices/neu"),
		URI.create("https://lb.tricked.dev/lowestbins")
	);
	private static final URI AVG_BIN_1_DAY = URI.create("https://hysky.de/api/auctions/lowestbins/average?days=1");
	private static final URI AVG_BIN_3_DAY = URI.create("https://hysky.de/api/auctions/lowestbins/average?days=3");
	private static final Pattern BAZAAR_BOOK = Pattern.compile("ENCHANTMENT_(.+)_(\\d+)");
	private static final Pattern AVG_PET = Pattern.compile("LVL_(\\d+)_([A-Z]+)_(.+)");
	private static final Pattern AVG_RUNE = Pattern.compile("(.+_RUNE)_(\\d+)");
	private static final long REFRESH_MILLIS = 5 * 60 * 1000L;

	/** Instant buy and sell prices of a bazaar product, per item. */
	public record BazaarPrice(double buy, double sell) {
	}

	private static volatile Map<String, BazaarPrice> bazaar = Map.of();
	private static volatile Map<String, Double> lowestBin = Map.of();
	private static volatile Map<String, Double> avgBin1Day = Map.of();
	private static volatile Map<String, Double> avgBin3Day = Map.of();
	private static volatile long lastRefresh;
	private static final AtomicBoolean refreshing = new AtomicBoolean();
	private static final AtomicInteger generation = new AtomicInteger();

	private Prices() {
	}

	public static void register() {
		SkyblockEvents.JOIN.register(Prices::refreshIfStale);
	}

	/** Call every client tick. */
	public static void tick() {
		if (SkyblockLocation.onSkyblock()) {
			refreshIfStale();
		}
	}

	private static void refreshIfStale() {
		if (System.currentTimeMillis() - lastRefresh >= REFRESH_MILLIS) {
			refresh();
		}
	}

	/** Fetches all price lists in the background, unless a fetch is running already. */
	public static void refresh() {
		if (!refreshing.compareAndSet(false, true)) {
			return;
		}
		lastRefresh = System.currentTimeMillis();
		Thread thread = new Thread(() -> {
			try {
				fetchBazaar();
				fetchLowestBin();
				fetchAvgBin(AVG_BIN_1_DAY, true);
				fetchAvgBin(AVG_BIN_3_DAY, false);
				generation.incrementAndGet();
			} finally {
				refreshing.set(false);
			}
		}, "EMSkyblock prices");
		thread.setDaemon(true);
		thread.start();
	}

	private static void fetchBazaar() {
		try {
			JsonObject json = getJson(BAZAAR).getAsJsonObject();
			Map<String, BazaarPrice> prices = new HashMap<>();
			for (Map.Entry<String, JsonElement> product : json.getAsJsonObject("products").entrySet()) {
				JsonObject status = product.getValue().getAsJsonObject().getAsJsonObject("quick_status");
				if (status != null) {
					BazaarPrice price = new BazaarPrice(status.get("buyPrice").getAsDouble(), status.get("sellPrice").getAsDouble());
					prices.put(product.getKey(), price);
					// The bazaar sells enchanted books as ENCHANTMENT_SHARPNESS_5; the NEU ID is SHARPNESS;5.
					Matcher book = BAZAAR_BOOK.matcher(product.getKey());
					if (book.matches()) {
						prices.put(book.group(1) + ";" + book.group(2), price);
					}
				}
			}
			bazaar = Map.copyOf(prices);
		} catch (IOException | RuntimeException exception) {
			EMSkyblockClient.LOGGER.warn("Could not fetch bazaar prices.", exception);
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
		}
	}

	private static void fetchLowestBin() {
		for (URI source : LOWEST_BIN) {
			try {
				Map<String, Double> prices = new HashMap<>();
				for (Map.Entry<String, JsonElement> entry : getJson(source).getAsJsonObject().entrySet()) {
					if (entry.getValue().isJsonPrimitive()) {
						prices.put(entry.getKey(), entry.getValue().getAsDouble());
					}
				}
				if (!prices.isEmpty()) {
					lowestBin = Map.copyOf(prices);
					return;
				}
			} catch (IOException | RuntimeException exception) {
				EMSkyblockClient.LOGGER.warn("Could not fetch lowest BIN prices from {}.", source.getHost(), exception);
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
				return;
			}
		}
	}

	// ----------
	// Average BIN price fetching
	// Description: Downloads 1-day and 3-day average BIN auction sell prices from hysky.de and indexes them under both SkyBlock API IDs and normalized NEU IDs.
	// ----------
	private static void fetchAvgBin(URI uri, boolean oneDay) {
		try {
			Map<String, Double> prices = new HashMap<>();
			for (Map.Entry<String, JsonElement> entry : getJson(uri).getAsJsonObject().entrySet()) {
				if (!entry.getValue().isJsonPrimitive()) {
					continue;
				}
				double price = entry.getValue().getAsDouble();
				if (price <= 0.0) {
					continue;
				}
				String key = entry.getKey();
				prices.put(key, price);
				putNormalizedAvgKey(prices, key, price);
			}
			if (!prices.isEmpty()) {
				if (oneDay) {
					avgBin1Day = Map.copyOf(prices);
				} else {
					avgBin3Day = Map.copyOf(prices);
				}
			}
		} catch (IOException | RuntimeException exception) {
			EMSkyblockClient.LOGGER.warn("Could not fetch {}-day average BIN prices from {}.", oneDay ? 1 : 3, uri.getHost(), exception);
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
		}
	}

	private static void putNormalizedAvgKey(Map<String, Double> prices, String key, double price) {
		Matcher book = BAZAAR_BOOK.matcher(key);
		if (book.matches()) {
			prices.putIfAbsent(book.group(1) + ";" + book.group(2), price);
			return;
		}
		Matcher pet = AVG_PET.matcher(key);
		if (pet.matches()) {
			Rarity tier = Rarity.fromLabel(pet.group(2));
			if (tier != null) {
				String base = pet.group(3) + ";" + tier.ordinal();
				if ("1".equals(pet.group(1))) {
					prices.putIfAbsent(base, price);
				}
				prices.putIfAbsent(base + ":LVL" + pet.group(1), price);
			}
			return;
		}
		Matcher rune = AVG_RUNE.matcher(key);
		if (rune.matches()) {
			prices.putIfAbsent(rune.group(1) + ";" + rune.group(2), price);
		}
	}

	private static JsonElement getJson(URI uri) throws IOException, InterruptedException {
		HttpResponse<String> response = Http.CLIENT.send(Http.request(uri).build(), HttpResponse.BodyHandlers.ofString());
		if (response.statusCode() != 200) {
			throw new IOException(uri.getHost() + " answered " + response.statusCode());
		}
		try {
			return JsonParser.parseString(response.body());
		} catch (JsonParseException exception) {
			throw new IOException("Unreadable JSON from " + uri.getHost(), exception);
		}
	}

	/** The bazaar's prices for a product, or null if it isn't sold on the bazaar. */
	public static @Nullable BazaarPrice bazaar(String neuId) {
		return bazaar.get(neuId);
	}

	/** The lowest BIN auction price, if it's sold on the auction house. */
	public static OptionalDouble lowestBin(String neuId) {
		Double price = lowestBin.get(neuId);
		return price == null ? OptionalDouble.empty() : OptionalDouble.of(price);
	}

	/** The 1-day average BIN auction sell price, if available. */
	public static OptionalDouble avgBin1Day(String neuId) {
		Double price = avgBin1Day.get(neuId);
		return price == null ? OptionalDouble.empty() : OptionalDouble.of(price);
	}

	/** The 3-day average BIN auction sell price, if available. */
	public static OptionalDouble avgBin3Day(String neuId) {
		Double price = avgBin3Day.get(neuId);
		return price == null ? OptionalDouble.empty() : OptionalDouble.of(price);
	}

	/**
	 * What one of the item costs to buy now: the bazaar's instant buy price for bazaar products, the lowest BIN
	 * otherwise; empty when neither has it.
	 */
	public static OptionalDouble price(String neuId) {
		BazaarPrice product = bazaar.get(neuId);
		if (product != null && product.buy() > 0.0) {
			return OptionalDouble.of(product.buy());
		}
		if (product != null && product.sell() > 0.0) {
			return OptionalDouble.of(product.sell());
		}
		return lowestBin(neuId);
	}

	/**
	 * Best available auction/bazaar unit price for valuation: bazaar instant buy (falling back to instant sell),
	 * then lowest BIN, then 3-day or 1-day average BIN when lowest BIN is missing.
	 */
	public static OptionalDouble valuationPrice(String neuId) {
		OptionalDouble direct = price(neuId);
		if (direct.isPresent() && direct.getAsDouble() > 0.0) {
			return direct;
		}
		OptionalDouble avg3 = avgBin3Day(neuId);
		if (avg3.isPresent() && avg3.getAsDouble() > 0.0) {
			return avg3;
		}
		return avgBin1Day(neuId);
	}

	/** Increments after every price refresh so caches know when to recalculate. */
	public static int generation() {
		return generation.get();
	}

	public static boolean loaded() {
		return !bazaar.isEmpty() || !lowestBin.isEmpty();
	}

	public static int bazaarCount() {
		return bazaar.size();
	}

	public static int lowestBinCount() {
		return lowestBin.size();
	}

	public static int avgBin1DayCount() {
		return avgBin1Day.size();
	}

	public static int avgBin3DayCount() {
		return avgBin3Day.size();
	}
}
