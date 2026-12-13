package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornMath;
import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;
import cn.yifang.soundhorn.TapePackets;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

final class MicInput {
    private static final Logger LOG = LogUtils.getLogger();
    static final AudioFormat FORMAT = new AudioFormat(TapePackets.SAMPLE_RATE, 16, 1, true, false);
    private static final int TAPE_SECONDS = TapePackets.SECONDS;
    static final int TAPE_BYTES = TapePackets.AUDIO_BYTES;
    private static final DataLine.Info LINE = new DataLine.Info(TargetDataLine.class, FORMAT);
    private static final int CALIBRATION_VERSION = 2;
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("soundhorn-input.properties");
    private static final List<Device> DEVICES = new ArrayList<>();
    private static Capture capture;
    static boolean enabled = true;
    static boolean muted;
    static float sensitivity = 1F;
    static float playbackVolume = 1F;
    static float soundDistanceScale = 1F;
    static int device;
    private static final float DEFAULT_FLOOR = -52, DEFAULT_VOICE = -23, DEFAULT_CEILING = -15;
    private static final List<Calibration> CALIBRATIONS = new ArrayList<>();
    private static final List<Calibration> MIGRATED = new ArrayList<>();
    private static Calibration calibration = new Calibration(DEFAULT_FLOOR, DEFAULT_VOICE, DEFAULT_CEILING);
    static boolean needsCalibration;

    static {
        DEVICES.add(new Device("System default", null));
        try {
            for (Mixer.Info info : AudioSystem.getMixerInfo()) {
                if (AudioSystem.getMixer(info).isLineSupported(LINE)) DEVICES.add(new Device(info.getName(), info));
            }
        } catch (RuntimeException error) {
            LOG.debug("Could not list Sound Horn microphone devices", error);
        }
        for (int i = 0; i < DEVICES.size(); i++) {
            CALIBRATIONS.add(null);
            MIGRATED.add(null);
        }
        Properties props = new Properties();
        if (Files.isRegularFile(FILE)) {
            try (var reader = Files.newBufferedReader(FILE)) {
                props.load(reader);
                enabled = Boolean.parseBoolean(props.getProperty("enabled", "true"));
                sensitivity = readSetting(props, "sensitivity", 0.5F, 1.5F);
                playbackVolume = readSetting(props, "playbackVolume", 0F, 1F);
                soundDistanceScale = readSetting(props, "soundDistanceScale", 0.5F, HornMath.MAX_SOUND_DISTANCE_SCALE);
                String name = props.getProperty("device");
                for (int i = 0; i < DEVICES.size(); i++) if (DEVICES.get(i).name.equals(name)) device = i;
                if (Integer.toString(CALIBRATION_VERSION).equals(props.getProperty("version"))) {
                    for (int i = 0; i < DEVICES.size(); i++) {
                        String value = props.getProperty(deviceKey(i));
                        if (value != null) CALIBRATIONS.set(i, Calibration.parse(value));
                        String migrated = props.getProperty(deviceKey(i) + ".migration");
                        if (migrated != null) MIGRATED.set(i, Calibration.parse(migrated));
                    }
                    loadDeviceCalibration();
                } else {
                    Calibration legacy = Calibration.parse(props.getProperty("floor", "-52") + ","
                            + props.getProperty("ceiling", "-23") + "," + props.getProperty("ceiling", "-23"));
                    if (legacy != null) {
                        float voice = Math.min(-7, legacy.voice);
                        calibration = new Calibration(Math.min(legacy.floor, voice - 4), voice, Math.min(0, voice + 8));
                        MIGRATED.set(device, calibration);
                    }
                    needsCalibration = true;
                }
            } catch (IOException | IllegalArgumentException error) {
                LOG.warn("Could not load Sound Horn microphone settings", error);
            }
        }
    }

    static void save() {
        Properties props = new Properties();
        props.setProperty("enabled", Boolean.toString(enabled));
        props.setProperty("sensitivity", Float.toString(sensitivity));
        props.setProperty("playbackVolume", Float.toString(playbackVolume));
        props.setProperty("soundDistanceScale", Float.toString(soundDistanceScale));
        props.setProperty("device", deviceName());
        props.setProperty("version", Integer.toString(CALIBRATION_VERSION));
        for (int i = 0; i < DEVICES.size(); i++) {
            Calibration stored = CALIBRATIONS.get(i);
            if (stored != null) props.setProperty(deviceKey(i), stored.floor + "," + stored.voice + "," + stored.ceiling);
            Calibration migrated = MIGRATED.get(i);
            if (migrated != null) props.setProperty(deviceKey(i) + ".migration",
                    migrated.floor + "," + migrated.voice + "," + migrated.ceiling);
        }
        try {
            Files.createDirectories(FILE.getParent());
            try (var writer = Files.newBufferedWriter(FILE)) { props.store(writer, "Sound Horn input settings"); }
        } catch (IOException error) {
            LOG.warn("Could not save Sound Horn microphone settings", error);
        }
    }

    private static float readSetting(Properties props, String key, float min, float max) {
        try {
            float value = Float.parseFloat(props.getProperty(key, "1"));
            if (Float.isFinite(value)) return Math.max(min, Math.min(max, value));
        } catch (NumberFormatException ignored) {
            // Invalid settings use the default.
        }
        return 1F;
    }

    static String deviceName() { return DEVICES.get(device).name; }
    private static String deviceKey(int index) { return "calibration." + DEVICES.get(index).name; }

    private static void loadDeviceCalibration() {
        Calibration stored = CALIBRATIONS.get(device);
        needsCalibration = stored == null;
        if (stored == null) stored = MIGRATED.get(device);
        calibration = stored == null ? new Calibration(DEFAULT_FLOOR, DEFAULT_VOICE, DEFAULT_CEILING) : stored;
    }

