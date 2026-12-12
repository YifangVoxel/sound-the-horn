package cn.yifang.soundhorn;

import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.EnumMap;
import java.util.Map;

public final class HornSounds {
    static final DeferredRegister<SoundEvent> EVENTS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, SoundHorn.ID);
    private static final Map<HornParts.Module, Map<HornParts.Tape, RegistryObject<SoundEvent>>> PROCESSED =
            new EnumMap<>(HornParts.Module.class);
    public static final RegistryObject<SoundEvent> RECORDING = EVENTS.register("recording",
            () -> SoundEvent.createVariableRangeEvent(SoundHorn.id("recording")));
    private static final Map<HornParts.Tape, RegistryObject<SoundEvent>> CHARGE = new EnumMap<>(HornParts.Tape.class);

    static {
        for (var module : HornParts.Module.values()) register(module);
        for (var tape : new HornParts.Tape[] {HornParts.Tape.LAO_WU, HornParts.Tape.BIG_DOG_BARK, HornParts.Tape.SAMPLE_114}) {
            String name = "charge_" + tape.key();
            CHARGE.put(tape, EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(SoundHorn.id(name))));
        }
    }

    private static final Map<HornParts.Module, RegistryObject<SoundEvent>> SCULK = new EnumMap<>(HornParts.Module.class);

    static {
        for (var module : HornParts.Module.values()) {
            String name = module.key() + ".sculk_default";
            SCULK.put(module, EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(SoundHorn.id(name))));
        }
    }

    private HornSounds() {}

    private static void register(HornParts.Module module) {
        var sounds = new EnumMap<HornParts.Tape, RegistryObject<SoundEvent>>(HornParts.Tape.class);
        for (var tape : HornParts.Tape.values()) {
            if (tape == HornParts.Tape.BLANK || tape == HornParts.Tape.RECORDED) continue;
            String name = module.key() + "." + tape.key();
            sounds.put(tape, EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(SoundHorn.id(name))));
        }
        PROCESSED.put(module, sounds);
    }

    public static SoundEvent release(HornParts.Module module, HornParts.Tape tape, boolean sculk) {
        if (sculk && tape == HornParts.Tape.DEFAULT) return SCULK.get(module).get();
        if (tape == HornParts.Tape.BLANK || tape == HornParts.Tape.RECORDED) return null;
        return PROCESSED.get(module).get(tape).get();
    }

    public static SoundEvent charge(HornParts.Tape tape) {
        var sound = CHARGE.get(tape);
        return sound == null ? null : sound.get();
    }
}
