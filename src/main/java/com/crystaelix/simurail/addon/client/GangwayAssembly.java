package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.CustomGangwayBlock;
import com.crystaelix.simurail.addon.GangwaySettings;
import com.crystaelix.simurail.addon.SimurailBrakeWeakenerBlocks;
import com.crystaelix.simurail.addon.client.bbmodel.BbModelLibrary;
import java.io.IOException;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Optional extension of the single-car editor's COUPLER part. */
public final class GangwayAssembly {
    public interface Part {
        GangwayAssembly osp$getGangway();
        void osp$setGangway(GangwayAssembly value);
        BlockPos osp$hook();
        Direction osp$facing();
    }

    public interface Blueprint {
        void osp$addGangway(BlockPos pos, BlockState state, CompoundTag tag);
        Set<String> osp$models();
    }

    public int x, y = 1, z;
    public double dx, dy, dz;
    public boolean automatic = true;
    public String model = "";

    public void install(Part part, Blueprint car) throws IOException {
        var mount = new BlockPos(x, y, z);
        if (!GangwaySettings.inRange(mount) || mount.equals(BlockPos.ZERO))
            throw new IOException("风挡需要在绑定车钩 8 格内的独立安装格");
        var offset = new Vec3(dx, dy, dz);
        String id = model;
        if (id == null) throw new IOException("请重新选择风挡模型");
        if (!id.isBlank()) {
            BbModelLibrary.loadConfiguredModels();
            if (!BbModelLibrary.isRenderable(id)) throw new IOException("缺少风挡模型 " + id);
            id = BbModelLibrary.ensureConfiguredPackage(id);
            car.osp$models().add(id);
        }
        var settings = new GangwaySettings(id, offset, mount.multiply(-1), automatic);
        if (!settings.offset().equals(offset)) throw new IOException("风挡偏移每轴最多 4 格");
        var pos = part.osp$hook().offset(mount);
        var block = SimurailBrakeWeakenerBlocks.CUSTOM_GANGWAY.get();
        var state = block.defaultBlockState().setValue(CustomGangwayBlock.FACING, part.osp$facing());
        var entity = block.newBlockEntity(pos, state);
        var tag = entity.saveWithFullMetadata(Minecraft.getInstance().level.registryAccess());
        settings.write(tag);
        car.osp$addGangway(pos, state, tag);
    }

    // The assembly classes are package-private and shipped in an optional nested jar.
    public static Object field(Object owner, String key) {
        try {
            var field = owner.getClass().getDeclaredField(key);
            field.setAccessible(true);
            return field.get(owner);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("无法读取单节装配字段 " + key, e);
        }
    }
}
