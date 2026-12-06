package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.AutomaticCouplerOffset;
import com.crystaelix.simurail.addon.GangwayFrameOffset;
import com.crystaelix.simurail.addon.OffsetRenderUtil;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1023 inherits setRemoved; inject at its declaring class to clear mesh flags. */
@Mixin(BlockEntity.class)
public abstract class OffsetBlockEntityRemovalMixin {
	@Inject(method = "setRemoved", at = @At("TAIL"), require = 1)
	private void simurail$clearRemovedOffset(CallbackInfo ci) {
		BlockEntity be = (BlockEntity)(Object)this;
		if(be instanceof AutomaticCouplerOffset || be instanceof GangwayFrameOffset) {
			OffsetRenderUtil.markClientRenderDirty(be, false);
		}
	}
}
