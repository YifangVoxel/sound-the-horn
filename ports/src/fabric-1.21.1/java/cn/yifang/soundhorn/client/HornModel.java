package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.SoundHorn;
import com.mojang.logging.LogUtils;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

final class HornModel {
    private static final ModelResourceLocation COPPER = new ModelResourceLocation(SoundHorn.id("horn"), "inventory");
    private static final ResourceLocation SCULK = SoundHorn.id("item/horn_sculk");

    private HornModel() {}

    static void register() {
        PreparableModelLoadingPlugin.register((resources, executor) -> CompletableFuture.supplyAsync(() ->
                new Meshes(read(resources, "horn_body"), read(resources, "horn_sculk_body")), executor),
                (meshes, context) -> context.modifyModelAfterBake().register((model, bake) -> {
                    if (model == null) return null;
                    boolean sculk = SCULK.equals(bake.resourceId());
                    if (!sculk && !COPPER.equals(bake.topLevelId()) && !SoundHorn.id("item/horn").equals(bake.resourceId())) return model;
                    var faces = sculk ? meshes.sculk : meshes.copper;
                    if (faces.isEmpty()) return model;
                    var texture = new Material(TextureAtlas.LOCATION_BLOCKS,
                            SoundHorn.id(sculk ? "item/horn_sculk_model" : "item/horn_model"));
                    var sprite = bake.textureGetter().apply(texture);
                    return new MeshModel(model, sprite, faces.stream().map(face -> bake(face, sprite)).toList());
                }));
    }

    private record Point(Vector3f position, Vector2f uv) {}
    private record Meshes(List<List<Point>> copper, List<List<Point>> sculk) {}

    private static List<List<Point>> read(ResourceManager resources, String name) {
        var id = SoundHorn.id("models/item/" + name + ".obj");
        List<Vector3f> positions = new ArrayList<>();
        List<Vector2f> coordinates = new ArrayList<>();
        List<List<Point>> faces = new ArrayList<>();
        try (var reader = resources.openAsReader(id)) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.strip().split("\\s+");
                switch (parts[0]) {
                    case "v" -> positions.add(new Vector3f(Float.parseFloat(parts[1]),
                            Float.parseFloat(parts[2]), Float.parseFloat(parts[3])));
                    case "vt" -> coordinates.add(new Vector2f(Float.parseFloat(parts[1]), Float.parseFloat(parts[2])));
                    case "f" -> {
                        List<Point> face = new ArrayList<>(4);
                        for (int i = 1; i < parts.length; i++) {
                            String[] indexes = parts[i].split("/");
                            face.add(new Point(positions.get(Integer.parseInt(indexes[0]) - 1),
                                    coordinates.get(Integer.parseInt(indexes[1]) - 1)));
                        }
                        if (face.size() == 4) faces.add(face);
                    }
                }
            }
        } catch (IOException | RuntimeException error) {
            LogUtils.getLogger().error("Could not load horn model {}", id, error);
            return List.of();
        }
        return List.copyOf(faces);
    }

    private static BakedQuad bake(List<Point> face, TextureAtlasSprite sprite) {
        var origin = face.get(0).position;
        var normal = new Vector3f(face.get(1).position).sub(origin)
                .cross(new Vector3f(face.get(2).position).sub(origin)).normalize();
        int packedNormal = ((byte) (normal.x * 127) & 255) | (((byte) (normal.y * 127) & 255) << 8)
                | (((byte) (normal.z * 127) & 255) << 16);
        int[] vertices = new int[32];
        for (int i = 0; i < face.size(); i++) {
            Point point = face.get(i);
            int offset = i * 8;
            vertices[offset] = Float.floatToRawIntBits(point.position.x);
            vertices[offset + 1] = Float.floatToRawIntBits(point.position.y);
            vertices[offset + 2] = Float.floatToRawIntBits(point.position.z);
            vertices[offset + 3] = -1;
            vertices[offset + 4] = Float.floatToRawIntBits(sprite.getU(point.uv.x));
            // The shared horn OBJ files use the texture's top edge as V = 0.
            vertices[offset + 5] = Float.floatToRawIntBits(sprite.getV(point.uv.y));
            vertices[offset + 7] = packedNormal;
        }
        return new BakedQuad(vertices, -1, Direction.getNearest(normal.x, normal.y, normal.z), sprite, true);
    }

    private record MeshModel(BakedModel parent, TextureAtlasSprite sprite, List<BakedQuad> faces) implements BakedModel {
        @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
            return side == null ? faces : List.of();
        }
        @Override public boolean useAmbientOcclusion() { return parent.useAmbientOcclusion(); }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return parent.usesBlockLight(); }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return sprite; }
        @Override public ItemTransforms getTransforms() { return parent.getTransforms(); }
        @Override public ItemOverrides getOverrides() { return parent.getOverrides(); }
    }
}
