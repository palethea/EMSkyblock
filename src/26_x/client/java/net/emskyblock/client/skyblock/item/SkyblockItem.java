package net.emskyblock.client.skyblock.item;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.emskyblock.client.mixin.CustomDataAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import org.jspecify.annotations.Nullable;

/**
 * What a SkyBlock item is, read from the item: Hypixel keeps its SkyBlock ID, UUID and other attributes in the
 * custom data, and the rarity in the lore's last line.
 *
 * @param id the SkyBlock ID, such as {@code HYPERION} or {@code PET}
 * @param uuid the item's own UUID, which only some items have; null otherwise
 * @param rarity the rarity from the lore; null when the lore names none
 * @param neuId the ID the NEU item repo and price sources use, which tells pets, enchanted books and runes apart:
 *     {@code ENDER_DRAGON;4}, {@code SHARPNESS;5}, {@code ANTLERS_RUNE;3}; the same as {@code id} for most items
 */
public record SkyblockItem(String id, @Nullable String uuid, @Nullable Rarity rarity, String neuId) {
	/** The SkyBlock item in {@code stack}, or null when it isn't one (no SkyBlock ID). */
	public static @Nullable SkyblockItem of(ItemStack stack) {
		CompoundTag data = customData(stack);
		String id = data.getStringOr("id", "");
		if (id.isEmpty()) {
			return null;
		}
		String uuid = data.getStringOr("uuid", "");
		return new SkyblockItem(id, uuid.isEmpty() ? null : uuid, Rarity.fromLore(lore(stack)), neuId(id, data));
	}

	/** The SkyBlock ID alone, cheaper than {@link #of} when that's all that's needed; empty when there is none. */
	public static String id(ItemStack stack) {
		return customData(stack).getStringOr("id", "");
	}

	/** The NEU-style ID alone (pets, enchanted books, runes, shiny items), or empty when the stack has no SkyBlock ID. */
	public static String neuId(ItemStack stack) {
		CompoundTag data = customData(stack);
		String id = data.getStringOr("id", "");
		return id.isEmpty() ? "" : neuId(id, data);
	}

	/** The item's custom data, which callers must not change; empty when it has none. */
	public static CompoundTag customData(ItemStack stack) {
		CustomData data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
		return ((CustomDataAccessor) (Object) data).emskyblock$tag();
	}

	/** The lore's lines without formatting. */
	public static List<String> lore(ItemStack stack) {
		ItemLore lore = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
		List<String> lines = new ArrayList<>(lore.lines().size());
		for (Component line : lore.lines()) {
			String text = ChatFormatting.stripFormatting(line.getString());
			lines.add(text == null ? "" : text);
		}
		return lines;
	}

	/** The NEU-style ID: pets, enchanted books with one enchantment, and runes carry their type and level. */
	static String neuId(String id, CompoundTag data) {
		switch (id) {
			case "PET" -> {
				String pet = petId(data.getStringOr("petInfo", ""));
				if (pet != null) {
					return pet;
				}
			}
			case "ENCHANTED_BOOK" -> {
				CompoundTag enchantments = data.getCompoundOrEmpty("enchantments");
				if (enchantments.keySet().size() == 1) {
					String name = enchantments.keySet().iterator().next();
					return name.toUpperCase(Locale.ROOT) + ";" + enchantments.getIntOr(name, 0);
				}
			}
			case "RUNE", "UNIQUE_RUNE" -> {
				CompoundTag runes = data.getCompoundOrEmpty("runes");
				if (runes.keySet().size() == 1) {
					String name = runes.keySet().iterator().next();
					return name.toUpperCase(Locale.ROOT) + "_RUNE;" + runes.getIntOr(name, 0);
				}
			}
			default -> {
			}
		}
		return id;
	}

	/** {@code ENDER_DRAGON;4} from the pet's info JSON, its tier as an index (common 0, legendary 4, mythic 5). */
	private static @Nullable String petId(String petInfo) {
		if (petInfo.isEmpty()) {
			return null;
		}
		try {
			JsonObject info = JsonParser.parseString(petInfo).getAsJsonObject();
			String type = info.has("type") ? info.get("type").getAsString() : null;
			Rarity tier = info.has("tier") ? Rarity.fromLabel(info.get("tier").getAsString()) : null;
			if (type == null || tier == null) {
				return null;
			}
			return type.toUpperCase(Locale.ROOT) + ";" + tier.ordinal();
		} catch (JsonParseException | IllegalStateException | UnsupportedOperationException exception) {
			return null;
		}
	}
}
