package com.crystaelix.simurail.addon.client.bbmodel;

import com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographBlock;
import com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographBlockEntity;
import com.crystaelix.simurail.addon.PantographAppearance;
import com.crystaelix.simurail.addon.PantographModelTransform;
import com.crystaelix.simurail.addon.compat.PantographEditorCompat;
import com.shanhaii.omiyadashpanels.pantograph.PantographOffsets;
import com.shanhaii.omiyadashpanels.pantograph.client.PantographPositionScreen;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.behaviour.MovementContext;
import dev.ryanhcode.sable.Sable;
import java.util.List;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4d;
import org.joml.Vector3d;

/** Linked only when ElectroEnergetics is installed. */
public final class PantographScene {
    private PantographScene() {}
    static boolean isPantograph(BlockEntity be) { return be instanceof PantographBlockEntity; }
    public static boolean selected(BlockState state) {
        return state.hasProperty(PantographAppearance.CUSTOM) && state.getValue(PantographAppearance.CUSTOM)
                && !state.getValue(PantographBlock.DOUBLE);
    }
    public static CeePantographSkin skin(PantographBlockEntity be) {
        return selected(be.getBlockState()) && be instanceof PantographAppearance appearance
                ? CeePantographSkin.resolve(appearance.simurail$modelId()) : null;
    }
    public static CeePantographSkin skin(MovementContext ctx) {
        return selected(ctx.state) ? CeePantographSkin.resolve(PantographAppearance.read(ctx.blockEntityData)) : null;
    }
    public static PantographModelTransform transform(PantographBlockEntity be) {
        return ((PantographAppearance) be).simurail$modelTransform();
    }

    public static PantographModelTransform transform(MovementContext ctx) {
        return PantographModelTransform.read(ctx.blockEntityData);
    }

    public static Vec3 offset(PantographBlockEntity be) {
        return PantographEditorCompat.AVAILABLE ? PantographPositionScreen.preview(be) : Vec3.ZERO;
    }

    public static Vec3 offset(MovementContext ctx) {
        if (!PantographEditorCompat.AVAILABLE || ctx.blockEntityData == null) return Vec3.ZERO;
        return PantographOffsets.fromFrame(PantographOffsets.read(ctx.blockEntityData), ctx.state.getValue(PantographBlock.FACING));
    }

    public static float extension(PantographBlockEntity be, float tick) {
        return Mth.lerp(tick, be.prevExtensionState, be.currentExtensionState);
    }
    public static float extension(MovementContext ctx, float tick) {
        return Mth.lerp(tick, ctx.data.getFloat("PrevExtensionState"), ctx.data.getFloat("CurrentExtensionState"));
    }

    static void stationary(List<TrainModelFrame.Instance> out, BlockEntity be, TrainModelFrame.Key key, Matrix4d world, float tick) {
        if (!(be instanceof PantographBlockEntity pantograph)) return;
        var skin = skin(pantograph);
        if (skin != null) {
            var offset = offset(pantograph);
            var instance = skin.instance(key, world.translate(offset.x, offset.y, offset.z),
                    be.getBlockState().getValue(PantographBlock.FACING), extension(pantograph, tick), transform(pantograph));
            if (instance != null) out.add(instance);
        }
    }

    static void actors(List<TrainModelFrame.Instance> out, ClientLevel level) {
        float tick = AnimationTickHolder.getPartialTicks();
        for (var entity : level.entitiesForRendering()) {
            if (!(entity instanceof AbstractContraptionEntity carrier) || carrier.isRemoved() || carrier.getContraption() == null) continue;
            var assembly = carrier.getContraption();
            Matrix4d root = null;
            for (var actor : assembly.getActors()) {
                var ctx = actor.getRight();
                if (ctx == null || !selected(ctx.state) || assembly.isHiddenInPortal(ctx.localPos)) continue;
                var skin = skin(ctx);
                if (skin == null) continue;
                if (root == null) {
                    var origin = new Vector3d(Mth.lerp(tick, carrier.xOld, carrier.getX()),
                            Mth.lerp(tick, carrier.yOld, carrier.getY()), Mth.lerp(tick, carrier.zOld, carrier.getZ()));
                    var mount = new PoseStack();
                    carrier.applyLocalTransforms(mount, tick);
                    root = TrainModelScene.worldAt(Sable.HELPER.getContainingClient(carrier), origin, tick)
                            .mul(new Matrix4d(mount.last().pose()));
                }
                var pos = ctx.localPos;
                var key = new TrainModelFrame.Key(level.dimension().location(), carrier.getUUID(), pos);
                var offset = offset(ctx);
                var instance = skin.instance(key, new Matrix4d(root).translate(pos.getX() + offset.x, pos.getY() + offset.y, pos.getZ() + offset.z),
                        ctx.state.getValue(PantographBlock.FACING), extension(ctx, tick), transform(ctx));
                if (instance != null) out.add(instance);
            }
        }
    }
}
