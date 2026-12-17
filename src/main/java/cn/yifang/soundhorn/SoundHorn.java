package cn.yifang.soundhorn;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import com.mojang.serialization.Codec;
import net.minecraftforge.common.loot.IGlobalLootModifier;

import java.util.List;

@Mod(SoundHorn.ID)
public final class SoundHorn {
    public static final String ID = "soundhorn";
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    private static final DeferredRegister<RecipeSerializer<?>> RECIPES =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, ID);
    private static final DeferredRegister<Codec<? extends IGlobalLootModifier>> LOOT =
            DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, ID);

    public static final RegistryObject<Item> HORN = ITEMS.register("horn", HornItem::new);
    public static final RegistryObject<Item> GUIDE = ITEMS.register("guide_book", HornManual::new);
    public static final RegistryObject<Item> SCULK_TRIM = ITEMS.register("sculk_trim", SculkShriekCoreItem::new);
    public static final RegistryObject<Item> WHALE = module("whale_song", HornParts.Module.WHALE);
    public static final RegistryObject<Item> ELECTRIC = module("electric_king", HornParts.Module.ELECTRIC);
    public static final RegistryObject<Item> BASS = module("bass_cannon", HornParts.Module.BASS);
    public static final RegistryObject<Item> GARDEN = module("full_distortion", HornParts.Module.GARDEN);
    public static final RegistryObject<Item> REVERSE = module("reverse_wave", HornParts.Module.REVERSE);
    public static final RegistryObject<Item> BLAST_ROAR = module("blast_roar", HornParts.Module.BLAST_ROAR);
    public static final RegistryObject<Item> BLANK = ITEMS.register("blank_tape", () -> new Item(new Item.Properties()) {
        @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("tooltip.soundhorn.tape_type").withStyle(ChatFormatting.LIGHT_PURPLE));
            lines.add(Component.translatable("tooltip.soundhorn.blank_use").withStyle(ChatFormatting.GRAY));
        }
    });
    public static final RegistryObject<Item> RECORDED = ITEMS.register("recorded_tape", RecordedTapeItem::new);
    public static final RegistryObject<Item> STEEL = tape(HornParts.Tape.STEEL, false);
    public static final RegistryObject<Item> VILLAGER = tape(HornParts.Tape.VILLAGER, false);
    public static final RegistryObject<MenuType<HornMenu>> MENU = MENUS.register("horn",
            () -> IForgeMenuType.create((id, inventory, buffer) -> new HornMenu(id, inventory, buffer.readVarInt(), false, buffer.readBoolean())));
    public static final RegistryObject<RecipeSerializer<TapeCopyRecipe>> TAPE_COPY = RECIPES.register("tape_copy",
            () -> new SimpleCraftingRecipeSerializer<>(TapeCopyRecipe::new));
    static final RegistryObject<RecipeSerializer<HornSkinRecipe>> HORN_SKIN = RECIPES.register("apply_sculk_trim",
            () -> new SimpleCraftingRecipeSerializer<>(HornSkinRecipe::new));

    static {
        for (var tape : HornParts.Tape.values()) {
            if (tape.ordinal() >= HornParts.Tape.BURST.ordinal()) tape(tape, tape.ordinal() >= HornParts.Tape.NO_SUCH.ordinal());
        }
        LOOT.register("treasure_tape", () -> Treasures.CODEC);
        LOOT.register("chest_tapes", () -> Treasures.CHEST_TAPES_CODEC);
        TABS.register("horn", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.soundhorn"))
                .icon(() -> new ItemStack(HORN.get()))
                .displayItems((parameters, output) -> {
                    output.accept(HORN.get());
                    ItemStack sculk = new ItemStack(HORN.get());
                    HornParts.applySculk(sculk);
                    output.accept(sculk);
                    ITEMS.getEntries().stream().filter(entry -> entry != HORN && entry != RECORDED)
                            .forEach(entry -> output.accept(entry.get()));
                })
                .build());
    }

    public SoundHorn() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        HornEnchantments.register(bus);
        MENUS.register(bus);
        TABS.register(bus);
        RECIPES.register(bus);
        LOOT.register(bus);
        HornSounds.EVENTS.register(bus);
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(HornAdvancements::registerPredicates));
        var forge = MinecraftForge.EVENT_BUS;
        forge.addListener((ServerAboutToStartEvent event) -> HornRules.load(event.getServer()));
        forge.addListener((ServerStoppedEvent event) -> HornRules.reset());
        forge.addListener((RegisterCommandsEvent event) -> HornCommands.register(event.getDispatcher(),
                source -> source.hasPermission(2), source -> source.getServer().isPvpAllowed()));
        HornNetwork.register();
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(ID, path);
    }

    public static boolean allowsMicrophone() { return HornRules.ALLOW_MIC.get(); }
    public static float microphoneOutput(float intensity) { return HornRules.microphoneOutput(intensity); }

    private static RegistryObject<Item> module(String name, HornParts.Module module) {
        return ITEMS.register(name, () -> new HornModuleItem(module));
    }

    private static RegistryObject<Item> tape(HornParts.Tape tape, boolean treasure) {
        return ITEMS.register(tape.key() + "_tape", () -> new PresetTapeItem(tape, treasure));
    }
}
