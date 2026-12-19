package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Direction.Axis;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector4f;

@EventBusSubscriber(modid = SimurailBrakeWeakener.MOD_ID, value = Dist.CLIENT)
public final class SeatDragHandles {
    private static final double LENGTH = .65;
    static final int[] COLORS = {0xffed6666, 0xff69df83, 0xff729dff};
    private final Handle[] handles = new Handle[3];
    private int grabbed = -1;
    private double grabOffset;

    // The ratio of clip W at the two endpoints recovers distance along the local
    // axis even when it points into the screen or the sublevel is scaled.
    record Handle(double x, double y, double dx, double dy, double wRatio) {
        double fraction(double mx, double my) {
            return ((mx-x)*dx + (my-y)*dy)/(dx*dx+dy*dy);
        }
        double distance(double mx, double my) {
            double t = Math.clamp(fraction(mx,my), 0, 1);
            return Math.hypot(mx-x-t*dx, my-y-t*dy);
        }
        double parameter(double mx, double my) {
            double t = fraction(mx,my);
            double divisor = (1-t)*wRatio+t;
            return divisor > 1e-6 ? LENGTH*t/divisor : Double.NaN;
        }
    }

    @SubscribeEvent
    public static void capture(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL
                && Minecraft.getInstance().screen instanceof SeatOffsetScreen screen)
            screen.handles.capture(event, screen, screen.seat, new Vec3(.5, .22, .5), screen.draft());
    }

    void capture(RenderLevelStageEvent event, Screen screen, BlockEntity target, Vec3 pivot, Vec3 draft) {
        remember(draft);
        Vec3 local = Vec3.atLowerCornerOf(target.getBlockPos()).add(pivot).add(draft);
        var clip = new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
        var sub = Sable.HELPER.getContainingClient(target);
        var pose = sub instanceof ClientSubLevel body ? body.renderPose(event.getPartialTick().getGameTimeDeltaPartialTick(false)) : null;
        Vector4f[] points = new Vector4f[4];
        for (int i=0; i<4; i++) {
            Vector3d point = new Vector3d(local.x + (i==1 ? LENGTH : 0), local.y + (i==2 ? LENGTH : 0), local.z + (i==3 ? LENGTH : 0));
            if (pose != null) pose.transformPosition(point);
            var camera = event.getCamera().getPosition();
            point.sub(camera.x,camera.y,camera.z);
            points[i] = clip.transform(new Vector4f((float)point.x,(float)point.y,(float)point.z,1));
        }
        Vector4f origin = points[0];
        for (int i=0; i<3; i++) {
            Vector4f end = points[i+1];
            handles[i] = null;
            if (origin.w <= .001f || origin.z < -origin.w || end.w <= .001f || end.z < -end.w) continue;
            double x=(1+origin.x/origin.w)*screen.width/2, y=(1-origin.y/origin.w)*screen.height/2;
            double dx=(1+end.x/end.w)*screen.width/2-x, dy=(1-end.y/end.w)*screen.height/2-y;
            if (Math.hypot(dx,dy)>=8) handles[i]=new Handle(x,y,dx,dy,end.w/origin.w);
        }
    }

    private int pick(double x, double y) {
        int best = -1;
        double radius = 7;
        for (int i=0; i<3; i++) {
            if (handles[i] == null) continue;
            double distance = handles[i].distance(x,y);
            if (distance < radius) { best=i; radius=distance; }
        }
        return best;
    }

    boolean press(double x, double y) {
        grabbed = pick(x,y);
        if (grabbed < 0) return false;
        grabOffset = handles[grabbed].parameter(x,y);
        if (!Double.isFinite(grabOffset)) { grabbed=-1; return false; }
        return true;
    }

    // Each frame is anchored to the draft used when that frame was captured.
    private final double[] frameValues = new double[3];
    void remember(Vec3 draft) {
        for (int i=0; i<3; i++) frameValues[i]=draft.get(Axis.values()[i]);
    }
    interface AxisSetter {
        void set(int axis, double value);
    }

    boolean drag(AxisSetter setter, double x, double y, boolean fine) {
        if (grabbed < 0) return false;
        var h=handles[grabbed];
        if (h != null) {
            double value = frameValues[grabbed] + h.parameter(x,y) - grabOffset;
            if (Double.isFinite(value)) {
                int units=fine ? 64 : 16;
                setter.set(grabbed, Math.round(value*units)/(double)units);
            }
        }
        return true;
    }
    boolean release() {
        boolean active=grabbed >= 0;
        grabbed=-1;
        return active;
    }

    void draw(GuiGraphics g, double mx, double my) {
        int highlight=grabbed>=0 ? grabbed : pick(mx,my);
        for (int i=0; i<3; i++) {
            Handle h=handles[i];
            if (h==null) continue;
            int color=i==highlight ? 0xffffda74 : COLORS[i];
            double length=Math.hypot(h.dx,h.dy);
            var stack=g.pose();
            stack.pushPose();
            stack.translate(h.x,h.y,0);
            stack.mulPose(new Quaternionf().rotationZ((float)Math.atan2(h.dy,h.dx)));
            int end=(int)Math.round(length);
            g.fill(0,-1,end,1,color);
            for (int k=0;k<6;k++) g.fill(end-6+k,-(6-k)/2-1,end-5+k,(6-k)/2+1,color);
            stack.popPose();
            g.drawString(Minecraft.getInstance().font,"XYZ".substring(i,i+1),(int)(h.x+h.dx)+3,(int)(h.y+h.dy)-4,color);
        }
    }
}
