package net.emskyblock.client.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// ----------
// GUI render state accessor
// Description: Exposes GuiGraphicsExtractor's GuiRenderState so cached static item render states can be submitted directly without re-resolving item models each frame.
// ----------
@Mixin(GuiGraphicsExtractor.class)
public interface GuiGraphicsAccessor {
	@Accessor("guiRenderState")
	GuiRenderState emskyblock$guiRenderState();
}
