package cn.yifang.soundhorn.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.AbstractSliderButton;
import cn.yifang.soundhorn.SoundHorn;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

final class MicScreen extends Screen {
    private final Screen parent;
    private final List<Float> quiet = new ArrayList<>();
    private final List<Float> speech = new ArrayList<>();
    private final List<Float> louder = new ArrayList<>();
    private long started;
    private String message = readyMessage();
    private Button mode;
    private Button device;
    private Button calibrate;
    private SettingSlider sensitivity;

    MicScreen(Screen parent) {
        super(Component.translatable("mic.soundhorn.title"));
        this.parent = parent;
    }

    @Override protected void init() {
        int x = width / 2 - 105;
        int y = height / 2 - 99;
        mode = addRenderableWidget(Button.builder(modeText(), button -> {
            MicInput.enabled = !MicInput.enabled;
            resetCalibration();
            MicInput.save();
            button.setMessage(modeText());
            updateInputControls();
        }).bounds(x, y, 210, 20).build());
        device = addRenderableWidget(Button.builder(Component.literal(MicInput.deviceName()), button -> {
            resetCalibration();
            MicInput.nextDevice();
            message = readyMessage();
            button.setMessage(Component.literal(MicInput.deviceName()));
        }).bounds(x, y + 24, 210, 20).build());
        calibrate = addRenderableWidget(Button.builder(Component.translatable("mic.soundhorn.calibrate"), button -> {
            resetCalibration();
            MicInput.start();
            started = System.nanoTime();
        }).bounds(x, y + 48, 210, 20).build());
        sensitivity = addRenderableWidget(new SettingSlider(x, y + 108, 103, Setting.SENSITIVITY));
        addRenderableWidget(new SettingSlider(x + 107, y + 108, 103, Setting.PLAYBACK));
        addRenderableWidget(new SettingSlider(x, y + 132, 210, Setting.DISTANCE));
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), button -> onClose())
                .bounds(x, y + 156, 210, 20).build());
        updateInputControls();
    }

    private void updateInputControls() {
        mode.active = SoundHorn.allowsMicrophone();
        boolean microphone = mode.active && MicInput.enabled;
        device.active = microphone;
        calibrate.active = microphone;
        sensitivity.active = microphone;
    }

    private static Component modeText() {
        if (!SoundHorn.allowsMicrophone()) return Component.translatable("mic.soundhorn.server_auto");
        return Component.translatable(MicInput.enabled ? "mic.soundhorn.on" : "mic.soundhorn.off");
    }

    @Override public void tick() {
        if (started == 0) return;
        if (MicInput.failed()) {
            resetCalibration();
            message = "mic.soundhorn.failed";
            return;
        }
        double seconds = (System.nanoTime() - started) / 1.0e9;
        float db = MicInput.latest();
        if (seconds < 3) {
            message = "mic.soundhorn.quiet";
            if (seconds > 0.35) quiet.add(db);
        } else if (seconds < 7) {
            message = "mic.soundhorn.speak";
            if (seconds > 3.35) speech.add(db);
        } else if (seconds < 11) {
            message = "mic.soundhorn.louder";
            if (seconds > 7.35) louder.add(db);
        } else {
            float noise = percentile(quiet, 0.90F);
            float voice = percentile(speech, 0.85F);
            float strong = percentile(louder, 0.85F);
            resetCalibration();
            if (voice < -75 || voice < noise + 10 || strong < voice + 1 || voice > -4) {
                message = "mic.soundhorn.low";
            } else {
                float floor = Math.max(-85, noise + 6);
                float normal = Math.min(-4, voice);
                float ceiling = Math.min(0, Math.max(normal + 6, Math.min(normal + 12, strong + 2)));
                MicInput.calibrate(floor, normal, ceiling);
                mode.setMessage(modeText());
                message = "mic.soundhorn.saved";
            }
        }
    }

    private static float percentile(List<Float> values, float fraction) {
        if (values.isEmpty()) return -100;
        values.sort(Float::compare);
        return values.get(Math.round((values.size() - 1) * fraction));
    }

    private void resetCalibration() {
        started = 0;
        quiet.clear();
        speech.clear();
        louder.clear();
        MicInput.stop();
        message = readyMessage();
    }

    private static String readyMessage() {
        return MicInput.needsCalibration ? "mic.soundhorn.recalibrate" : "mic.soundhorn.ready";
    }

    @Override public void removed() {
        resetCalibration();
        MicInput.save();
    }

    @Override public void onClose() { minecraft.setScreen(parent); }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void render(GuiGraphics gui, int mx, int my, float partial) {
        renderBackground(gui);
        super.render(gui, mx, my, partial);
        int center = width / 2;
        int y = height / 2;
        gui.drawCenteredString(font, title, center, y - 117, 0xFFF4CFAB);
        boolean microphone = MicInput.enabled && SoundHorn.allowsMicrophone();
        gui.drawCenteredString(font, Component.translatable(microphone ? message : "mic.soundhorn.auto_hint"),
                center, y - 15, 0xFFEBDAC7);
        if (microphone) {
            gui.fill(center - 105, y - 3, center + 105, y + 4, 0xFF29232B);
            float level = MicInput.normalized(MicInput.latest());
            gui.fill(center - 104, y - 2, center - 104 + Math.round(level * 208), y + 3, 0xFF67D9E2);
        }
    }

    private enum Setting {
        SENSITIVITY("sensitivity"), PLAYBACK("playback"), DISTANCE("distance");

        final String key;

        Setting(String key) { this.key = "mic.soundhorn." + key; }

        float initialValue() {
            return switch (this) {
                case SENSITIVITY -> MicInput.sensitivity - 0.5F;
                case PLAYBACK -> MicInput.playbackVolume;
                case DISTANCE -> MicInput.soundDistanceScale - 0.5F;
            };
        }
    }

    private final class SettingSlider extends AbstractSliderButton {
        private final Setting setting;

        SettingSlider(int x, int y, int width, Setting setting) {
            super(x, y, width, 20, Component.empty(), setting.initialValue());
            this.setting = setting;
            updateMessage();
        }

        @Override protected void updateMessage() {
            int percent = (int) Math.round(100 * switch (setting) {
                case SENSITIVITY, DISTANCE -> value + 0.5;
                case PLAYBACK -> value;
            });
            setMessage(Component.translatable(setting.key, percent));
        }

        @Override protected void applyValue() {
            switch (setting) {
                case SENSITIVITY -> MicInput.sensitivity = (float) (0.5 + value);
                case PLAYBACK -> MicInput.playbackVolume = (float) value;
                case DISTANCE -> MicInput.soundDistanceScale = 0.5F + Math.round(value * 100) / 100F;
            }
        }
    }
}
