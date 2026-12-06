package com.crystaelix.simurail.addon.bbmodel;
import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.nio.file.*;
import java.util.List;
import java.util.zip.*;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
final class BlueprintModelArchiveTest {
    @TempDir Path root;
    private static final String ID = "bogey-0123456789abcdef";
    private Path makeModel() throws IOException {
        Path dir = root.resolve("local").resolve(ID); Files.createDirectories(dir.resolve("textures"));
        Files.writeString(dir.resolve("bogey.bbmodel"), "{\"textures\":[{\"relative_path\":\"textures/wheel.png\"}]}");
        Files.write(dir.resolve("textures/wheel.png"), new byte[]{1,2,3,4}); return dir;
    }
    @Test void blueprintCarriesModelAndExternalTextureOnceIntoFreshServer() throws Exception {
        Path source = makeModel();
        var tag = BlueprintModelArchive.exportModels(List.of(ID, ID, ""), root.resolve("shared"), root.resolve("local"));
        assertEquals(1, tag.size());
        Path destination = root.resolve("new-server"); BlueprintModelArchive.installModels(tag, destination);
        assertEquals(Files.readString(source.resolve("bogey.bbmodel")), Files.readString(destination.resolve(ID).resolve("bogey.bbmodel")));
        assertArrayEquals(new byte[]{1,2,3,4}, Files.readAllBytes(destination.resolve(ID).resolve("textures/wheel.png")));
        BlueprintModelArchive.installModels(tag, destination);
    }
    @Test void missingPackageFailsExportInsteadOfSilentlyLosingModel() {
        assertThrows(IOException.class, () -> BlueprintModelArchive.exportModels(List.of(ID), root.resolve("shared"), root.resolve("local")));
    }
    @Test void invalidIdAndZipTraversalNeverCreatePublishedPackage() throws Exception {
        CompoundTag tag = new CompoundTag(); tag.putByteArray("../outside", new byte[]{1});
        assertThrows(IOException.class, () -> BlueprintModelArchive.installModels(tag, root.resolve("dest")));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("bogey.bbmodel")); zip.write("{}".getBytes()); zip.closeEntry();
            zip.putNextEntry(new ZipEntry("../outside.png")); zip.write(new byte[]{1}); zip.closeEntry();
        }
        tag.remove("../outside"); tag.putByteArray(ID, bytes.toByteArray());
        Path dest = root.resolve("dest");
        assertThrows(IOException.class, () -> BlueprintModelArchive.installModels(tag, dest));
        assertFalse(Files.exists(dest.resolve(ID))); assertFalse(Files.exists(root.resolve("outside.png")));
        try (var paths = Files.list(dest)) { assertEquals(0, paths.count()); }
    }
    @Test void alreadyInstalledModelIsNeverOverwritten() throws Exception {
        makeModel(); var tag = BlueprintModelArchive.exportModels(List.of(ID), root.resolve("shared"), root.resolve("local"));
        Path dest = root.resolve("dest"); BlueprintModelArchive.installModels(tag, dest);
        Path existing = dest.resolve(ID).resolve("bogey.bbmodel"); Files.writeString(existing, "keep-existing");
        BlueprintModelArchive.installModels(tag, dest); assertEquals("keep-existing", Files.readString(existing));
    }
    @Test void oversizedOrMalformedArchiveIsRejected() {
        CompoundTag tag = new CompoundTag(); tag.putString(ID, "not an archive");
        assertThrows(IOException.class, () -> BlueprintModelArchive.installModels(tag, root.resolve("dest")));
        tag.putByteArray(ID, new byte[BlueprintModelArchive.MAX_TOTAL_BYTES + 1]);
        assertThrows(IOException.class, () -> BlueprintModelArchive.installModels(tag, root.resolve("dest")));
    }
}
