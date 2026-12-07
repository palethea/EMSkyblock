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
import java.util.Map;
import java.util.OptionalDouble;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.skyblock.SkyblockEvents;
import net.emskyblock.client.skyblock.SkyblockLocation;
import net.emskyblock.client.util.Http;
import org.jspecify.annotations.Nullable;

/**
 * Item prices by NEU ID: the bazaar from Hypixel's public API, and the lowest BIN (buy it now) auction price.
 * The lowest BIN comes from Coflnet's public price list, with lb.tricked.dev as a fallback, since Hypixel itself
 * only serves raw auction pages.
 *
 * <p>Prices are fetched in the background on joining SkyBlock and every few minutes while there; until the first
 * fetch finishes, there are none.
 */
public final class Prices {
	private static final URI BAZAAR = URI.create("https://api.hypixel.net/v2/skyblock/bazaar");
	private static final List<URI> LOWEST_BIN = List.of(
		URI.create("https://sky.coflnet.com/api/prices/neu"),
		URI.create("https://lb.tricked.dev/lowestbins")
	);
	private static final Pattern BAZAAR_BOOK = Pattern.compile("ENCHANTMENT_(.+)_(\\d+)");
	private static final long REFRESH_MILLIS = 5 * 60 * 1000L;

	/** Instant buy and sell prices of a bazaar product, per item. */
	public record BazaarPrice(double buy, double sell) {
	}

	private static volatile Map<String, BazaarPrice> bazaar = Map.of();
	private static volatile Map<String, Double> lowestBin = Map.of();
	private static volatile long lastRefresh;
	private static final AtomicBoolean refreshing = new AtomicBoolean();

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

	/** Fetches both price lists in the background, unless a fetch is running already. */
	public static void refresh() {
		if (!refreshing.compareAndSet(false, true)) {
			return;
		}
		lastRefresh = System.currentTimeMillis();
		Thread thread = new Thread(() -> {
			try {
				fetchBazaar();
				fetchLowestBin();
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

	/**
	 * What one of the item costs to buy now: the bazaar's instant buy price for bazaar products, the lowest BIN
	 * otherwise; empty when neither has it.
	 */
	public static OptionalDouble price(String neuId) {
		BazaarPrice product = bazaar.get(neuId);
		return product != null ? OptionalDouble.of(product.buy()) : lowestBin(neuId);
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
}
