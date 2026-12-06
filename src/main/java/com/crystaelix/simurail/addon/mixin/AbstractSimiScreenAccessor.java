package com.crystaelix.simurail.addon.mixin;

import net.createmod.catnip.gui.AbstractSimiScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 读取 Create Simi 屏幕 guiLeft/guiTop。
 * Access Create Simi-screen guiLeft/guiTop.
 */
@Mixin(AbstractSimiScreen.class)
public interface AbstractSimiScreenAccessor {

	@Accessor("guiLeft")
	int simurail$getGuiLeft();

	@Accessor("guiTop")
	int simurail$getGuiTop();
}
