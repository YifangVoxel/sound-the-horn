package cn.yifang.soundhorn;

import com.mojang.logging.LogUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

final class HornSettingsFiles {
    private static final String FILE = "soundhorn-server.properties";
    private static final String PVP = "allowPvp";
    private static final String LEGACY_KNOCKBACK = "allowPvpKnockback";
    private static final String INHERIT = "inherit";

    private HornSettingsFiles() {}

    static Properties instance(Path configDirectory) {
        Path file = configDirectory.resolve("soundhorn").resolve(FILE);
        try {
            if (Files.notExists(file)) {
                Files.createDirectories(file.getParent());
                try (var template = HornSettingsFiles.class.getResourceAsStream("/soundhorn/server-defaults.properties")) {
                    if (template == null) throw new IOException("Missing bundled Sound the Horn! settings");
                    Files.copy(template, file);
                }
            }
        } catch (IOException error) {
            LogUtils.getLogger().error("Could not create horn instance settings at {}", file, error);
        }
        return readForStartup(file);
    }

    static Path worldDirectory(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("serverconfig");
    }

    static Properties merge(MinecraftServer server, Properties instance, Properties legacy) {
        Properties world = readForStartup(worldDirectory(server).resolve(FILE));
        Properties settings = new Properties();
        settings.putAll(instance);
        settings.putAll(legacy);
        settings.putAll(world);
        if (INHERIT.equalsIgnoreCase(world.getProperty(PVP))) {
            settings.setProperty(PVP, Integer.toString(pvpMode(instance, HornServerPolicy.PVP_DAMAGE_AND_KNOCKBACK)));
        }
        return settings;
    }

    static int pvpMode(Properties properties, int fallback) {
        return switch (properties.getProperty(PVP, "").trim().toLowerCase(java.util.Locale.ROOT)) {
            case "0", "false" -> HornServerPolicy.PVP_OFF;
            case "1" -> HornServerPolicy.PVP_DAMAGE;
            case "2" -> HornServerPolicy.PVP_DAMAGE_AND_KNOCKBACK;
            case "true" -> "false".equalsIgnoreCase(properties.getProperty(LEGACY_KNOCKBACK, "").trim())
                    ? HornServerPolicy.PVP_DAMAGE : HornServerPolicy.PVP_DAMAGE_AND_KNOCKBACK;
            default -> fallback;
        };
    }

    static void writePvp(MinecraftServer server, Integer value) throws IOException {
        Path file = worldDirectory(server).resolve(FILE);
        Properties properties = read(file);
        properties.setProperty(PVP, value == null ? INHERIT : value.toString());
        properties.remove(LEGACY_KNOCKBACK);
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "soundhorn-settings-", ".tmp");
        try {
            try (var output = Files.newBufferedWriter(temporary)) {
                properties.store(output, "Sound the Horn! World overrides. allowPvp=inherit uses the instance default.");
            }
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static Properties readForStartup(Path file) {
        try {
            Properties properties = read(file);
            if (Files.isRegularFile(file)) LogUtils.getLogger().info("Loaded horn settings from {}", file);
            return properties;
        } catch (IOException | IllegalArgumentException error) {
            LogUtils.getLogger().error("Could not load horn settings from {}", file, error);
            return new Properties();
        }
    }

    private static Properties read(Path file) throws IOException {
        Properties properties = new Properties();
        if (!Files.notExists(file)) {
            try (var input = Files.newBufferedReader(file)) { properties.load(input); }
        }
        return properties;
    }
}
