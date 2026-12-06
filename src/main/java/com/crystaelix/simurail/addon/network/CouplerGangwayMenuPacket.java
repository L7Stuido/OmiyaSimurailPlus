package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.CouplerSettings;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerMenu;
import foundry.veil.api.network.handler.ServerPacketContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

public record CouplerGangwayMenuPacket(BlockPos pos) implements CustomPacketPayload {
    public static final Type<CouplerGangwayMenuPacket> TYPE = new Type<>(SimurailBrakeWeakener.id("coupler_gangway_menu"));
    public static final StreamCodec<ByteBuf,CouplerGangwayMenuPacket> CODEC = BlockPos.STREAM_CODEC.map(CouplerGangwayMenuPacket::new, CouplerGangwayMenuPacket::pos);
    @Override public Type<CouplerGangwayMenuPacket> type() { return TYPE; }
    public void handle(ServerPacketContext ctx) {
        if (ctx.player() instanceof ServerPlayer player && CouplerSettings.mayEdit(player,pos)
                && ctx.level().getBlockEntity(pos) instanceof AutomaticCouplerBlockEntity be)
            player.openMenu(be, buf -> AutomaticCouplerMenu.prepare(buf, be, true));
    }
}
