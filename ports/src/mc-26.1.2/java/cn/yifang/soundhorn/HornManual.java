package cn.yifang.soundhorn;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public final class HornManual extends Item {
    static final List<String> RECIPES = List.of("horn", "apply_sculk_trim", "whale_song", "electric_king",
            "bass_cannon", "full_distortion", "reverse_wave", "blast_roar", "blank_tape", "steel_tape",
            "villager_tape", "burst_tape", "wolf_tape", "cow_tape", "sheep_tape", "chicken_tape", "pig_tape",
            "snap_tape", "tape_copy");
    public static final List<HornParts.Tape> TAPES = Arrays.stream(HornParts.Tape.values())
            .filter(tape -> tape != HornParts.Tape.DEFAULT).toList();
    private static final String DISCOVERED = "SoundHornDiscoveredTapes";
    private static final String RECORDING = "SoundHornManualRecording";
    private static final String PENDING_BOOK = "SoundHornPendingManual";

    HornManual() { super(SoundHorn.itemProperties("guide_book").stacksTo(1)); }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            scan(serverPlayer);
            UUID recording = HornRules.allowRecordedTapes() ? recording(serverPlayer) : null;
            HornNetwork.openManual(serverPlayer, discovered(serverPlayer), recording);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display, java.util.function.Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable("guide.soundhorn.tooltip").withStyle(ChatFormatting.GRAY));
    }

    static UUID recording(ServerPlayer player) {
        var data = HornPlayerData.of(player);
        return readRecording(data);
    }

    public static ItemStack tapeStack(HornParts.Tape tape) {
        return switch (tape) {
            case BLANK -> new ItemStack(SoundHorn.BLANK.get());
            case RECORDED -> new ItemStack(SoundHorn.RECORDED.get());
            default -> new ItemStack(BuiltInRegistries.ITEM.getValue(SoundHorn.id(tape.key() + "_tape")));
        };
    }

    public static long flag(HornParts.Tape tape) { return 1L << tape.ordinal(); }

    private static UUID readRecording(net.minecraft.nbt.CompoundTag data) {
        return data.read(RECORDING, net.minecraft.core.UUIDUtil.CODEC).orElse(null);
    }

    private static long discovered(ServerPlayer player) {
        return HornPlayerData.of(player).getLongOr(DISCOVERED, 0);
    }

    static void discover(ServerPlayer player, ItemStack stack) {
        long before = discovered(player);
        store(player, before, before | discoverStack(player, stack));
    }

    private static long discoverStack(ServerPlayer player, ItemStack stack) {
        if (stack.is(SoundHorn.HORN.get())) {
            if (!HornParts.isSculk(stack)) HornAdvancements.award(player, SoundHorn.id("root"), "copper_horn");
            stack = HornParts.get(stack, HornParts.TAPE_SLOT);
        }
        if (stack.is(SoundHorn.BLANK.get())) return flag(HornParts.Tape.BLANK);
        if (stack.getItem() instanceof PresetTapeItem tape) return flag(tape.tape);
        UUID id = RecordedTapeItem.id(stack);
        if (id == null) return 0;
        HornPlayerData.of(player).store(RECORDING, net.minecraft.core.UUIDUtil.CODEC, id);
        return flag(HornParts.Tape.RECORDED);
    }

    private static void store(ServerPlayer player, long before, long after) {
        if (after != before) HornPlayerData.of(player).putLong(DISCOVERED, after);
        if (after != before && TAPES.stream().allMatch(tape -> (after & flag(tape)) != 0)) {
            HornAdvancements.award(player, SoundHorn.id("chrono_bibliotheca"));
        }
    }

    private static void scan(ServerPlayer player) {
        long before = discovered(player);
        long after = before;
        for (var inventory : List.of(player.getInventory().getNonEquipmentItems(), List.of(player.getOffhandItem()))) {
            for (ItemStack stack : inventory) after |= discoverStack(player, stack);
        }
        store(player, before, after);
    }

    static void join(ServerPlayer player) {
        HornPlayerData.of(player).putBoolean(PENDING_BOOK, true);
        scan(player);
    }

    static void copy(ServerPlayer original, ServerPlayer replacement) {
        var previous = HornPlayerData.of(original);
        var next = HornPlayerData.of(replacement);
        next.putLong(DISCOVERED, previous.getLongOr(DISCOVERED, 0));
        UUID recording = readRecording(previous);
        if (recording != null) next.store(RECORDING, net.minecraft.core.UUIDUtil.CODEC, recording);
        if (previous.getBooleanOr(PENDING_BOOK, false)) next.putBoolean(PENDING_BOOK, true);
    }

    static void tick(ServerPlayer player) {
        if (player.tickCount % 10 != 0) return;
        scan(player);
        var data = HornPlayerData.of(player);
        if (data.getBooleanOr(PENDING_BOOK, false)) {
            ItemStack book = new ItemStack(SoundHorn.GUIDE.get());
            boolean hasBook = java.util.stream.Stream.concat(player.getInventory().getNonEquipmentItems().stream(),
                    List.of(player.getOffhandItem()).stream()).anyMatch(stack -> stack.is(SoundHorn.GUIDE.get()));
            if (hasBook || player.getInventory().add(book)) data.remove(PENDING_BOOK);
        }
    }

    public static void crafted(Player owner, ItemStack result, net.minecraft.world.inventory.CraftingContainer crafting) {
        if (!(owner instanceof ServerPlayer player)) return;
        discover(player, result);
        if (HornParts.copyableTape(result) && !TapeCopyRecipe.source(crafting.asCraftInput()).isEmpty()) {
            HornAdvancements.award(player, SoundHorn.id("pirated_music"));
        }
    }
}
