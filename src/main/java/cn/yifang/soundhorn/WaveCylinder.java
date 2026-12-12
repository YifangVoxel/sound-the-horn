package cn.yifang.soundhorn;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import javax.annotation.Nullable;

record WaveCylinder(Vec3 origin, Vec3 forward, double radius, double length) {
    boolean contains(double x, double y, double z) {
        double dx = x - origin.x;
        double dy = y - origin.y;
        double dz = z - origin.z;
        double depth = dx * forward.x + dy * forward.y + dz * forward.z;
        return depth >= 0 && depth <= length
                && dx * dx + dy * dy + dz * dz - depth * depth <= radius * radius;
    }

    @Nullable Vec3 hitPoint(AABB box) {
        Vec3 center = box.getCenter();
        if (contains(center.x, center.y, center.z)) return center;
        Vec3 end = origin.add(forward.scale(length));
        if (box.contains(origin)) return origin;
        var directHit = box.clip(origin, end);
        if (directHit.isPresent()) return directHit.get();

        double depth = Mth.clamp(center.subtract(origin).dot(forward), 0, length);
        Vec3 axis = origin.add(forward.scale(depth));
        Vec3 closest = new Vec3(Mth.clamp(axis.x, box.minX, box.maxX), Mth.clamp(axis.y, box.minY, box.maxY),
                Mth.clamp(axis.z, box.minZ, box.maxZ));
        if (contains(closest.x, closest.y, closest.z)) return closest;
        // Near the end caps, the center and the closest point can both lie outside the valid depth.
        for (int corner = 0; corner < 8; corner++) {
            double x = (corner & 1) == 0 ? box.minX : box.maxX;
            double y = (corner & 2) == 0 ? box.minY : box.maxY;
            double z = (corner & 4) == 0 ? box.minZ : box.maxZ;
            if (contains(x, y, z)) return new Vec3(x, y, z);
        }
        return null;
    }

    AABB bounds() {
        Vec3 end = origin.add(forward.scale(length));
        return new AABB(origin, end).inflate(
                radius * Math.sqrt(Math.max(0, 1 - forward.x * forward.x)),
                radius * Math.sqrt(Math.max(0, 1 - forward.y * forward.y)),
                radius * Math.sqrt(Math.max(0, 1 - forward.z * forward.z)));
    }
}
