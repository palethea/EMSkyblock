package net.emskyblock.client.skyblock.storage;

import com.mojang.serialization.DynamicOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.emskyblock.client.EMSkyblockClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * What EMSkyblock remembers of each storage page, per SkyBlock profile: the page's items, and from the overview
 * which pages exist and their icons. Kept in {@code config/emskyblock/storage/<player uuid>.nbt}, items written with
 * Minecraft's own item codec, so pages show after a restart.
 */
public final class StorageData {
	/** One remembered page: how many rows it has and its items, row by row. */
	public static final class Page {
		private final int rows;
		private final List<ItemStack> items;

		public Page(int rows, List<ItemStack> items) {
			this.rows = rows;
			this.items = items;
		}

		public int rows() {
			return rows;
		}

		/** The item in slot {@code index} (0 is the top left), or empty. */
		public ItemStack item(int index) {
			return index >= 0 && index < items.size() ? items.get(index) : ItemStack.EMPTY;
		}

		public List<ItemStack> items() {
			return items;
		}
	}

	/** One profile's pages. */
	public static final class Profile {
		private final @Nullable Page[] pages = new Page[StorageScreens.PAGES];
		/** From the overview: true for pages that exist, false for locked or empty ones, null if not seen yet. */
		private final @Nullable Boolean[] present = new Boolean[StorageScreens.PAGES];
		private final ItemStack[] icons = new ItemStack[StorageScreens.PAGES];
		private int revision;

		private Profile() {
			java.util.Arrays.fill(icons, ItemStack.EMPTY);
		}

		/** Incremented whenever a page, its presence, or its icon changes so the overlay can skip redundant relayouts. */
		public int revision() {
			return revision;
		}

		public @Nullable Page page(int index) {
			return pages[index];
		}

		/** Whether the page exists, as far as is known: the overview says so, or it has been opened. */
		public boolean exists(int index) {
			return present[index] != null ? present[index] : pages[index] != null;
		}

		/** The page's icon from the overview, or empty. */
		public ItemStack icon(int index) {
			return icons[index];
		}

		public void setPage(int index, Page page) {
			pages[index] = page;
			present[index] = true;
			revision++;
			dirty = true;
		}

		public void setPresent(int index, boolean exists, ItemStack icon) {
			if (!exists) {
				pages[index] = null;
			}
			present[index] = exists;
			icons[index] = exists ? icon : ItemStack.EMPTY;
			revision++;
			dirty = true;
		}
	}

	private static final Map<String, Profile> PROFILES = new HashMap<>();
	private static @Nullable UUID loadedFor;
	private static boolean dirty;

	private StorageData() {
	}

	/** The current profile's storage, or null outside SkyBlock or before the profile is known. */
	public static @Nullable Profile current(Minecraft client) {
		String key = net.emskyblock.client.skyblock.SkyblockLocation.profileKey();
		if (client.player == null) {
			return null;
		}
		ensureLoaded(client);
		if (key == null) {
			key = "unknown";
		}
		// Pages remembered under the profile's name, before its ID was known, move to the ID.
		String name = net.emskyblock.client.skyblock.SkyblockLocation.profileName();
		if (!key.startsWith("name:") && !key.equals("unknown") && name != null && !PROFILES.containsKey(key)) {
			Profile byName = PROFILES.remove("name:" + name.toLowerCase(java.util.Locale.ROOT));
			if (byName != null) {
				PROFILES.put(key, byName);
				dirty = true;
			}
		}
		return PROFILES.computeIfAbsent(key, k -> new Profile());
	}

