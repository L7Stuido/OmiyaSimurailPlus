package com.crystaelix.simurail.addon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * 定向白烟粒子数据包，复用气鸣烟囱贴图。
 * Directional white-puff particle payload using Railways chimney sprites.
 */
public record DirectionalPuffSmokeParticleData(double velocityX, double velocityY, double velocityZ,
		double accelerationX, double accelerationY, double accelerationZ, double maximumDistance) implements ParticleOptions {

	public static final MapCodec<DirectionalPuffSmokeParticleData> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.DOUBLE.fieldOf("velocity_x").forGetter(DirectionalPuffSmokeParticleData::velocityX),
			Codec.DOUBLE.fieldOf("velocity_y").forGetter(DirectionalPuffSmokeParticleData::velocityY),
			Codec.DOUBLE.fieldOf("velocity_z").forGetter(DirectionalPuffSmokeParticleData::velocityZ),
			Codec.DOUBLE.fieldOf("acceleration_x").forGetter(DirectionalPuffSmokeParticleData::accelerationX),
			Codec.DOUBLE.fieldOf("acceleration_y").forGetter(DirectionalPuffSmokeParticleData::accelerationY),
			Codec.DOUBLE.fieldOf("acceleration_z").forGetter(DirectionalPuffSmokeParticleData::accelerationZ),
			Codec.DOUBLE.fieldOf("maximum_distance").forGetter(DirectionalPuffSmokeParticleData::maximumDistance))
			.apply(instance, DirectionalPuffSmokeParticleData::new));

	public static final StreamCodec<RegistryFriendlyByteBuf, DirectionalPuffSmokeParticleData> STREAM_CODEC =
			new StreamCodec<>() {
				@Override
				public DirectionalPuffSmokeParticleData decode(RegistryFriendlyByteBuf buffer) {
					return new DirectionalPuffSmokeParticleData(
							buffer.readDouble(), buffer.readDouble(), buffer.readDouble(),
							buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
				}

				@Override
				public void encode(RegistryFriendlyByteBuf buffer, DirectionalPuffSmokeParticleData data) {
					buffer.writeDouble(data.velocityX());
					buffer.writeDouble(data.velocityY());
					buffer.writeDouble(data.velocityZ());
					buffer.writeDouble(data.accelerationX());
					buffer.writeDouble(data.accelerationY());
					buffer.writeDouble(data.accelerationZ());
					buffer.writeDouble(data.maximumDistance());
				}
			};

	@Override
	public ParticleType<?> getType() {
		return SimurailBrakeWeakenerParticles.DIRECTIONAL_PUFF_SMOKE.get();
	}
}
