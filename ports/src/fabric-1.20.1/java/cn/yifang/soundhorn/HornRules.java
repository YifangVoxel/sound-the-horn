package cn.yifang.soundhorn;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;

import java.util.EnumMap;
import java.util.Map;
import java.util.Properties;
import java.util.function.Supplier;

final class HornRules {
    private static final Map<HornParts.Module, ModuleRule> DEFAULT_MODULES = Map.of(
            HornParts.Module.BASIC, new ModuleRule(true, 70, 1),
            HornParts.Module.WHALE, new ModuleRule(true, 80, 1),
            HornParts.Module.ELECTRIC, new ModuleRule(true, 100, 2),
            HornParts.Module.BASS, new ModuleRule(true, 70, 1),
            HornParts.Module.GARDEN, new ModuleRule(true, 120, 1),
            HornParts.Module.REVERSE, new ModuleRule(true, 180, 2),
            HornParts.Module.BLAST_ROAR, new ModuleRule(true, 600, 30));
    private static final String DEFAULT_TARGETS = "soundhorn:extra_targets";
    private static final String DEFAULT_PLANTS = "soundhorn:garden_plants";

    private static volatile Settings settings = defaults();

    static final Supplier<Boolean> ALLOW_MIC = () -> settings.allowMicrophone;
    static final Supplier<Boolean> ALLOW_FRIENDLY_MOBS = () -> settings.allowFriendlyMobs;

    static boolean allowRecordedTapes() { return settings.allowRecordedTapes; }
    static int recordingUploadInterval() { return settings.recordingInterval; }
    static int maxWorldRecordings() { return settings.maxRecordings; }

    private HornRules() {}

    static void load(MinecraftServer server) {
        Properties instance = HornSettingsFiles.instance(FabricLoader.getInstance().getConfigDir());
        Properties properties = HornSettingsFiles.merge(server, instance, new Properties());
        HornServerPolicy.load(instance, properties);
        var modules = new EnumMap<HornParts.Module, ModuleRule>(HornParts.Module.class);
        DEFAULT_MODULES.forEach((module, rule) -> {
            String key = "modules." + module.key() + ".";
            modules.put(module, new ModuleRule(
                    module == HornParts.Module.BASIC || bool(properties, key + "enabled", true),
                    (int) number(properties, key + "cooldownTicks", rule.cooldown, 0, 1200),
                    (int) number(properties, key + "durabilityCost", rule.durability, 0, 192)));
        });
        settings = new Settings(bool(properties, "allowMicrophone", true),
                (float) number(properties, "maxMicrophoneOutput", 1, 0, 1),
                bool(properties, "allowFriendlyMobs", true),
                tag(properties, "extraTargets", DEFAULT_TARGETS), tag(properties, "gardenPlants", DEFAULT_PLANTS),
                Map.copyOf(modules), bool(properties, "allowRecordedTapes", true),
                (int) number(properties, "recordingUploadIntervalSeconds", 3, 1, 60),
                (int) number(properties, "maxWorldRecordings", 1024, 1, 10000));
    }

    private static boolean bool(Properties properties, String key, boolean fallback) {
        String value = properties.getProperty(key);
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        return fallback;
    }

    private static double number(Properties properties, String key, double fallback, double min, double max) {
        try {
            double value = Double.parseDouble(properties.getProperty(key, Double.toString(fallback)));
            if (Double.isFinite(value) && value >= min && value <= max) return value;
        } catch (NumberFormatException ignored) {
            // Retain the documented default when an administrator enters an invalid value.
        }
        return fallback;
    }

    private static ResourceLocation tag(Properties properties, String key, String fallback) {
        ResourceLocation id = ResourceLocation.tryParse(properties.getProperty(key, fallback));
        return id == null ? new ResourceLocation(fallback) : id;
    }

    static void reset() {
        settings = defaults();
        HornServerPolicy.reset();
    }
    private static Settings defaults() {
        return new Settings(true, 1F, true, new ResourceLocation(DEFAULT_TARGETS),
                new ResourceLocation(DEFAULT_PLANTS), DEFAULT_MODULES, true, 3, 1024);
    }

    static boolean enabled(HornParts.Module module) { return settings.modules.get(module).enabled; }
    static int cooldown(HornParts.Module module) { return settings.modules.get(module).cooldown; }
    static int durability(HornParts.Module module) { return settings.modules.get(module).durability; }
    static float microphoneOutput(float input) { return Math.min(input, settings.microphoneCap); }
    static TagKey<EntityType<?>> extraTargets() { return TagKey.create(Registries.ENTITY_TYPE, settings.targets); }
    static TagKey<Block> gardenPlants() { return TagKey.create(Registries.BLOCK, settings.plants); }

    private record ModuleRule(boolean enabled, int cooldown, int durability) {}
    private record Settings(boolean allowMicrophone, float microphoneCap, boolean allowFriendlyMobs,
                             ResourceLocation targets, ResourceLocation plants,
                            Map<HornParts.Module, ModuleRule> modules, boolean allowRecordedTapes,
                            int recordingInterval, int maxRecordings) {}
}
