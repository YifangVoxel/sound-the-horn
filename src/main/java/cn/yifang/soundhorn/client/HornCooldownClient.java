package cn.yifang.soundhorn.client;

import net.minecraft.client.Minecraft;

import java.lang.ref.WeakReference;

public final class HornCooldownClient {
    private static WeakReference<Object> bypassConnection = new WeakReference<>(null);

    private HornCooldownClient() {}

    public static void setEnabled(boolean enabled) {
        bypassConnection = new WeakReference<>(enabled ? null : Minecraft.getInstance().getConnection());
    }

    public static boolean enabled() {
        Object connection = Minecraft.getInstance().getConnection();
        return connection == null || connection != bypassConnection.get();
    }
}
