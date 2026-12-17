package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornManual;
import cn.yifang.soundhorn.HornParts;
import cn.yifang.soundhorn.HornSounds;
import cn.yifang.soundhorn.SoundHorn;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class HornManualScreen extends Screen {
    private static final int WIDTH = 352, HEIGHT = 216, ROWS = 7;
    private static final int INK = 0xFF2E383B;
    private static final Identifier PAPER = SoundHorn.id("textures/gui/manual_spread.png");
    private static final Identifier SLOT = SoundHorn.id("textures/gui/manual_slot.png");
    private static final Identifier CAPTIONS = SoundHorn.id("textures/gui/manual_text.png");
    private final List<Page> pages = new ArrayList<>();
    private final long discovered;
    private final UUID recording;
    private final Map<String, Optional<RecipeDisplay>> recipes;
    private int page;
    private int selected;
    private boolean collection;
    private HornParts.Tape tape = HornParts.Tape.BLANK;
    private ItemStack hovered = ItemStack.EMPTY;
    private float scale;
    private int left, top;

    private HornManualScreen(long discovered, UUID recording, Map<String, Optional<RecipeDisplay>> recipes) {
        super(Component.translatable("item.soundhorn.guide_book"));
        this.discovered = discovered;
        this.recording = recording;
        this.recipes = Map.copyOf(recipes);
    }

    public static void open(long discovered, UUID recording, Map<String, Optional<RecipeDisplay>> recipes) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.level != null) minecraft.setScreen(new HornManualScreen(discovered, recording, recipes));
    }

    @Override
    protected void init() {
        if (pages.isEmpty()) loadPages();
        scale = Math.min(1F, Math.min((width - 12F) / WIDTH, (height - 12F) / HEIGHT));
        left = Math.round((width - WIDTH * scale) / 2);
        top = Math.round((height - HEIGHT * scale) / 2);
        updateButtons();
    }

    private void loadPages() {
        addRecipe("horn", tr("horn"));
        var sculk = new ItemStack(SoundHorn.HORN.get());
        HornParts.applySculk(sculk);
        if (recipes.containsKey("apply_sculk_trim")) {
            pages.add(new Page(sculk, grid(List.of(new ItemStack(SoundHorn.HORN.get()), new ItemStack(SoundHorn.SCULK_TRIM.get())), 3),
                    tr("shapeless"), tr("sculk")));
        }
        var core = new ItemStack(SoundHorn.SCULK_TRIM.get());
        pages.add(new Page(core, core.getHoverName(), List.of(), tr("core"), tr("core_use")));
        String[] modules = {"whale_song", "electric_king", "bass_cannon", "full_distortion", "reverse_wave", "blast_roar"};
        for (String id : modules) addRecipe(id, tr(id));

        pages.add(new Page(new ItemStack(SoundHorn.GUIDE.get()),
                grid(List.of(new ItemStack(Items.BOOK), new ItemStack(Items.NOTE_BLOCK)), 3),
                tr("shapeless"), Component.empty()));
        addRecipe("blank_tape", tr("blank_tape"));
        String[] tapes = {"steel_tape", "villager_tape", "burst_tape", "wolf_tape", "cow_tape", "sheep_tape",
                "chicken_tape", "pig_tape", "snap_tape"};
        for (String id : tapes) addRecipe(id, Component.empty());
        pages.add(new Page(new ItemStack(SoundHorn.RECORDED.get()), List.of(), tr("recorded"), tr("recorded_use")));
        var treasure = HornManual.tapeStack(HornParts.Tape.SAMPLE_114);
        pages.add(new Page(treasure, tr("treasure_tapes"), List.of(), tr("treasure"), tr("treasure_use")));
        if (recipes.containsKey("tape_copy")) {
            var original = new ItemStack(SoundHorn.STEEL.get());
            var blank = new ItemStack(SoundHorn.BLANK.get());
            pages.add(new Page(original.copyWithCount(2), tr("copy"), grid(List.of(original, blank), 3),
                    tr("shapeless"), tr("copy_note")));
        }
    }

    private void addRecipe(String id, Component note) {
        var recipe = recipes.getOrDefault(id, Optional.empty()).orElse(null);
        List<SlotDisplay> ingredients;
        int gridWidth;
        if (recipe instanceof ShapedCraftingRecipeDisplay shaped) {
            ingredients = shaped.ingredients();
            gridWidth = shaped.width();
        } else if (recipe instanceof ShapelessCraftingRecipeDisplay shapeless) {
            ingredients = shapeless.ingredients();
            gridWidth = 3;
        } else {
            return;
        }
        if (gridWidth < 1 || gridWidth > 3 || ingredients.size() > gridWidth * 3) return;
        var context = SlotDisplayContext.fromLevel(minecraft.level);
        List<ItemStack> inputs = ingredients.stream().map(slot -> slot.resolveForFirstStack(context)).toList();
        pages.add(new Page(recipe.result().resolveForFirstStack(context), grid(inputs, gridWidth),
                tr(recipe instanceof ShapedCraftingRecipeDisplay ? "shaped" : "shapeless"), note));
    }

    private static List<ItemStack> grid(List<ItemStack> items, int gridWidth) {
        List<ItemStack> grid = new ArrayList<>(java.util.Collections.nCopies(9, ItemStack.EMPTY));
        for (int i = 0; i < items.size(); i++) grid.set(i / gridWidth * 3 + i % gridWidth, items.get(i));
        return grid;
    }

    private void updateButtons() {
        clearWidgets();
        button(25, 4, 58, 18, "recipes", () -> tab(false));
        button(88, 4, 58, 18, "collection", () -> tab(true));
        button(299, 5, 32, 16, "close", this::onClose);
        if (collection) {
            for (int i = 0; i < HornManual.TAPES.size(); i++) {
                var type = HornManual.TAPES.get(i);
                hitbox(tapeX(i), tapeY(i), 22, 22, known(type) ? HornManual.tapeStack(type).getHoverName() : tr("locked"), () -> {
                    HornReverb.stopPreview();
                    tape = type;
                    updateButtons();
                });
            }
            if (canPreview()) button(196, 165, 80, 16, "preview", this::preview);
            return;
        }
        if (page > 0) button(25, 182, 38, 16, "previous", () -> turn(-1));
        if ((page + 1) * ROWS < pages.size()) button(128, 182, 38, 16, "next", () -> turn(1));
        for (int row = 0; row < ROWS && page * ROWS + row < pages.size(); row++) {
            int entry = page * ROWS + row;
            hitbox(25, 45 + row * 18, 142, 16, pages.get(entry).title(), () -> selected = entry);
        }
    }

    private void tab(boolean collection) {
        HornReverb.stopPreview();
        this.collection = collection;
        updateButtons();
    }

    private void turn(int step) {
        page += step;
        selected = page * ROWS;
        updateButtons();
    }

    private void button(int x, int y, int w, int h, String label, Runnable callback) {
        hitbox(x, y, w, h, tr(label), callback);
    }

    private void hitbox(int x, int y, int w, int h, Component title, Runnable callback) {
        addRenderableWidget(new Button(left + Math.round(x * scale), top + Math.round(y * scale),
                Math.round(w * scale), Math.round(h * scale), title, ignored -> callback.run(),
                supplier -> supplier.get()) {
            @Override
            protected void extractContents(GuiGraphicsExtractor gui, int mx, int my, float partialTick) {}
        });
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor gui, int mx, int my, float partialTick) {
        hovered = ItemStack.EMPTY;
        int x = (int) ((mx - left) / scale), y = (int) ((my - top) / scale);
        var pose = gui.pose();
        pose.pushMatrix();
        pose.translate(left, top);
        pose.scale(scale, scale);
        gui.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, PAPER, 0, 22, 0, 0, WIDTH, 194, WIDTH, 194);
        caption(gui, 25, 4, 58, 18, "recipes", 0, !collection, x, y);
        caption(gui, 88, 4, 58, 18, "collection", 118, collection, x, y);
        caption(gui, 299, 5, 32, 16, "close", 236, false, x, y);
        if (collection) drawCollection(gui, x, y);
        else drawRecipes(gui, x, y);
        pose.popMatrix();
        super.extractRenderState(gui, mx, my, partialTick);
        if (!hovered.isEmpty()) gui.setTooltipForNextFrame(font, hovered, mx, my);
    }

    private void drawRecipes(GuiGraphicsExtractor gui, int mx, int my) {
        gui.text(font, tr("heading"), 26, 35, INK, false);
        for (int row = 0; row < ROWS && page * ROWS + row < pages.size(); row++) {
            int index = page * ROWS + row, y = 45 + row * 18;
            var entry = pages.get(index);
            box(gui, 25, y, 142, 16, selected == index ? 0xFF679C8B : 0xFFC6A77C,
                    selected == index || inside(mx, my, 25, y, 142, 16) ? 0xFFBCD2AC : 0xFFDFC499);
            item(gui, entry.result(), 27, y, mx, my);
            gui.text(font, font.plainSubstrByWidth(entry.title().getString(), 115), 47, y + 4, INK, false);
        }
        if (page > 0) caption(gui, 25, 182, 38, 16, "previous", 302, false, mx, my);
        if ((page + 1) * ROWS < pages.size()) caption(gui, 128, 182, 38, 16, "next", 380, false, mx, my);
        String current = (page + 1) + " / " + Math.max(1, (pages.size() + ROWS - 1) / ROWS);
        gui.text(font, current, 95 - font.width(current) / 2, 186, INK, false);
        if (pages.isEmpty()) return;

        var entry = pages.get(selected);
        gui.text(font, font.plainSubstrByWidth(entry.title().getString(), 138), 196, 35, INK, false);
        if (!entry.cells().isEmpty()) {
            gui.text(font, entry.method(), 196, 50, INK, false);
            for (int i = 0; i < entry.cells().size(); i++) {
                int x = 196 + (i % 3) * 20, y = 62 + (i / 3) * 20;
                gui.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, SLOT, x, y, 0, 0, 20, 20, 20, 20);
                item(gui, entry.cells().get(i), x + 2, y + 2, mx, my);
            }
            gui.text(font, "→", 273, 87, INK, false);
            item(gui, entry.result(), 305, 83, mx, my);
            gui.text(font, "×" + entry.result().getCount(), 306, 104, INK, false);
            Map<ItemStack, Integer> materials = new LinkedHashMap<>();
            for (var stack : entry.cells()) {
                if (stack.isEmpty()) continue;
                ItemStack key = materials.keySet().stream().filter(item -> ItemStack.isSameItemSameComponents(item, stack))
                        .findFirst().orElse(stack);
                materials.merge(key, 1, Integer::sum);
            }
            int y = 136;
            section(gui, "materials", 125);
            for (var material : materials.entrySet()) {
                gui.text(font, font.plainSubstrByWidth(material.getKey().getHoverName().getString(), 112), 196, y, INK, false);
                String count = "×" + material.getValue();
                gui.text(font, count, 333 - font.width(count), y, INK, false);
                y += 8;
            }
            if (!entry.note().getString().isEmpty()) {
                section(gui, "notes", y + 1);
                paragraph(gui, entry.note(), y + 12, 199);
            }
        } else {
            section(gui, "source", 50);
            paragraph(gui, entry.method(), 63, 100);
            section(gui, "notes", 107);
            paragraph(gui, entry.note(), 120, 173);
            item(gui, entry.result(), 305, 177, mx, my);
        }
    }

    private void drawCollection(GuiGraphicsExtractor gui, int mx, int my) {
        gui.text(font, tr("collection"), 26, 35, INK, false);
        long count = HornManual.TAPES.stream().filter(this::known).count();
        gui.text(font, tr("count", count, HornManual.TAPES.size()), 26, 51, INK, false);
        for (int i = 0; i < HornManual.TAPES.size(); i++) {
            var type = HornManual.TAPES.get(i);
            int x = tapeX(i), y = tapeY(i);
            box(gui, x, y, 22, 22, type == tape ? 0xFF537F7D : 0xFFC6A77C,
                    known(type) ? 0xFFDECAA5 : 0xFF535052);
            if (known(type)) item(gui, track(type), x + 3, y + 3, mx, my);
            else gui.centeredText(font, "?", x + 11, y + 7, 0xFFF4E9CE);
        }
        boolean known = known(tape);
        ItemStack selectedStack = known ? track(tape) : HornManual.tapeStack(HornParts.Tape.BLANK);
        Component name = known ? selectedStack.getHoverName() : tr("locked");
        gui.text(font, font.plainSubstrByWidth(name.getString(), 138), 196, 40, INK, false);
        item(gui, selectedStack, 250, 73, mx, my);
        String note = !known ? "locked_note" : tape == HornParts.Tape.BLANK ? "blank_tape"
                : tape == HornParts.Tape.RECORDED && !canPreview() ? "recorded" : "preview_hint";
        paragraph(gui, tr(note), 111, 160);
        if (canPreview()) caption(gui, 196, 165, 80, 16, "preview", 458, false, mx, my);
    }

    private void section(GuiGraphicsExtractor gui, String name, int y) {
        gui.fill(196, y - 2, 334, y - 1, 0xFFCEB88F);
        gui.text(font, tr(name), 196, y + 1, 0xFF476560, false);
    }

    private void paragraph(GuiGraphicsExtractor gui, Component text, int y, int bottom) {
        var pose = gui.pose();
        pose.pushMatrix();
        pose.translate(196, y);
        float textScale = 0.86F;
        var lines = font.split(text, (int) (138 / textScale));
        while (lines.size() * 10 * textScale > bottom - y && textScale > 0.55F) {
            textScale -= 0.05F;
            lines = font.split(text, (int) (138 / textScale));
        }
        pose.scale(textScale, textScale);
        int line = 0;
        for (var part : lines) {
            gui.text(font, part, 0, line * 10, INK, false);
            line++;
        }
        pose.popMatrix();
    }

    private void item(GuiGraphicsExtractor gui, ItemStack stack, int x, int y, int mx, int my) {
        if (stack.isEmpty()) return;
        gui.item(stack, x, y);
        if (inside(mx, my, x, y, 16, 16)) hovered = stack;
    }

    private void caption(GuiGraphicsExtractor gui, int x, int y, int w, int h, String label, int u, boolean active, int mx, int my) {
        box(gui, x, y, w, h, active ? 0xFF79C8BA : 0xFF4E7478,
                active || inside(mx, my, x, y, w, h) ? 0xFF28585D : 0xFF2E4D55);
        if (minecraft.getLanguageManager().getSelected().startsWith("zh")) {
            gui.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, CAPTIONS, x, y + (h - 10) / 2, u, 0, w, 10, w * 2, 20, 620, 20);
        } else gui.centeredText(font, tr(label), x + w / 2, y + (h - 8) / 2, 0xFFF7FFFA);
    }

    private static void box(GuiGraphicsExtractor gui, int x, int y, int w, int h, int border, int fill) {
        gui.fill(x, y, x + w, y + h, border);
        gui.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    private static boolean inside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private static int tapeX(int i) { return 27 + (i % 5) * 27; }
    private static int tapeY(int i) { return 67 + (i / 5) * 30; }
    private boolean known(HornParts.Tape type) { return (discovered & HornManual.flag(type)) != 0; }
    private boolean canPreview() {
        return known(tape) && tape != HornParts.Tape.BLANK
                && (tape != HornParts.Tape.RECORDED || recording != null);
    }

    private ItemStack track(HornParts.Tape type) {
        ItemStack stack = HornManual.tapeStack(type);
        if (type == HornParts.Tape.RECORDED && recording != null) net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, stack, data -> data.store("Recording", net.minecraft.core.UUIDUtil.CODEC, recording));
        return stack;
    }

    private void preview() {
        if (!canPreview() || HornReverb.stopPreview()) return;
        if (tape == HornParts.Tape.RECORDED) ClientTapeTransfer.preview(recording);
        else minecraft.getSoundManager().play(SimpleSoundInstance.forUI(HornSounds.release(HornParts.Module.BASIC, tape, false),
                1F, 0.65F));
    }

    @Override public void removed() { HornReverb.stopPreview(); }
    @Override public boolean isPauseScreen() { return false; }

    private static Component tr(String key, Object... args) { return Component.translatable("guide.soundhorn." + key, args); }

    private record Page(ItemStack result, Component title, List<ItemStack> cells, Component method, Component note) {
        Page(ItemStack result, List<ItemStack> cells, Component method, Component note) {
            this(result, result.getHoverName(), cells, method, note);
        }
    }
}
