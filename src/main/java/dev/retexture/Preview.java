package dev.retexture;

import com.google.gson.*;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import org.joml.Matrix3x2f;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Draws a model straight from pack files, so it works before anything is saved or reloaded. */
public class Preview {
    private record Tex(Identifier id, int w, int h) {}
    private record Face(float[][] p, float[] uv, Tex tex, int shade) {}
    private record Mesh(List<Face> faces, List<Tex> flat) {}
    private record Quad(float[][] s, float depth, Face face) {}
    private final Map<String, Tex> textures = new HashMap<>();
    private final Map<String, Mesh> meshes = new HashMap<>();

    private static byte[] bytes(PackIO.Pack pack, String path) {
        byte[] data = pack.files().get(path);
        if (data != null) return data;
        String[] p = path.split("/", 3);
        var io = Minecraft.getInstance().getVanillaPackResources()
                .getResource(PackType.CLIENT_RESOURCES, Identifier.fromNamespaceAndPath(p[1], p[2]));
        if (io == null) return null;
        try (InputStream in = io.get()) { return in.readAllBytes(); } catch (IOException e) { return null; }
    }

    private Tex texture(PackIO.Pack pack, String path) {
        String key = System.identityHashCode(pack) + path;
        if (textures.containsKey(key)) return textures.get(key);
        Tex tex = null;
        try {
            NativeImage img = NativeImage.read(new ByteArrayInputStream(bytes(pack, path)));
            Identifier id = Identifier.fromNamespaceAndPath("retexture_studio", "preview/" + UUID.randomUUID());
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, img));
            tex = new Tex(id, img.getWidth(), img.getHeight());
        } catch (Exception e) { /* missing or broken texture: leave it out */ }
        textures.put(key, tex);
        return tex;
    }

    private Tex resolve(PackIO.Pack pack, Map<String, String> vars, String ref) {
        for (int i = 0; i < 16 && ref != null && ref.startsWith("#"); i++) ref = vars.get(ref.substring(1));
        return ref == null || ref.startsWith("#") ? null : texture(pack, PackIO.path(ref, "textures", ".png"));
    }

    private Mesh build(PackIO.Pack pack, String path) {
        Map<String, String> vars = new HashMap<>();
        JsonArray elements = null;
        for (int depth = 0; depth < 32 && path != null; depth++) {
            byte[] data = bytes(pack, path);
            if (data == null) break;
            JsonObject m = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
            if (m.has("textures")) for (var t : m.getAsJsonObject("textures").entrySet())
                if (t.getValue().isJsonPrimitive()) vars.putIfAbsent(t.getKey(), t.getValue().getAsString());
            if (elements == null && m.has("elements")) elements = m.getAsJsonArray("elements");
            String parent = m.has("parent") ? m.get("parent").getAsString() : null;
            path = parent == null || parent.contains("builtin/") ? null : PackIO.path(parent, "models", ".json");
        }
        Mesh mesh = new Mesh(new ArrayList<>(), new ArrayList<>());
        if (elements == null) {
            for (int i = 0; vars.containsKey("layer" + i); i++) {
                Tex t = resolve(pack, vars, "#layer" + i);
                if (t != null) mesh.flat().add(t);
            }
            return mesh;
        }
        for (JsonElement el : elements) {
            JsonObject e = el.getAsJsonObject();
            float[] a = floats(e, "from"), b = floats(e, "to");
            float x0 = a[0], y0 = a[1], z0 = a[2], x1 = b[0], y1 = b[1], z1 = b[2];
            for (var f : e.getAsJsonObject("faces").entrySet()) {
                JsonObject face = f.getValue().getAsJsonObject();
                float[][] c; float[] uv; int shade;
                switch (f.getKey()) { // corners: top-left, top-right, bottom-right, bottom-left
                    case "up" -> { c = new float[][]{{x0,y1,z0},{x1,y1,z0},{x1,y1,z1},{x0,y1,z1}}; uv = new float[]{x0,z0,x1,z1}; shade = 255; }
                    case "down" -> { c = new float[][]{{x0,y0,z1},{x1,y0,z1},{x1,y0,z0},{x0,y0,z0}}; uv = new float[]{x0,16-z1,x1,16-z0}; shade = 130; }
                    case "north" -> { c = new float[][]{{x1,y1,z0},{x0,y1,z0},{x0,y0,z0},{x1,y0,z0}}; uv = new float[]{16-x1,16-y1,16-x0,16-y0}; shade = 205; }
                    case "south" -> { c = new float[][]{{x0,y1,z1},{x1,y1,z1},{x1,y0,z1},{x0,y0,z1}}; uv = new float[]{x0,16-y1,x1,16-y0}; shade = 205; }
                    case "west" -> { c = new float[][]{{x0,y1,z0},{x0,y1,z1},{x0,y0,z1},{x0,y0,z0}}; uv = new float[]{z0,16-y1,z1,16-y0}; shade = 160; }
                    default -> { c = new float[][]{{x1,y1,z1},{x1,y1,z0},{x1,y0,z0},{x1,y0,z1}}; uv = new float[]{16-z1,16-y1,16-z0,16-y0}; shade = 160; }
                }
                Tex tex = resolve(pack, vars, face.get("texture").getAsString());
                if (tex == null) continue;
                if (face.has("uv")) uv = floats(face, "uv");
                int k = face.has("rotation") ? face.get("rotation").getAsInt() / 90 : 0;
                float[][] p = {c[k % 4].clone(), c[(k + 1) % 4].clone(), c[(k + 3) % 4].clone()};
                if (e.has("rotation")) rotate(p, e.getAsJsonObject("rotation"));
                mesh.faces().add(new Face(p, uv, tex, shade));
            }
        }
        return mesh;
    }

    private static float[] floats(JsonObject o, String key) {
        JsonArray a = o.getAsJsonArray(key);
        float[] out = new float[a.size()];
        for (int i = 0; i < out.length; i++) out[i] = a.get(i).getAsFloat();
        return out;
    }

    private static void rotate(float[][] points, JsonObject r) {
        if (!r.has("axis")) return;
        float[] o = floats(r, "origin");
        int axis = "xyz".indexOf(r.get("axis").getAsString()), i = (axis + 1) % 3, j = (axis + 2) % 3;
        double rad = Math.toRadians(r.get("angle").getAsDouble()), cos = Math.cos(rad), sin = Math.sin(rad);
        for (float[] p : points) {
            double u = p[i] - o[i], v = p[j] - o[j];
            p[i] = (float) (o[i] + u * cos - v * sin);
            p[j] = (float) (o[j] + u * sin + v * cos);
        }
    }

    /** Draws the model at path (a model or a plain texture) into a size x size square. */
    public void draw(GuiGraphics g, PackIO.Pack pack, String path, int x, int y, int size, float yaw) {
        Mesh mesh = meshes.computeIfAbsent(System.identityHashCode(pack) + path, k -> {
            try {
                if (!path.endsWith(".png")) return build(pack, path);
                Tex t = texture(pack, path);
                return new Mesh(List.of(), t == null ? List.of() : List.of(t));
            } catch (Exception e) { return new Mesh(List.of(), List.of()); }
        });
        for (Tex t : mesh.flat()) {
            int frame = Math.min(t.w(), t.h());
            g.blit(RenderPipelines.GUI_TEXTURED, t.id(), x, y, 0, 0, size, size, frame, frame, t.w(), t.h());
        }
        double cy = Math.cos(yaw), sy = Math.sin(yaw), cp = Math.cos(Math.PI / 6), sp = Math.sin(Math.PI / 6);
        List<Quad> quads = new ArrayList<>();
        float radius = 8;
        for (Face f : mesh.faces()) {
            float[][] s = new float[3][];
            float depth = 0;
            for (int i = 0; i < 3; i++) {
                float px = f.p()[i][0] - 8, py = f.p()[i][1] - 8, pz = f.p()[i][2] - 8;
                double rx = px * cy + pz * sy, rz = -px * sy + pz * cy;
                s[i] = new float[]{(float) rx, (float) -(py * cp - rz * sp)};
                if (i > 0) depth += (float) (py * sp + rz * cp); // the two far corners give the face centre
                radius = Math.max(radius, (float) Math.sqrt(px * px + py * py + pz * pz));
            }
            float cross = (s[1][0] - s[0][0]) * (s[2][1] - s[0][1]) - (s[1][1] - s[0][1]) * (s[2][0] - s[0][0]);
            if (cross > 0.01f) quads.add(new Quad(s, depth, f));
        }
        quads.sort(Comparator.comparingDouble(Quad::depth));
        float scale = size / (radius * 1.7f), mid = size / 2f;
        for (Quad q : quads) {
            float[][] s = q.s();
            float ox = x + mid + s[0][0] * scale, oy = y + mid + s[0][1] * scale;
            float[] uv = q.face().uv();
            Tex t = q.face().tex();
            g.pose().pushMatrix();
            g.pose().mul(new Matrix3x2f(
                    (s[1][0] - s[0][0]) * scale / 16, (s[1][1] - s[0][1]) * scale / 16,
                    (s[2][0] - s[0][0]) * scale / 16, (s[2][1] - s[0][1]) * scale / 16, ox, oy));
            int c = q.face().shade();
            g.blit(RenderPipelines.GUI_TEXTURED, t.id(), 0, 0, uv[0] * 16, uv[1] * 16, 16, 16,
                    Math.round((uv[2] - uv[0]) * 16), Math.round((uv[3] - uv[1]) * 16),
                    256, 256 * t.h() / t.w(), 0xFF000000 | c << 16 | c << 8 | c);
            g.pose().popMatrix();
        }
    }

    public void close() {
        textures.values().forEach(t -> { if (t != null) Minecraft.getInstance().getTextureManager().release(t.id()); });
        textures.clear();
        meshes.clear();
    }
}
