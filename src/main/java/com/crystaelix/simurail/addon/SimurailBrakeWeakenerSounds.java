package com.crystaelix.simurail.addon;

import java.util.function.Supplier;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 过轨撞击声。
 * Rail-joint click sounds.
 */
public final class SimurailBrakeWeakenerSounds {

	private static final DeferredRegister<SoundEvent> SOUNDS =
			DeferredRegister.create(Registries.SOUND_EVENT, SimurailBrakeWeakener.MOD_ID);

	public static final Supplier<SoundEvent> RAIL_JOINT = sound("block.physics_bogey.rail_joint");

	private SimurailBrakeWeakenerSounds() {}

	public static void register(IEventBus modEventBus) {
		SOUNDS.register(modEventBus);
	}

	private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
		return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(SimurailBrakeWeakener.id(name)));
	}
}
