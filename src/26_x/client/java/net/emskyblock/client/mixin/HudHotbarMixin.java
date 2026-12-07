package net.emskyblock.client.mixin;

import net.emskyblock.client.skyblock.item.RarityHighlight;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the rarity highlight behind hotbar items. */
@Mixin(Hud.class)
public abstract class HudHotbarMixin {
	@Inject(method = "extractSlot", at = @At("HEAD"))
	private void emskyblock$rarityBehindHotbarItem(GuiGraphicsExtractor context, int x, int y, DeltaTracker deltaTracker, Player player, ItemStack stack, int seed, CallbackInfo ci) {
		RarityHighlight.draw(context, stack, x, y, RarityHighlight.Place.HOTBAR);
	}
}
