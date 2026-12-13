package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornMath;
import cn.yifang.soundhorn.HornMenu;
import cn.yifang.soundhorn.HornNetwork;
import cn.yifang.soundhorn.HornParts;
import cn.yifang.soundhorn.HornSounds;
import cn.yifang.soundhorn.RecordedTapeItem;
import cn.yifang.soundhorn.SoundHorn;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.Util;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.io.IOException;
import java.util.UUID;

final class HornScreen extends AbstractContainerScreen<HornMenu> {
    private static final ResourceLocation COPPER_GUI = SoundHorn.id("textures/gui/horn_copper.png");
    private static final ResourceLocation SCULK_GUI = SoundHorn.id("textures/gui/horn_sculk.png");
    private static final ResourceLocation[][] HORN_OUTLINES = {
            outlineTextures("copper"), outlineTextures("sculk")
    };
    private static final ResourceLocation COPPER_WAVE = SoundHorn.id("textures/gui/horn_wave_copper.png");
    private static final ResourceLocation SCULK_WAVE = SoundHorn.id("textures/gui/horn_wave_sculk.png");
    private static final ResourceLocation RECORD_BUTTON = SoundHorn.id("textures/gui/record_button.png");
    private static final int TAPE_BUTTON_X = 120;
    private static final int TAPE_BUTTON_Y = 73;
    private static final int TAPE_BUTTON_WIDTH = 40;
    private static final int WAVE_FRAME_WIDTH = 256;
    private static final int WAVE_FRAME_HEIGHT = 192;
    private static final int WAVE_COLUMNS = 8;
    private static final int WAVE_ROWS = 3;
    private static final int WAVE_FRAME_MILLIS = 50;

    private static ResourceLocation[] outlineTextures(String material) {
        var textures = new ResourceLocation[6];
        for (int i = 0; i < textures.length; i++) {
            textures[i] = SoundHorn.id("textures/gui/horn_outline_" + material + "_" + (i + 1) + "x.png");
        }
        return textures;
    }
    private static final ResourceLocation COMMUNITY_ICON = SoundHorn.id("textures/gui/community_icon.png");
    private static final ResourceLocation COMMUNITY_LOGO = SoundHorn.id("textures/gui/community_logo.png");
    private static final float DETAIL_SCALE = 0.625F;
    private static final int COMMUNITY_ICON_SIZE = 7;
    private static final int CHINESE_TITLE_LIMIT = 5;
    private static final int TITLE_CHARACTER_LIMIT = 12;
    private static final String QQ_COMMUNITY_URL = "https://qun.qq.com/universal-share/share?ac=1"
            + "&authKey=rgwsJa2259UDqQmzo0C6C8nWlyftEfang%2B7m8fCfr5Bsd4DLaYZFuBGb3YtdwdSE"
            + "&busi_data=eyJncm91cENvZGUiOiIxMDU1MTk2OTQwIiwidG9rZW4iOiJ1OCtjNmVsYlVqYWNKMW9LT3RKUnFYamxwWHFWd1JDeXZ2ZFB0bkNZejlkcm90V0hlMndHTlFrbkI5THZOZG1KIiwidWluIjoiMTMyMDgxMjU5MSJ9"
            + "&data=XMHU7foJvWU4pV4o73MER9yqF86Z3lYMwYJynHgDEEv9Uc8To7fjKPOmj4Icl_e-8nVuFyn2JeyojUZD-5RyrA"
            + "&svctype=4&tempid=h5_group_info";
    private static final String GITHUB_FEEDBACK_URL = "https://github.com/YifangVoxel/sound-the-horn/issues/new/choose";
    private Button community;
    private boolean chinese;
    private Button record;
    private Button preview;
    private long recordingSince;
    private long awaitingTapeSince;
    private String recordingStatus;
    HornScreen(HornMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = HornMenu.WIDTH;
        imageHeight = HornMenu.HEIGHT;
        titleLabelX = 11;
        titleLabelY = 11;
    }

