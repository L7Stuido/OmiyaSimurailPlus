package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.content.bogey.PhysicsBogeyMenu;

import net.minecraft.core.BlockPos;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 读取物理转向架菜单方块坐标。
 * Access the Physics Bogey menu block position.
 */
@Mixin(PhysicsBogeyMenu.class)
public interface PhysicsBogeyMenuAccessor {

	@Accessor("dimension")
	net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> simurail$getDimension();

	@Accessor("pos")
	BlockPos simurail$getPos();
}
