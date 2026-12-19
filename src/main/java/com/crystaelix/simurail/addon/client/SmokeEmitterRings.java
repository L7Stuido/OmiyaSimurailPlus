package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector4f;

@EventBusSubscriber(modid = SimurailBrakeWeakener.MOD_ID, value = Dist.CLIENT)
public final class SmokeEmitterRings {
    private static final int STEPS = 80;
    private static final double ANGLE = 2 * Math.PI / STEPS;
    private static final double RADIUS = .85;
    private record Point(double x, double y) {}
    private record Arc(int axis, Point from, Point to) {
        double distance(double x, double y) {
            double dx = to.x - from.x, dy = to.y - from.y;
            double t = Math.clamp(((x - from.x) * dx + (y - from.y) * dy) / (dx * dx + dy * dy), 0, 1);
            return Math.hypot(x - from.x - t * dx, y - from.y - t * dy);
        }
    }

    private final List<Arc> arcs = new ArrayList<>(STEPS * 3);
    private final Matrix4f[] clip = new Matrix4f[3];
    private Arc grabbed;
    private Matrix4f dragPlane;
    private double startValue, startX, startY, previousAngle, delta;

    @SubscribeEvent
    public static void capture(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL
                || !(Minecraft.getInstance().screen instanceof SmokeEmitterScreen screen)) return;
        var target = screen.target();
        if (target == null) return;
        var transform = screen.draft();
        if (!screen.rotating()) {
            screen.translation.capture(event, screen, target, new Vec3(.5, .5, .5), transform.offset());
            return;
        }

        var camera = event.getCamera().getPosition();
        Vec3 center = Vec3.atCenterOf(target.getBlockPos()).add(transform.offset());
        var origin = new Vector3d(center.x, center.y, center.z);
        var rotation = new Quaterniond();
        if (Sable.HELPER.getContainingClient(target) instanceof ClientSubLevel body) {
            var pose = body.renderPose(event.getPartialTick().getGameTimeDeltaPartialTick(false));
            pose.transformPosition(origin);
            rotation.set(pose.orientation());
        }
        origin.sub(camera.x, camera.y, camera.z);
        var basis = new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix())
                .translate((float) origin.x, (float) origin.y, (float) origin.z).rotate(new Quaternionf(rotation));
        var rings = screen.rings;
        rings.arcs.clear();
        // For Rx * Ry * Rz the Y ring follows X, and the Z ring follows X and Y.
        for (int axis = 0; axis < 3; axis++) {
            rings.clip[axis] = new Matrix4f(basis);
            rings.project(axis, screen.width, screen.height);
            float angle = (float) Math.toRadians(transform.component(3 + axis) / 10.0);
            if (axis == 0) basis.rotateX(angle);
            if (axis == 1) basis.rotateY(angle);
        }
    }

    private void project(int axis, int width, int height) {
        Point previous = null;
        for (int i = 0; i <= STEPS; i++) {
            var p = new Vector4f(0, 0, 0, 1);
            p.setComponent((axis + 1) % 3, (float) (Math.cos(i * ANGLE) * RADIUS));
            p.setComponent((axis + 2) % 3, (float) (Math.sin(i * ANGLE) * RADIUS));
            clip[axis].transform(p);
            Point next = p.w <= .001 || p.z < -p.w ? null :
                    new Point((1 + p.x / p.w) * width / 2, (1 - p.y / p.w) * height / 2);
            if (previous != null && next != null) arcs.add(new Arc(axis, previous, next));
            previous = next;
        }
    }

    private Arc hit(double x, double y) {
        Arc best = null;
        double radius = 7;
        for (Arc arc : arcs) {
            double distance = arc.distance(x, y);
            if (distance < radius) {
                radius = distance;
                best = arc;
            }
        }
        return best;
    }

    void draw(GuiGraphics graphics, double x, double y) {
        Arc selected = grabbed != null ? grabbed : hit(x, y);
        var pose = graphics.pose();
        for (var arc : arcs) {
            double dx = arc.to.x - arc.from.x, dy = arc.to.y - arc.from.y;
            boolean highlight = selected != null && selected.axis == arc.axis;
            pose.pushPose();
            pose.translate(arc.from.x, arc.from.y, 0);
            pose.mulPose(new Quaternionf().rotationZ((float) Math.atan2(dy, dx)));
            graphics.fill(0, -1, (int) Math.ceil(Math.hypot(dx, dy)), highlight ? 2 : 1,
                    highlight ? 0xffffda74 : SeatDragHandles.COLORS[arc.axis]);
            pose.popPose();
        }
    }

    private double angleAt(SmokeEmitterScreen screen, double x, double y) {
        float mx = (float) (2 * x / screen.width - 1), my = (float) (1 - 2 * y / screen.height);
        var near = dragPlane.transformProject(new org.joml.Vector3f(mx, my, -1));
        var ray = dragPlane.transformProject(new org.joml.Vector3f(mx, my, 0)).sub(near).normalize();
        int axis = grabbed.axis;
        if (Math.abs(ray.get(axis)) < .12) return Double.NaN;
        float t = -near.get(axis) / ray.get(axis);
        if (t <= 0) return Double.NaN;
        near.fma(t, ray);
        return Math.atan2(near.get((axis + 2) % 3), near.get((axis + 1) % 3));
    }

    boolean press(SmokeEmitterScreen screen, double x, double y) {
        grabbed = hit(x, y);
        if (grabbed == null) return false;
        dragPlane = new Matrix4f(clip[grabbed.axis]).invert();
        startX = x;
        startY = y;
        startValue = screen.draft().component(grabbed.axis + 3) / 10.0;
        previousAngle = angleAt(screen, x, y);
        delta = 0;
        return true;
    }

    boolean drag(SmokeEmitterScreen screen, double x, double y, boolean fine) {
        if (grabbed == null) return false;
        if (Double.isFinite(previousAngle)) {
            double angle = angleAt(screen, x, y);
            if (!Double.isFinite(angle)) return true;
            double change = angle - previousAngle;
            delta += Math.atan2(Math.sin(change), Math.cos(change));
            previousAngle = angle;
        } else {
            // An edge-on ring projects to a line. Drag along its initial tangent.
            double dx = grabbed.to.x - grabbed.from.x, dy = grabbed.to.y - grabbed.from.y;
            delta = ANGLE * ((x - startX) * dx + (y - startY) * dy) / (dx * dx + dy * dy);
        }
        double degrees = startValue + Math.toDegrees(delta);
        if (Double.isFinite(degrees)) screen.setAngle(grabbed.axis, fine ? degrees : Math.rint(degrees));
        return true;
    }

    boolean release() {
        boolean active = grabbed != null;
        grabbed = null;
        return active;
    }
}