    @Override protected void init() {
        super.init();
        String language = minecraft.getLanguageManager().getSelected();
        chinese = language.startsWith("zh_") || language.equals("lzh");
        String communityUrl = chinese ? QQ_COMMUNITY_URL : GITHUB_FEEDBACK_URL;
        var communityAction = Component.translatable("screen.soundhorn.community_action");
        int communityWidth = (int) Math.ceil(font.width(communityAction) * DETAIL_SCALE) + 16;
        community = addRenderableWidget(new Button(leftPos + imageWidth - communityWidth - 10, topPos + 7,
                communityWidth, 16, communityAction, button -> Util.getPlatform().openUri(communityUrl),
                message -> message.get()) {
            @Override protected void renderWidget(GuiGraphics gui, int mx, int my, float partial) {
                int iconX = getX() + width - COMMUNITY_ICON_SIZE - 3;
                int y = getY() + height / 2;
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                gui.blit(COMMUNITY_ICON, iconX, y - COMMUNITY_ICON_SIZE / 2, COMMUNITY_ICON_SIZE, COMMUNITY_ICON_SIZE,
                        0, 0, 12, 12, 12, 12);
                RenderSystem.disableBlend();
                var pose = gui.pose();
                pose.pushPose();
                pose.translate(iconX - 3, y - font.lineHeight * DETAIL_SCALE / 2, 0);
                pose.scale(DETAIL_SCALE, DETAIL_SCALE, 1);
                gui.drawString(font, getMessage(), -font.width(getMessage()), 0, 0xFFFFFFFF, false);
                pose.popPose();
            }
        });
        preview = addRenderableWidget(new TextureButton(TAPE_BUTTON_X, TAPE_BUTTON_Y, TAPE_BUTTON_WIDTH,
                Component.translatable("screen.soundhorn.preview"), button -> {
            if (HornReverb.stopPreview()) return;
            var stack = previewStack();
            var module = HornParts.module(stack);
            UUID id = RecordedTapeItem.id(menu.getSlot(HornParts.TAPE_SLOT).getItem());
            if (id != null) {
                if (ClientTapeTransfer.allowed()) {
                    recordingStatus = null;
                    ClientTapeTransfer.preview(id);
                } else recordingStatus = "record.soundhorn.disabled";
                return;
            }
            var sound = HornSounds.release(module, HornParts.tape(stack), menu.isSculk());
            if (sound != null) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, 1F, 0.65F));
        }));
        addRenderableWidget(new TextureButton(15, 73, 40, Component.translatable("screen.soundhorn.input"),
                button -> minecraft.setScreen(new MicScreen(this))));
        record = addRenderableWidget(new TextureButton(TAPE_BUTTON_X, TAPE_BUTTON_Y, TAPE_BUTTON_WIDTH,
                Component.translatable("record.soundhorn.start"), button -> {
            if (recordingSince != 0) {
                stopRecording("record.soundhorn.canceled");
            } else if (awaitingTapeSince == 0 && canRecord()) {
                HornReverb.stopPreview();
                MicInput.startRecording();
                recordingSince = System.nanoTime();
                recordingStatus = null;
            }
            updateRecordButton();
        }));
        updateRecordButton();
    }

    private boolean canRecord() {
        return ClientTapeTransfer.allowed() && menu.getSlot(HornParts.TAPE_SLOT).getItem().is(SoundHorn.BLANK.get());
    }

    @Override protected void containerTick() {
        super.containerTick();
        preview.setMessage(Component.translatable(HornReverb.previewing()
                ? "screen.soundhorn.stop_preview" : "screen.soundhorn.preview"));
        if (awaitingTapeSince != 0) {
            if (!canRecord()) awaitingTapeSince = 0;
            else if (System.nanoTime() - awaitingTapeSince > 10_000_000_000L) {
                awaitingTapeSince = 0;
                recordingStatus = "record.soundhorn.save_failed";
            }
        }
        if (recordingSince != 0) {
            if (!canRecord() || !minecraft.isWindowActive()) {
                stopRecording("record.soundhorn.canceled");
            } else if (MicInput.failed() || System.nanoTime() - recordingSince > 7_000_000_000L) {
                stopRecording("mic.soundhorn.failed");
            } else {
                byte[] recording = MicInput.completedRecording();
                if (recording != null) {
                    UUID id = UUID.randomUUID();
                    stopRecording(null);
                    var server = minecraft.getSingleplayerServer();
                    if (server != null && !server.isPublished()) {
                        try {
                            RecordedTapePlayback.save(id, recording);
                        } catch (IOException error) {
                            LogUtils.getLogger().warn("Could not save a local copy of horn tape {}", id, error);
                        }
                    }
                    HornNetwork.record(menu.containerId, id, recording);
                    awaitingTapeSince = System.nanoTime();
                }
            }
        }
        updateRecordButton();
    }

    private void updateRecordButton() {
        boolean activeRecording = recordingSince != 0;
        record.visible = canRecord() || activeRecording;
        preview.visible = !record.visible;
        record.active = awaitingTapeSince == 0;
        if (activeRecording) {
            int tenths = MicInput.recordingTenthsLeft();
            record.setMessage(Component.translatable("record.soundhorn.progress", tenths / 10 + "." + tenths % 10));
        } else {
            record.setMessage(Component.translatable(awaitingTapeSince != 0
                    ? "record.soundhorn.saving" : "record.soundhorn.start"));
        }
        if (getFocused() == preview && record.visible) setFocused(record);
        else if (getFocused() == record && preview.visible) setFocused(preview);
    }

    private void stopRecording(String message) {
        if (recordingSince != 0) MicInput.stop();
        recordingSince = 0;
        recordingStatus = message;
    }

    @Override public void removed() {
        stopRecording(null);
        HornReverb.stopPreview();
        awaitingTapeSince = 0;
        super.removed();
    }

    private ItemStack previewStack() {
        var stack = menu.copyHorn();
        HornParts.set(stack, HornParts.MODULE_SLOT, menu.getSlot(0).getItem());
        HornParts.set(stack, HornParts.TAPE_SLOT, menu.getSlot(1).getItem());
        return stack;
    }

    @Override public void render(GuiGraphics gui, int mx, int my, float partial) {
        renderBackground(gui);
        super.render(gui, mx, my, partial);
        renderTooltip(gui, mx, my);
        if (minecraft.isWindowActive() && community.isMouseOver(mx, my)) renderCommunityCard(gui);
    }

    private void renderCommunityCard(GuiGraphics gui) {
        var paragraphs = java.util.List.of(Component.translatable("screen.soundhorn.community_project"),
                Component.translatable("screen.soundhorn.community_invite"),
                Component.translatable("screen.soundhorn.community_contribution"));
        int margin = 5;
        int panelRight = leftPos + imageWidth + margin;
        int available = width - panelRight - margin;
        boolean docked = available >= 108;
        int panelWidth = Math.min(docked ? available : width - 2 * margin, 148);
        int padding = 9;
        float textScale = panelWidth < 128 ? 0.8F : 0.9F;
        int wrapWidth = (int) ((panelWidth - 2 * padding) / textScale);
        var lines = paragraphs.stream().map(paragraph -> font.split(paragraph, wrapWidth)).toList();
        var hintLines = font.split(Component.translatable("screen.soundhorn.community_hint"), wrapWidth);
        int lineHeight = (int) Math.ceil(font.lineHeight * textScale) + 2;
        int contentHeight = lines.stream().mapToInt(java.util.List::size).sum() * lineHeight;
        int panelHeight = 49 + contentHeight + 4 * (lines.size() - 1) + hintLines.size() * lineHeight;
        int x = docked ? panelRight : width - panelWidth - margin;
        int preferredY = docked ? topPos : community.getY() + community.getHeight() + margin;
        int y = Math.max(margin, Math.min(preferredY, height - panelHeight - margin));
        int logoWidth = Math.min(78, panelWidth - 2 * padding);
        int logoHeight = Math.round(logoWidth * (109F / 460F));
        gui.pose().pushPose();
        gui.pose().translate(0, 0, 400);
        gui.fill(x, y, x + panelWidth, y + panelHeight, 0xFF14242B);
        gui.renderOutline(x, y, panelWidth, panelHeight, 0xFF70C8BA);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gui.blit(COMMUNITY_LOGO, x + (panelWidth - logoWidth) / 2, y + 8, logoWidth, logoHeight,
                0, 0, 460, 109, 460, 109);
        RenderSystem.disableBlend();
        int textY = y + 34;
        for (int paragraph = 0; paragraph < lines.size(); paragraph++) {
            for (var line : lines.get(paragraph)) {
                drawCommunityLine(gui, line, x + padding, textY, textScale, 0xFFF7FAFC);
                textY += lineHeight;
            }
            textY += 4;
        }
        gui.fill(x + padding, textY, x + panelWidth - padding, textY + 1, 0xFF35525C);
        textY += 5;
        for (var line : hintLines) {
            drawCommunityLine(gui, line, x + padding, textY, textScale, 0xFF9BEADB);
            textY += lineHeight;
        }
        gui.pose().popPose();
    }

    private void drawCommunityLine(GuiGraphics gui, net.minecraft.util.FormattedCharSequence line,
                                   int x, int y, float scale, int color) {
        gui.pose().pushPose();
        gui.pose().translate(x, y, 0);
        gui.pose().scale(scale, scale, 1);
        gui.drawString(font, line, 0, 0, color, false);
        gui.pose().popPose();
    }

    private ResourceLocation skin() { return menu.isSculk() ? SCULK_GUI : COPPER_GUI; }

    private int accentColor() { return menu.isSculk() ? 0xFF9BEADB : 0xFFFFB665; }

    @Override protected void renderBg(GuiGraphics gui, float partial, int mx, int my) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gui.blit(skin(), leftPos, topPos, 0, 44, imageWidth, imageHeight);
        RenderSystem.disableBlend();
        // Cover the guide icons while their slots are occupied.
        for (int i = 0; i < 2; i++) {
            var slot = menu.getSlot(i);
            if (!slot.hasItem()) continue;
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            gui.fill(x, y, x + 16, y + 16, 0xFF8B8B8B);
        }
    }

    @Override protected void renderLabels(GuiGraphics gui, int mx, int my) {
        String name = title.getString();
        int limit = chinese ? CHINESE_TITLE_LIMIT : TITLE_CHARACTER_LIMIT;
        boolean clipped = name.codePointCount(0, name.length()) > limit;
        if (clipped) {
            name = name.substring(0, name.offsetByCodePoints(0, limit)) + "…";
        }
        int maxWidth = community.getX() - leftPos - titleLabelX - 2;
        if (font.width("[" + name + "]") > maxWidth) {
            name = font.plainSubstrByWidth(title.getString(), Math.max(0, maxWidth - font.width("[…]"))) + "…";
            clipped = true;
        }
        name = "[" + name + "]";
        gui.drawString(font, name, titleLabelX, titleLabelY, accentColor(), false);
        if (clipped
                && mx >= titleLabelX && mx < titleLabelX + font.width(name)
                && my >= titleLabelY && my < titleLabelY + font.lineHeight) {
            gui.renderTooltip(font, title, mx, my);
        }
        var horn = menu.copyHorn();
        int enchantY = 21;
        for (var entry : EnchantmentHelper.getEnchantments(horn).entrySet()) {
            if (enchantY > 57) break;
            String line = entry.getKey().getFullname(entry.getValue()).getString();
            var pose = gui.pose();
            pose.pushPose();
            pose.translate(titleLabelX, enchantY, 0);
            float scale = Math.min(DETAIL_SCALE, 43F / Math.max(1, font.width(line)));
            pose.scale(scale, scale, 1);
            gui.drawString(font, line, 0, 0, accentColor(), false);
            pose.popPose();
            enchantY += 6;
        }
        int artWidth = 64;
        int artHeight = 48;
        int x = (imageWidth - artWidth) / 2;
        int y = 16;
        boolean sculk = menu.isSculk();
        int frame = (int) (Util.getMillis() / WAVE_FRAME_MILLIS % (WAVE_COLUMNS * WAVE_ROWS));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gui.blit(sculk ? SCULK_WAVE : COPPER_WAVE, x, y, artWidth, artHeight,
                frame % WAVE_COLUMNS * WAVE_FRAME_WIDTH, frame / WAVE_COLUMNS * WAVE_FRAME_HEIGHT,
                WAVE_FRAME_WIDTH, WAVE_FRAME_HEIGHT,
                WAVE_COLUMNS * WAVE_FRAME_WIDTH, WAVE_ROWS * WAVE_FRAME_HEIGHT);
        var outlines = HORN_OUTLINES[sculk ? 1 : 0];
        int scale = Math.min(outlines.length, Math.max(1, (int) Math.round(minecraft.getWindow().getGuiScale())));
        int textureWidth = artWidth * scale;
        int textureHeight = artHeight * scale;
        gui.blit(outlines[scale - 1], x, y, artWidth, artHeight,
                0, 0, textureWidth, textureHeight, textureWidth, textureHeight);
        RenderSystem.disableBlend();
        if (recordingStatus != null) {
            drawEffectLabel(gui, Component.translatable(recordingStatus), 0xFFFFB3A2);
        } else {
            var module = HornParts.moduleFromPart(menu.getSlot(HornParts.MODULE_SLOT).getItem());
            Component description;
            if (module == HornParts.Module.BLAST_ROAR) {
                double max = HornMath.blastCraterRadius(1F, menu.isSculk());
                String radius = menu.isSculk() ? String.format(java.util.Locale.ROOT, "%.1f", max) : "64";
                description = Component.translatable("screen.soundhorn.crater_preview", radius);
            } else {
                String key = menu.isSculk() && module == HornParts.Module.BASIC ? "sculk_wave" : module.key();
                description = Component.translatable("screen.soundhorn." + key);
            }
            drawEffectLabel(gui, description, accentColor());
        }
    }

    private void drawEffectLabel(GuiGraphics gui, Component label, int color) {
        var pose = gui.pose();
        pose.pushPose();
        pose.translate(imageWidth / 2F, 63, 0);
        pose.scale(DETAIL_SCALE, DETAIL_SCALE, 1);
        gui.drawString(font, label, -font.width(label) / 2, 0, color, false);
        pose.popPose();
    }

    private final class TextureButton extends Button {
        TextureButton(int x, int y, int width, Component label, OnPress action) {
            super(leftPos + x, topPos + y, width, 16, label, action, DEFAULT_NARRATION);
        }

        @Override protected void renderWidget(GuiGraphics gui, int mx, int my, float partial) {
            int x = getX();
            int y = getY();
            boolean recordingButton = this == record;
            if (recordingButton) {
                gui.blit(RECORD_BUTTON, x, y, 0, 0, width, height, TAPE_BUTTON_WIDTH, 16);
            } else {
                gui.blit(skin(), x, y, width, height, 181, 117, 40, 16, 256, 256);
            }
            boolean highlighted = isHovered() || (isFocused() && minecraft.getLastInputType().isKeyboard());
            if (!active) gui.fill(x + 2, y + 2, x + width - 2, y + height - 2, 0x428B8B8B);
            else if (highlighted) gui.renderOutline(x + 1, y + 1, width - 2, height - 2, accentColor());
            var pose = gui.pose();
            pose.pushPose();
            int textWidth = font.width(getMessage());
            float scale = recordingButton ? Math.min(0.8F, (width - 5F) / Math.max(1, textWidth))
                    : 0.8F * Math.min(1F, (width - 6F) / Math.max(1, textWidth));
            pose.translate(x + (width - textWidth * scale) / 2F,
                    y + (height - (font.lineHeight - 1) * scale) / 2F, 0);
            pose.scale(scale, scale, 1);
            int color = recordingButton ? 0xFFFFFFFF : !active ? 0xFF595959 : 0xFF272727;
            gui.drawString(font, getMessage(), 0, 0, color, false);
            pose.popPose();
        }
    }
}
