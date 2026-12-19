package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.*;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;
import foundry.veil.api.network.handler.ServerPacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.*;
import io.netty.buffer.ByteBuf;

/** Re-pick on the server: a long or shifted head may lie outside vanilla's clicked-block packet bounds. */
public record CouplerUsePacket(BlockPos pos, CouplerSettings.Action action) implements CustomPacketPayload {
    public static final Type<CouplerUsePacket> TYPE = new Type<>(SimurailBrakeWeakener.id("coupler_action"));
    public static final StreamCodec<ByteBuf,CouplerUsePacket> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC,CouplerUsePacket::pos,
            net.minecraft.network.codec.ByteBufCodecs.idMapper(i -> CouplerSettings.Action.values()[i], CouplerSettings.Action::ordinal), CouplerUsePacket::action,CouplerUsePacket::new);
    @Override public Type<CouplerUsePacket> type() {return TYPE;}
    public void handle(ServerPacketContext ctx) {
        boolean turn = action == CouplerSettings.Action.TURN;
        if (!(ctx.player() instanceof ServerPlayer player) || !player.mayBuild() || player.isSpectator()
                || (!player.getMainHandItem().isEmpty() && !(turn && com.simibubi.create.AllItems.WRENCH.isIn(player.getMainHandItem())))
                || (turn && !player.isShiftKeyDown())) return;
        var ray = player.pick(player.blockInteractionRange(),1,false);
        if (!(ray instanceof BlockHitResult hit) || hit.getType()!=HitResult.Type.BLOCK || !pos.equals(hit.getBlockPos())
                || !(player.serverLevel().getBlockEntity(pos) instanceof com.crystaelix.simurail.content.automatic_coupler.AutomaticCoupler be)) return;
        if (!turn && player.isShiftKeyDown() && !CouplerSettings.acceptsShiftedBase(be, action)) return;
        if (turn) {
            if (be instanceof AutomaticCouplerBlockEntity regular) CouplerSettings.turn(player,regular);
        } else if (be instanceof KnuckleLatch && CouplerSettings.actionAt(be, hit.getLocation()) == action) CouplerSettings.use(player,be,hit.getLocation());
    }
}
