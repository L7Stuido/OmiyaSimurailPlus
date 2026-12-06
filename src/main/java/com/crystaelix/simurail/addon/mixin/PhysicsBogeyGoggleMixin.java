package com.crystaelix.simurail.addon.mixin;

import java.util.List;

import com.crystaelix.simurail.addon.PhysicsBogeyTelemetry;
import com.crystaelix.simurail.addon.PhysicsBogeyInertia;
import com.crystaelix.simurail.addon.SimurailBrakeWeakenerConfig;
import com.crystaelix.simurail.addon.PhysicsBogeyVerticalSuspension;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 护目镜遥测，并显示附属黏着限幅是否启用。
 * Goggles telemetry, including whether the addon adhesion limiter is on.
 */
@Mixin(targets = "com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity")
public abstract class PhysicsBogeyGoggleMixin implements IHaveGoggleInformation, PhysicsBogeyTelemetry {

	@Unique private volatile double simurail$tractionImpulse;
	@Unique private volatile double simurail$requestedTractionImpulse;
	@Unique private volatile double simurail$brakeImpulse;
	@Unique private volatile double simurail$adhesionLimit;
	@Unique private volatile double simurail$normalLoad;
	@Unique private volatile boolean simurail$sliding;
	@Unique private volatile boolean simurail$wheelSpin;
	@Unique private volatile boolean simurail$wheelLock;
	@Unique private volatile double simurail$wheelSurfaceSpeed;
	@Unique private volatile double simurail$physicalSpeed;
	@Unique private volatile double simurail$axleSampledSpeed;
	@Unique private volatile double simurail$bodyPointSpeed;
	@Unique private volatile double simurail$trackPointSpeed;
	@Unique private volatile boolean simurail$telemetryDirty;

	@Override
	public void simurail$recordKinematicTelemetry(double authoritativeSpeed, double axleSampledSpeed,
			double bodyPointSpeed, double trackPointSpeed) {
		simurail$physicalSpeed = simurail$finiteSigned(authoritativeSpeed);
		simurail$axleSampledSpeed = simurail$finiteSigned(axleSampledSpeed);
		simurail$bodyPointSpeed = simurail$finiteSigned(bodyPointSpeed);
		simurail$trackPointSpeed = simurail$finiteSigned(trackPointSpeed);
		simurail$telemetryDirty = true;
	}

	@Override
	public void simurail$recordAdhesionTelemetry(double requestedTractionImpulse, double tractionImpulse,
			double brakeImpulse, double adhesionLimit, double normalLoad, boolean sliding,
			boolean wheelSpin, boolean wheelLock, double wheelSurfaceSpeed) {
		simurail$requestedTractionImpulse = simurail$finiteNonNegative(requestedTractionImpulse);
		simurail$tractionImpulse = simurail$finiteNonNegative(tractionImpulse);
		simurail$brakeImpulse = simurail$finiteNonNegative(brakeImpulse);
		simurail$adhesionLimit = simurail$finiteNonNegative(adhesionLimit);
		simurail$normalLoad = simurail$finiteNonNegative(normalLoad);
		simurail$sliding = sliding;
		simurail$wheelSpin = wheelSpin;
		simurail$wheelLock = wheelLock;
		simurail$wheelSurfaceSpeed = simurail$finiteNonNegative(wheelSurfaceSpeed);
		simurail$telemetryDirty = true;
	}

	@Inject(method = "tick", at = @At("TAIL"), require = 0)
	private void simurail$syncTelemetry(CallbackInfo callbackInfo) {
		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		Level level = bogey.getLevel();
		if(!simurail$telemetryDirty || level == null || level.isClientSide() || bogey.isRemoved()
				|| !level.hasChunkAt(bogey.getBlockPos())) {
			return;
		}
		long interval = SimurailBrakeWeakenerConfig.TELEMETRY_SYNC_INTERVAL.get();
		if(interval <= 1 || Math.floorMod(level.getGameTime() + bogey.getBlockPos().asLong(), interval) == 0) {
			simurail$telemetryDirty = false;
			try {
				bogey.sendData();
			}
			catch(RuntimeException ignored) {
				// The block entity can be unloaded between the chunk check and packet creation.
				simurail$telemetryDirty = true;
			}
		}
	}

