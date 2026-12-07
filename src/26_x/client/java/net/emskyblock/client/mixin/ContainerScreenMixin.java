package net.emskyblock.client.mixin;

import net.emskyblock.client.skyblock.storage.StorageOverlay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The storage overlay draws in place of the chest's texture, over the same menu background (blur and dimming) the
 * chest screen draws first.
 */
@Mixin(ContainerScreen.class)
public abstract class ContainerScreenMixin extends AbstractContainerScreen<ChestMenu> {
	protected ContainerScreenMixin(ChestMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
	}

	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
	private void emskyblock$drawStorageOverlay(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		if (StorageOverlay.active(this)) {
			// Slots are placed in screen coordinates, so the chest's corner is the screen's.
			leftPos = 0;
			topPos = 0;
			super.extractBackground(context, mouseX, mouseY, delta);
			StorageOverlay.render((ContainerScreen) (Object) this, context, mouseX, mouseY);
			ci.cancel();
		}
	}
}
