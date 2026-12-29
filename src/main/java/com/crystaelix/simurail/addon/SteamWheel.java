package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.addon.network.SteamWheelPacket;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import foundry.veil.api.network.VeilPacketManager;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/** Signed travel at the bogey pivot. One authoritative sample per game tick, even
 * when the chimney ticks before its driving bogey. Phases are measured in turns. */
public final class SteamWheel {
    public interface Carrier {
        SteamWheel simurail$steamWheel();
    }

    public static final String ROLE = "bbmodel_steam";
    public static final double DRIVER_CIRCUMFERENCE = Math.PI * 31.47138 / 16;
    public static final double SMALL_CIRCUMFERENCE = Math.PI * 15.73570 / 16;
    public record Frame(double turns, double rolling, double travel) {}

    private double turns, rolling, travel;
    private double step, rollStep, previousTravel;
    private long tick = Long.MIN_VALUE;
    private Vec3 previous;
    private int beats;
    private double exhaust;
    private double slip;
    private long lastSnapshot = Long.MIN_VALUE;
    private final Map<UUID, Integer> watching = new HashMap<>();
    private int interval = 1;
    private static long lastFrameNanos;
    private static double clientClock;
    private double arrival;
    private double renderedAt = Double.NaN;
    private Frame displayed;
    private UUID owner;
    private String model = "";

    // One timebase for the train scene, ordinary BER, shadow and lighting passes.
    // The client world clock may jump backwards on a server time correction.
    public static void beginFrame(long nanos, boolean paused, float tickRate) {
        if (!paused && lastFrameNanos != 0) {
            double seconds = Math.clamp((nanos - lastFrameNanos) * 1.0e-9, 0, .25);
            clientClock += seconds * tickRate;
        }
        lastFrameNanos = nanos;
    }

    public static final String DIAMETER = "bbmodel_wheel_diameter";
    public static final String SMALL_DIAMETER = "bbmodel_small_diameter";

    private static double circumference(CompoundTag options, String key, double fallback) {
        double diameter = options == null ? 0 : options.getDouble(key);
        return diameter >= 1 && diameter <= 128 ? Math.PI * diameter / 16 : fallback;
    }

    public long lastSnapshot() { return lastSnapshot; }
    public double slip() { return slip; }

    public static boolean driver(CompoundTag data) {
        return data != null && ("driver".equals(data.getString(ROLE))
                || "c571_forward".equals(FreeBogeyCompat.animationName(data)));
    }

    public static boolean enabled(CompoundTag data) {
        return driver(data) || data != null && ("idler".equals(data.getString(ROLE))
                || "c571_roll".equals(FreeBogeyCompat.animationName(data)));
    }

    private static double snap(double turns) {
        // Accumulating fractions of a revolution can leave the crank just across
        // a beat boundary. Snap round-off before reversing direction at that pin.
        double nearest = Math.rint(turns * 4) / 4;
        return Math.abs(turns - nearest) < 1e-12 ? nearest : turns;
    }

    public static double wrap(double turns) {
        turns = snap(turns);
        return turns - Math.floor(turns);
    }

    public static int crossings(double start, double end) {
        double last = snap(end);
        if (last < start) return (int)(Math.ceil(start * 4) - Math.ceil(last * 4));
        return (int)(Math.floor(last * 4) - Math.floor(start * 4));
    }

    public void advance(double distance, double slip, double u, double strength) {
        advance(null, true, distance, slip, u, strength);
    }

    public void advance(CompoundTag options, boolean driven, double distance, double slip, double u, double strength) {
        double large = circumference(options, DIAMETER, driven ? DRIVER_CIRCUMFERENCE : SMALL_CIRCUMFERENCE);
        double small = driven ? circumference(options, SMALL_DIAMETER, SMALL_CIRCUMFERENCE) : large;
        this.slip = driven && Double.isFinite(slip) ? Math.clamp(slip, -128, 128) : 0;
        step = (distance + this.slip / 20) / large;
        rollStep = distance / small;
        previousTravel = travel;
        travel = Math.clamp(u, -1, 1);
        exhaust = Math.clamp(strength, 0, 1);
        beats = exhaust > 0 ? crossings(turns, turns + step) : 0;
        turns = wrap(turns + step);
        rolling = wrap(rolling + rollStep);
    }

    public int beats() { return beats; }
    public double exhaust() { return exhaust; }

    public Frame sample(double partial) {
        double a = Math.clamp(partial, 0, 1);
        return new Frame(wrap(turns - (1 - a) * step), wrap(rolling - (1 - a) * rollStep),
                previousTravel + (travel - previousTravel) * a);
    }