	@Inject(method = "write", at = @At("TAIL"), require = 0)
	private void simurail$writeTelemetry(CompoundTag tag, HolderLookup.Provider registries,
			boolean clientPacket, CallbackInfo callbackInfo) {
		if(clientPacket) {
			tag.putDouble("simurail_physical_speed", simurail$physicalSpeed);
			tag.putDouble("simurail_axle_sampled_speed", simurail$axleSampledSpeed);
			tag.putDouble("simurail_body_point_speed", simurail$bodyPointSpeed);
			tag.putDouble("simurail_track_point_speed", simurail$trackPointSpeed);
			tag.putDouble("simurail_requested_traction_impulse", simurail$requestedTractionImpulse);
			tag.putDouble("simurail_traction_impulse", simurail$tractionImpulse);
			tag.putDouble("simurail_brake_impulse", simurail$brakeImpulse);
			tag.putDouble("simurail_adhesion_limit", simurail$adhesionLimit);
			tag.putDouble("simurail_normal_load", simurail$normalLoad);
			tag.putBoolean("simurail_sliding", simurail$sliding);
			tag.putBoolean("simurail_wheel_spin", simurail$wheelSpin);
			tag.putBoolean("simurail_wheel_lock", simurail$wheelLock);
			tag.putDouble("simurail_wheel_surface_speed", simurail$wheelSurfaceSpeed);
		}
	}

	@Inject(method = "read", at = @At("TAIL"), require = 0)
	private void simurail$readTelemetry(CompoundTag tag, HolderLookup.Provider registries,
			boolean clientPacket, CallbackInfo callbackInfo) {
		if(clientPacket) {
			simurail$physicalSpeed = simurail$finiteSigned(tag.getDouble("simurail_physical_speed"));
			simurail$axleSampledSpeed = simurail$finiteSigned(tag.getDouble("simurail_axle_sampled_speed"));
			simurail$bodyPointSpeed = simurail$finiteSigned(tag.getDouble("simurail_body_point_speed"));
			simurail$trackPointSpeed = simurail$finiteSigned(tag.getDouble("simurail_track_point_speed"));
			simurail$requestedTractionImpulse = simurail$finiteNonNegative(
				tag.getDouble("simurail_requested_traction_impulse"));
			simurail$tractionImpulse = simurail$finiteNonNegative(tag.getDouble("simurail_traction_impulse"));
			simurail$brakeImpulse = simurail$finiteNonNegative(tag.getDouble("simurail_brake_impulse"));
			simurail$adhesionLimit = simurail$finiteNonNegative(tag.getDouble("simurail_adhesion_limit"));
			simurail$normalLoad = simurail$finiteNonNegative(tag.getDouble("simurail_normal_load"));
			simurail$sliding = tag.getBoolean("simurail_sliding");
			simurail$wheelSpin = tag.getBoolean("simurail_wheel_spin");
			simurail$wheelLock = tag.getBoolean("simurail_wheel_lock");
			simurail$wheelSurfaceSpeed = simurail$finiteNonNegative(
				tag.getDouble("simurail_wheel_surface_speed"));
		}
	}

