package com.crystaelix.simurail.addon.client.bbmodel;

import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.util.function.Consumer;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/** Persistent cutout geometry drawn in the caller's BER coordinate system. */
public final class BogeyVertexBuffer implements AutoCloseable {
	private static ShaderInstance shader;
	private final VertexBuffer vertices;
	private final RenderType material;

	private BogeyVertexBuffer(VertexBuffer vertices, ResourceLocation texture) {
		this.vertices = vertices;
		this.material = RenderType.entityCutoutNoCull(texture);
	}

	public static void registerShader(RegisterShadersEvent event) {
		var id = ResourceLocation.fromNamespaceAndPath(SimurailBrakeWeakener.MOD_ID, "bogey_cutout");
		shader = null;
		try {
			event.registerShader(new ShaderInstance(event.getResourceProvider(), id, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL),
					loaded -> shader = loaded);
		} catch(IOException e) {
			com.mojang.logging.LogUtils.getLogger().warn("Could not load the bogey mesh shader, using buffered rendering", e);
		}
	}

	static boolean supportsDirectDraw() {
		return shader != null && RenderSystem.isOnRenderThread()
				&& !(ModList.get().isLoaded("iris") && IrisApi.getInstance().isShaderPackInUse());
	}

	static BogeyVertexBuffer upload(ResourceLocation texture, Consumer<VertexConsumer> write) {
		try(var bytes = new ByteBufferBuilder(16384)) {
			var builder = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
			write.accept(builder);
			var vertices = new VertexBuffer(VertexBuffer.Usage.STATIC);
			try {
				vertices.bind();
				vertices.upload(builder.buildOrThrow());
				return new BogeyVertexBuffer(vertices, texture);
			} catch(RuntimeException | Error e) {
				vertices.close();
				throw e;
			} finally {
				VertexBuffer.unbind();
			}
		}
	}

	void draw(PoseStack.Pose pose, int light, int overlay) {
		material.setupRenderState();
		try {
			shader.safeGetUniform("PartPose").set(pose.pose());
			shader.safeGetUniform("PartNormal").set(pose.normal());
			shader.safeGetUniform("LightUV").set((light & 0xffff) >> 4, (light >>> 16) >> 4);
			shader.safeGetUniform("OverlayUV").set(overlay & 0xffff, overlay >>> 16);
			vertices.bind();
			vertices.drawWithShader(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), shader);
		} finally {
			VertexBuffer.unbind();
			material.clearRenderState();
		}
	}

	@Override public void close() { vertices.close(); }
}
