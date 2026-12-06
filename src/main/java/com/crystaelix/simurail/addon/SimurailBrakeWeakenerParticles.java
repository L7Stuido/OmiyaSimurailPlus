package com.crystaelix.simurail.addon;

import java.util.function.Supplier;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 车轮火花与定向烟雾粒子注册。
 * Wheel-spark and directional smoke particle registration.
 */
public final class SimurailBrakeWeakenerParticles {

	private static final DeferredRegister<ParticleType<?>> PARTICLES =
			DeferredRegister.create(Registries.PARTICLE_TYPE, SimurailBrakeWeakener.MOD_ID);

	/** Railways-style medium smoke with explicit nozzle-direction acceleration. */
	public static final Supplier<ParticleType<DirectionalPuffSmokeParticleData>> DIRECTIONAL_PUFF_SMOKE =
			PARTICLES.register("directional_puff_smoke", () -> new ParticleType<>(false) {
				@Override
				public MapCodec<DirectionalPuffSmokeParticleData> codec() {
					return DirectionalPuffSmokeParticleData.CODEC;
				}

				@Override
				public StreamCodec<? super RegistryFriendlyByteBuf, DirectionalPuffSmokeParticleData> streamCodec() {
					return DirectionalPuffSmokeParticleData.STREAM_CODEC;
				}
			});

	public static void register(IEventBus modEventBus) {
		PARTICLES.register(modEventBus);
	}

	private SimurailBrakeWeakenerParticles() {}
}
