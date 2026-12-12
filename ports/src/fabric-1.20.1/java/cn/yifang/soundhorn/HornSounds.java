package cn.yifang.soundhorn;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.function.Supplier;

import java.util.EnumMap;
import java.util.Map;

public final class HornSounds {
    private static final Map<HornParts.Module, Map<HornParts.Tape, Supplier<SoundEvent>>> PROCESSED =
            new EnumMap<>(HornParts.Module.class);
    public static final Supplier<SoundEvent> RECORDING = sound("recording");
    private static final Map<HornParts.Tape, Supplier<SoundEvent>> CHARGE = new EnumMap<>(HornParts.Tape.class);

    static {
        for (var module : HornParts.Module.values()) register(module);
        for (var tape : new HornParts.Tape[] {HornParts.Tape.LAO_WU, HornParts.Tape.BIG_DOG_BARK, HornParts.Tape.SAMPLE_114}) {
            String name = "charge_" + tape.key();
            CHARGE.put(tape, sound(name));
        }
    }

    private static final Map<HornParts.Module, Supplier<SoundEvent>> SCULK = new EnumMap<>(HornParts.Module.class);

    static {
        for (var module : HornParts.Module.values()) {
            String name = module.key() + ".sculk_default";
            SCULK.put(module, sound(name));
        }
    }

    private HornSounds() {}

    static void register() { /* Calling this method initializes the sound registrations. */ }

    private static Supplier<SoundEvent> sound(String name) {
        var id = SoundHorn.id(name);
        var sound = Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
        return () -> sound;
    }

    private static void register(HornParts.Module module) {
        var sounds = new EnumMap<HornParts.Tape, Supplier<SoundEvent>>(HornParts.Tape.class);
        for (var tape : HornParts.Tape.values()) {
            if (tape == HornParts.Tape.BLANK || tape == HornParts.Tape.RECORDED) continue;
            String name = module.key() + "." + tape.key();
            sounds.put(tape, sound(name));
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
