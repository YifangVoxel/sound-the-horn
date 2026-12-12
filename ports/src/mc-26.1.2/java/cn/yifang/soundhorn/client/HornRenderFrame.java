package cn.yifang.soundhorn.client;

import net.minecraft.client.Camera;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;

public record HornRenderFrame(Camera camera, float partialTick, PoseStack pose, SubmitNodeCollector collector) {}
