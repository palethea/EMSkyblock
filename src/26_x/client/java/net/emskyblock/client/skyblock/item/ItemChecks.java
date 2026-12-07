package net.emskyblock.client.skyblock.item;

import java.util.List;
import net.emskyblock.client.debug.DevChecks;
import net.emskyblock.client.skyblock.price.Prices;
import net.emskyblock.client.skyblock.repo.NeuItem;
import net.emskyblock.client.skyblock.repo.NeuRecipe;
import net.emskyblock.client.skyblock.repo.NeuRepo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import static net.emskyblock.client.debug.DevChecks.check;
import static net.emskyblock.client.debug.DevChecks.checkEquals;

/** Dev checks for item identity, the NEU item repo (downloaded for real) and prices (fetched for real). */
public final class ItemChecks {
	private ItemChecks() {
	}

	public static void register() {
		if (!DevChecks.active()) {
			return;
		}
		DevChecks.add(new DevChecks.Step("rarity from lore", 0, client -> {
		}, client -> {
			checkEquals(Rarity.LEGENDARY, Rarity.fromLore(List.of("Damage: +260", "", "This item can be reforged!", "LEGENDARY DUNGEON SWORD")), "legendary from the last line");
			checkEquals(Rarity.MYTHIC, Rarity.fromLore(List.of("a MYTHIC DUNGEON SWORD a")), "recombobulated mythic between the obfuscated marks");
			checkEquals(Rarity.VERY_SPECIAL, Rarity.fromLore(List.of("VERY SPECIAL HATCESSORY")), "very special over special");
			checkEquals(Rarity.UNCOMMON, Rarity.fromLore(List.of("UNCOMMON")), "uncommon over common");
			checkEquals(null, Rarity.fromLore(List.of("A rare drop from zombies.")), "lowercase prose names no rarity");
		}));

		DevChecks.add(new DevChecks.Step("SkyBlock items from stacks", 0, client -> {
		}, client -> {
			CompoundTag hyperion = new CompoundTag();
			hyperion.putString("id", "HYPERION");
			hyperion.putString("uuid", "0f2b7c3e-1111-2222-3333-444455556666");
			SkyblockItem sword = SkyblockItem.of(stack(hyperion, "§d§l§ka§r §d§lMYTHIC DUNGEON SWORD §d§l§ka"));
			check(sword != null, "an item with a SkyBlock ID is a SkyBlock item");
			if (sword != null) {
				checkEquals("HYPERION", sword.id(), "SkyBlock ID");
				checkEquals("0f2b7c3e-1111-2222-3333-444455556666", sword.uuid(), "UUID");
				checkEquals(Rarity.MYTHIC, sword.rarity(), "rarity from formatted lore");
				checkEquals("HYPERION", sword.neuId(), "a plain item's NEU ID is its ID");
			}
			check(SkyblockItem.of(new ItemStack(Items.DIAMOND)) == null, "a vanilla item isn't a SkyBlock item");

			CompoundTag pet = new CompoundTag();
			pet.putString("id", "PET");
			pet.putString("petInfo", "{\"type\":\"ENDER_DRAGON\",\"active\":false,\"exp\":0.0,\"tier\":\"LEGENDARY\"}");
			checkEquals("ENDER_DRAGON;4", SkyblockItem.of(stack(pet, "LEGENDARY PET")).neuId(), "a pet's NEU ID has its tier");

			CompoundTag book = new CompoundTag();
			book.putString("id", "ENCHANTED_BOOK");
			CompoundTag enchantments = new CompoundTag();
			enchantments.putInt("sharpness", 5);
			book.put("enchantments", enchantments);
			checkEquals("SHARPNESS;5", SkyblockItem.of(stack(book, "UNCOMMON")).neuId(), "an enchanted book's NEU ID");

			CompoundTag rune = new CompoundTag();
			rune.putString("id", "RUNE");
			CompoundTag runes = new CompoundTag();
			runes.putInt("ANTLERS", 3);
			rune.put("runes", runes);
			checkEquals("ANTLERS_RUNE;3", SkyblockItem.of(stack(rune, "LEGENDARY COSMETIC")).neuId(), "a rune's NEU ID");
		}));

		DevChecks.add(new DevChecks.Step("NEU item repo download", 0, 20 * 300, client -> NeuRepo.state() != NeuRepo.State.LOADING, client -> NeuRepo.start(), client -> {
			checkEquals(NeuRepo.State.READY, NeuRepo.state(), "the repo downloaded and loaded");
			check(NeuRepo.itemCount() > 5000, "the repo has thousands of items (" + NeuRepo.itemCount() + ")");
			NeuItem hyperion = NeuRepo.item("HYPERION");
			check(hyperion != null, "Hyperion is in the repo");
			if (hyperion != null) {
				checkEquals("Hyperion", hyperion.name(), "Hyperion's name without formatting");
				checkEquals("minecraft:iron_sword", hyperion.minecraftId(), "Hyperion looks like an iron sword");
				check(!hyperion.recipes().isEmpty(), "Hyperion has a crafting recipe");
				if (!hyperion.recipes().isEmpty()) {
					NeuRecipe recipe = hyperion.recipes().getFirst();
					checkEquals(1, recipe.totals().getOrDefault("NECRON_BLADE", 0), "the recipe needs a Necron's Blade");
				}
			}
			check(NeuRepo.item("SHARPNESS;5") != null, "enchanted books are listed by NEU ID");
			checkEquals("HYPERION", NeuRepo.idByName("hyperion"), "items can be looked up by name");
			check(NeuRepo.constants("pets") != null, "constants files can be read");
		}));

		DevChecks.add(new DevChecks.Step("prices", 0, 20 * 60, client -> Prices.bazaarCount() > 0 && Prices.lowestBinCount() > 0, client -> Prices.refresh(), client -> {
			check(Prices.bazaarCount() > 500, "bazaar prices loaded (" + Prices.bazaarCount() + ")");
			check(Prices.lowestBinCount() > 1000, "lowest BIN prices loaded (" + Prices.lowestBinCount() + ")");
			check(Prices.bazaar("ENCHANTED_DIAMOND") != null, "enchanted diamonds are on the bazaar");
			check(Prices.bazaar("SHARPNESS;5") != null, "bazaar books are found by their NEU ID");
			check(Prices.price("ENCHANTED_DIAMOND").orElse(0) > 0, "a bazaar item has a price");
			check(Prices.price("HYPERION").orElse(0) > 1_000_000, "a Hyperion costs more than a million on the auction house");
		}));
	}

	private static ItemStack stack(CompoundTag data, String rarityLine) {
		ItemStack stack = new ItemStack(Items.IRON_SWORD);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
		stack.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Some description"), Component.literal(rarityLine))));
		return stack;
	}
}
