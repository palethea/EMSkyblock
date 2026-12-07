package net.emskyblock.client.skyblock;

import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * The SkyBlock islands, by the mode Hypixel's Mod API reports for each server ({@code hub}, {@code mining_3}, ...).
 * A mode this list doesn't know yet is {@link #UNKNOWN}, never an error, so new islands don't break anything.
 */
public enum SkyblockIsland {
	PRIVATE_ISLAND("dynamic", "Private Island"),
	GARDEN("garden", "Garden"),
	HUB("hub", "Hub"),
	FARMING_ISLANDS("farming_1", "The Farming Islands"),
	THE_PARK("foraging_1", "The Park"),
	GALATEA("foraging_2", "Galatea"),
	TORRHUS_CANYON("foraging_3", "Torrhus Canyon"),
	SPIDERS_DEN("combat_1", "Spider's Den"),
	THE_END("combat_3", "The End"),
	CRIMSON_ISLE("crimson_isle", "Crimson Isle"),
	GOLD_MINE("mining_1", "Gold Mine"),
	DEEP_CAVERNS("mining_2", "Deep Caverns"),
	DWARVEN_MINES("mining_3", "Dwarven Mines"),
	CRYSTAL_HOLLOWS("crystal_hollows", "Crystal Hollows"),
	GLACITE_MINESHAFTS("mineshaft", "Glacite Mineshafts"),
	BACKWATER_BAYOU("fishing_1", "Backwater Bayou"),
	DUNGEON_HUB("dungeon_hub", "Dungeon Hub"),
	DUNGEON("dungeon", "Dungeons"),
	KUUDRA("kuudra", "Kuudra's Hollow"),
	JERRYS_WORKSHOP("winter", "Jerry's Workshop"),
	THE_RIFT("rift", "The Rift"),
	DARK_AUCTION("dark_auction", "Dark Auction"),
	SAFARI("safari", "Safari"),
	LOTUS_ATOLL("lotus_atoll", "Lotus Atoll"),
	UNKNOWN("unknown", "Unknown");

	private final String mode;
	private final String displayName;

	SkyblockIsland(String mode, String displayName) {
		this.mode = mode;
		this.displayName = displayName;
	}

	/** The Mod API's mode for this island. */
	public String mode() {
		return mode;
	}

	public String displayName() {
		return displayName;
	}

	/** The island for a Mod API mode; {@link #UNKNOWN} for null or a mode that isn't listed. */
	public static SkyblockIsland fromMode(@Nullable String mode) {
		if (mode != null) {
			String lower = mode.toLowerCase(Locale.ROOT);
			for (SkyblockIsland island : values()) {
				if (island.mode.equals(lower)) {
					return island;
				}
			}
		}
		return UNKNOWN;
	}
}
