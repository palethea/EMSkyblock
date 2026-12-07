package net.emskyblock.client.mixin;

import net.emskyblock.client.skyblock.item.RarityHighlight;
import net.emskyblock.client.skyblock.storage.StorageOverlay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hooks the storage overlay into the chest screen it replaces: slot positions relative to the screen's corner,
 * the open page's slots cut off at the edge of the scrolling pages, no chest labels, and the overlay's own clicks,
 * scrolling and typing before the chest screen's.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin extends Screen {
	@Shadow
	protected int leftPos;
	@Shadow
	protected int topPos;

	protected AbstractContainerScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void emskyblock$storageInit(CallbackInfo ci) {
		if (StorageOverlay.active(this)) {
			// Slots are placed in screen coordinates, so the chest's corner is the screen's.
			leftPos = 0;
			topPos = 0;
			StorageOverlay.layout((ContainerScreen) (Object) this);
		}
	}

	@Inject(method = "extractLabels", at = @At("HEAD"), cancellable = true)
	private void emskyblock$storageLabels(GuiGraphicsExtractor context, int mouseX, int mouseY, CallbackInfo ci) {
		if (StorageOverlay.active(this)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractSlot", at = @At("HEAD"), cancellable = true)
	private void emskyblock$beforeSlot(GuiGraphicsExtractor context, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		boolean storage = StorageOverlay.active(this);
		if (storage) {
			if (StorageOverlay.isHiddenSlot(slot)) {
				ci.cancel();
				return;
			}
			if (StorageOverlay.isPageSlot(slot)) {
				StorageOverlay.beginPageSlotClip(context);
			}
		}
		// The storage overlay's own pages and inventory count as the storage overlay, every other screen as an inventory.
		RarityHighlight.draw(context, slot.getItem(), slot.x, slot.y, storage ? RarityHighlight.Place.STORAGE : RarityHighlight.Place.INVENTORY);
	}

	@Inject(method = "extractSlot", at = @At("TAIL"))
	private void emskyblock$endClipPageSlot(GuiGraphicsExtractor context, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		if (StorageOverlay.active(this) && StorageOverlay.isPageSlot(slot)) {
			context.disableScissor();
		}
	}

	@Inject(method = "extractContents", at = @At("TAIL"))
	private void emskyblock$afterSlots(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		if (StorageOverlay.active(this)) {
			StorageOverlay.renderAfterSlots((ContainerScreen) (Object) this, context);
		}
	}

	@Inject(method = "isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z", at = @At("HEAD"), cancellable = true)
	private void emskyblock$hoverInsidePages(Slot slot, double mouseX, double mouseY, CallbackInfoReturnable<Boolean> cir) {
		if (StorageOverlay.active(this) && StorageOverlay.isPageSlot(slot) && !StorageOverlay.inPages(mouseX, mouseY)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "hasClickedOutside", at = @At("HEAD"), cancellable = true)
	private void emskyblock$clickOutsideOverlay(double mouseX, double mouseY, int left, int top, CallbackInfoReturnable<Boolean> cir) {
		if (StorageOverlay.active(this)) {
			cir.setReturnValue(!StorageOverlay.inside(mouseX, mouseY));
		}
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void emskyblock$storageClick(MouseButtonEvent click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
		if (StorageOverlay.active(this) && StorageOverlay.mouseClicked((ContainerScreen) (Object) this, click)) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
	private void emskyblock$storageDrag(MouseButtonEvent click, double deltaX, double deltaY, CallbackInfoReturnable<Boolean> cir) {
		if (StorageOverlay.active(this) && StorageOverlay.mouseDragged(click)) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
	private void emskyblock$storageRelease(MouseButtonEvent click, CallbackInfoReturnable<Boolean> cir) {
		if (StorageOverlay.active(this) && StorageOverlay.mouseReleased()) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
	private void emskyblock$storageScroll(double mouseX, double mouseY, double horizontal, double vertical, CallbackInfoReturnable<Boolean> cir) {
		if (StorageOverlay.active(this) && StorageOverlay.mouseScrolled(mouseX, mouseY, vertical)) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void emskyblock$storageKey(KeyEvent input, CallbackInfoReturnable<Boolean> cir) {
		if (StorageOverlay.active(this) && StorageOverlay.keyPressed(input)) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "removed", at = @At("HEAD"))
	private void emskyblock$storageRemoved(CallbackInfo ci) {
		if ((Object) this instanceof ContainerScreen) {
			StorageOverlay.removed();
		}
	}

	/** Typing goes to the overlay's search while it's focused; container screens don't take typed text otherwise. */
	@Override
	public boolean charTyped(CharacterEvent input) {
		if (StorageOverlay.active(this) && StorageOverlay.charTyped(input)) {
			return true;
		}
		return super.charTyped(input);
	}
}
