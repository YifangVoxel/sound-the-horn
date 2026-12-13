package cn.yifang.soundhorn;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

public final class HornMath {
    private static final int RANGE_RAMP_START_TICKS = 5;
    public static final int FULL_TICKS = 30;
    public static final int FOCUS_TICKS = 18;
    public static final int AUTO_FULL_TICKS = 70;
    public static final float MAX_SOUND_DISTANCE_SCALE = 1.5F;
    public static final float SCULK_VOLUME = 1.15F;
    private static final float BLAST_VOLUME = 1.25F;
    public static final int SCULK_SENSE_RADIUS = 12;
    public static final int SCULK_COLOR = 0x54E8D2;

    private HornMath() {}

    public static float charge(float ticks) {
        return unit((ticks - RANGE_RAMP_START_TICKS) / (float) (FULL_TICKS - RANGE_RAMP_START_TICKS));
    }

    public static float automaticVolume(int ticks) {
        return unit(ticks / (float) AUTO_FULL_TICKS);
    }

    public static float modulePlaybackGain(HornParts.Module module) {
        return switch (module) {
            case GARDEN -> 0.90F;
            case BLAST_ROAR -> 1.25F;
            default -> 1F;
        };
    }

    public static int soundDistance(HornParts.Module module, float volume) {
        return module == HornParts.Module.BLAST_ROAR ? 256 : Math.round(16F + 48F * unit(volume));
    }

    public static double range(HornParts.Module module, float charge) {
        return switch (module) {
            case BASIC -> 3 + 6 * charge;
            case WHALE -> 3.5 + 5.5 * charge;
            case ELECTRIC -> 5 + 11 * charge;
            case BASS -> 2 + 4.5 * charge;
            case GARDEN, REVERSE, BLAST_ROAR -> 0;
        };
    }

    public static double halfAngle(HornParts.Module module, float charge) {
        return Math.toRadians(switch (module) {
            case BASIC -> 20 + 20 * charge;
            case WHALE -> 25 + 20 * charge;
            case BASS -> 38 + 12 * charge;
            case ELECTRIC, GARDEN, REVERSE, BLAST_ROAR -> 0;
        });
    }

    public static float damage(HornParts.Module module, float charge, float volume) {
        return damage(module, charge, volume, false);
    }

    public static float damage(HornParts.Module module, float charge, float volume, boolean sculk) {
        return switch (module) {
            case BASIC -> (3 + 3 * charge) * (1 + volume);
            case WHALE -> 5;
            case ELECTRIC -> scaled(6 + 3 * charge, 12 + 6 * charge, volume, sculk);
            case BASS -> scaled(3 + 2 * charge, 6 + 4 * charge, volume, sculk);
            case GARDEN -> 4;
            case BLAST_ROAR -> scaled(20, 150, blastPower(volume), sculk);
            case REVERSE -> 0;
        };
    }

    public static float unit(float value) {
        return Math.max(0F, Math.min(1F, value));
    }

    /** Preserve the minimum and scale the full-volume endpoint for the sculk horn. */
    public static float scaled(float min, float max, float volume, boolean sculk) {
        return min + (max * (sculk ? SCULK_VOLUME : 1F) - min) * volume;
    }

    public static double sculkRadius(float volume) { return 1.5 + volume; }
    public static double sculkLength(float volume) { return 5 + 7 * volume; }
    public static float sculkDamage(float volume) { return 4 + 11 * volume; }
    public static double gardenRadius(float volume, boolean sculk) { return scaled(3, 8, volume, sculk); }

    public static float volumeLimit(HornParts.Module module, boolean sculk) {
        float extra = sculk ? SCULK_VOLUME - 1F : 0F;
        if (module == HornParts.Module.BLAST_ROAR) extra += BLAST_VOLUME - 1F;
        return 1F + extra;
    }

    public static float blastOutput(float volume) { return BLAST_VOLUME * volume; }
    public static float blastPower(float volume) { return unit(blastOutput(volume)); }
    public static double blastRadius(float volume, boolean sculk) { return scaled(8, 30, blastPower(volume), sculk); }
    public static double blastLength(float volume, boolean sculk) { return scaled(75, 150, blastPower(volume), sculk); }
    public static double blastCraterRadius(float volume, boolean sculk) { return scaled(20, 64, blastPower(volume), sculk); }

    public static Direction blastCraterFace(Vec3 forward, Direction hitFace) {
        return forward.y <= -0.25 ? Direction.UP : hitFace;
    }

    public static double reverseSpeed(float volume, boolean sculk) { return scaled(1.2F, 2.1F, volume, sculk); }
}
