package cn.yifang.soundhorn;

import net.minecraft.ChatFormatting;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class SoundHorn implements ModInitializer {
    public static final String ID = "soundhorn";
    private static final List<Item> ITEMS = new ArrayList<>();

    public static final Supplier<Item> HORN = item("horn", HornItem::new);
    public static final Supplier<Item> GUIDE = item("guide_book", HornManual::new);
    public static final Supplier<Item> SCULK_TRIM = item("sculk_trim", SculkShriekCoreItem::new);
    public static final Supplier<Item> WHALE = module("whale_song", HornParts.Module.WHALE);
    public static final Supplier<Item> ELECTRIC = module("electric_king", HornParts.Module.ELECTRIC);
    public static final Supplier<Item> BASS = module("bass_cannon", HornParts.Module.BASS);
    public static final Supplier<Item> GARDEN = module("full_distortion", HornParts.Module.GARDEN);
    public static final Supplier<Item> REVERSE = module("reverse_wave", HornParts.Module.REVERSE);
    public static final Supplier<Item> BLAST_ROAR = module("blast_roar", HornParts.Module.BLAST_ROAR);
    public static final Supplier<Item> BLANK = item("blank_tape", () -> new Item(itemProperties("blank_tape")) {
        @Override public void appendHoverText(ItemStack stack, TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display, java.util.function.Consumer<Component> lines, TooltipFlag flag) {
            lines.accept(Component.translatable("tooltip.soundhorn.tape_type").withStyle(ChatFormatting.LIGHT_PURPLE));
            lines.accept(Component.translatable("tooltip.soundhorn.blank_use").withStyle(ChatFormatting.GRAY));
        }
    });
    public static final Supplier<Item> RECORDED = item("recorded_tape", RecordedTapeItem::new);
    public static final Supplier<Item> STEEL = tape(HornParts.Tape.STEEL, false);
    public static final Supplier<Item> VILLAGER = tape(HornParts.Tape.VILLAGER, false);
    public static final Supplier<MenuType<HornMenu>> MENU = register(BuiltInRegistries.MENU, "horn",
            new ExtendedMenuType<>((id, inventory, data) -> new HornMenu(id, inventory, data.selected(), false, data.sculk()), HornMenu.OpenData.CODEC));
    public static final Supplier<RecipeSerializer<TapeCopyRecipe>> TAPE_COPY = register(BuiltInRegistries.RECIPE_SERIALIZER, "tape_copy",
            customRecipe(TapeCopyRecipe::new));
    static final Supplier<RecipeSerializer<HornSkinRecipe>> HORN_SKIN = register(BuiltInRegistries.RECIPE_SERIALIZER, "apply_sculk_trim",
            customRecipe(HornSkinRecipe::new));

    static {
        for (var tape : HornParts.Tape.values()) {
            if (tape.ordinal() >= HornParts.Tape.BURST.ordinal()) tape(tape, tape.ordinal() >= HornParts.Tape.NO_SUCH.ordinal());
        }
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id("horn"), net.minecraft.world.item.CreativeModeTab.builder(net.minecraft.world.item.CreativeModeTab.Row.TOP, 0)
                .title(Component.translatable("itemGroup.soundhorn"))
                .icon(() -> new ItemStack(HORN.get()))
                .displayItems((parameters, output) -> {
                    output.accept(HORN.get());
                    ItemStack sculk = new ItemStack(HORN.get());
                    HornParts.applySculk(sculk);
                    output.accept(sculk);
                    ITEMS.stream().filter(entry -> entry != HORN.get() && entry != RECORDED.get())
                            .forEach(output::accept);
                })
                .build());
    }

    @Override
    public void onInitialize() {
        HornSounds.register();
        HornNetwork.registerClientboundTypes();
        HornNetwork.register();
        HornLifecycle.register();
        Treasures.register();
    }

    private static Supplier<Item> item(String name, Supplier<Item> factory) {
        Item item = Registry.register(BuiltInRegistries.ITEM, id(name), factory.get());
        ITEMS.add(item);
        return () -> item;
    }

    private static <T, V extends T> Supplier<V> register(Registry<T> registry, String name, V value) {
        Registry.register(registry, id(name), value);
        return () -> value;
    }

    static Item.Properties itemProperties(String name) {
        return new Item.Properties().setId(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.ITEM, id(name)));
    }

    private static <T extends net.minecraft.world.item.crafting.CustomRecipe> RecipeSerializer<T> customRecipe(Supplier<T> factory) {
        return new RecipeSerializer<>(com.mojang.serialization.MapCodec.unit(factory),
                StreamCodec.of((buffer, recipe) -> {}, buffer -> factory.get()));
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ID, path);
    }

    @net.fabricmc.api.Environment(net.fabricmc.api.EnvType.CLIENT)
    public static boolean allowsMicrophone() { return cn.yifang.soundhorn.client.HornClient.allowsMicrophone(); }

    @net.fabricmc.api.Environment(net.fabricmc.api.EnvType.CLIENT)
    public static float microphoneOutput(float intensity) {
        return cn.yifang.soundhorn.client.HornClient.microphoneOutput(intensity);
    }

    private static Supplier<Item> module(String name, HornParts.Module module) {
        return item(name, () -> new HornModuleItem(name, module));
    }

    private static Supplier<Item> tape(HornParts.Tape tape, boolean treasure) {
        return item(tape.key() + "_tape", () -> new PresetTapeItem(tape, treasure));
    }
}