    static void calibrate(float floor, float voice, float ceiling) {
        calibration = new Calibration(floor, voice, ceiling);
        CALIBRATIONS.set(device, calibration);
        MIGRATED.set(device, null);
        needsCalibration = false;
        enabled = true;
        save();
    }
    static boolean selectDevice(String namePrefix) {
        for (int index = 0; index < DEVICES.size(); index++) {
            if (DEVICES.get(index).name.startsWith(namePrefix)) {
                device = index;
                loadDeviceCalibration();
                return true;
            }
        }
        return false;
    }
    static void nextDevice() {
        stop();
        device = (device + 1) % DEVICES.size();
        loadDeviceCalibration();
        save();
    }

    static void start() {
        start(false);
    }

    static void startRecording() {
        start(true);
    }

    private static void start(boolean recording) {
        stop();
        capture = new Capture(DEVICES.get(device), recording);
        Thread worker = new Thread(capture, "Sound Horn microphone");
        worker.setDaemon(true);
        worker.start();
    }

    static void stop() {
        if (capture != null) {
            capture.running = false;
            capture = null;
        }
    }

    static boolean failed() { return capture != null && capture.failed; }
    static float latest() { return capture == null || capture.failed ? -100 : capture.level.latest; }

    static float volume() { return capture == null || capture.failed ? 0 : normalized(capture.level.latest); }

    private static int recordedBytes() { return capture == null ? 0 : capture.recordedBytes; }

    static int recordingTenthsLeft() {
        return ((TAPE_BYTES - recordedBytes()) * TAPE_SECONDS * 10 + TAPE_BYTES - 1) / TAPE_BYTES;
    }

    static byte[] completedRecording() {
        return recordedBytes() == TAPE_BYTES ? capture.recording : null;
    }

    static float normalized(float db) { return HornMath.unit(calibration.map(db) * sensitivity); }

    private record Device(String name, Mixer.Info mixer) {}

    record Calibration(float floor, float voice, float ceiling) {
        private static Calibration parse(String value) {
            String[] parts = value.split(",");
            if (parts.length != 3) return null;
            try {
                float floor = Float.parseFloat(parts[0]);
                float voice = Float.parseFloat(parts[1]);
                float ceiling = Float.parseFloat(parts[2]);
                if (Float.isFinite(floor) && Float.isFinite(voice) && Float.isFinite(ceiling)
                        && floor < voice && voice <= ceiling && ceiling <= 0) return new Calibration(floor, voice, ceiling);
            } catch (NumberFormatException ignored) {
                // An invalid profile uses the defaults.
            }
            return null;
        }

        float map(float db) {
            return db <= voice ? 0.55F * HornMath.unit((db - floor) / (voice - floor))
                    : 0.55F + 0.45F * HornMath.unit((db - voice) / (ceiling - voice));
        }
    }

    /** Five 20 ms frames. Trimming the two loudest frames rejects isolated transients across frame boundaries. */
    static final class Level {
        private final double[] frames = new double[5];
        private int count, next;
        volatile float latest = -100;

        void add(double power) {
            frames[next] = power;
            next = (next + 1) % frames.length;
            if (count < frames.length) count++;
            if (count < frames.length) return;
            double sum = 0;
            double loudest = 0;
            double second = 0;
            for (double frame : frames) {
                sum += frame;
                if (frame > loudest) {
                    second = loudest;
                    loudest = frame;
                } else if (frame > second) {
                    second = frame;
                }
            }
            latest = (float) (10 * Math.log10(Math.max(1.0e-10, (sum - loudest - second) / (frames.length - 2))));
        }
    }

    private static final class Capture implements Runnable {
        private final Device device;
        private final Level level = new Level();
        private final byte[] recording;
        volatile int recordedBytes;
        private static final Object DEVICE_LOCK = new Object();
        volatile boolean running = true;
        volatile boolean failed;
        Capture(Device device, boolean recordAudio) {
            this.device = device;
            recording = recordAudio ? new byte[TAPE_BYTES] : null;
        }

        @Override public void run() {
            synchronized (DEVICE_LOCK) {
                if (!running) return;
                try (TargetDataLine line = (TargetDataLine) (device.mixer == null
                        ? AudioSystem.getLine(LINE) : AudioSystem.getMixer(device.mixer).getLine(LINE))) {
                    byte[] data = new byte[1920];
                    line.open(FORMAT, data.length * 4);
                    if (!running) return;
                    line.start();
                    long lastRead = System.nanoTime();
                    while (running && line.isOpen()) {
                        if (line.available() < data.length) {
                            if (System.nanoTime() - lastRead > 1_000_000_000L) break;
                            Thread.sleep(5);
                            continue;
                        }
                        int size = line.read(data, 0, data.length);
                        if (size < 2) break;
                        lastRead = System.nanoTime();
                        double squares = 0;
                        for (int i = 0; i + 1 < size; i += 2) {
                            short sample = (short) ((data[i] & 255) | (data[i + 1] << 8));
                            double unit = sample / 32768.0;
                            squares += unit * unit;
                        }
                        if (!running) break;
                        this.level.add(squares / (size / 2));
                        if (recording != null) {
                            int length = Math.min(size, recording.length - recordedBytes);
                            System.arraycopy(data, 0, recording, recordedBytes, length);
                            recordedBytes += length;
                            if (recordedBytes == recording.length) return;
                        }
                    }
                    if (running) failed = true;
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                } catch (LineUnavailableException | RuntimeException error) {
                    if (running) {
                        failed = true;
                        LOG.debug("Could not read Sound Horn microphone {}", device.name, error);
                    }
                }
            }
        }
    }
}
