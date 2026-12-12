package cn.yifang.soundhorn;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.LootTableLoadEvent;

final class Treasures {
    private Treasures() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(Treasures::modify);
    }

    private static void modify(LootTableLoadEvent event) {
        var table = event.getTable();
        var key = event.getKey();
        boolean fishing = key.equals(BuiltInLootTables.FISHING_TREASURE);
        boolean chest = table.getParamSet() == LootContextParamSets.CHEST || key.location().getPath().startsWith("chests/");
        if (fishing || chest) {
            var pool = LootPool.lootPool();
            pool.when(LootItemRandomChanceCondition.randomChance(fishing ? 0.20F : 0.12F));
            for (var tape : HornManual.TAPES) {
                if (tape.ordinal() >= HornParts.Tape.NO_SUCH.ordinal()) {
                    pool.add(LootItem.lootTableItem(BuiltInRegistries.ITEM.get(SoundHorn.id(tape.key() + "_tape"))));
                }
            }
            table.addPool(pool.name(SoundHorn.ID + "_treasure_tapes").build());
        }
        if (key.equals(BuiltInLootTables.ANCIENT_CITY)) {
            table.addPool(LootPool.lootPool().name(SoundHorn.ID + "_sculk_core")
                    .add(LootItem.lootTableItem(SoundHorn.SCULK_TRIM.get()))
                    .when(LootItemRandomChanceCondition.randomChance(0.15F)).build());
        }
        if (key.location().equals(ResourceLocation.withDefaultNamespace("entities/warden"))) {
            table.addPool(LootPool.lootPool().name(SoundHorn.ID + "_sculk_core")
                    .add(LootItem.lootTableItem(SoundHorn.SCULK_TRIM.get())).build());
        }
    }
}
