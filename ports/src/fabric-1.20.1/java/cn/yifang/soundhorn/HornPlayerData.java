package cn.yifang.soundhorn;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

public interface HornPlayerData {
    CompoundTag soundhorn$data();

    static CompoundTag of(ServerPlayer player) {
        return ((HornPlayerData) player).soundhorn$data();
    }
}
