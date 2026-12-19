package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.FreeBogeyCompat;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.addon.SteamWheel;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import dev.ryanhcode.sable.Sable;
import foundry.veil.api.network.handler.ClientPacketContext;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Full, independent snapshots. No historical beats are sent to later observers. */
public record SteamWheelPacket(BlockPos pos, UUID owner, String model, long serverTick, float turns, float rolling,
                               float step, float rollStep, float travel, float slip, int interval,
                               float exhaust) implements CustomPacketPayload {
    public SteamWheelPacket(BlockPos pos, UUID owner, String model, long serverTick, float turns, float rolling,
                            float step, float rollStep, float travel, float slip, int interval) {
        this(pos, owner, model, serverTick, turns, rolling, step, rollStep, travel, slip, interval, 0);
    }

    public static final Type<SteamWheelPacket> TYPE = new Type<>(SimurailBrakeWeakener.id("steam_wheel"));
    public static final StreamCodec<ByteBuf, SteamWheelPacket> CODEC = new StreamCodec<>() {
        public void encode(ByteBuf buffer, SteamWheelPacket packet) {
            var out = new FriendlyByteBuf(buffer);
            out.writeBlockPos(packet.pos);
            out.writeUUID(packet.owner);
            out.writeUtf(packet.model, 256);
            out.writeVarLong(packet.serverTick);
            out.writeFloat(packet.turns);
            out.writeFloat(packet.rolling);
            out.writeFloat(packet.step);
            out.writeFloat(packet.rollStep);
            out.writeFloat(packet.travel);
            out.writeFloat(packet.slip);
            out.writeByte(packet.interval);
            if (packet.exhaust != 0) out.writeFloat(packet.exhaust);
        }

        public SteamWheelPacket decode(ByteBuf buffer) {
            var in = new FriendlyByteBuf(buffer);
            return new SteamWheelPacket(in.readBlockPos(), in.readUUID(), in.readUtf(256), in.readVarLong(),
                    in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(),
                    in.readUnsignedByte(), in.isReadable() ? in.readFloat() : 0);
        }
    };

    public boolean valid() {
        return turns >= 0 && turns <= 1 && rolling >= 0 && rolling <= 1 && Math.abs(travel) <= 1
                && Math.abs(slip) <= 128 && Math.abs(step) <= 80 && Math.abs(rollStep) <= 48
                && exhaust >= 0 && exhaust <= 1
                && (interval == 1 || interval == 4 || interval == 10);
    }

    @Override public Type<SteamWheelPacket> type() { return TYPE; }

    public void handle(ClientPacketContext context) {
        var level = context.level();
        if (level == null || !level.hasChunkAt(pos)
                || !(level.getBlockEntity(pos) instanceof PhysicsBogeyBlockEntity bogey) || bogey.isRemoved()) return;
        var body = Sable.HELPER.getContaining(bogey);
        var options = bogey.getOptions();
        if (body == null || body.isRemoved() || options == null || options.type == null
                || !SteamWheel.enabled(options.type.extra())) return;
        var id = options.type.extra().getString(FreeBogeyCompat.MODEL_ID);
        ((SteamWheel.Carrier)bogey).simurail$steamWheel().receive(this, body.getUniqueId(), id, level.getGameTime());
    }
}
