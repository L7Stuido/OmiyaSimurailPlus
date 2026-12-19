package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.PantographAppearance;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.addon.compat.PantographEditorCompat;
import foundry.veil.api.network.handler.ServerPacketContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

public record PantographTransformPacket(BlockPos pos, int menuId, boolean rotation, int axis, int delta) implements CustomPacketPayload {
    public static final Type<PantographTransformPacket> TYPE = new Type<>(SimurailBrakeWeakener.id("pantograph_model_transform"));
    public static final StreamCodec<ByteBuf, PantographTransformPacket> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, PantographTransformPacket::pos, ByteBufCodecs.VAR_INT, PantographTransformPacket::menuId,
            ByteBufCodecs.BOOL, PantographTransformPacket::rotation, ByteBufCodecs.VAR_INT, PantographTransformPacket::axis,
            ByteBufCodecs.VAR_INT, PantographTransformPacket::delta, PantographTransformPacket::new);

    @Override public Type<PantographTransformPacket> type() { return TYPE; }

    public void handle(ServerPacketContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        var be = PantographEditorCompat.editableTarget(player, menuId, pos);
        if (!(be instanceof PantographAppearance appearance) || appearance.simurail$modelId().isEmpty()) return;
        var previous = appearance.simurail$modelTransform();
        var next = previous.adjust(rotation, axis, delta);
        if (next.equals(previous)) return;
        appearance.simurail$setModelTransform(next);
        be.setChanged();
        be.sendData();
    }
}
