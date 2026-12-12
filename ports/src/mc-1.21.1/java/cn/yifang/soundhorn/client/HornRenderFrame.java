package cn.yifang.soundhorn.client;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.culling.Frustum;
import org.joml.Matrix4f;

record HornRenderFrame(Camera camera, float partialTick, Matrix4f modelView, Matrix4f projectionMatrix, Frustum frustum) {}
