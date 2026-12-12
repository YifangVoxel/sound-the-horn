package cn.yifang.soundhorn;

import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;

final class Treasures {
    private Treasures() {}

    static void register() {
        LootTableEvents.MODIFY.register((key, table, source, registries) -> {
            var id = key.identifier();
            boolean fishing = key.equals(BuiltInLootTables.FISHING_TREASURE);
            boolean chest = id.getPath().startsWith("chests/")
                    || ((cn.yifang.soundhorn.mixin.LootTableBuilderAccessor) table).soundhorn$parameterSet() == LootContextParamSets.CHEST;
            if (fishing || chest) {
                var pool = LootPool.lootPool();
                pool.when(LootItemRandomChanceCondition.randomChance(fishing ? 0.20F : 0.12F));
                for (var tape : HornManual.TAPES) {
                    if (tape.ordinal() >= HornParts.Tape.NO_SUCH.ordinal()) {
                        pool.add(LootItem.lootTableItem(BuiltInRegistries.ITEM.getValue(SoundHorn.id(tape.key() + "_tape"))));
                    }
                }
                table.withPool(pool);
            }
            if (key.equals(BuiltInLootTables.ANCIENT_CITY)) {
                table.withPool(LootPool.lootPool().add(LootItem.lootTableItem(SoundHorn.SCULK_TRIM.get()))
                        .when(LootItemRandomChanceCondition.randomChance(0.15F)));
            }
            if (id.equals(net.minecraft.resources.Identifier.withDefaultNamespace("entities/warden"))) {
                table.withPool(LootPool.lootPool().add(LootItem.lootTableItem(SoundHorn.SCULK_TRIM.get())));
            }
        });
    }
}
