package cn.yifang.soundhorn;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;

@Mod.EventBusSubscriber(modid = SoundHorn.ID)
final class Treasures extends LootModifier {
    private static final java.util.List<ResourceLocation> TAPES = java.util.Arrays.stream(HornParts.Tape.values())
            .filter(tape -> tape.ordinal() >= HornParts.Tape.NO_SUCH.ordinal())
            .map(tape -> SoundHorn.id(tape.key() + "_tape")).toList();

    static final Codec<ChestTapes> CHEST_TAPES_CODEC = RecordCodecBuilder.create(instance ->
            codecStart(instance).apply(instance, ChestTapes::new));

    @SubscribeEvent
    public static void fishing(LootTableLoadEvent event) {
        if (!event.getName().equals(BuiltInLootTables.FISHING_TREASURE)) return;
        var pool = LootPool.lootPool().name(SoundHorn.ID + "_treasure_tapes")
                .when(LootItemRandomChanceCondition.randomChance(0.20F));
        for (ResourceLocation id : TAPES) pool.add(LootItem.lootTableItem(BuiltInRegistries.ITEM.get(id)));
        event.getTable().addPool(pool.build());
    }

    static final class ChestTapes extends LootModifier {
        ChestTapes(LootItemCondition[] conditions) { super(conditions); }

        @Override protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generated, LootContext context) {
            var id = context.getQueriedLootTableId();
            var table = context.getLevel().getServer().getLootData().getLootTable(id);
            if (table.getParamSet() == LootContextParamSets.CHEST || id.getPath().startsWith("chests/")) {
                var tape = TAPES.get(context.getRandom().nextInt(TAPES.size()));
                generated.add(new ItemStack(BuiltInRegistries.ITEM.get(tape)));
            }
            return generated;
        }

        @Override public Codec<? extends IGlobalLootModifier> codec() { return CHEST_TAPES_CODEC; }
    }

    static final Codec<Treasures> CODEC = RecordCodecBuilder.create(instance ->
            codecStart(instance).and(BuiltInRegistries.ITEM.byNameCodec().fieldOf("item")
                    .forGetter(modifier -> modifier.item)).apply(instance, Treasures::new));

    private final Item item;

    Treasures(LootItemCondition[] conditions, Item item) {
        super(conditions);
        this.item = item;
    }

    @Override protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generated, LootContext context) {
        generated.add(new ItemStack(item));
        return generated;
    }

    @Override public Codec<? extends IGlobalLootModifier> codec() { return CODEC; }
}
