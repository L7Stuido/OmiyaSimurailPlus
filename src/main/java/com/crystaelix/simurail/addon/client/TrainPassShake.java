package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class TrainPassShake {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    public static final ModConfigSpec.IntValue STRENGTH = BUILDER.defineInRange("trainPassShakePercent", 100, 0, 200);
    public static final ModConfigSpec CONFIG = BUILDER.build();
    private static final double RANGE = 24;
    private static ClientLevel level;
    private static double previous, current;

    private TrainPassShake() {}

    public static OptionInstance<Integer> option() {
        return new OptionInstance<>("simurail_brake_weakener.options.train_shake", OptionInstance.noTooltip(),
                (caption, percent) -> Component.translatable("options.generic_value", caption, percent + "%"),
                new OptionInstance.IntRange(0, 200), STRENGTH.get(), value -> {
                    STRENGTH.set(value);
                    CONFIG.save();
                });
    }

    private static boolean eligible(Minecraft mc) {
        var player = mc.player;
        return player != null && mc.getCameraEntity() == player && player.onGround() && !player.isPassenger()
                && !player.isSpectator() && !player.getAbilities().flying && !player.isInWaterOrBubble()
                && !(mc.screen instanceof OffsetEditorScreen) && Sable.HELPER.getTrackingOrVehicleSubLevel(player) == null;
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        if (mc.level != level || !eligible(mc) || STRENGTH.get() == 0) {
            previous = current = 0;
            level = mc.level;
            return;
        }
        Vec3 eye = mc.player.getEyePosition();
        var nearby = new BoundingBox3d(eye.x-RANGE, eye.y-RANGE, eye.z-RANGE, eye.x+RANGE, eye.y+RANGE, eye.z+RANGE);
        double strongest = 0;
        for (var body : Sable.HELPER.getAllIntersecting(level, nearby)) {
            if (!body.isRemoved() && hasBogey(body)) strongest = Math.max(strongest, amplitude(body, eye));
        }
        previous = current;
        current = Mth.lerp(strongest > current ? .45 : .23, current, strongest);
        if (current < .0001) current = 0;
    }

    private static boolean hasBogey(SubLevel body) {
        for (var actor : body.getPlot().getBlockEntityActors()) {
            if (actor instanceof PhysicsBogeyBlockEntity bogey && !bogey.isRemoved()) return true;
        }
        return false;
    }

    private static double amplitude(SubLevel body, Vec3 eye) {
        var pose = body.logicalPose();
        var p = pose.transformPositionInverse(eye);
        var b = body.getPlot().getBoundingBox();
        var scale = pose.scale();
        double dx = (p.x - Mth.clamp(p.x, b.minX(), b.maxX()+1.)) * scale.x();
        double dy = (p.y - Mth.clamp(p.y, b.minY(), b.maxY()+1.)) * scale.y();
        double dz = (p.z - Mth.clamp(p.z, b.minZ(), b.maxZ()+1.)) * scale.z();
        double proximity = Math.max(0, 1 - Math.sqrt(dx*dx+dy*dy+dz*dz) / RANGE);
        // Tick-to-tick translation of the same local point excludes angular velocity at the car ends.
        var speed = Sable.HELPER.getVelocity(level, body, pose.rotationPoint(), new org.joml.Vector3d());
        double kmh = 3.6 * Math.hypot(speed.x, speed.z);
        return Double.isFinite(kmh) ? proximity * proximity * Mth.clamp((kmh-1)/119, 0, 1) : 0;
    }

    public static void angles(ViewportEvent.ComputeCameraAngles event) {
        var mc = Minecraft.getInstance();
        if ((previous == 0 && current == 0) || !eligible(mc) || mc.level != level) return;
        double partial = event.getPartialTick();
        double gain = Mth.lerp(partial, previous, current) * STRENGTH.get() / 100.;
        double t = (mc.player.tickCount + partial) / 20.;
        event.setRoll(event.getRoll() + (float)(gain * (1.5*Math.sin(22*t) + .5*Math.sin(35*t))));
        event.setPitch(event.getPitch() + (float)(gain * (.65*Math.sin(28*t) + .25*Math.sin(41*t))));
    }
}
