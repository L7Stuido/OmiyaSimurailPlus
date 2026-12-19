package com.crystaelix.simurail.addon.client.bbmodel;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** Array indices are Blockbench face bindings, including invalid and auxiliary entries. */
final class MaterialImages {
    enum Role { BASE, NORMAL, NORMAL_DX, MER, LAB_N, LAB_S, UNUSED }
    record Slot(JsonObject json, Role role, String group, String stem) {}
    record Image(byte[] png, int width, int height, byte[] alpha, boolean translucent) {}
    interface Source { InputStream open(String relative) throws IOException; }

    final List<Slot> slots = new ArrayList<>();
    private final Map<Integer, Map<Boolean, Integer>> pairs = new HashMap<>();
    private static final int MAX_MAPS = 64;
    private static final int MAX_PIXELS = 16 * 1024 * 1024;
    private long pixels;
    private long bytes;

    MaterialImages(JsonObject root) throws IOException {
        JsonArray array = root.getAsJsonArray("textures");
        if (array == null) return;
        if (array.size() > BbModelLibrary.MAX_TEXTURES + MAX_MAPS) throw new IOException("Too many texture slots");
        Set<String> materials = new java.util.HashSet<>();
        JsonArray groups = root.getAsJsonArray("texture_groups");
        if (groups != null) for (JsonElement entry : groups) {
            if (!entry.isJsonObject()) continue;
            JsonObject group = entry.getAsJsonObject();
            if ("true".equals(text(group, "is_material"))) materials.add(text(group, "uuid"));
        }
        int bases = 0, maps = 0;
        for (JsonElement entry : array) {
            JsonObject t = entry.isJsonObject() ? entry.getAsJsonObject() : new JsonObject();
            String name = text(t, "name");
            if (name.isEmpty()) name = BbModelLibrary.textureReference(t);
            String file = name.replace('\\', '/').toLowerCase(Locale.ROOT);
            file = file.substring(file.lastIndexOf('/') + 1).replaceFirst("\\.[^.]+$", "");
            Role role = role(t, file);
            if (role == Role.BASE) bases++; else maps++;
            String group = text(t, "group");
            slots.add(new Slot(t, role, materials.contains(group) ? group : "",
                    file.replaceFirst("_(normal_dx|normal|mer|n|s|albedo|basecolor)$", "")));
        }
        if (bases > BbModelLibrary.MAX_TEXTURES || maps > MAX_MAPS) throw new IOException("Too many base materials or companion maps");
        for (int i = 0; i < slots.size(); i++) {
            Slot base = slots.get(i);
            if (base.role != Role.BASE) continue;
            Map<Boolean, Integer> result = new HashMap<>();
            for (boolean normal : List.of(true, false)) {
                int best = 0, selected = -1;
                for (int j = 0; j < slots.size(); j++) {
                    Slot map = slots.get(j);
                    if (map.role == Role.BASE || map.role == Role.UNUSED || normal != isNormal(map.role)) continue;
                    int score = match(base, map);
                    if (score == 0) continue;
                    score = score * 2 + (map.role == Role.LAB_N || map.role == Role.LAB_S ? 1 : 0);
                    if (score > best) { best = score; selected = j; }
                    else if (score == best) selected = -1;
                }
                if (best > 0) result.put(normal, selected);
            }
            pairs.put(i, result);
        }
    }

    private int match(Slot base, Slot map) {
        String parent = text(map.json, "aw_pbr_parent");
        if (!parent.isEmpty()) return parent.equals(text(base.json, "uuid")) ? 3 : 0;
        if (!map.group.isEmpty()) {
            if (!base.group.equals(map.group)) return 0;
            return slots.stream().filter(s -> s.role == Role.BASE && s.group.equals(base.group)).count() == 1 ? 2 : 0;
        }
        if (base.stem.isEmpty() || !base.stem.equals(map.stem)) return 0;
        return slots.stream().filter(s -> s.role == Role.BASE && s.stem.equals(base.stem)).count() == 1 ? 1 : 0;
    }

