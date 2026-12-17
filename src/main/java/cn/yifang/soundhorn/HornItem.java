package cn.yifang.soundhorn;

import cn.yifang.soundhorn.client.HornCooldownClient;
import cn.yifang.soundhorn.client.HornClient;
import cn.yifang.soundhorn.client.HornPose;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.fml.DistExecutor;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Consumer;

public final class HornItem extends Item {
    private static final String COOLDOWN_END = "HornCooldownEnd";
    private static final String COOLDOWN_DURATION = "HornCooldownDuration";

    public HornItem() { super(new Properties().durability(192).setNoRepair()); }

    public static long cooldownRemaining(ItemStack horn, Level level) {
        boolean enabled = level.isClientSide ? HornCooldownClient.enabled() : HornServerPolicy.cooldownEnabled();
        if (!enabled) return 0;
        return horn.hasTag() ? Math.max(0, horn.getTag().getLong(COOLDOWN_END) - level.getGameTime()) : 0;
    }

    public static float cooldownProgress(ItemStack horn, Level level, float partialTick) {
        long remaining = cooldownRemaining(horn, level);
        if (remaining == 0) return 0;
        int duration = horn.getTag().getInt(COOLDOWN_DURATION);
        if (duration <= 0) duration = HornEnchantments.cooldown(horn, HornRules.cooldown(HornParts.module(horn)));
        return net.minecraft.util.Mth.clamp((remaining - partialTick) / Math.max(1, duration), 0, 1);
    }

    static void startCooldown(ItemStack horn, Level level, int ticks) {
        if (HornServerPolicy.cooldownEnabled() && ticks > 0) {
            var tag = horn.getOrCreateTag();
            tag.putLong(COOLDOWN_END, level.getGameTime() + ticks);
            tag.putInt(COOLDOWN_DURATION, ticks);
        } else {
            horn.removeTagKey(COOLDOWN_END);
            horn.removeTagKey(COOLDOWN_DURATION);
        }
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(HornPose.INSTANCE);
    }

    @Override
    public Component getName(ItemStack stack) {
        return HornParts.isSculk(stack)
                ? Component.translatable("item.soundhorn.sculk_horn").withStyle(style -> style.withColor(0x54DFCC))
                : super.getName(stack).copy().withStyle(ChatFormatting.GOLD);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || player.isUsingItem()) {
            return InteractionResultHolder.fail(stack);
        }
        if (player.isShiftKeyDown()) {
            if (player instanceof ServerPlayer server) openMenu(server, server.getInventory().selected);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        long remaining = cooldownRemaining(stack, level);
        if (remaining > 0) {
            if (level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.soundhorn.cooling",
                        String.format(java.util.Locale.ROOT, "%.1f", remaining / 20.0)), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        if (player.isUsingItem()) {
            if (player instanceof ServerPlayer server) HornUse.start(server, stack);
            else if (player.isLocalPlayer()) DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> HornClient::begin);
        }
        return InteractionResultHolder.consume(stack);
    }

    static void openMenu(ServerPlayer player, int selected) {
        if (!player.isAlive() || player.isSpectator() || player.isUsingItem()
                || player.containerMenu != player.inventoryMenu || player.getInventory().selected != selected
                || !player.getMainHandItem().is(SoundHorn.HORN.get())) return;
        ItemStack horn = player.getMainHandItem();
        boolean sculk = HornParts.isSculk(horn);
        Component title = horn.hasCustomHoverName() ? horn.getHoverName()
                : Component.translatable(sculk ? "screen.soundhorn.sculk_title" : "screen.soundhorn.title");
        NetworkHooks.openScreen(player, new SimpleMenuProvider(
                (id, inventory, owner) -> new HornMenu(id, inventory, selected, true, sculk),
                title), buffer -> {
            buffer.writeVarInt(selected);
            buffer.writeBoolean(sculk);
        });
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || context.getHand() != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        return use(context.getLevel(), player, context.getHand()).getResult();
    }

    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.TOOT_HORN; }
    @Override public int getUseDuration(ItemStack stack) { return Integer.MAX_VALUE; }
    @Override public int getEnchantmentValue() { return 13; }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (user instanceof ServerPlayer player) HornUse.released(player, stack);
    }

    @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return material.is(Items.COPPER_INGOT); }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        if (HornParts.isSculk(stack)) {
            lines.add(Component.translatable("tooltip.soundhorn.sculk_volume").withStyle(ChatFormatting.AQUA));
            if (HornParts.module(stack) == HornParts.Module.BASIC) {
                lines.add(Component.translatable("tooltip.soundhorn.sculk_wave").withStyle(ChatFormatting.GRAY));
                lines.add(Component.translatable("tooltip.soundhorn.sculk_sense").withStyle(ChatFormatting.GRAY));
            }
            lines.add(Component.empty());
        }
        lines.add(Component.translatable("tooltip.soundhorn.use").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.soundhorn.menu").withStyle(ChatFormatting.GRAY));
        for (int slot = 0; slot < 2; slot++) {
            ItemStack part = HornParts.get(stack, slot);
            if (!part.isEmpty()) lines.add(Component.translatable(
                    slot == HornParts.MODULE_SLOT ? "tooltip.soundhorn.module" : "tooltip.soundhorn.tape",
                    part.getHoverName().copy().withStyle(ChatFormatting.WHITE))
                    .withStyle(slot == HornParts.MODULE_SLOT ? ChatFormatting.AQUA : ChatFormatting.LIGHT_PURPLE));
        }
    }
}
