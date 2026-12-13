package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornNetwork;
import cn.yifang.soundhorn.TapePackets;
import net.minecraft.client.Minecraft;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

final class ClientTapeTransfer {
    private static final Set<UUID> imported = new HashSet<>();
    private static java.lang.ref.WeakReference<Object> connection = new java.lang.ref.WeakReference<>(null);
    private static boolean allowed;
    private static Object previewScreen;
    private static int previewRequest;
    private static int nextRequest;

    private ClientTapeTransfer() {}

    static void setAllowed(boolean value) {
        if (connected()) allowed = value;
    }

    static boolean allowed() { return connected() && allowed; }

    static void importLocal(UUID id) {
        if (id == null || !allowed() || imported.contains(id)) return;
        byte[] audio = RecordedTapePlayback.readLocal(id);
        if (audio != null) HornNetwork.record(TapePackets.Upload.IMPORT, id, audio);
    }

    static void acknowledge(UUID id) {
        if (connected()) imported.add(id);
    }

    static void preview(UUID id) {
        if (!allowed()) return;
        importLocal(id);
        if (nextRequest == Integer.MAX_VALUE) nextRequest = 0;
        previewRequest = ++nextRequest;
        previewScreen = Minecraft.getInstance().screen;
        HornNetwork.previewTape(previewRequest, id);
    }

    static boolean acceptPreview(int request) {
        if (!connected() || request != previewRequest || previewScreen != Minecraft.getInstance().screen) return false;
        cancelPreview();
        return true;
    }

    static void cancelPreview() {
        previewRequest = 0;
        previewScreen = null;
    }

    private static boolean connected() {
        Object current = Minecraft.getInstance().getConnection();
        if (current != connection.get()) {
            connection = new java.lang.ref.WeakReference<>(current);
            allowed = false;
            imported.clear();
            cancelPreview();
        }
        return current != null;
    }
}
