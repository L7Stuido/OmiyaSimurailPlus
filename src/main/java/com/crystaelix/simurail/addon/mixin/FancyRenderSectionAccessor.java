package com.crystaelix.simurail.addon.mixin;

import dev.ryanhcode.sable.sublevel.render.fancy.FancySubLevelSectionCompiler.CompiledSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(targets = "dev.ryanhcode.sable.sublevel.render.fancy.FancySubLevelSectionCompiler$RenderSection",
		remap = false)

/**
 * 取得 Sable Fancy RenderSection 的编译结果。
 * Access a Sable Fancy RenderSection compiled result.
 */
public interface FancyRenderSectionAccessor {

	@Invoker("getCompiledSection")
	CompiledSection simurail$getCompiledSection();
}
