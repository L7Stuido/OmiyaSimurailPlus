package com.crystaelix.simurail.addon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * 定向烟雾批次，喷口速度和载体速度分开处理。
 * Nozzle-relative motion and density of one smoke batch.
 */
public record DirectionalPuffSmokeParticleData(double velocityX, double velocityY, double velocityZ,
		double accelerationX, double accelerationY, double accelerationZ, double maximumDistance, int density, int soot)
		implements ParticleOptions {

	// One byte per batch: low nibble is density (1..10), high nibble soot (0 = white steam).
	public static final int MAX_SOOT = 15;

	public DirectionalPuffSmokeParticleData {
		density = Math.clamp(density, 1, SmokeEmitterBlockEntity.MAX_DENSITY);
		soot = Math.clamp(soot, 0, MAX_SOOT);
	}

	public DirectionalPuffSmokeParticleData(double velocityX, double velocityY, double velocityZ,
			double accelerationX, double accelerationY, double accelerationZ, double maximumDistance, int density) {
		this(velocityX, velocityY, velocityZ, accelerationX, accelerationY, accelerationZ, maximumDistance, density, 0);
	}

	public DirectionalPuffSmokeParticleData(double velocityX, double velocityY, double velocityZ,
			double accelerationX, double accelerationY, double accelerationZ, double maximumDistance) {
		this(velocityX, velocityY, velocityZ, accelerationX, accelerationY, accelerationZ, maximumDistance, 1);
	}

	public static final MapCodec<DirectionalPuffSmokeParticleData> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.DOUBLE.fieldOf("velocity_x").forGetter(DirectionalPuffSmokeParticleData::velocityX),
			Codec.DOUBLE.fieldOf("velocity_y").forGetter(DirectionalPuffSmokeParticleData::velocityY),
			Codec.DOUBLE.fieldOf("velocity_z").forGetter(DirectionalPuffSmokeParticleData::velocityZ),
			Codec.DOUBLE.fieldOf("acceleration_x").forGetter(DirectionalPuffSmokeParticleData::accelerationX),
			Codec.DOUBLE.fieldOf("acceleration_y").forGetter(DirectionalPuffSmokeParticleData::accelerationY),
			Codec.DOUBLE.fieldOf("acceleration_z").forGetter(DirectionalPuffSmokeParticleData::accelerationZ),
			Codec.DOUBLE.fieldOf("maximum_distance").forGetter(DirectionalPuffSmokeParticleData::maximumDistance),
			Codec.intRange(1, 10).optionalFieldOf("density", 1).forGetter(DirectionalPuffSmokeParticleData::density),
			Codec.intRange(0, MAX_SOOT).optionalFieldOf("soot", 0).forGetter(DirectionalPuffSmokeParticleData::soot))
			.apply(instance, DirectionalPuffSmokeParticleData::new));

	public static final StreamCodec<RegistryFriendlyByteBuf, DirectionalPuffSmokeParticleData> STREAM_CODEC =
			new StreamCodec<>() {
				@Override
				public DirectionalPuffSmokeParticleData decode(RegistryFriendlyByteBuf buffer) {
					double vx = buffer.readDouble(), vy = buffer.readDouble(), vz = buffer.readDouble();
					double ax = buffer.readDouble(), ay = buffer.readDouble(), az = buffer.readDouble();
					double distance = buffer.readDouble();
					int packed = buffer.readUnsignedByte();
					return new DirectionalPuffSmokeParticleData(vx, vy, vz, ax, ay, az, distance,
							packed & 15, packed >>> 4);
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
					buffer.writeByte(data.density() | (data.soot() << 4));
				}
			};

	@Override
	public ParticleType<?> getType() {
		return SimurailBrakeWeakenerParticles.DIRECTIONAL_PUFF_SMOKE.get();
	}
}
