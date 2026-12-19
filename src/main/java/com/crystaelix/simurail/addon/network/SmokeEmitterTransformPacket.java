package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.addon.SmokeEmitterMenu;
import com.crystaelix.simurail.addon.SmokeEmitterTransform;
import foundry.veil.api.network.handler.ServerPacketContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A single axis edit is scoped to the emitter that opened this menu. */
public record SmokeEmitterTransformPacket(int containerId, int index, int value) implements CustomPacketPayload {
    public static final Type<SmokeEmitterTransformPacket> TYPE = new Type<>(SimurailBrakeWeakener.id("smoke_emitter_transform"));
    public static final StreamCodec<ByteBuf, SmokeEmitterTransformPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SmokeEmitterTransformPacket::containerId,
            ByteBufCodecs.VAR_INT, SmokeEmitterTransformPacket::index,
            ByteBufCodecs.VAR_INT, SmokeEmitterTransformPacket::value, SmokeEmitterTransformPacket::new);

    @Override public Type<SmokeEmitterTransformPacket> type() { return TYPE; }

    public void handle(ServerPacketContext context) {
        var player = context.player();
        if (!(player.containerMenu instanceof SmokeEmitterMenu menu) || menu.containerId != containerId
                || index < 0 || index >= SmokeEmitterTransform.COMPONENTS) return;
        var emitter = menu.editableSource(player);
        if (emitter != null) emitter.setTransform(emitter.transform().with(index, value));
    }
}