    private static String text(JsonObject t, String key) {
        JsonElement value = t.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    private static Role role(JsonObject t, String name) {
        if (name.endsWith("_n")) return Role.LAB_N;
        if (name.endsWith("_s")) return Role.LAB_S;
        return switch (text(t, "pbr_channel").toLowerCase(Locale.ROOT)) {
            case "normal" -> name.endsWith("_normal_dx") ? Role.NORMAL_DX : Role.NORMAL;
            case "normal_dx" -> Role.NORMAL_DX;
            case "mer" -> Role.MER;
            case "color", "albedo" -> Role.BASE;
            case "" -> {
                if (name.endsWith("_normal_dx")) yield Role.NORMAL_DX;
                if (name.endsWith("_normal")) yield Role.NORMAL;
                if (name.endsWith("_mer")) yield Role.MER;
                yield Role.BASE;
            }
            default -> Role.UNUSED;
        };
    }

    static Source directory(Path root) {
        return relative -> {
            Path safe = safePath(relative);
            if (safe == null || root == null) return null;
            Path candidate = root.resolve(safe);
            if (!Files.isRegularFile(candidate) || !candidate.toRealPath().startsWith(root.toRealPath())) return null;
            return Files.newInputStream(candidate);
        };
    }

    static Path safePath(String name) {
        try {
            if (name.isBlank() || name.contains(":")) return null;
            Path path = Path.of(name.replace('\\', '/')).normalize();
            return path.isAbsolute() || path.getRoot() != null || path.startsWith("..") ? null : path;
        } catch (RuntimeException ex) { return null; }
    }

    static boolean isNormal(Role role) {
        return role == Role.NORMAL || role == Role.NORMAL_DX || role == Role.LAB_N;
    }

    List<String> sidecars(int index, boolean normal) {
        Slot base = slots.get(index);
        if (base.role != Role.BASE || pairs.get(index).containsKey(normal)) return List.of();
        String path = BbModelLibrary.textureReference(base.json);
        if (safePath(path) == null || !path.matches("(?i).+\\.(png|jpe?g)$")) return List.of();
        // Adjacent files are implicit dependencies only for a uniquely named base.
        if (slots.stream().filter(s -> s.role == Role.BASE && s.stem.equals(base.stem)).count() != 1) return List.of();
        String stem = path.replaceFirst("(?i)(_(albedo|basecolor))?\\.(png|jpe?g)$", "");
        return normal ? List.of(stem + "_n.png", stem + "_normal.png", stem + "_normal_dx.png")
                      : List.of(stem + "_s.png", stem + "_mer.png");
    }

    Image base(int index, Source source) throws IOException {
        return read(slots.get(index).json, source, Role.BASE);
    }

    Image companion(int index, boolean normal, Source source) throws IOException {
        Integer companion = pairs.get(index).get(normal);
        if (companion != null) {
            if (companion < 0) return null;
            Slot map = slots.get(companion);
            return read(map.json, source, map.role);
        }
        for (String path : sidecars(index, normal)) {
            JsonObject file = new JsonObject();
            file.addProperty("name", path);
            Image image = read(file, source, role(file, path.substring(0, path.length() - 4)));
            if (image != null) return image;
        }
        return null;
    }

    private Image read(JsonObject t, Source source, Role role) throws IOException {
        byte[] data;
        try {
            String embedded = text(t, "source");
            if (embedded.stripLeading().regionMatches(true, 0, "data:image/", 0, 11)) {
                data = BbModelLibrary.embeddedTextureBytes(embedded);
            } else {
                try (InputStream in = source.open(BbModelLibrary.textureReference(t))) {
                    if (in == null) return null;
                    data = in.readNBytes((int) BbModelLibrary.MAX_MODEL_BYTES + 1);
                }
            }
        } catch (IOException | IllegalArgumentException ex) { return null; }
        if (data == null) return null;
        bytes += data.length;
        if (bytes > BbModelLibrary.MAX_MODEL_BYTES) throw new IOException("Texture data exceeds 50 MiB");
        try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) return null;
            var reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                long count = (long) w * h;
                if (count > MAX_PIXELS || pixels + count > MAX_PIXELS) throw new BudgetExceeded();
                pixels += count;
                BufferedImage raw = reader.read(0);
                BufferedImage packed = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                byte[] alpha = role == Role.BASE && raw.getColorModel().hasAlpha() ? new byte[(int) count] : null;
                boolean translucent = false, nonOpaque = false;
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    int pixel = raw.getRGB(x, y), a = pixel >>> 24;
                    if (alpha != null) {
                        alpha[y * w + x] = (byte) a;
                        translucent |= a > 0 && a < 255;
                        nonOpaque |= a != 255;
                    }
                    packed.setRGB(x, y, pack(role, pixel));
                }
                var out = new ByteArrayOutputStream();
                ImageIO.write(packed, "png", out);
                return new Image(out.toByteArray(), w, h, nonOpaque ? alpha : null, translucent);
            } finally { reader.dispose(); }
        } catch (BudgetExceeded ex) { throw ex; }
        catch (IOException | RuntimeException ex) { return null; }
    }

    private static final class BudgetExceeded extends IOException {
        BudgetExceeded() { super("Decoded textures exceed 16 megapixels"); }
    }

    static int pack(Role role, int argb) {
        int red = argb >>> 16 & 255, green = argb >>> 8 & 255, blue = argb & 255;
        return switch (role) {
            case MER -> Math.round(green * (254f / 255f)) << 24 | (255 - blue) << 16 | (red >= 128 ? 255 : 10) << 8;
            case NORMAL, NORMAL_DX -> 0xff0000ff | red << 16 | (role == Role.NORMAL ? 255 - green : green) << 8;
            default -> argb;
        };
    }
}
