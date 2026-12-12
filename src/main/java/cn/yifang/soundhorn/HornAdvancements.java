package cn.yifang.soundhorn;

import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.item.ItemStack;

final class HornAdvancements {
    private static final ResourceLocation NOISE_MARINE = SoundHorn.id("noise_marine");
    private static final ResourceLocation ONE_MILLION_VOICES = SoundHorn.id("one_million_voices");
    private static final ResourceLocation SOTOA_IMPRESSED = SoundHorn.id("sotoa_impressed");
    private static final ResourceLocation HUMAN_RADIO = SoundHorn.id("the_human_radio");

    private HornAdvancements() {}

    static void registerPredicates() {
        ItemPredicate.register(SoundHorn.id("copper_horn"), json -> new ItemPredicate() {
            @Override public boolean matches(ItemStack stack) {
                return stack.is(SoundHorn.HORN.get()) && !HornParts.isSculk(stack);
            }
        });
    }

    static void released(ServerPlayer player, HornParts.Module module, HornParts.Tape tape, float volume,
                         boolean fallFlying) {
        if (module != HornParts.Module.BASIC && tape != HornParts.Tape.DEFAULT) award(player, NOISE_MARINE);
        if (module == HornParts.Module.BLAST_ROAR && HornMath.blastOutput(volume) >= 1F) {
            award(player, ONE_MILLION_VOICES);
        }
        if (fallFlying) award(player, SOTOA_IMPRESSED);
    }

    static void recorded(ServerPlayer player) { award(player, HUMAN_RADIO); }

    static void sculkKill(ServerPlayer player, LivingEntity target) {
        if (target instanceof Enemy && !(target instanceof NeutralMob || target instanceof Spider || target instanceof Piglin)
                && !player.isAlliedTo(target)) {
            award(player, SoundHorn.id("watch_the_warden"));
        }
    }

    static void award(ServerPlayer player, ResourceLocation id) {
        var advancement = player.serverLevel().getServer().getAdvancements().getAdvancement(id);
        if (advancement != null) player.getAdvancements().award(advancement, "completed");
    }
}
