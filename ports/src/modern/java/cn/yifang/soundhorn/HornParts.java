package cn.yifang.soundhorn;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.ItemStack;

public final class HornParts {
    public static final int MODULE_SLOT = 0;
    public static final int TAPE_SLOT = 1;
    private static final String[] KEYS = {"HornModule", "HornTape"};
    private static final String SCULK = "SculkTrim";

    public enum Module {
        BASIC(0xFF9E47), WHALE(0x33D1FF), ELECTRIC(0xFFD93D), BASS(0xFF4D59), GARDEN(0x73EB4D), REVERSE(0xF585DB),
        BLAST_ROAR(0xB563FF);

        private final int color;
        Module(int color) { this.color = color; }
        public int color() { return color; }
        public String key() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    public enum Tape {
        DEFAULT, BLANK, STEEL, VILLAGER, RECORDED,
        BURST, WOLF, COW, SHEEP, CHICKEN, PIG, SNAP,
        NO_SUCH, EVERYONE, SAMPLE_114, LAO_WU, DEEP_DARK, CLASSIC, BIG_DOG_BARK;
        public String key() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    private HornParts() {}

    public static boolean accepts(int slot, ItemStack stack) {
        return switch (slot) {
            case MODULE_SLOT -> stack.getItem() instanceof HornModuleItem;
            case TAPE_SLOT -> stack.is(SoundHorn.BLANK.get()) || copyableTape(stack);
            default -> false;
        };
    }

    public static boolean copyableTape(ItemStack stack) {
        return stack.getItem() instanceof PresetTapeItem || RecordedTapeItem.id(stack) != null;
    }

    public static ItemStack get(ItemStack horn, int slot) {
        if (slot < MODULE_SLOT || slot > TAPE_SLOT) return ItemStack.EMPTY;
        var stored = horn.get(DataComponents.CONTAINER);
        ItemStack part;
        if (stored == null) {
            var data = horn.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            part = HornStackData.legacyPart(data.get(KEYS[slot]));
        } else {
            var slots = NonNullList.withSize(KEYS.length, ItemStack.EMPTY);
            stored.copyInto(slots);
            part = slots.get(slot);
        }
        return accepts(slot, part) ? part.copyWithCount(1) : ItemStack.EMPTY;
    }

    public static void set(ItemStack horn, int slot, ItemStack part) {
        if (slot < MODULE_SLOT || slot > TAPE_SLOT || (!part.isEmpty() && !accepts(slot, part))) return;
        var slots = NonNullList.withSize(KEYS.length, ItemStack.EMPTY);
        for (int index = 0; index < slots.size(); index++) {
            slots.set(index, index == slot ? part.copyWithCount(1) : get(horn, index));
        }
        horn.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(slots));
        CustomData.update(DataComponents.CUSTOM_DATA, horn, data -> {
            for (String key : KEYS) data.remove(key);
            data.remove("HornPartsVersion");
        });
    }

    public static boolean isSculk(ItemStack horn) {
        CompoundTag data = horn.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return HornStackData.isSculk(data, SCULK);
    }

    public static void applySculk(ItemStack horn) {
        CustomData.update(DataComponents.CUSTOM_DATA, horn, data -> data.putBoolean(SCULK, true));
    }

    public static Module module(ItemStack horn) {
        return moduleFromPart(get(horn, MODULE_SLOT));
    }

    public static Module moduleFromPart(ItemStack part) {
        return part.getItem() instanceof HornModuleItem item ? item.module : Module.BASIC;
    }

    public static Tape tape(ItemStack horn) {
        ItemStack part = get(horn, TAPE_SLOT);
        if (part.is(SoundHorn.BLANK.get())) return Tape.BLANK;
        if (part.getItem() instanceof PresetTapeItem item) return item.tape;
        if (RecordedTapeItem.id(part) != null) return Tape.RECORDED;
        return Tape.DEFAULT;
    }

}