    public void update(PhysicsBogeyBlockEntity bogey) {
        if (!(bogey.getLevel() instanceof ServerLevel level) || tick == level.getGameTime()
                || !(Sable.HELPER.getContaining(bogey) instanceof ServerSubLevel body) || body.isRemoved()) return;
        var pose = body.logicalPose();
        var pos = bogey.getBlockPos();
        Vec3 current = pose.transformPosition(pos.getCenter());
        var forward = new Vector3d(0, 0, -1);
        pose.transformNormal(forward);
        double distance = 0;
        if (previous != null && tick + 1 == level.getGameTime() && previous.distanceToSqr(current) < 64) {
            Vec3 delta = current.subtract(previous);
            distance = delta.x * forward.x + delta.y * forward.y + delta.z * forward.z;
            if (Math.abs(distance) < 1e-6) distance = 0;
        }
        previous = current;
        tick = level.getGameTime();
        var options = bogey.getOptions().type.extra();
        boolean driven = driver(options);
        String id = options.getString(FreeBogeyCompat.MODEL_ID);
        if (id.length() > 256) return;
        if (!body.getUniqueId().equals(owner) || !model.equals(id)) {
            watching.clear();
            owner = body.getUniqueId();
            model = id;
            distance = 0;
        }
        boolean moving = step != 0 || rollStep != 0;
        double oldExhaust = exhaust;
        double oldSlip = slip;
        double oldStep = step;
        double oldRollStep = rollStep;
        advance(options, driven, distance, driven ? Input.read(level, pos, "STEAM_SLIP_MPS") : 0,
                driven ? Input.read(level, pos, "STEAM_TRAVEL") : 0,
                driven ? Input.read(level, pos, "STEAM_EXHAUST") : 0);
        var tracking = body.getTrackingPlayers();
        watching.keySet().retainAll(tracking);
        // A distant viewer must learn about an abrupt change before extrapolating
        // another four or ten ticks at the old speed.
        boolean changed = previousTravel != travel || oldSlip != 0 && slip == 0
                || (oldExhaust > 0) != (exhaust > 0)
                || moving && step == 0 && rollStep == 0
                || speedChanged(oldStep, step) || speedChanged(oldRollStep, rollStep);
        for (UUID viewer : tracking) {
            var player = level.getServer().getPlayerList().getPlayer(viewer);
            if (player == null || player.level() != level) continue;
            int interval = interval(player.distanceToSqr(current));
            Integer prior = watching.put(viewer, interval);
            if (prior == null || prior != interval || changed || tick % 20 == 0
                    || (moving || step != 0 || rollStep != 0) && tick % interval == 0) {
                VeilPacketManager.player(player).sendPacket(new SteamWheelPacket(pos, owner, model, tick,
                        (float)turns, (float)rolling, (float)step, (float)rollStep, (float)travel, (float)slip, interval,
                        (float)exhaust));
            }
        }
    }

    private static boolean speedChanged(double previous, double current) {
        return Math.abs(current - previous) > Math.max(1e-6, .25 * Math.abs(previous));
    }

    public static int interval(double distanceSquared) {
        if (distanceSquared <= 48 * 48) return 1;
        return distanceSquared <= 96 * 96 ? 4 : 10;
    }

    public boolean receive(SteamWheelPacket packet, UUID currentOwner, String currentModel, long time) {
        if (!packet.owner().equals(currentOwner) || !packet.model().equals(currentModel) || !packet.valid()) return false;
        boolean same = currentOwner.equals(owner) && currentModel.equals(model);
        if (same && packet.serverTick() <= lastSnapshot) return false;
        if (!same || packet.serverTick() - lastSnapshot > 20) displayed = null;
        previousTravel = same && lastSnapshot != Long.MIN_VALUE ? travel : packet.travel();
        owner = currentOwner;
        model = currentModel;
        lastSnapshot = packet.serverTick();
        turns = packet.turns();
        rolling = packet.rolling();
        step = packet.step();
        rollStep = packet.rollStep();
        travel = packet.travel();
        slip = packet.slip();
        exhaust = packet.exhaust();
        interval = packet.interval();
        arrival = clientClock;
        tick = time;
        return true;
    }

    public Frame render(long time, float partial) {
        if (lastSnapshot == Long.MIN_VALUE) return sample(1);
        if (lastFrameNanos == 0) {
            double dt = Math.clamp(time - tick - 1 + (double)partial, -1, interval - 1);
            return new Frame(wrap(turns + step * dt), wrap(rolling + rollStep * dt), travel);
        }
        if (displayed != null && renderedAt == clientClock) return displayed;
        double age = clientClock - arrival;
        double dt = clientClock - renderedAt;
        renderedAt = clientClock;
        if (displayed == null || dt > interval + 3) {
            displayed = sample(1);
        } else if (age <= interval + 2) {
            double u = displayed.travel + (travel - displayed.travel) * Math.min(1, dt);
            if (Math.abs(travel - u) < 1e-5) u = travel;
            displayed = new Frame(interpolate(displayed.turns, turns, step, dt, age),
                    interpolate(displayed.rolling, rolling, rollStep, dt, age), u);
        }
        return displayed;
    }

