package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.FreeBogeyCompat;
import com.crystaelix.simurail.api.bogey.BogeySubtype;
import com.crystaelix.simurail.api.bogey.menu.BogeyMenuManager;
import com.crystaelix.simurail.api.bogey.menu.BogeyMenuSelection;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 保存的自由转向架优先匹配附属菜单条目。
 * Keep saved free bogies bound to this addon's menu entries.
 */
@Mixin(BogeyMenuManager.class)
public abstract class BogeyMenuManagerFreeSelectionMixin {

	@Inject(method = "findEntry", at = @At("HEAD"), cancellable = true, require = 0)
	private static void simurail$findFreeEntry(BogeySubtype type, boolean inverted,
			CallbackInfoReturnable<BogeyMenuSelection> callbackInfo) {
		if(type == null || !FreeBogeyCompat.isFree(type.extra())) {
			return;
		}
		BogeyMenuSelection selection = FreeBogeyCompat.findSelection(type.type(), type.extra(), inverted);
		if(selection != null) {
			callbackInfo.setReturnValue(selection);
		}
	}
}
