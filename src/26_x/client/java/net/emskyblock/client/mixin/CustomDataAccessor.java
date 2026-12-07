package net.emskyblock.client.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Reads an item's custom data without copying it. {@code CustomData.copyTag()} copies the whole tag on every call,
 * which adds up for features that look at every slot every frame. Callers must not change the tag.
 */
@Mixin(CustomData.class)
public interface CustomDataAccessor {
	@Accessor("tag")
	CompoundTag emskyblock$tag();
}
