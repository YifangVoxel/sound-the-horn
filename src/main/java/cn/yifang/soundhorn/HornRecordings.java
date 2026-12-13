package cn.yifang.soundhorn;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

final class HornRecordings {
    private static final byte[] NO_AUDIO = new byte[0];
    private static final long UPLOAD_TIMEOUT = TimeUnit.SECONDS.toNanos(10);
    private static final long PLAY_INTERVAL = TimeUnit.MILLISECONDS.toNanos(300);
    private static final Map<ServerPlayer, PlayerState> PLAYERS = new WeakHashMap<>();

    private HornRecordings() {}

    static void clear() { PLAYERS.clear(); }

    static void receive(ServerPlayer player, TapePackets.Upload chunk, Consumer<UUID> acknowledge,
                        Consumer<String> error) {
        if (!chunk.valid() || player.isSpectator() || !player.isAlive()) return;
        final boolean importing = chunk.menu() == TapePackets.Upload.IMPORT;
        if (!HornRules.allowRecordedTapes()) {
            if (chunk.offset() == 0 && !importing) error.accept("record.soundhorn.disabled");
            return;
        }
        HornMenu menu = currentMenu(player);
        if (importing ? moduleFor(player, menu, chunk.id()) == null
                : menu == null || menu.containerId != chunk.menu()
                        || !menu.canWriteRecording(player)) {
            if (chunk.offset() == 0 && !importing) error.accept("record.soundhorn.slot_changed");
            return;
        }

        var state = PLAYERS.computeIfAbsent(player, ignored -> new PlayerState());
        long now = System.nanoTime();
        if (chunk.offset() == 0) {
            Path destination = file(player, chunk.id());
            if (Files.exists(destination)) {
                if (importing && read(destination).length != 0) acknowledge.accept(chunk.id());
                else if (!importing) error.accept("record.soundhorn.save_failed");
                return;
            }
            if (state.lastUpload != 0 && now - state.lastUpload < TimeUnit.SECONDS.toNanos(HornRules.recordingUploadInterval())) {
                if (!importing) error.accept("record.soundhorn.upload_wait");
                return;
            }
            state.lastUpload = now;
            state.upload = new Upload(chunk.id(), menu, chunk.menu(), now);
        }
        var upload = state.upload;
        if (upload == null || upload.menu.get() != menu || upload.slot != chunk.menu() || !upload.id.equals(chunk.id())
                || now - upload.started > UPLOAD_TIMEOUT || upload.received != chunk.offset()) return;
        if (!importing && upload.blankTape != menu.getSlot(HornParts.TAPE_SLOT).getItem()) {
            state.upload = null;
            error.accept("record.soundhorn.slot_changed");
            return;
        }
        System.arraycopy(chunk.data(), 0, upload.audio, upload.received, chunk.data().length);
        upload.received += chunk.data().length;
        if (upload.received != upload.audio.length) return;
        state.upload = null;

        Path destination = file(player, upload.id);
        try {
            if (!save(destination, upload.audio)) {
                if (!importing) error.accept("record.soundhorn.storage_full");
                return;
            }
            if (!importing && !menu.writeRecording(player, upload.id)) {
                Files.deleteIfExists(destination);
                error.accept("record.soundhorn.slot_changed");
                return;
            }
            acknowledge.accept(upload.id);
        } catch (IOException | java.io.UncheckedIOException failure) {
            LogUtils.getLogger().warn("Could not save horn tape {}", upload.id, failure);
            if (!importing) error.accept("record.soundhorn.save_failed");
        }
    }

    static void preview(ServerPlayer player, TapePackets.Preview request, Consumer<TapePackets.Audio> send) {
        if (request.request() <= 0 || !HornRules.allowRecordedTapes() || !player.isAlive()) return;
        var state = PLAYERS.computeIfAbsent(player, ignored -> new PlayerState());
        long now = System.nanoTime();
        if (state.lastPreview != 0 && now - state.lastPreview < PLAY_INTERVAL) return;
        state.lastPreview = now;
        var module = moduleFor(player, currentMenu(player), request.id());
        byte[] audio = module == null ? NO_AUDIO : read(file(player, request.id()));
        send.accept(new TapePackets.Audio(request.request(), module == null ? HornParts.Module.BASIC : module,
                1F, player.getId(), 16, Vec3.ZERO, audio));
    }

