package com.crystaelix.simurail.addon.client.bbmodel;

import com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographBlock;
import com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographBlockEntity;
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
    public static boolean custom(BlockState state) {
        return CeePantographSkin.isActive() && state.getBlock() instanceof PantographBlock && !state.getValue(PantographBlock.DOUBLE);
    }
    public static float extension(PantographBlockEntity be, float tick) {
        return Mth.lerp(tick, be.prevExtensionState, be.currentExtensionState);
    }
    public static float extension(MovementContext ctx, float tick) {
        return Mth.lerp(tick, ctx.data.getFloat("PrevExtensionState"), ctx.data.getFloat("CurrentExtensionState"));
    }

    static void stationary(List<TrainModelFrame.Instance> out, BlockEntity be, TrainModelFrame.Key key, Matrix4d world, float tick) {
        if (be instanceof PantographBlockEntity pantograph && custom(be.getBlockState()))
            out.add(CeePantographSkin.instance(key, world, be.getBlockState().getValue(PantographBlock.FACING), extension(pantograph, tick)));
    }

    static void actors(List<TrainModelFrame.Instance> out, ClientLevel level) {
        float tick = AnimationTickHolder.getPartialTicks();
        for (var entity : level.entitiesForRendering()) {
            if (!(entity instanceof AbstractContraptionEntity carrier) || carrier.isRemoved() || carrier.getContraption() == null) continue;
            var assembly = carrier.getContraption();
            Matrix4d root = null;
            for (var actor : assembly.getActors()) {
                var ctx = actor.getRight();
                if (ctx == null || !custom(ctx.state) || assembly.isHiddenInPortal(ctx.localPos)) continue;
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
                out.add(CeePantographSkin.instance(key, new Matrix4d(root).translate(pos.getX(), pos.getY(), pos.getZ()),
                        ctx.state.getValue(PantographBlock.FACING), extension(ctx, tick)));
            }
        }
    }
}
