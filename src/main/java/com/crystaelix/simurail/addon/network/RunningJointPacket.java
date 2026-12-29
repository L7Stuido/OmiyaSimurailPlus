package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.addon.SimurailBrakeWeakenerSounds;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.google.gson.JsonParser;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import foundry.veil.api.network.VeilPacketManager;
import foundry.veil.api.network.handler.ClientPacketContext;
import io.netty.buffer.ByteBuf;
import java.lang.reflect.Method;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** A single scheduled crossing. The listener chooses exactly one sound, even on a cache miss. */
public record RunningJointPacket(BlockPos pos, UUID owner, Vec3 origin, float volume, float pitch)
        implements CustomPacketPayload {
    public static final Type<RunningJointPacket> TYPE = new Type<>(SimurailBrakeWeakener.id("running_joint"));
    public static final StreamCodec<ByteBuf, RunningJointPacket> CODEC = new StreamCodec<>() {
        public void encode(ByteBuf buffer, RunningJointPacket packet) {
            var out = new FriendlyByteBuf(buffer);
            out.writeBlockPos(packet.pos);
            out.writeUUID(packet.owner);
            out.writeVec3(packet.origin);
            out.writeFloat(packet.volume);
            out.writeFloat(packet.pitch);
        }

        public RunningJointPacket decode(ByteBuf buffer) {
            var in = new FriendlyByteBuf(buffer);
            return new RunningJointPacket(in.readBlockPos(), in.readUUID(), in.readVec3(), in.readFloat(), in.readFloat());
        }
    };

    @Override public Type<RunningJointPacket> type() { return TYPE; }

    /** Routing hint only. The sound client validates the full profile and resources. */
    public static boolean hasJoint(String profile) {
        if (profile.isEmpty() || profile.length() > 16384) return false;
        try {
            var data = JsonParser.parseString(profile).getAsJsonObject();
            if (!data.has("layers") || !data.get("layers").isJsonArray()) return false;
            for (var item : data.getAsJsonArray("layers")) {
                var kind = item.getAsJsonObject().get("kind");
                if (kind != null && kind.isJsonPrimitive() && "joint".equals(kind.getAsString())) return true;
            }
        } catch (RuntimeException invalid) {
            return false;
        }
        return false;
    }

    public static boolean send(PhysicsBogeyBlockEntity bogey, float volume, float pitch) {
        if (!(Sable.HELPER.getContaining(bogey) instanceof ServerSubLevel body) || body.isRemoved()) return false;
        var pos = bogey.getBlockPos();
        var origin = body.logicalPose().transformPosition(pos.getCenter());
        var packet = new RunningJointPacket(pos, body.getUniqueId(), origin, volume, pitch);
        double range = SimurailBrakeWeakenerSounds.RAIL_JOINT.get().getRange(volume);
        for (var player : body.getLevel().players()) {
            if (player.distanceToSqr(origin) <= range * range) VeilPacketManager.player(player).sendPacket(packet);
        }
        return true;
    }

    public void handle(ClientPacketContext context) {
        Level level = context.level();
        if (level == null || !level.isClientSide() || !Double.isFinite(origin.lengthSqr())
                || !(volume > 0 && volume <= 1 && pitch > 0 && pitch <= 2)) return;
        if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof PhysicsBogeyBlockEntity bogey
                && !bogey.isRemoved()) {
            var body = Sable.HELPER.getContaining(bogey);
            if (body != null && !body.isRemoved() && owner.equals(body.getUniqueId()) && Client.play(bogey)) return;
        }
        level.playLocalSound(origin.x, origin.y, origin.z, SimurailBrakeWeakenerSounds.RAIL_JOINT.get(),
                SoundSource.NEUTRAL, volume, pitch, false);
    }

    private static final class Client {
        private static final Method PLAY = lookup();

        private static Method lookup() {
            try {
                return Class.forName("cn.v16diesel.client.RunningJointAudio").getMethod("play", BlockEntity.class);
            } catch (ReflectiveOperationException | LinkageError missing) {
                return null;
            }
        }

        private static boolean play(BlockEntity bogey) {
            if (PLAY == null) return false;
            try {
                return Boolean.TRUE.equals(PLAY.invoke(null, bogey));
            } catch (ReflectiveOperationException | LinkageError unavailable) {
                return false;
            }
        }
    }
}
