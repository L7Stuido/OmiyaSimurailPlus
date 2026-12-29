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

	private final SmokeEmitterBlockEntity source;
	public final BlockPos pos;
	public final SmokeEmitterTransform initialTransform;
	public final int maximumDistance;
	public final int density;
	public final int emissionSpeed;
	public final int emissionAcceleration;
	public final boolean automatic;
	public final boolean fourBeat;
	public final boolean diesel;

	public SmokeEmitterMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
		super(SimurailBrakeWeakenerMenus.SMOKE_EMITTER.get(), containerId);
		source = null;
		pos = buffer.readBlockPos();
		initialTransform = new SmokeEmitterTransform(buffer.readShort(), buffer.readShort(), buffer.readShort(),
				buffer.readShort(), buffer.readShort(), buffer.readShort());
		maximumDistance = buffer.readVarInt();
		density = buffer.readVarInt();
		emissionSpeed = buffer.readVarInt();
		emissionAcceleration = buffer.readVarInt();
		automatic = buffer.readBoolean();
		fourBeat = buffer.readBoolean();
		diesel = buffer.readBoolean();
	}

	public SmokeEmitterMenu(int containerId, SmokeEmitterBlockEntity emitter) {
		super(SimurailBrakeWeakenerMenus.SMOKE_EMITTER.get(), containerId);
		source = emitter;
		pos = emitter.getBlockPos();
		initialTransform = emitter.transform();
		maximumDistance = emitter.getMaximumDistance();
		density = emitter.getDensity();
		emissionSpeed = emitter.getEmissionSpeed();
		emissionAcceleration = emitter.getEmissionAcceleration();
		fourBeat = emitter.fourBeat();
		diesel = emitter.diesel();
		automatic = emitter.getBlockState().getBlock() instanceof SmokeEmitterBlock block && block.isAutomatic();
	}

	public static void prepare(RegistryFriendlyByteBuf buffer, SmokeEmitterBlockEntity emitter) {
		buffer.writeBlockPos(emitter.getBlockPos());
		for (int i = 0; i < SmokeEmitterTransform.COMPONENTS; i++) buffer.writeShort(emitter.transform().component(i));
		buffer.writeVarInt(emitter.getMaximumDistance());
		buffer.writeVarInt(emitter.getDensity());
		buffer.writeVarInt(emitter.getEmissionSpeed());
		buffer.writeVarInt(emitter.getEmissionAcceleration());
		buffer.writeBoolean(emitter.getBlockState().getBlock() instanceof SmokeEmitterBlock block && block.isAutomatic());
		buffer.writeBoolean(emitter.fourBeat());
		buffer.writeBoolean(emitter.diesel());
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		return ItemStack.EMPTY;
	}

	@Override
	public boolean stillValid(Player player) {
		if (player.level().isClientSide()) return true;
		return source != null && !source.isRemoved() && player.isAlive() && !player.isSpectator()
				&& player.level() == source.getLevel() && player.level().hasChunkAt(pos)
				&& player.level().getBlockEntity(pos) == source;
	}

	public SmokeEmitterBlockEntity editableSource(Player player) {
		return player.mayBuild() && player.level().mayInteract(player, pos) && stillValid(player) ? source : null;
	}
}
