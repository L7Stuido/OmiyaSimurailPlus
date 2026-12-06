package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 读取客户端同步的转向架平移速度。
 * Read the client-synced bogey translation speed.
 */
@Mixin(PhysicsBogeyBlockEntity.class)
public interface PhysicsBogeyMovementSpeedAccessor {

	@Accessor("movementSpeed")
	float simurail$getSyncedMovementSpeed();
}
