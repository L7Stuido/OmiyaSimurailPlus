package com.crystaelix.simurail.addon;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/**
 * 烟雾发生器距离/密度/速度/加速度容器。
 * Container for smoke distance, density, speed, and acceleration.
 */
public final class SmokeEmitterMenu extends AbstractContainerMenu {

	public final BlockPos pos;
	public final int maximumDistance;
	public final int density;
	public final int emissionSpeed;
	public final int emissionAcceleration;
	public final boolean automatic;

	public SmokeEmitterMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
		super(SimurailBrakeWeakenerMenus.SMOKE_EMITTER.get(), containerId);
		pos = buffer.readBlockPos();
		maximumDistance = buffer.readVarInt();
		density = buffer.readVarInt();
		emissionSpeed = buffer.readVarInt();
		emissionAcceleration = buffer.readVarInt();
		automatic = buffer.readBoolean();
	}

	public SmokeEmitterMenu(int containerId, SmokeEmitterBlockEntity emitter) {
		super(SimurailBrakeWeakenerMenus.SMOKE_EMITTER.get(), containerId);
		pos = emitter.getBlockPos();
		maximumDistance = emitter.getMaximumDistance();
		density = emitter.getDensity();
		emissionSpeed = emitter.getEmissionSpeed();
		emissionAcceleration = emitter.getEmissionAcceleration();
		automatic = emitter.getBlockState().getBlock() instanceof SmokeEmitterBlock block && block.isAutomatic();
	}

	public static void prepare(RegistryFriendlyByteBuf buffer, SmokeEmitterBlockEntity emitter) {
		buffer.writeBlockPos(emitter.getBlockPos());
		buffer.writeVarInt(emitter.getMaximumDistance());
		buffer.writeVarInt(emitter.getDensity());
		buffer.writeVarInt(emitter.getEmissionSpeed());
		buffer.writeVarInt(emitter.getEmissionAcceleration());
		buffer.writeBoolean(emitter.getBlockState().getBlock() instanceof SmokeEmitterBlock block && block.isAutomatic());
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		return ItemStack.EMPTY;
	}

	@Override
	public boolean stillValid(Player player) {
		return true;
	}
}
