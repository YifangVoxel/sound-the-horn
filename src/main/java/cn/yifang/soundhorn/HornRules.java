package cn.yifang.soundhorn;

import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.toml.TomlParser;
import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;

import java.io.IOException;
import java.nio.file.Files;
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
        Properties instance = HornSettingsFiles.instance(FMLPaths.CONFIGDIR.get());
        Properties properties = HornSettingsFiles.merge(server, instance, legacySettings(server));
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

    private static Properties legacySettings(MinecraftServer server) {
        var file = HornSettingsFiles.worldDirectory(server).resolve("soundhorn-server.toml");
        Properties properties = new Properties();
        if (Files.notExists(file)) return properties;
        try (var input = Files.newBufferedReader(file)) {
            copyLegacy(new TomlParser().parse(input), "", properties);
            String blastCost = "modules.blast_roar.durabilityCost";
            if ("2".equals(properties.getProperty(blastCost))) properties.setProperty(blastCost, "30");
            LogUtils.getLogger().info("Loaded previous Forge horn settings from {}", file);
        } catch (IOException | RuntimeException error) {
            LogUtils.getLogger().error("Could not load previous Forge horn settings from {}", file, error);
        }
        return properties;
    }

    private static void copyLegacy(Config section, String prefix, Properties properties) {
        section.valueMap().forEach((key, value) -> {
            if (value instanceof Config child) copyLegacy(child, prefix + key + ".", properties);
            else properties.setProperty(prefix + key, String.valueOf(value));
        });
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
