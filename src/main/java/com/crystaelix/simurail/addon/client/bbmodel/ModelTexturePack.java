package com.crystaelix.simurail.addon.client.bbmodel;

import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/** Exposes the same generated PNGs to TextureManager, Iris and the lighting backend. */
public final class ModelTexturePack extends AbstractPackResources {
    private static final String NS = SimurailBrakeWeakener.MOD_ID;
    private static final Map<ResourceLocation, byte[]> FILES = new ConcurrentHashMap<>();
    private static final byte[] METADATA = """
            {"pack":{"pack_format":34,"description":"SimuRail model textures"}}
            """.getBytes(java.nio.charset.StandardCharsets.UTF_8);

    private ModelTexturePack(PackLocationInfo location) { super(location); }

    public static void addPack(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;
        var info = new PackLocationInfo(NS + ":model_textures", Component.literal("SimuRail model textures"),
                PackSource.BUILT_IN, Optional.empty());
        event.addRepositorySource(output -> {
            var pack = Pack.readMetaAndCreate(info, new Pack.ResourcesSupplier() {
                public PackResources openPrimary(PackLocationInfo location) { return new ModelTexturePack(location); }
                public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) { return openPrimary(location); }
            }, PackType.CLIENT_RESOURCES, new PackSelectionConfig(true, Pack.Position.TOP, true));
            if (pack != null) output.accept(pack.hidden());
        });
    }

    static ResourceLocation companion(ResourceLocation base, String suffix) {
        String path = base.getPath();
        return base.withPath(path.substring(0, path.length() - 4) + suffix + ".png");
    }

    static void publish(ResourceLocation id, MaterialImages.Image image) {
        if (image != null) FILES.put(id, image.png());
    }

    static void release(ResourceLocation base) {
        FILES.remove(base);
        FILES.remove(companion(base, "_n"));
        FILES.remove(companion(base, "_s"));
    }

    @Override public IoSupplier<InputStream> getRootResource(String... path) {
        return path.length == 1 && "pack.mcmeta".equals(path[0]) ? () -> new ByteArrayInputStream(METADATA) : null;
    }

    @Override public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
        byte[] data = type == PackType.CLIENT_RESOURCES ? FILES.get(id) : null;
        return data == null ? null : () -> new ByteArrayInputStream(data);
    }

    @Override public void listResources(PackType type, String namespace, String prefix, ResourceOutput output) {
        if (type == PackType.CLIENT_RESOURCES && NS.equals(namespace)) FILES.forEach((id, data) -> {
            if (prefix.isEmpty() || id.getPath().startsWith(prefix + "/")) output.accept(id, () -> new ByteArrayInputStream(data));
        });
    }
    @Override public Set<String> getNamespaces(PackType type) { return type == PackType.CLIENT_RESOURCES ? Set.of(NS) : Set.of(); }
    @Override public void close() {}
}
