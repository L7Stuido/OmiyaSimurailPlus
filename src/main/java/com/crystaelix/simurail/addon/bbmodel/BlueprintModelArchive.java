package com.crystaelix.simurail.addon.bbmodel;

import java.io.IOException;
import java.nio.file.*;
import java.util.Comparator;
import java.util.Collection;
import java.util.TreeSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** One bounded archive per model id, staged before becoming visible to download requests. */
public final class BlueprintModelArchive {
    public static final int MAX_TOTAL_BYTES = 12 * 1024 * 1024;
    private BlueprintModelArchive() {}

    public static CompoundTag exportModels(Collection<String> ids, Path shared, Path local) throws IOException {
        CompoundTag models = new CompoundTag();
        long total = 0;
        for (String id : new TreeSet<>(ids)) {
            if (id.isEmpty()) continue;
            if (!BbModelPackages.isId(id)) throw new IOException("Model must be imported as a persistent package: " + id);
            Path dir = shared.resolve(id);
            if (BbModelPackages.findBbmodel(dir) == null) dir = local.resolve(id);
            if (BbModelPackages.findBbmodel(dir) == null) throw new IOException("Missing model package for blueprint: " + id);
            byte[] bytes = BbModelPackages.zip(dir);
            if (bytes.length > BbModelPackages.MAX_PACKAGE_BYTES) throw new IOException("Model package is too large: " + id);
            total += bytes.length;
            if (total > MAX_TOTAL_BYTES) throw new IOException("Blueprint model packages exceed 12 MiB");
            models.putByteArray(id, bytes);
        }
        return models;
    }

    public static void installModels(CompoundTag models, Path directory) throws IOException {
        long total = 0;
        for (String id : models.getAllKeys()) {
            if (!BbModelPackages.isId(id) || !models.contains(id, Tag.TAG_BYTE_ARRAY))
                throw new IOException("Invalid blueprint model package");
            total += models.getByteArray(id).length;
            if (total > MAX_TOTAL_BYTES) throw new IOException("Blueprint model packages exceed 12 MiB");
        }
        Path root = directory.toAbsolutePath().normalize();
        Files.createDirectories(root);
        for (String id : models.getAllKeys()) {
            Path destination = root.resolve(id);
            if (BbModelPackages.findBbmodel(destination) != null) continue;
            if (Files.exists(destination)) throw new IOException("Incomplete model directory already exists: " + id);
            Path staging = Files.createTempDirectory(root, ".blueprint-");
            try {
                BbModelPackages.unzip(models.getByteArray(id), staging);
                Files.move(staging, destination);
            } finally {
                if (Files.exists(staging)) {
                    try (var paths = Files.walk(staging)) {
                        for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
                    }
                }
            }
        }
    }
}
