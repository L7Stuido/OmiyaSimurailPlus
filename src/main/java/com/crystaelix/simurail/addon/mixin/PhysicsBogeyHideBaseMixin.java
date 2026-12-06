package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.OffsetRenderState;
import com.crystaelix.simurail.addon.OffsetRenderUtil;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyOptions;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 确认/读档后刷新网格，使隐藏底座立即生效。
 * Rebuild the chunk mesh after hide-base is saved or loaded.
 */
@Mixin(PhysicsBogeyBlockEntity.class)
public abstract class PhysicsBogeyHideBaseMixin {

	@Inject(method = "setOptions", at = @At("TAIL"), require = 0)
	private void simurail$refreshHiddenBase(PhysicsBogeyOptions options, CallbackInfo callbackInfo) {
		simurail$refreshHiddenBaseMesh();
	}

	@Inject(method = "read", at = @At("TAIL"), require = 0)
	private void simurail$refreshHiddenBaseOnRead(CompoundTag tag, HolderLookup.Provider registries,
			boolean clientPacket, CallbackInfo callbackInfo) {
		simurail$refreshHiddenBaseMesh();
	}

	@Unique
	private void simurail$refreshHiddenBaseMesh() {
		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		Level level = bogey.getLevel();
		if(level == null || !level.isClientSide() || bogey.isRemoved()) {
			return;
		}
		OffsetRenderUtil.markClientRenderDirty(bogey, OffsetRenderState.hidesBogeyBase(bogey));
	}
}