	@Override
	public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		tooltip.add(Component.translatable("simurail_brake_weakener.goggles.title").withStyle(ChatFormatting.GOLD));
		boolean addonAdhesion = SimurailBrakeWeakenerConfig.ADDON_ADHESION_LIMITER_ENABLED.get();
		tooltip.add(Component.translatable(addonAdhesion
						? "simurail_brake_weakener.goggles.adhesion_addon_on"
						: "simurail_brake_weakener.goggles.adhesion_addon_off")
				.withStyle(addonAdhesion ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
		tooltip.add(Component.translatable("simurail_brake_weakener.goggles.speed",
				simurail$format(simurail$physicalSpeed)).withStyle(ChatFormatting.WHITE));
		tooltip.add(Component.translatable("simurail_brake_weakener.goggles.visual_speed",
				simurail$format(bogey.visualSpeed)).withStyle(ChatFormatting.DARK_GRAY));
		if(Double.isFinite(bogey.slipSpeed) && Math.abs(bogey.slipSpeed) > 1E-4) {
			tooltip.add(Component.translatable("simurail_brake_weakener.goggles.slip_speed",
					simurail$format(bogey.slipSpeed)).withStyle(ChatFormatting.RED));
		}
		tooltip.add(Component.translatable("simurail_brake_weakener.goggles.brake",
				simurail$format(bogey.getGroupBrakeStrength()), simurail$format(bogey.getControlStrength())).withStyle(ChatFormatting.WHITE));
		tooltip.add(Component.translatable("simurail_brake_weakener.goggles.force",
				simurail$format(simurail$requestedTractionImpulse), simurail$format(simurail$tractionImpulse),
				simurail$format(simurail$brakeImpulse)).withStyle(ChatFormatting.WHITE));
		if(addonAdhesion) {
			tooltip.add(Component.translatable("simurail_brake_weakener.goggles.adhesion",
					simurail$format(simurail$adhesionLimit), Component.translatable(simurail$sliding
						? "simurail_brake_weakener.goggles.sliding" : "simurail_brake_weakener.goggles.adhering"))
					.withStyle(simurail$sliding ? ChatFormatting.RED : ChatFormatting.GREEN));
			if(simurail$wheelSpin) {
				tooltip.add(Component.translatable("simurail_brake_weakener.goggles.wheel_spin",
						simurail$format(simurail$wheelSurfaceSpeed)).withStyle(ChatFormatting.RED));
			}
			if(simurail$wheelLock) {
				tooltip.add(Component.translatable("simurail_brake_weakener.goggles.wheel_lock",
						simurail$format(simurail$wheelSurfaceSpeed)).withStyle(ChatFormatting.RED));
			}
		}

		if(isPlayerSneaking) {
			tooltip.add(Component.translatable("simurail_brake_weakener.goggles.kinematics",
					simurail$format(simurail$axleSampledSpeed), simurail$format(simurail$bodyPointSpeed),
					simurail$format(simurail$trackPointSpeed)).withStyle(ChatFormatting.GRAY));
			if(bogey instanceof PhysicsBogeyVerticalSuspension suspension) {
				tooltip.add(Component.translatable("simurail_brake_weakener.goggles.suspension",
					suspension.simurail$getVerticalSuspensionStrength()).withStyle(ChatFormatting.GRAY));
			}
			double inertiaMultiplier = SimurailBrakeWeakenerConfig.PIVOT_MASS_MULTIPLIER.get();
			if(bogey instanceof PhysicsBogeyInertia inertia) {
				inertiaMultiplier *= inertia.simurail$getInertiaSize() / 100.0D;
				tooltip.add(Component.translatable("simurail_brake_weakener.goggles.inertia_setting",
					inertia.simurail$getInertiaSize()).withStyle(ChatFormatting.GRAY));
			}
			tooltip.add(Component.translatable("simurail_brake_weakener.goggles.load",
					simurail$format(simurail$normalLoad)).withStyle(ChatFormatting.GRAY));
			if(addonAdhesion) {
				tooltip.add(Component.translatable("simurail_brake_weakener.goggles.coefficients",
						simurail$format(SimurailBrakeWeakenerConfig.RAIL_ADHESION_PEAK.get()),
						simurail$format(SimurailBrakeWeakenerConfig.RAIL_ADHESION_SLIDING.get()),
						simurail$format(SimurailBrakeWeakenerConfig.RAIL_CONDITION_MULTIPLIER.get())).withStyle(ChatFormatting.GRAY));
			}
			tooltip.add(Component.translatable("simurail_brake_weakener.goggles.inertia",
					simurail$format(inertiaMultiplier),
					simurail$format(bogey.getStressMultiplier())).withStyle(ChatFormatting.GRAY));
		}
		return true;
	}

	@Unique
	private static String simurail$format(double value) {
		return String.format(java.util.Locale.ROOT, "%.3f", value);
	}

	@Unique
	private static double simurail$finiteNonNegative(double value) {
		return Double.isFinite(value) && value >= 0 ? value : 0;
	}

	@Unique
	private static double simurail$finiteSigned(double value) {
		return Double.isFinite(value) ? value : 0;
	}
}
