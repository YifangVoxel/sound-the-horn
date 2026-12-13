package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornParts;
import cn.yifang.soundhorn.HornSounds;
import cn.yifang.soundhorn.SoundHorn;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;

final class RemoteChargeSound extends AbstractTickableSoundInstance {
    private static final Map<Player, RemoteChargeSound> PLAYING = new HashMap<>();

    private final Player player;
    private final HornParts.Tape tape;

    private RemoteChargeSound(Player player, HornParts.Tape tape, SoundEvent sound) {
        super(sound, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
        this.player = player;
        this.tape = tape;
        attenuation = Attenuation.LINEAR;
        tick();
    }

    static void tickPlayers(Minecraft minecraft) {
        PLAYING.entrySet().removeIf(entry -> {
            RemoteChargeSound sound = entry.getValue();
            if (sound.stillCharging()) return false;
            minecraft.getSoundManager().stop(sound);
            return true;
        });
        if (minecraft.level == null) return;
        for (Player player : minecraft.level.players()) {
            if (player == minecraft.player || PLAYING.containsKey(player) || !usingHorn(player)) continue;
            HornParts.Tape tape = HornParts.tape(player.getUseItem());
            SoundEvent event = HornSounds.charge(tape);
            if (event == null) continue;
            var sound = new RemoteChargeSound(player, tape, event);
            PLAYING.put(player, sound);
            minecraft.getSoundManager().play(sound);
        }
    }

    private static boolean usingHorn(Player player) {
        return player.isAlive() && !player.isRemoved() && player.isUsingItem()
                && player.getUseItem().is(SoundHorn.HORN.get());
    }

    private boolean stillCharging() {
        return Minecraft.getInstance().level == player.level() && usingHorn(player)
                && HornParts.tape(player.getUseItem()) == tape;
    }

    @Override
    public void tick() {
        if (!stillCharging()) {
            stop();
            return;
        }
        x = player.getX();
        y = player.getEyeY();
        z = player.getZ();
        volume = MicInput.playbackVolume;
    }
}
