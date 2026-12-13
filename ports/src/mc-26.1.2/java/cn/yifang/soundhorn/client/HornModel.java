package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornParts;
import cn.yifang.soundhorn.SoundHorn;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4fc;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class HornModel implements ItemModel.Unbaked {
    public static final MapCodec<HornModel> CODEC = MapCodec.unit(new HornModel());
    private static final Identifier DISPLAY = Identifier.fromNamespaceAndPath(SoundHorn.ID, "item/horn_body");

    @Override public MapCodec<HornModel> type() { return CODEC; }

    @Override public void resolveDependencies(ResolvableModel.Resolver resolver) {
        resolver.markDependency(DISPLAY);
    }

    @Override
    public ItemModel bake(ItemModel.BakingContext ctx, Matrix4fc transform) {
        var baker = ctx.blockModelBaker();
        var display = baker.getModel(DISPLAY);
        Mesh copper = bakeMesh(ctx, "horn_body", "horn_model");
        Mesh sculk = bakeMesh(ctx, "horn_sculk_body", "horn_sculk_model");
        return (state, stack, resolver, view, level, owner, seed) -> {
            Mesh mesh = HornParts.isSculk(stack) ? sculk : copper;
            state.appendModelIdentityElement(mesh);
            var layer = state.newLayer();
            layer.setExtents(mesh::extents);
            var pose = new com.mojang.blaze3d.vertex.PoseStack();
            // LayerRenderState applies NO_TRANSFORM before this matrix, translating by -0.5.
            // Move that centering step after the authored rotation and scale, as in Forge 1.20.1.
            pose.translate(0.5F, 0.5F, 0.5F);
            var entity = owner == null ? null : owner.asLivingEntity();
            if (entity != null && entity.getMainHandItem().is(SoundHorn.HORN.get())
                    && view.leftHand() == (entity.getMainArm() == HumanoidArm.LEFT)
                    && HornPose.transformHeld(entity, view, pose, view.leftHand())) {
                pose.translate(-0.5F, -0.5F, -0.5F);
                layer.setLocalTransform(pose.last().pose().mul(transform));
                state.setAnimated();
            } else {
                layer.setLocalTransform(transform);
                layer.setItemTransform(display.getTopTransforms().getTransform(view));
            }
            layer.setUsesBlockLight(display.getTopGuiLight() == UnbakedModel.GuiLight.SIDE);
            layer.setParticleMaterial(mesh.material());
            if (stack.hasFoil()) {
                layer.setFoilType(ItemStackRenderState.FoilType.STANDARD);
                state.appendModelIdentityElement(ItemStackRenderState.FoilType.STANDARD);
                state.setAnimated();
            }
            layer.prepareQuadList().addAll(mesh.quads());
        };
    }

    private static Mesh bakeMesh(ItemModel.BakingContext ctx, String obj, String texture) {
        var material = ctx.blockModelBaker().materials().get(
                new Material(Identifier.fromNamespaceAndPath(SoundHorn.ID, "item/" + texture)), () -> SoundHorn.ID + ":" + obj);
        List<BakedQuad> quads = read(obj).stream().map(face -> bake(face, material)).toList();
        return new Mesh(material, quads, CuboidItemModelWrapper.computeExtents(quads));
    }

    private record Mesh(Material.Baked material, List<BakedQuad> quads, Vector3fc[] extents) {}

    private record Point(Vector3f position, Vector2f uv) {}

    private static List<List<Point>> read(String name) {
        String path = "/assets/soundhorn/models/item/" + name + ".obj";
        List<Vector3f> positions = new ArrayList<>();
        List<Vector2f> coordinates = new ArrayList<>();
        List<List<Point>> faces = new ArrayList<>();
        try (var reader = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(HornModel.class.getResourceAsStream(path), path), StandardCharsets.UTF_8))) {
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
        } catch (IOException error) {
            throw new IllegalStateException("Could not read " + path, error);
        }
        return List.copyOf(faces);
    }

    private static BakedQuad bake(List<Point> face, Material.Baked material) {
        Vector3f a = face.get(0).position();
        Vector3f b = face.get(1).position();
        Vector3f c = face.get(2).position();
        Vector3f d = face.get(3).position();
        Vector3f normal = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
        var sprite = material.sprite();
        var info = BakedQuad.MaterialInfo.of(material, sprite.transparency(), -1, true, 0);
        return new BakedQuad(a, b, c, d, uv(face.get(0), sprite), uv(face.get(1), sprite),
                uv(face.get(2), sprite), uv(face.get(3), sprite), Direction.getApproximateNearest(normal.x, normal.y, normal.z), info);
    }

    private static long uv(Point point, TextureAtlasSprite sprite) {
        // Both shared OBJ textures use the top edge as V = 0.
        return UVPair.pack(sprite.getU(point.uv().x), sprite.getV(point.uv().y));
    }
}
