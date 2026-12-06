package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockShape;

import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 偏移后重试车钩风挡连接。
 * Retry coupler-to-gangway linking after an offset.
 */
@Mixin(AutomaticCouplerBlockEntity.class)
public abstract class AutomaticCouplerGangwayRetryMixin {

	@Unique private int simurail$gangwayRetryTicks;

	@Inject(method = "tick", at = @At("TAIL"), require = 0)
	private void simurail$retryGangwayAfterCoupling(CallbackInfo callbackInfo) {
		AutomaticCouplerBlockEntity self = (AutomaticCouplerBlockEntity)(Object)this;
		Level level = self.getLevel();
		if(level == null || level.isClientSide()
				|| !self.hasCouplerPartner()
				|| self.getGangwayPartner() != null
				|| self.getGangwayShape() == GangwayFrameBlockShape.NONE
				|| self.isGangwayPowered()) {
			simurail$gangwayRetryTicks = 0;
			return;
		}
		if(simurail$gangwayRetryTicks > 0) {
			simurail$gangwayRetryTicks--;
			return;
		}
		simurail$gangwayRetryTicks = 5;
		self.tryConnectGangway(level, 15);
	}
}
