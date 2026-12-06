package com.crystaelix.simurail.addon.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 遍历 Sable Fancy 子世界全部渲染 section。
 * Iterate all Sable Fancy sub-level render sections.
 */
@Mixin(targets = "dev.ryanhcode.sable.sublevel.render.fancy.FancySubLevelRenderData", remap = false)
public interface FancySubLevelRenderDataAccessor {

	@Accessor("allRenderSections")
	List<?> simurail$getAllRenderSections();
}
