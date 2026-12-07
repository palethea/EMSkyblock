package net.emskyblock.client.mixin;

import net.emskyblock.client.skyblock.item.RarityHighlight;
import net.emskyblock.client.skyblock.price.EstimatedValueOverlay;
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
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hooks the storage overlay into the chest screen it replaces: slot positions relative to the screen's corner,
 * the open page's slots cut off at the edge of the scrolling pages, scaled inventory slot rendering/hit-testing,
 * normal/storage view toggling, and the overlay's own clicks, scrolling and typing before the chest screen's.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin extends Screen {
	@Shadow
	protected int leftPos;
	@Shadow
	protected int topPos;
	@Shadow
	@Final
	protected int imageWidth;
	@Shadow
	protected @Nullable Slot hoveredSlot;

	@Unique
	private boolean emskyblock$scaledSlotPushed;
	@Unique
	private boolean emskyblock$scaledHighlightBackPushed;
	@Unique
	private boolean emskyblock$scaledHighlightFrontPushed;

	protected AbstractContainerScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void emskyblock$storageInit(CallbackInfo ci) {
		if (StorageOverlay.active(this)) {
			// Slots are placed in screen coordinates, so the chest's corner is the screen's.
			leftPos = 0;
			topPos = 0;
			ContainerScreen container = (ContainerScreen) (Object) this;
			StorageOverlay.layout(container);
			StorageOverlay.suppressExternalSearch(container);
		}
	}

	@Inject(method = "extractLabels", at = @At("HEAD"), cancellable = true)
	private void emskyblock$storageLabels(GuiGraphicsExtractor context, int mouseX, int mouseY, CallbackInfo ci) {
		if (StorageOverlay.active(this)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractSlotHighlightBack", at = @At("HEAD"))
	private void emskyblock$beforeHighlightBack(GuiGraphicsExtractor context, CallbackInfo ci) {
		emskyblock$scaledHighlightBackPushed = StorageOverlay.active(this)
			&& hoveredSlot != null
			&& StorageOverlay.pushInventoryTransform(context, hoveredSlot);
	}

	@Inject(method = "extractSlotHighlightBack", at = @At("TAIL"))
	private void emskyblock$afterHighlightBack(GuiGraphicsExtractor context, CallbackInfo ci) {
		if (emskyblock$scaledHighlightBackPushed) {
			emskyblock$scaledHighlightBackPushed = false;
			StorageOverlay.popInventoryTransform(context);
		}
	}

	@Inject(method = "extractSlotHighlightFront", at = @At("HEAD"))
	private void emskyblock$beforeHighlightFront(GuiGraphicsExtractor context, CallbackInfo ci) {
		emskyblock$scaledHighlightFrontPushed = StorageOverlay.active(this)
			&& hoveredSlot != null
			&& StorageOverlay.pushInventoryTransform(context, hoveredSlot);
	}

	@Inject(method = "extractSlotHighlightFront", at = @At("TAIL"))
	private void emskyblock$afterHighlightFront(GuiGraphicsExtractor context, CallbackInfo ci) {
		if (emskyblock$scaledHighlightFrontPushed) {
			emskyblock$scaledHighlightFrontPushed = false;
			StorageOverlay.popInventoryTransform(context);
		}
	}

	@Inject(method = "extractSlot", at = @At("HEAD"), cancellable = true)
	private void emskyblock$beforeSlot(GuiGraphicsExtractor context, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		boolean storage = StorageOverlay.active(this);
		emskyblock$scaledSlotPushed = false;
		if (storage) {
			if (StorageOverlay.isHiddenSlot(slot)) {
				ci.cancel();
				return;
			}
			if (StorageOverlay.isPageSlot(slot)) {
				StorageOverlay.beginPageSlotClip(context);
			} else {
				emskyblock$scaledSlotPushed = StorageOverlay.pushInventoryTransform(context, slot);
			}
		}
		// The storage overlay's own pages and inventory count as the storage overlay, every other screen as an inventory.
		RarityHighlight.draw(context, slot.getItem(), slot.x, slot.y, storage ? RarityHighlight.Place.STORAGE : RarityHighlight.Place.INVENTORY);
	}

	@Inject(method = "extractSlot", at = @At("TAIL"))
	private void emskyblock$endClipPageSlot(GuiGraphicsExtractor context, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		if (emskyblock$scaledSlotPushed) {
			emskyblock$scaledSlotPushed = false;
			StorageOverlay.popInventoryTransform(context);
		} else if (StorageOverlay.active(this) && StorageOverlay.isPageSlot(slot)) {
			context.disableScissor();
		}
	}

	@Inject(method = "extractContents", at = @At("TAIL"))
	private void emskyblock$afterSlots(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		if (StorageOverlay.active(this)) {
			StorageOverlay.renderAfterSlots((ContainerScreen) (Object) this, context);
		} else if (StorageOverlay.canShowNormalToggle(this)) {
			StorageOverlay.renderNormalViewToggle((ContainerScreen) (Object) this, context, leftPos, topPos, imageWidth, mouseX, mouseY);
		}
		EstimatedValueOverlay.render((AbstractContainerScreen<?>) (Object) this, context, leftPos, topPos, imageWidth, hoveredSlot, mouseX, mouseY);
	}

	@Inject(method = "isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z", at = @At("HEAD"), cancellable = true)
	private void emskyblock$hoverInsidePages(Slot slot, double mouseX, double mouseY, CallbackInfoReturnable<Boolean> cir) {
		if (!StorageOverlay.active(this)) {
			return;
		}
		if (StorageOverlay.isPageSlot(slot) && !StorageOverlay.inPages(mouseX, mouseY)) {
			cir.setReturnValue(false);
		} else if (StorageOverlay.isScaledInventorySlot(slot)) {
			cir.setReturnValue(StorageOverlay.isHoveringScaledInventorySlot(slot, mouseX, mouseY));
		}
	}

	@Inject(method = "hasClickedOutside", at = @At("HEAD"), cancellable = true)
	private void emskyblock$clickOutsideOverlay(double mouseX, double mouseY, int left, int top, CallbackInfoReturnable<Boolean> cir) {
		if (StorageOverlay.active(this)) {
			cir.setReturnValue(!StorageOverlay.inside(mouseX, mouseY));
		} else if (StorageOverlay.canShowNormalToggle(this)
			&& StorageOverlay.onNormalViewToggle((ContainerScreen) (Object) this, leftPos, topPos, imageWidth, mouseX, mouseY)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void emskyblock$storageClick(MouseButtonEvent click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
		if (StorageOverlay.active(this) && StorageOverlay.mouseClicked((ContainerScreen) (Object) this, click)) {
			cir.setReturnValue(true);
		} else if (StorageOverlay.canShowNormalToggle(this)
			&& StorageOverlay.mouseClickedNormalView((ContainerScreen) (Object) this, leftPos, topPos, imageWidth, click)) {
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
