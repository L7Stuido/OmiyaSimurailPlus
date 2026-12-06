package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.DirectionalPuffSmokeParticleData;
import com.crystaelix.simurail.addon.SimurailBrakeWeakenerParticles;
import com.railwayteam.railways.content.smokestack.particles.puffs.PuffSmokeParticle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/**
 * 客户端定向白烟粒子。
 * Client directional white-puff particle.
 */
public final class DirectionalPuffSmokeParticle extends PuffSmokeParticle {

	private final double directionX;
	private final double directionY;
	private final double directionZ;
	private final double accelerationX;
	private final double accelerationY;
	private final double accelerationZ;
	private final double sourceX;
	private final double sourceY;
	private final double sourceZ;
	private final double maximumDistance;

	private DirectionalPuffSmokeParticle(ClientLevel level, double x, double y, double z,
			DirectionalPuffSmokeParticleData data, SpriteSet sprites) {
		super(level, x, y, z, level.getRandom(), false, data.velocityY());
		sourceX = x;
		sourceY = y;
		sourceZ = z;
		double accelerationLength = Math.sqrt(data.accelerationX() * data.accelerationX()
				+ data.accelerationY() * data.accelerationY() + data.accelerationZ() * data.accelerationZ());
		if (accelerationLength > 1.0E-8D) {
			directionX = data.accelerationX() / accelerationLength;
			directionY = data.accelerationY() / accelerationLength;
			directionZ = data.accelerationZ() / accelerationLength;
		}
		else {
			directionX = 0.0D;
			directionY = 0.0D;
			directionZ = 0.0D;
		}
		accelerationX = data.accelerationX();
		accelerationY = data.accelerationY();
		accelerationZ = data.accelerationZ();
		maximumDistance = Math.max(0.0D, data.maximumDistance());

		setParticleSpeed(data.velocityX(), data.velocityY(), data.velocityZ());
		setLifetime(level.getRandom().nextIntBetweenInclusive(65, 105));
		age = level.getRandom().nextInt(5);
		setSprite(sprites.get(0, 18));
	}

	@Override
	public void tick() {
		super.tick();
		if (removed) {
			return;
		}
		double travelledDistance = (x - sourceX) * directionX + (y - sourceY) * directionY + (z - sourceZ) * directionZ;
		if (travelledDistance >= maximumDistance) {
			remove();
			return;
		}

		xd += accelerationX;
		yd += accelerationY;
		zd += accelerationZ;
	}

	private record Provider(SpriteSet sprites) implements ParticleProvider<DirectionalPuffSmokeParticleData> {
		@Override
		public Particle createParticle(DirectionalPuffSmokeParticleData data, ClientLevel level,
				double x, double y, double z, double velocityX, double velocityY, double velocityZ) {
			return new DirectionalPuffSmokeParticle(level, x, y, z, data, sprites);
		}
	}

	public static void registerParticleProvider(RegisterParticleProvidersEvent event) {
		event.registerSpriteSet(SimurailBrakeWeakenerParticles.DIRECTIONAL_PUFF_SMOKE.get(), Provider::new);
	}
}
