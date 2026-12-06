package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.content.bogey.PhysicsBogeyRenderer;

import org.spongepowered.asm.mixin.Mixin;

/**
 * 加大物理转向架 BER 视距。
 * Increase Physics Bogey BER view distance.
 */
@Mixin(PhysicsBogeyRenderer.class)
public abstract class PhysicsBogeyRenderDistanceMixin {

	public int getViewDistance() {
		return 512;
	}
}
