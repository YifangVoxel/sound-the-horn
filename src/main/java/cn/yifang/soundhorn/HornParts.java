package cn.yifang.soundhorn;

import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

public final class HornParts {
    public static final int MODULE_SLOT = 0;
    public static final int TAPE_SLOT = 1;
    private static final String[] KEYS = {"HornModule", "HornTape"};
    private static final String VERSION = "HornPartsVersion";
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
        if (horn.getTag() == null || !horn.getTag().contains(KEYS[slot], Tag.TAG_COMPOUND)) return ItemStack.EMPTY;
        ItemStack part = ItemStack.of(horn.getTag().getCompound(KEYS[slot]));
        if (!accepts(slot, part)) return ItemStack.EMPTY;
        part.setCount(1);
        return part;
    }

    public static void set(ItemStack horn, int slot, ItemStack part) {
        if (part.isEmpty()) horn.removeTagKey(KEYS[slot]);
        else if (accepts(slot, part)) {
            ItemStack one = part.copyWithCount(1);
            var tag = horn.getOrCreateTag();
            tag.putInt(VERSION, Math.max(1, tag.getInt(VERSION)));
            tag.put(KEYS[slot], one.save(new net.minecraft.nbt.CompoundTag()));
        }
    }

    public static boolean isSculk(ItemStack horn) {
        return horn.hasTag() && horn.getTag().getBoolean(SCULK);
    }

    static void applySculk(ItemStack horn) { horn.getOrCreateTag().putBoolean(SCULK, true); }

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
