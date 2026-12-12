package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.SoundHorn;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(value = SoundHorn.ID, dist = Dist.CLIENT)
public final class SoundHornClient {
    public SoundHornClient(IEventBus bus) {
        HornClient.register(bus);
    }
}
