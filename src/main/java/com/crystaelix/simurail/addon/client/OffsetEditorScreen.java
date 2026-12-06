package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.AutomaticCouplerOffset;
import com.crystaelix.simurail.addon.GangwayFrameOffset;
import com.crystaelix.simurail.addon.GangwayFrameOffsetUtil;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockEntity;
import com.simibubi.create.foundation.gui.widget.ScrollInput;
import dev.ryanhcode.sable.Sable;
import java.util.IdentityHashMap;
import java.util.Map;
import net.createmod.catnip.gui.AbstractSimiScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector2d;
import org.joml.Vector3d;
import org.joml.Vector4f;

/** Projects the three block-local axes into the actual world view, including Sable's render pose. */
@EventBusSubscriber(modid = SimurailBrakeWeakener.MOD_ID, value = Dist.CLIENT)
public abstract class OffsetEditorScreen extends AbstractSimiScreen {
    protected final BlockPos pos;
    protected final double[] offset = new double[3];
    protected final ScrollInput[] axes = new ScrollInput[3];
    private static final int[] COLORS = {0xfff65d58, 0xff75da72, 0xff65a5ff};
    private final Map<BlockEntity, Vector3d> previous = new IdentityHashMap<>();
    private final Vector2d[] projected = new Vector2d[4];
    private boolean committed;
    private int dragging = -1;
    private double startX, startY, startValue;
    private final Vector2d dragDirection = new Vector2d();
    private double perspective;
    private final double[] endRatio = new double[3];

    OffsetEditorScreen(Component title, BlockPos pos) { super(title); this.pos = pos.immutable(); }

    protected void change(int axis, double value) {
        offset[axis] = value;
        if (minecraft.level == null) return;
        var be = minecraft.level.getBlockEntity(pos);
        if (be instanceof GangwayFrameBlockEntity frame) {
            for (var related : GangwayFrameOffsetUtil.collect(frame, minecraft.level)) {
                if (related instanceof BlockEntity target && target instanceof GangwayFrameOffset f) {
                    previous.computeIfAbsent(target, key -> new Vector3d(f.simurail$getGangwayOffsetX(),
                            f.simurail$getGangwayOffsetY(), f.simurail$getGangwayOffsetZ()));
                    f.simurail$setGangwayOffset(offset[0], offset[1], offset[2]);
                }
            }
        } else if (be instanceof AutomaticCouplerOffset c) {
            previous.computeIfAbsent(be, key -> new Vector3d(c.simurail$getCouplerOffsetX(),
                    c.simurail$getCouplerOffsetY(), c.simurail$getCouplerOffsetZ()));
            c.simurail$setCouplerOffset(offset[0], offset[1], offset[2]);
        }
    }

    protected Vector3d handleOrigin(BlockEntity be) {
        return new Vector3d(pos.getX()+.5+offset[0],pos.getY()+.5+offset[1],pos.getZ()+.5+offset[2]);
    }
    protected void finish() { committed = true; onClose(); }

    @Override public void removed() {
        if (!committed) previous.forEach((be, v) -> {
            if (be.isRemoved() || be.getLevel() != minecraft.level) return;
            if (be instanceof AutomaticCouplerOffset c) c.simurail$setCouplerOffset(v.x, v.y, v.z);
            if (be instanceof GangwayFrameOffset f) f.simurail$setGangwayOffset(v.x, v.y, v.z);
        });
        previous.clear();
        super.removed();
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float tick) {}
    @Override protected void renderWindowBackground(GuiGraphics g, int x, int y, float tick) { drawAxes(g, x, y); }

    @SubscribeEvent public static void project(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc = Minecraft.getInstance();
        if (!(mc.screen instanceof OffsetEditorScreen screen) || mc.level == null) return;
        var be = mc.level.getBlockEntity(screen.pos);
        if (be == null) { java.util.Arrays.fill(screen.projected, null); return; }
        var owner = Sable.HELPER.getContainingClient(be);
        float tick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var origin = screen.handleOrigin(be);
        var camera = event.getCamera().getPosition();
        var clip = new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
        float originW = 0;
        for (int i = 0; i < 4; i++) {
            var p = new Vector3d(origin);
            if (i != 0) p.setComponent(i-1, p.get(i-1)+1);
            if (owner != null) owner.renderPose(tick).transformPosition(p);
            var v = clip.transform(new Vector4f((float)(p.x-camera.x), (float)(p.y-camera.y), (float)(p.z-camera.z), 1));
            screen.projected[i] = !v.isFinite() || v.w <= .001f || v.z < -v.w ? null :
                    new Vector2d((.5+.5*v.x/v.w)*screen.width, (.5-.5*v.y/v.w)*screen.height);
            if (i == 0) originW = v.w;
            else screen.endRatio[i-1] = v.w / originW;
        }
    }

    private int hit(double x, double y) {
        if (projected[0] == null || x >= guiLeft && x <= guiLeft+windowWidth && y >= guiTop && y <= guiTop+windowHeight) return -1;
        int best = -1;
        double distance = 7;
        for (int i = 0; i < 3; i++) {
            if (projected[i+1] == null) continue;
            var d = projected[i+1].sub(projected[0], new Vector2d());
            if (d.lengthSquared() < 64) continue;
            double t = ((x-projected[0].x)*d.x + (y-projected[0].y)*d.y)/d.lengthSquared();
            if (t < .12 || t > 1.08) continue;
            double gap = Math.hypot(x-projected[0].x-t*d.x,y-projected[0].y-t*d.y);
            if (gap < distance) { best=i; distance=gap; }
        }
        return best;
    }

    private void drawAxes(GuiGraphics g, int x, int y) {
        if (projected[0] == null) return;
        var o = projected[0];
        int active = dragging >= 0 ? dragging : hit(x,y);
        for (int i = 0; i < 3; i++) {
            var p = projected[i+1];
            if (p == null || p.distance(o) < 8) continue;
            int color = active == i ? 0xffffd062 : COLORS[i];
            g.pose().pushPose();
            g.pose().translate(o.x, o.y, 0);
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotation((float)Math.atan2(p.y-o.y, p.x-o.x)));
            int len = (int)p.distance(o);
            g.fill(0,-1,len,1,color);
            for (int n = 0; n < 4; n++) g.fill(len-8+n*2,-4+n,len-6+n*2,4-n,color);
            g.pose().popPose();
            g.drawString(font, "XYZ".substring(i,i+1), (int)p.x+3, (int)p.y-4, color);
        }
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && (dragging = hit(x,y)) >= 0) {
            startX=x; startY=y; startValue=offset[dragging];
            projected[dragging+1].sub(projected[0], dragDirection);
            perspective=endRatio[dragging];
            return true;
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (button != 0 || dragging < 0) return super.mouseDragged(x,y,button,dx,dy);
        double fraction = ((x-startX)*dragDirection.x+(y-startY)*dragDirection.y)/dragDirection.lengthSquared();
        double along = fraction / Math.max(.01, perspective-fraction*(perspective-1));
        int state = (int)Math.round(16*AutomaticCouplerOffset.clamp(startValue+along));
        axes[dragging].setState(state);
        axes[dragging].onChanged();
        return true;
    }
    @Override public boolean mouseReleased(double x, double y, int button) {
        if (button == 0 && dragging >= 0) { dragging=-1; return true; }
        return super.mouseReleased(x,y,button);
    }
}
