package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.PantographAppearance;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.addon.bbmodel.BbModelPackages;
import foundry.veil.api.network.handler.ServerPacketContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import com.crystaelix.simurail.addon.compat.PantographEditorCompat;
import net.minecraft.world.level.block.Block;

public record PantographModelPacket(BlockPos pos, int menuId, String model) implements CustomPacketPayload {
    public static final Type<PantographModelPacket> TYPE = new Type<>(SimurailBrakeWeakener.id("pantograph_menu_model"));
    public static final StreamCodec<ByteBuf, PantographModelPacket> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, PantographModelPacket::pos, ByteBufCodecs.VAR_INT, PantographModelPacket::menuId,
            ByteBufCodecs.stringUtf8(65),
            PantographModelPacket::model, PantographModelPacket::new);

    @Override public Type<PantographModelPacket> type() { return TYPE; }

    public void handle(ServerPacketContext context) {
        if (!(context.player() instanceof ServerPlayer player) || (!model.isEmpty() && !BbModelPackages.isId(model))) return;
        var be = PantographEditorCompat.editableTarget(player, menuId, pos);
        if (!(be instanceof PantographAppearance appearance)) return;
        var state = be.getBlockState();
        appearance.simurail$setModelId(model);
        var next = state.setValue(PantographAppearance.CUSTOM, !model.isEmpty());
        if (next != state) player.serverLevel().setBlock(pos, next, Block.UPDATE_CLIENTS);
        be.setChanged();
        be.sendData();
    }
}
