package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.SmokeEmitterBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import org.joml.Quaternionf;

public final class SmokeEmitterRenderer implements BlockEntityRenderer<SmokeEmitterBlockEntity> {
    private static final java.lang.reflect.Method GUNWOOD = visibilityCheck();

    private static java.lang.reflect.Method visibilityCheck() {
        try {
            return Class.forName("io.github.stevezhang123.gunwood.client.render.GunwoodRenderVisibility")
                    .getMethod("shouldHideBlockEntity", net.minecraft.world.level.block.entity.BlockEntity.class);
        } catch (ReflectiveOperationException | LinkageError absent) {
            return null;
        }
    }

    static boolean hidden(SmokeEmitterBlockEntity emitter) {
        if (GUNWOOD == null) return false;
        try {
            return (boolean)GUNWOOD.invoke(null, emitter);
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return false;
        }
    }

    @Override
    public void render(SmokeEmitterBlockEntity emitter, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay) {
        if (hidden(emitter)) return;
        var mc = Minecraft.getInstance();
        var transform = mc.screen instanceof SmokeEmitterScreen screen && screen.target() == emitter
                ? screen.draft() : emitter.transform();
        var offset = transform.offset();
        var dispatcher = mc.getBlockRenderer();
        var state = emitter.getBlockState();
        pose.pushPose();
        try {
            pose.translate(.5 + offset.x, .5 + offset.y, .5 + offset.z);
            pose.mulPose(new Quaternionf(transform.rotation()));
            pose.translate(-.5, -.5, -.5);
            dispatcher.getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.solidBlockSheet()),
                    state, dispatcher.getBlockModel(state), 1, 1, 1, light, overlay);
        } finally {
            pose.popPose();
        }
    }

    @Override public int getViewDistance() { return 128; }
}
