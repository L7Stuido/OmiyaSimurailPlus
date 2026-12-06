package com.crystaelix.simurail.addon;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 服务端配置：惯性、附属黏着/悬挂开关。
 * Server config for inertia and addon adhesion/suspension toggles.
 */
public final class SimurailBrakeWeakenerConfig {

	private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

	public static final ModConfigSpec.DoubleValue PIVOT_MASS_MULTIPLIER = BUILDER
			.comment("Multiplies each Simurail Physics Bogey pivot mass. Higher values increase train inertia,"
					+ " including unpowered coasting distance. Requires recreating the train physics after a change.")
			.defineInRange("pivotMassMultiplier", 4.0D, 1.0D, 64.0D);

	public static final ModConfigSpec.BooleanValue ADDON_ADHESION_LIMITER_ENABLED = BUILDER
			.comment("When true, this addon also clamps traction/brake to its own peak/sliding coefficients."
					+ " Simurail 0908 already has adhesion and slip, so the default is false to avoid stacking.")
			.define("addonAdhesionLimiterEnabled", false);

	public static final ModConfigSpec.BooleanValue ADDON_SUSPENSION_OVERRIDE_ENABLED = BUILDER
			.comment("When true, the per-bogey Vertical suspension slider overrides Simurail's LINEAR_Y spring."
					+ " Disable to keep 0908's built-in vertical/lateral/roll motors unchanged.")
			.define("addonSuspensionOverrideEnabled", true);

	public static final ModConfigSpec.DoubleValue RAIL_ADHESION_PEAK = BUILDER
			.comment("Peak steel wheel to rail adhesion coefficient on a clean, dry rail.")
			.defineInRange("railAdhesionPeak", 0.25D, 0.01D, 1.0D);

	public static final ModConfigSpec.DoubleValue RAIL_ADHESION_SLIDING = BUILDER
			.comment("Sliding adhesion coefficient after the requested force exceeds the peak coefficient.")
			.defineInRange("railAdhesionSliding", 0.18D, 0.01D, 1.0D);

	public static final ModConfigSpec.DoubleValue RAIL_CONDITION_MULTIPLIER = BUILDER
			.comment("Multiplies both rail adhesion coefficients. Use about 0.5 for wet rails and 0.25 for severe contamination.")
			.defineInRange("railConditionMultiplier", 1.0D, 0.05D, 2.0D);

	public static final ModConfigSpec.DoubleValue ROLLING_RESISTANCE = BUILDER
			.comment("Rolling resistance coefficient for steel wheels on rail. Set to 0 to disable.")
			.defineInRange("rollingResistanceCoefficient", 0.0015D, 0.0D, 0.05D);

	public static final ModConfigSpec.DoubleValue AERODYNAMIC_DRAG = BUILDER
			.comment("Approximate aerodynamic drag coefficient in Simurail force units. Set to 0 to disable.")
			.defineInRange("aerodynamicDragCoefficient", 0.0005D, 0.0D, 0.1D);

	public static final ModConfigSpec.DoubleValue LOW_SPEED_RESISTANCE_FADE_SPEED = BUILDER
			.comment("Speed below which rolling resistance fades linearly to zero, preventing a fixed impulse from reversing a creeping train.")
			.defineInRange("lowSpeedResistanceFadeSpeed", 1.0D, 0.005D, 1.0D);

	public static final ModConfigSpec.DoubleValue LOW_SPEED_BRAKE_FADE_SPEED = BUILDER
			.comment("Speed below which braking impulse is limited by the available per-tick stopping distance. This prevents a server tick from snapping a creeping train to a full stop.")
			.defineInRange("lowSpeedBrakeFadeSpeed", 1.0D, 0.05D, 3.0D);

	public static final ModConfigSpec.DoubleValue LOW_SPEED_BRAKE_STOP_FACTOR = BUILDER
			.comment("Maximum fraction of the current speed that low-speed braking may remove in one physics step. Lower values make the final crawl softer.")
			.defineInRange("lowSpeedBrakeStopFactor", 0.85D, 0.1D, 1.0D);

	public static final ModConfigSpec.BooleanValue WHEEL_SPIN_ENABLED = BUILDER
			.comment("Shows driven wheel spin when requested traction exceeds available peak adhesion.")
			.define("wheelSpinEnabled", true);

	public static final ModConfigSpec.DoubleValue WHEEL_SPIN_ACTIVATION_RATIO = BUILDER
			.comment("Requested traction divided by peak adhesion required to begin wheel spin.")
			.defineInRange("wheelSpinActivationRatio", 1.05D, 1.0D, 4.0D);

	public static final ModConfigSpec.DoubleValue WHEEL_SPIN_FULL_RATIO = BUILDER
			.comment("Requested traction divided by peak adhesion at which wheel spin reaches its maximum visual speed.")
			.defineInRange("wheelSpinFullRatio", 1.75D, 1.01D, 16.0D);

	public static final ModConfigSpec.DoubleValue WHEEL_SPIN_MAX_SPEED_MULTIPLIER = BUILDER
			.comment("Maximum wheel surface speed relative to vehicle speed while spinning.")
			.defineInRange("wheelSpinMaxSpeedMultiplier", 3.0D, 1.0D, 10.0D);

	public static final ModConfigSpec.DoubleValue WHEEL_SPIN_MIN_SURFACE_SPEED = BUILDER
			.comment("Minimum visible wheel surface speed during a standing-start wheel spin.")
			.defineInRange("wheelSpinMinSurfaceSpeed", 0.15D, 0.0D, 5.0D);

	public static final ModConfigSpec.BooleanValue WHEEL_LOCK_ENABLED = BUILDER
			.comment("Shows a braking wheel lock only after brake demand exceeds peak adhesion while the train is moving.")
			.define("wheelLockEnabled", true);

	public static final ModConfigSpec.DoubleValue WHEEL_LOCK_ACTIVATION_RATIO = BUILDER
			.comment("Requested brake divided by peak adhesion required to begin wheel lock.")
			.defineInRange("wheelLockActivationRatio", 1.10D, 1.0D, 4.0D);

	public static final ModConfigSpec.DoubleValue WHEEL_LOCK_FULL_RATIO = BUILDER
			.comment("Requested brake divided by peak adhesion at which a locked wheel reaches its minimum rotational speed.")
			.defineInRange("wheelLockFullRatio", 2.00D, 1.01D, 16.0D);

	public static final ModConfigSpec.DoubleValue WHEEL_LOCK_MIN_SPEED = BUILDER
			.comment("Minimum train speed in m/s at which a brake-induced wheel lock can become visible.")
			.defineInRange("wheelLockMinSpeed", 0.40D, 0.05D, 20.0D);

	public static final ModConfigSpec.DoubleValue WHEEL_LOCK_MIN_SPEED_MULTIPLIER = BUILDER
			.comment("Lowest wheel rotational speed relative to train speed while fully locked. Zero is a complete visual lock.")
			.defineInRange("wheelLockMinSpeedMultiplier", 0.03D, 0.0D, 0.5D);

	public static final ModConfigSpec.IntValue TELEMETRY_SYNC_INTERVAL = BUILDER
			.comment("Server ticks between Engineer's Goggles telemetry updates. Lower values are more responsive but use more network bandwidth.")
			.defineInRange("telemetrySyncInterval", 4, 1, 20);

	public static final ModConfigSpec SPEC = BUILDER.build();

	private SimurailBrakeWeakenerConfig() {}
}