    static void play(ServerPlayer player, UUID id, HornParts.Module module, float pitch, int distance,
                     Iterable<ServerPlayer> listeners, BiConsumer<ServerPlayer, TapePackets.Audio> send) {
        if (!HornRules.allowRecordedTapes()) return;
        var state = PLAYERS.computeIfAbsent(player, ignored -> new PlayerState());
        long now = System.nanoTime();
        if (state.lastRelease != 0 && now - state.lastRelease < PLAY_INTERVAL) return;
        state.lastRelease = now;
        byte[] audio = read(file(player, id));
        if (audio.length == 0) return;
        Vec3 origin = player.getEyePosition();
        var packet = new TapePackets.Audio(TapePackets.Audio.RELEASE, module, pitch, player.getId(), distance, origin, audio);
        double maximum = distance * HornMath.MAX_SOUND_DISTANCE_SCALE;
        for (ServerPlayer listener : listeners) {
            if (listener.getEyePosition().distanceToSqr(origin) <= maximum * maximum) send.accept(listener, packet);
        }
    }

    private static HornMenu currentMenu(ServerPlayer player) {
        return player.containerMenu instanceof HornMenu menu && menu.stillValid(player) ? menu : null;
    }

    private static HornParts.Module moduleFor(ServerPlayer player, HornMenu menu, UUID id) {
        if (menu != null && id.equals(RecordedTapeItem.id(menu.getSlot(HornParts.TAPE_SLOT).getItem()))) {
            return HornParts.module(menu.copyHorn());
        }
        var held = player.getMainHandItem();
        if (id.equals(RecordedTapeItem.id(HornParts.get(held, HornParts.TAPE_SLOT)))) return HornParts.module(held);
        return id.equals(HornManual.recording(player)) ? HornParts.Module.BASIC : null;
    }

    private static Path file(ServerPlayer player, UUID id) {
        return player.level().getServer().getWorldPath(LevelResource.ROOT)
                .resolve("soundhorn-recordings").resolve(id + ".pcm");
    }

    private static byte[] read(Path file) {
        try (var input = Files.newInputStream(file)) {
            byte[] audio = input.readNBytes(TapePackets.AUDIO_BYTES + 1);
            return audio.length == TapePackets.AUDIO_BYTES ? audio : NO_AUDIO;
        } catch (IOException failure) {
            return NO_AUDIO;
        }
    }

    private static boolean save(Path file, byte[] audio) throws IOException {
        Path directory = Files.createDirectories(file.getParent());
        int limit = HornRules.maxWorldRecordings();
        try (var paths = Files.list(directory)) {
            if (paths.filter(path -> path.getFileName().toString().endsWith(".pcm")).limit(limit).count() >= limit) {
                return false;
            }
        }
        if (Files.exists(file)) return false;
        Path temporary = Files.createTempFile(directory, "tape-", ".tmp");
        try {
            Files.write(temporary, audio);
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, file);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
        return true;
    }

    private static final class PlayerState {
        Upload upload;
        long lastUpload;
        long lastRelease;
        long lastPreview;
    }

    private static final class Upload {
        final UUID id;
        final WeakReference<HornMenu> menu;
        final ItemStack blankTape;
        final int slot;
        final long started;
        final byte[] audio = new byte[TapePackets.AUDIO_BYTES];
        int received;

        Upload(UUID id, HornMenu menu, int slot, long started) {
            this.id = id;
            this.menu = new WeakReference<>(menu);
            this.blankTape = slot == TapePackets.Upload.IMPORT ? ItemStack.EMPTY : menu.getSlot(HornParts.TAPE_SLOT).getItem();
            this.slot = slot;
            this.started = started;
        }
    }
}
