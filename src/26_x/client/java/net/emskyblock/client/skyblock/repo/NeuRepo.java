package net.emskyblock.client.skyblock.repo;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.util.AtomicFiles;
import net.emskyblock.client.util.Http;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * The NEU item repo (github.com/NotEnoughUpdates/NotEnoughUpdates-REPO, MIT): every SkyBlock item's name, lore,
 * wiki links and recipes, plus game data in its {@code constants} folder.
 *
 * <p>It's downloaded at runtime, never bundled. On start, the newest commit is compared with the one on disk; only
 * a new commit downloads the repo again, keeping just its {@code items} and {@code constants} folders. Without a
 * connection the copy on disk is used. Everything happens on a background thread; {@link #item} returns null until
 * the items are loaded.
 */
public final class NeuRepo {
	private static final String REPO = "NotEnoughUpdates/NotEnoughUpdates-REPO";
	private static final String BRANCH = "master";

	public enum State {
		NOT_STARTED, LOADING, READY, FAILED
	}

	private static volatile State state = State.NOT_STARTED;
	private static volatile Map<String, NeuItem> items = Map.of();
	private static volatile Map<String, String> idsByName = Map.of();
	private static volatile @Nullable String commit;
	private static final Map<String, JsonElement> CONSTANTS = new ConcurrentHashMap<>();
	private static final List<Runnable> READY_LISTENERS = new ArrayList<>();

	private NeuRepo() {
	}

	public static Path root() {
		return FabricLoader.getInstance().getConfigDir().resolve("emskyblock").resolve("neu-repo");
	}

	private static Path dataDir() {
		return root().resolve("data");
	}

	private static Path commitFile() {
		return root().resolve("commit.txt");
	}

	/** Updates and loads the repo in the background; does nothing if that has started already. */
	public static synchronized void start() {
		if (state != State.NOT_STARTED) {
			return;
		}
		state = State.LOADING;
		Thread thread = new Thread(NeuRepo::updateAndLoad, "EMSkyblock NEU repo");
		thread.setDaemon(true);
		thread.start();
	}

	private static void updateAndLoad() {
		try {
			update();
		} catch (IOException | RuntimeException exception) {
			EMSkyblockClient.LOGGER.warn("Could not update the NEU item repo; using the copy on disk, if any.", exception);
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			return;
		}
		try {
			load();
			state = State.READY;
			EMSkyblockClient.LOGGER.info("Loaded {} items from the NEU item repo at {}.", items.size(), commit);
			Minecraft.getInstance().execute(NeuRepo::fireReady);
		} catch (IOException | RuntimeException exception) {
			state = State.FAILED;
			EMSkyblockClient.LOGGER.warn("Could not load the NEU item repo.", exception);
		}
	}

	/** Downloads the newest commit's items and constants when the copy on disk is older or missing. */
	private static void update() throws IOException, InterruptedException {
		String local = Files.isRegularFile(commitFile()) ? Files.readString(commitFile()).strip() : null;
		HttpResponse<String> head = Http.CLIENT.send(
			Http.request(URI.create("https://api.github.com/repos/" + REPO + "/commits/" + BRANCH)).header("Accept", "application/vnd.github.sha").build(),
			HttpResponse.BodyHandlers.ofString()
		);
		if (head.statusCode() != 200) {
			throw new IOException("GitHub answered " + head.statusCode() + " for the NEU repo's newest commit");
		}
		String latest = head.body().strip();
		if (latest.equals(local) && Files.isDirectory(dataDir().resolve("items"))) {
			return;
		}
		EMSkyblockClient.LOGGER.info("Downloading the NEU item repo at {}.", latest);
		Path temp = root().resolve("download");
		deleteTree(temp);
		Files.createDirectories(temp);
		HttpRequest request = Http.request(URI.create("https://github.com/" + REPO + "/archive/" + latest + ".zip")).timeout(Duration.ofMinutes(5)).build();
		HttpResponse<InputStream> response = Http.CLIENT.send(request, HttpResponse.BodyHandlers.ofInputStream());
		if (response.statusCode() != 200) {
			response.body().close();
			throw new IOException("GitHub answered " + response.statusCode() + " for the NEU repo download");
		}
		int files = 0;
		try (ZipInputStream zip = new ZipInputStream(response.body())) {
			for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
				// Entries are "<repo>-<commit>/items/HYPERION.json"; only items and constants are kept.
				String name = entry.getName();
				int slash = name.indexOf('/');
				String path = slash < 0 ? name : name.substring(slash + 1);
				if (entry.isDirectory() || !(path.startsWith("items/") || path.startsWith("constants/")) || !path.endsWith(".json") || path.contains("..")) {
					continue;
				}
				Path target = temp.resolve(path);
				Files.createDirectories(target.getParent());
				Files.copy(zip, target);
				files++;
			}
		}
		if (files == 0) {
			throw new IOException("The NEU repo download had no items");
		}
		deleteTree(dataDir());
		Files.move(temp, dataDir());
		AtomicFiles.writeString(commitFile(), latest);
		CONSTANTS.clear();
	}

	private static void load() throws IOException {
		Path itemsDir = dataDir().resolve("items");
		if (!Files.isDirectory(itemsDir)) {
			throw new IOException("There's no NEU repo on disk yet");
		}
		Map<String, NeuItem> loaded = new HashMap<>();
		Map<String, String> names = new HashMap<>();
		try (DirectoryStream<Path> files = Files.newDirectoryStream(itemsDir, "*.json")) {
			for (Path file : files) {
				try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
					if (JsonParser.parseReader(reader) instanceof JsonObject json) {
						NeuItem item = NeuItem.parse(json);
						if (item != null) {
							loaded.put(item.id(), item);
							names.putIfAbsent(item.name().toLowerCase(Locale.ROOT), item.id());
						}
					}
				} catch (JsonParseException | IllegalStateException exception) {
					EMSkyblockClient.LOGGER.debug("Skipping unreadable NEU repo item {}", file.getFileName(), exception);
				}
			}
		}
		items = Map.copyOf(loaded);
		idsByName = Map.copyOf(names);
		commit = Files.isRegularFile(commitFile()) ? Files.readString(commitFile()).strip() : null;
	}

	private static void fireReady() {
		List<Runnable> listeners;
		synchronized (READY_LISTENERS) {
			listeners = List.copyOf(READY_LISTENERS);
		}
		listeners.forEach(Runnable::run);
	}

	/** Runs {@code listener} on the client thread once the items are loaded, or right away if they are. */
	public static void onReady(Runnable listener) {
		synchronized (READY_LISTENERS) {
			READY_LISTENERS.add(listener);
		}
		if (state == State.READY) {
			listener.run();
		}
	}

	public static State state() {
		return state;
	}

	/** The repo's commit on disk, once loaded. */
	public static @Nullable String commit() {
		return commit;
	}

	/** The item with this NEU ID; null while loading or for an unknown ID. */
	public static @Nullable NeuItem item(String neuId) {
		return items.get(neuId);
	}

	/** The NEU ID for an item's name without formatting, such as {@code Hyperion}, ignoring case; null if none. */
	public static @Nullable String idByName(String name) {
		return idsByName.get(name.toLowerCase(Locale.ROOT).strip());
	}

	public static int itemCount() {
		return items.size();
	}

	/**
	 * A file of the repo's {@code constants} folder, such as {@code pets} or {@code reforges}, parsed and cached;
	 * null if it's missing or unreadable.
	 */
	public static @Nullable JsonElement constants(String name) {
		if (state != State.READY) {
			return null;
		}
		return CONSTANTS.computeIfAbsent(name, key -> {
			Path file = dataDir().resolve("constants").resolve(key + ".json");
			try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				return JsonParser.parseReader(reader);
			} catch (IOException | JsonParseException exception) {
				return null;
			}
		});
	}

	private static void deleteTree(Path dir) throws IOException {
		if (!Files.exists(dir)) {
			return;
		}
		try (Stream<Path> paths = Files.walk(dir)) {
			for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
				Files.delete(path);
			}
		}
	}
}
