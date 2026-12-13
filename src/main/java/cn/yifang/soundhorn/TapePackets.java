package cn.yifang.soundhorn;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.UUID;
import java.util.function.Consumer;

public final class TapePackets {
    public static final int SECONDS = 3;
    public static final int SAMPLE_RATE = 48_000;
    public static final int AUDIO_BYTES = SECONDS * SAMPLE_RATE * 2;
    private static final int CHUNK_BYTES = 24_000;

    private TapePackets() {}

    public static void upload(int menu, UUID id, byte[] audio, Consumer<Upload> send) {
        if (audio.length != AUDIO_BYTES) throw new IllegalArgumentException("Invalid tape length");
        for (int offset = 0; offset < audio.length; offset += CHUNK_BYTES) {
            send.accept(new Upload(menu, id, offset, Arrays.copyOfRange(audio, offset, offset + CHUNK_BYTES)));
        }
    }

    public record Upload(int menu, UUID id, int offset, byte[] data) {
        public static final int IMPORT = -1;

        void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(menu);
            buffer.writeUUID(id);
            buffer.writeVarInt(offset);
            buffer.writeByteArray(data);
        }

        static Upload read(FriendlyByteBuf buffer) {
            return new Upload(buffer.readVarInt(), buffer.readUUID(), buffer.readVarInt(), buffer.readByteArray(CHUNK_BYTES));
        }

        boolean valid() {
            return offset >= 0 && offset < AUDIO_BYTES && offset % CHUNK_BYTES == 0 && data.length == CHUNK_BYTES;
        }
    }

    public record Preview(int request, UUID id) {
        void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(request);
            buffer.writeUUID(id);
        }

        static Preview read(FriendlyByteBuf buffer) {
            return new Preview(buffer.readVarInt(), buffer.readUUID());
        }
    }

    public record Audio(int request, HornParts.Module module, float pitch, int playerId, int distance, Vec3 origin, byte[] data) {
        public static final int RELEASE = 0;

        void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(request);
            buffer.writeEnum(module);
            buffer.writeFloat(pitch);
            buffer.writeVarInt(playerId);
            buffer.writeVarInt(distance);
            buffer.writeDouble(origin.x);
            buffer.writeDouble(origin.y);
            buffer.writeDouble(origin.z);
            buffer.writeByteArray(data);
        }

        static Audio read(FriendlyByteBuf buffer) {
            return new Audio(buffer.readVarInt(), buffer.readEnum(HornParts.Module.class), buffer.readFloat(),
                    buffer.readVarInt(), buffer.readVarInt(), new Vec3(buffer.readDouble(), buffer.readDouble(),
                    buffer.readDouble()), buffer.readByteArray(AUDIO_BYTES));
        }
    }
}
