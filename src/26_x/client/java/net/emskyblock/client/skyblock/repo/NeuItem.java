package net.emskyblock.client.skyblock.repo;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import org.jspecify.annotations.Nullable;

/**
 * One item of the NEU item repo.
 *
 * @param id the NEU ID, such as {@code HYPERION} or {@code ENDER_DRAGON;4}
 * @param displayName the name with Minecraft formatting codes, such as {@code §6Hyperion}
 * @param minecraftId the vanilla item it looks like, such as {@code minecraft:iron_sword}
 * @param lore the lore lines with formatting codes
 * @param wiki links to the item's wiki pages
 * @param recipes its crafting recipes, possibly none
 */
public record NeuItem(String id, String displayName, String minecraftId, List<String> lore, List<String> wiki, List<NeuRecipe> recipes) {
	/** The name without formatting, such as {@code Hyperion}. */
	public String name() {
		String name = ChatFormatting.stripFormatting(displayName);
		return name == null ? id : name;
	}

	static @Nullable NeuItem parse(JsonObject json) {
		String id = string(json, "internalname");
		if (id == null) {
			return null;
		}
		List<NeuRecipe> recipes = new ArrayList<>();
		if (json.get("recipe") instanceof JsonObject grid) {
			NeuRecipe recipe = NeuRecipe.parseCrafting(grid, id);
			if (recipe != null) {
				recipes.add(recipe);
			}
		}
		if (json.get("recipes") instanceof JsonArray list) {
			for (JsonElement element : list) {
				if (element instanceof JsonObject grid && "crafting".equals(string(grid, "type"))) {
					NeuRecipe recipe = NeuRecipe.parseCrafting(grid, id);
					if (recipe != null) {
						recipes.add(recipe);
					}
				}
			}
		}
		String name = string(json, "displayname");
		String minecraftId = string(json, "itemid");
		return new NeuItem(id, name == null ? id : name, minecraftId == null ? "minecraft:barrier" : minecraftId, strings(json, "lore"), strings(json, "info"), List.copyOf(recipes));
	}

	static @Nullable String string(JsonObject json, String key) {
		JsonElement element = json.get(key);
		return element != null && element.isJsonPrimitive() ? element.getAsString() : null;
	}

	private static List<String> strings(JsonObject json, String key) {
		if (!(json.get(key) instanceof JsonArray array)) {
			return List.of();
		}
		List<String> values = new ArrayList<>(array.size());
		for (JsonElement element : array) {
			if (element.isJsonPrimitive()) {
				values.add(element.getAsString());
			}
		}
		return List.copyOf(values);
	}
}