	private static void ensureLoaded(Minecraft client) {
		UUID player = client.player.getUUID();
		if (player.equals(loadedFor)) {
			return;
		}
		flush(client);
		PROFILES.clear();
		loadedFor = player;
		Path file = file(player);
		if (!Files.isRegularFile(file) || client.level == null) {
			return;
		}
		try {
			read(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()), client.level.registryAccess().createSerializationContext(NbtOps.INSTANCE));
		} catch (IOException | RuntimeException exception) {
			EMSkyblockClient.LOGGER.warn("Could not read the remembered storage {}; starting empty.", file, exception);
			try {
				Files.copy(file, file.resolveSibling(file.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
				// Nothing more to do; the next save replaces it.
			}
		}
	}

	private static Path file(UUID player) {
		return FabricLoader.getInstance().getConfigDir().resolve("emskyblock").resolve("storage").resolve(player + ".nbt");
	}

	/** Writes the remembered storage if it changed. */
	public static void flush(Minecraft client) {
		if (!dirty || loadedFor == null || client.level == null) {
			return;
		}
		Path file = file(loadedFor);
		try {
			Files.createDirectories(file.getParent());
			Path temp = file.resolveSibling(file.getFileName() + ".tmp");
			NbtIo.writeCompressed(write(client.level.registryAccess().createSerializationContext(NbtOps.INSTANCE)), temp);
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			dirty = false;
		} catch (IOException | RuntimeException exception) {
			EMSkyblockClient.LOGGER.warn("Could not save the remembered storage {}.", file, exception);
		}
	}

	private static CompoundTag write(DynamicOps<Tag> ops) {
		CompoundTag root = new CompoundTag();
		CompoundTag profiles = new CompoundTag();
		for (Map.Entry<String, Profile> entry : PROFILES.entrySet()) {
			Profile profile = entry.getValue();
			ListTag pages = new ListTag();
			for (int i = 0; i < StorageScreens.PAGES; i++) {
				CompoundTag page = new CompoundTag();
				page.putInt("index", i);
				if (profile.present[i] != null) {
					page.putBoolean("present", profile.present[i]);
				}
				if (!profile.icons[i].isEmpty()) {
					page.put("icon", ItemStack.OPTIONAL_CODEC.encodeStart(ops, profile.icons[i]).getOrThrow());
				}
				Page contents = profile.pages[i];
				if (contents != null) {
					page.putInt("rows", contents.rows());
					ListTag items = new ListTag();
					for (ItemStack stack : contents.items()) {
						items.add(ItemStack.OPTIONAL_CODEC.encodeStart(ops, stack).getOrThrow());
					}
					page.put("items", items);
				}
				if (page.size() > 1) {
					pages.add(page);
				}
			}
			CompoundTag tag = new CompoundTag();
			tag.put("pages", pages);
			profiles.put(entry.getKey(), tag);
		}
		root.put("profiles", profiles);
		root.putInt("version", 1);
		return root;
	}

	private static void read(CompoundTag root, DynamicOps<Tag> ops) {
		CompoundTag profiles = root.getCompoundOrEmpty("profiles");
		for (String key : profiles.keySet()) {
			Profile profile = new Profile();
			for (Tag element : profiles.getCompoundOrEmpty(key).getListOrEmpty("pages")) {
				if (!(element instanceof CompoundTag page)) {
					continue;
				}
				int index = page.getIntOr("index", -1);
				if (index < 0 || index >= StorageScreens.PAGES) {
					continue;
				}
				if (page.contains("present")) {
					profile.present[index] = page.getBooleanOr("present", false);
				}
				page.getCompound("icon").ifPresent(icon -> profile.icons[index] = decode(ops, icon));
				if (page.contains("items")) {
					List<ItemStack> items = new ArrayList<>();
					for (Tag item : page.getListOrEmpty("items")) {
						items.add(decode(ops, item));
					}
					profile.pages[index] = new Page(page.getIntOr("rows", Math.max(1, items.size() / 9)), items);
				}
			}
			PROFILES.put(key, profile);
		}
	}

	private static ItemStack decode(DynamicOps<Tag> ops, Tag tag) {
		return ItemStack.OPTIONAL_CODEC.parse(ops, tag).result().orElse(ItemStack.EMPTY);
	}

	/** Drops everything in memory, for the dev checks. */
	static void clearForChecks() {
		PROFILES.clear();
		loadedFor = null;
		dirty = false;
	}
}
