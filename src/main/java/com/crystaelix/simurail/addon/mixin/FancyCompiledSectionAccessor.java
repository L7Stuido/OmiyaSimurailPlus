package com.crystaelix.simurail.addon.mixin;

import java.util.List;

import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(targets = "dev.ryanhcode.sable.sublevel.render.fancy.FancySubLevelSectionCompiler$CompiledSection",
		remap = false)

/**
 * 读取 Sable Fancy 编译 section 中的方块实体。
 * Read block entities from a Sable Fancy compiled section.
 */
public interface FancyCompiledSectionAccessor {

	@Invoker("getRenderableBlockEntities")
	List<BlockEntity> simurail$getRenderableBlockEntities();
}
