package cn.yifang.soundhorn;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.event.config.ModConfigEvent;

import java.util.EnumMap;
import java.util.Map;

final class HornRules {
    private static final int BLAST_DURABILITY = 30;
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();
    static final ForgeConfigSpec.BooleanValue ALLOW_MIC = BUILDER
            .comment("Allow the microphone to control output. False uses only server-measured charge time.")
            .define("allowMicrophone", true);
    private static final ForgeConfigSpec.BooleanValue ALLOW_RECORDED_TAPES = BUILDER
            .comment("Allow recording and playback of custom tapes in this world.")
            .define("allowRecordedTapes", true);
    private static final ForgeConfigSpec.IntValue RECORDING_INTERVAL = BUILDER
            .defineInRange("recordingUploadIntervalSeconds", 3, 1, 60);
    private static final ForgeConfigSpec.IntValue MAX_RECORDINGS = BUILDER
            .defineInRange("maxWorldRecordings", 1024, 1, 10000);

    static boolean allowRecordedTapes() { return ALLOW_RECORDED_TAPES.get(); }
    static int recordingUploadInterval() { return RECORDING_INTERVAL.get(); }
    static int maxWorldRecordings() { return MAX_RECORDINGS.get(); }

    private static final ForgeConfigSpec.DoubleValue MIC_CAP = BUILDER
            .comment("Maximum effective microphone output (0 to 1). Keyboard output is independent.")
            .defineInRange("maxMicrophoneOutput", 1.0, 0.0, 1.0);
    static final ForgeConfigSpec.BooleanValue ALLOW_PVP = BUILDER
            .comment("Allow damage to other players where vanilla PvP and team rules permit it.")
            .define("allowPvp", false);
    static final ForgeConfigSpec.BooleanValue ALLOW_PVP_KNOCKBACK = BUILDER
            .comment("Allow the extra horn knockback on players. Requires allowPvp.")
            .define("allowPvpKnockback", true);
    static final ForgeConfigSpec.BooleanValue ALLOW_FRIENDLY_MOBS = BUILDER
            .comment("Allow combat waves to hit passive and neutral mobs, including tamed mobs.")
            .define("allowFriendlyMobs", true);
    private static final ForgeConfigSpec.ConfigValue<String> TARGET_TAG = tag("extraTargets", "soundhorn:extra_targets",
            "Extra living entity types the horn can affect. With allowFriendlyMobs off, teams and tamed pets are protected.");
    private static final ForgeConfigSpec.ConfigValue<String> PLANT_TAG = tag("gardenPlants", "soundhorn:garden_plants",
            "Allowed grasses and crops for the Full Distortion module.");
    private static final Map<HornParts.Module, ModuleRule> MODULES = new EnumMap<>(HornParts.Module.class);
    static final ForgeConfigSpec SPEC;

    static {
        BUILDER.push("modules");
        module(HornParts.Module.BASIC, 70, 1);
        module(HornParts.Module.WHALE, 80, 1);
        module(HornParts.Module.ELECTRIC, 100, 2);
        module(HornParts.Module.BASS, 70, 1);
        module(HornParts.Module.GARDEN, 120, 1);
        module(HornParts.Module.REVERSE, 180, 2);
        module(HornParts.Module.BLAST_ROAR, 600, BLAST_DURABILITY);
        BUILDER.pop();
        SPEC = BUILDER.build();
    }

    private HornRules() {}

    private static ForgeConfigSpec.ConfigValue<String> tag(String key, String defaultTag, String comment) {
        return BUILDER.comment(comment).define(key, defaultTag,
                value -> value instanceof String name && ResourceLocation.tryParse(name) != null && !name.isBlank());
    }

    private static void module(HornParts.Module module, int cooldown, int durability) {
        BUILDER.push(module.key());
        var enabled = module == HornParts.Module.BASIC ? null : BUILDER.define("enabled", true);
        var cooldownTicks = BUILDER.defineInRange("cooldownTicks", cooldown, 0, 1200);
        var durabilityCost = BUILDER.defineInRange("durabilityCost", durability, 0, 192);
        MODULES.put(module, new ModuleRule(enabled, cooldownTicks, durabilityCost));
        BUILDER.pop();
    }

    static void migrateBlastDurability(ModConfigEvent.Loading event) {
        var config = event.getConfig();
        if (config.getSpec() != SPEC) return;
        String path = "modules.blast_roar.durabilityCost";
        var data = config.getConfigData();
        if (Integer.valueOf(2).equals(data.get(path))) {
            data.set(path, BLAST_DURABILITY);
            config.save();
        }
    }

    static boolean enabled(HornParts.Module module) {
        var enabled = MODULES.get(module).enabled();
        return enabled == null || enabled.get();
    }

    static int cooldown(HornParts.Module module) { return MODULES.get(module).cooldown().get(); }
    static int durability(HornParts.Module module) { return MODULES.get(module).durability().get(); }
    static float microphoneOutput(float input) { return Math.min(input, MIC_CAP.get().floatValue()); }

    static TagKey<EntityType<?>> extraTargets() {
        return TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation(TARGET_TAG.get()));
    }

    static TagKey<Block> gardenPlants() {
        return TagKey.create(Registries.BLOCK, new ResourceLocation(PLANT_TAG.get()));
    }

    private record ModuleRule(ForgeConfigSpec.BooleanValue enabled, ForgeConfigSpec.IntValue cooldown,
                              ForgeConfigSpec.IntValue durability) {}
}
