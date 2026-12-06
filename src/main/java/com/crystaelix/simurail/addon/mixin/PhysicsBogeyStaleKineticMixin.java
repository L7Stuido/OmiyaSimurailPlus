package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;

import net.createmod.catnip.nbt.NBTHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 去掉应力输出后，旧存档里转向架仍把自己写成动能网络根。
 * 在 Create 读 NBT 之前剥掉 Speed/Source/Network，避免 attachKinetics。
 * Strip leftover regen-source NBT before Create rebuilds the kinetic graph.
 */
@Mixin(PhysicsBogeyBlockEntity.class)
public abstract class PhysicsBogeyStaleKineticMixin {

	@Inject(method = "read", at = @At("HEAD"), require = 0)
	private void simurail$stripStaleKineticNbt(CompoundTag tag, HolderLookup.Provider registries,
			boolean clientPacket, CallbackInfo callbackInfo) {
		if(clientPacket || tag == null) {
			return;
		}
		BlockPos pos = ((BlockEntity)(Object)this).getBlockPos();
		boolean selfNetwork = false;
		if(tag.contains("Network")) {
			selfNetwork = tag.getCompound("Network").getLong("Id") == pos.asLong();
		}
		boolean selfSource = false;
		if(tag.contains("Source")) {
			BlockPos stored = NBTHelper.readBlockPos(tag, "Source");
			selfSource = stored != null && stored.equals(pos);
		}
		if(selfNetwork || selfSource) {
			tag.remove("Speed");
			tag.remove("Source");
			tag.remove("Network");
		}
	}

	@Inject(method = "tick", at = @At("HEAD"), require = 0)
	private void simurail$holdStaleGraph(CallbackInfo callbackInfo) {
		KineticBlockEntity kinetic = (KineticBlockEntity)(Object)this;
		if(kinetic.getGeneratedSpeed() != 0) {
			return;
		}
		BlockPos pos = kinetic.getBlockPos();
		boolean selfSource = kinetic.source != null && kinetic.source.equals(pos);
		boolean selfNetwork = kinetic.network != null && kinetic.network == pos.asLong();
		if(!selfSource && !selfNetwork) {
			return;
		}
		kinetic.source = null;
		kinetic.network = null;
		kinetic.setSpeed(0);
		kinetic.updateSpeed = false;
	}
}
