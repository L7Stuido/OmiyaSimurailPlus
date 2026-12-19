package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.*;
import com.crystaelix.simurail.addon.bbmodel.BbModelPackages;
import foundry.veil.api.network.handler.ServerPacketContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

public record CustomGangwayPacket(BlockPos pos, String model, Vec3 offset, BlockPos hook, boolean automatic)
        implements CustomPacketPayload {
    public static final Type<CustomGangwayPacket> TYPE = new Type<>(SimurailBrakeWeakener.id("custom_gangway"));
    private static final StreamCodec<ByteBuf, Vec3> OFFSET = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, Vec3::x, ByteBufCodecs.DOUBLE, Vec3::y, ByteBufCodecs.DOUBLE, Vec3::z, Vec3::new);
    public static final StreamCodec<ByteBuf, CustomGangwayPacket> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, CustomGangwayPacket::pos, ByteBufCodecs.stringUtf8(65), CustomGangwayPacket::model,
            OFFSET, CustomGangwayPacket::offset, BlockPos.STREAM_CODEC, CustomGangwayPacket::hook,
            ByteBufCodecs.BOOL, CustomGangwayPacket::automatic, CustomGangwayPacket::new);

    @Override public Type<CustomGangwayPacket> type() { return TYPE; }

    public void handle(ServerPacketContext context) {
        if (!(context.player() instanceof ServerPlayer player) || !CouplerSettings.mayEdit(player, pos)
                || !player.level().mayInteract(player, pos) || !Double.isFinite(offset.lengthSqr())
                || !model.isEmpty() && !BbModelPackages.isId(model)
                || !(player.level().getBlockEntity(pos) instanceof CustomGangwayBlockEntity be)) return;
        if (!hook.equals(BlockPos.ZERO) && !hook.equals(be.settings().hook()) && !be.accepts(hook)) return;
        be.configure(new GangwaySettings(model, offset, hook, automatic));
    }
}
