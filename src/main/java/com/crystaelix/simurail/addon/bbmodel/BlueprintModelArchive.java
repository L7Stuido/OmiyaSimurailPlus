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
    public static final int MAX_TOTAL_BYTES = 64 * 1024 * 1024;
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
            if (bytes.length > BbModelPackages.MAX_ZIP_BYTES) throw new IOException("Model package is too large: " + id);
            total += bytes.length;
            if (total > MAX_TOTAL_BYTES) throw new IOException("Blueprint model packages exceed 64 MiB");
            models.putByteArray(id, bytes);
        }
        return models;
    }

    public static void installModels(CompoundTag models, Path directory) throws IOException {
        install(models, directory.toAbsolutePath().normalize(), false);
    }

    public static synchronized void install(CompoundTag models, Path root, boolean verifyVersion) throws IOException {
        if (models.isEmpty()) return;
        long total = 0;
        for (String id : models.getAllKeys()) {
            if (!BbModelPackages.isId(id) || !models.contains(id, Tag.TAG_BYTE_ARRAY))
                throw new IOException("Invalid blueprint model package");
            total += models.getByteArray(id).length;
            if (total > MAX_TOTAL_BYTES) throw new IOException("Blueprint model packages exceed 64 MiB");
        }
        Files.createDirectories(root);
        Path pending = Files.createTempDirectory(root, ".staging-");
        try {
            for (String id : models.getAllKeys()) {
                Path target = root.resolve(id);
                Path current = BbModelPackages.findBbmodel(target);
                if (current != null) {
                    if (verifyVersion && !BbModelPackages.matchesEmbedded(id, current))
                        throw new IOException("model version conflict: " + id);
                    continue;
                }
                if (Files.exists(target)) throw new IOException("incomplete model directory: " + id);
                Path staged = pending.resolve(id);
                BbModelPackages.unzip(models.getByteArray(id), staged);
                Path model = BbModelPackages.findBbmodel(staged);
                if (model == null || verifyVersion && !BbModelPackages.matchesEmbedded(id, model))
                    throw new IOException("model content mismatch: " + id);
            }
            for (String id : models.getAllKeys()) {
                Path staged = pending.resolve(id);
                if (Files.exists(staged)) Files.move(staged, root.resolve(id));
            }
        } finally {
            try (var paths = Files.walk(pending)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }
}