    // Run continuously at the signed axle speed. Spread packet jitter across
    // frames and bound the correction so it cannot drive a moving wheel backwards.
    private double interpolate(double start, double end, double speed, double dt, double age) {
        double remaining = Math.IEEEremainder(end - start, 1);
        if (speed == 0) {
            // Settle the last fraction of a turn over the final tick.
            if (age >= 1 || Math.abs(remaining) < 1e-7) return end;
            return wrap(start + remaining * dt / (1 - age + dt));
        }
        // Leave half a tick in reserve for jitter at the end of a braking run.
        double predicted = start + dt * speed;
        double error = Math.IEEEremainder(end + (age - 1.5) * speed - predicted, 1);
        double limit = .35 * Math.abs(speed) * dt;
        double delta = speed * dt + Math.clamp(error * Math.min(1, dt / 4), -limit, limit);
        // At close range the next sample is only a tick away. Ease into the
        // confirmed position instead of overshooting it if a packet runs late.
        if (interval == 1 && Math.abs(speed) < .25 && remaining * speed > 0) {
            delta = Math.copySign(Math.min(Math.abs(delta), .8 * Math.abs(remaining)), speed);
        }
        return wrap(start + delta);
    }

    public Frame mounted(PhysicsBogeyBlockEntity bogey, float partial) {
        var frame = render(bogey.getLevel().getGameTime(), partial);
        var data = bogey.getOptions().type.extra();
        return orient(frame, bogey.getFacing().getAxisDirection().getStep(),
                data.getInt(FreeBogeyCompat.MODEL_RY), data.getInt(FreeBogeyCompat.MODEL_RZ),
                FreeBogeyCompat.animationInverted(data));
    }

    private static boolean reversed(int facing, int yaw, int roll, boolean invert) {
        double axis = facing * Math.cos(Math.toRadians(yaw)) * Math.cos(Math.toRadians(roll));
        return (axis < 0) ^ invert;
    }

    public static Frame orient(Frame frame, int facing, int yaw, int roll, boolean invert) {
        return reversed(facing, yaw, roll, invert)
                ? new Frame(wrap(-frame.turns), wrap(-frame.rolling), frame.travel) : frame;
    }

    private boolean currentSnapshot(UUID body, CompoundTag data) {
        // Stationary drivers only send a heartbeat once per second.
        int expiry = step == 0 ? 22 : interval + 2;
        return lastSnapshot != Long.MIN_VALUE && body.equals(owner)
                && model.equals(data.getString(FreeBogeyCompat.MODEL_ID)) && clientClock - arrival <= expiry;
    }

    float[] runningSample(UUID body, CompoundTag data) {
        if (!currentSnapshot(body, data)) return null;
        double length = circumference(data, DIAMETER, driver(data) ? DRIVER_CIRCUMFERENCE : SMALL_CIRCUMFERENCE);
        return RunningAudioAccess.values(step * 20 * length, length / Math.PI, slip);
    }

    float[] audioSample(UUID body, CompoundTag data, int facing, long time) {
        if (!currentSnapshot(body, data)) return null;

        boolean reverse = reversed(facing, data.getInt(FreeBogeyCompat.MODEL_RY),
                data.getInt(FreeBogeyCompat.MODEL_RZ), FreeBogeyCompat.animationInverted(data));
        double angle = render(time, 1).turns();
        float phase = (float)wrap(reverse ? -angle : angle);
        return new float[]{phase == 1 ? 0 : phase, (float)exhaust, (float)(reverse ? -step : step)};
    }

    public void save(CompoundTag tag) {
        tag.putDouble("OmiyaDriverPhase", turns);
        tag.putDouble("OmiyaRollingPhase", rolling);
        tag.putDouble("OmiyaTravel", travel);
    }

    public void load(CompoundTag tag) {
        turns = wrap(tag.getDouble("OmiyaDriverPhase"));
        rolling = wrap(tag.getDouble("OmiyaRollingPhase"));
        previousTravel = travel = Math.clamp(tag.getDouble("OmiyaTravel"), -1, 1);
    }

    private static final class Input {
        private static final Method SAMPLE = find();
        private static Method find() {
            try {
                return Class.forName("com.shanhaii.omiyadashpanels.api.SteamAccess")
                        .getMethod("sample", Level.class, BlockPos.class, String.class);
            } catch (ReflectiveOperationException | LinkageError unavailable) {
                return null;
            }
        }
        static double read(Level level, BlockPos pos, String channel) {
            if (SAMPLE == null) return 0;
            try {
                double value = (double)SAMPLE.invoke(null, level, pos, channel);
                return Double.isFinite(value) ? value : 0;
            } catch (ReflectiveOperationException | LinkageError unavailable) {
                return 0;
            }
        }
    }
}
