package cn.yifang.soundhorn;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public final class HornManual extends Item {
    public static final List<HornParts.Tape> TAPES = Arrays.stream(HornParts.Tape.values())
            .filter(tape -> tape != HornParts.Tape.DEFAULT).toList();
    private static final String DISCOVERED = "SoundHornDiscoveredTapes";
    private static final String RECORDING = "SoundHornManualRecording";
    private static final String PENDING_BOOK = "SoundHornPendingManual";

    HornManual() { super(new Properties().stacksTo(1)); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            scan(serverPlayer);
            UUID recording = HornRules.allowRecordedTapes() ? recording(serverPlayer) : null;
            HornNetwork.openManual(serverPlayer, discovered(serverPlayer), recording);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("guide.soundhorn.tooltip").withStyle(ChatFormatting.GRAY));
    }

    static UUID recording(ServerPlayer player) {
        var data = HornPlayerData.of(player);
        return data.hasUUID(RECORDING) ? data.getUUID(RECORDING) : null;
    }

    public static ItemStack tapeStack(HornParts.Tape tape) {
        return switch (tape) {
            case BLANK -> new ItemStack(SoundHorn.BLANK.get());
            case RECORDED -> new ItemStack(SoundHorn.RECORDED.get());
            default -> new ItemStack(BuiltInRegistries.ITEM.get(SoundHorn.id(tape.key() + "_tape")));
        };
    }

    public static long flag(HornParts.Tape tape) { return 1L << tape.ordinal(); }

    private static long discovered(ServerPlayer player) {
        return HornPlayerData.of(player).getLong(DISCOVERED);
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
        HornPlayerData.of(player).putUUID(RECORDING, id);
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
        for (var inventory : List.of(player.getInventory().items, player.getInventory().offhand)) {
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
        next.putLong(DISCOVERED, previous.getLong(DISCOVERED));
        if (previous.hasUUID(RECORDING)) next.putUUID(RECORDING, previous.getUUID(RECORDING));
        if (previous.getBoolean(PENDING_BOOK)) next.putBoolean(PENDING_BOOK, true);
    }

    static void tick(ServerPlayer player) {
        if (player.tickCount % 10 != 0) return;
        scan(player);
        var data = HornPlayerData.of(player);
        if (data.getBoolean(PENDING_BOOK)) {
            ItemStack book = new ItemStack(SoundHorn.GUIDE.get());
            boolean hasBook = java.util.stream.Stream.concat(player.getInventory().items.stream(),
                    player.getInventory().offhand.stream()).anyMatch(stack -> stack.is(SoundHorn.GUIDE.get()));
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
