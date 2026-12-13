package cn.yifang.soundhorn;

import net.minecraft.world.SimpleContainer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

public final class HornMenu extends AbstractContainerMenu {
    public record OpenData(int selected, boolean sculk) {
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenData> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, OpenData::selected, ByteBufCodecs.BOOL, OpenData::sculk, OpenData::new);
    }

    private final int hotbarSlot;
    private final ItemStack horn;
    private final boolean sculk;

    public static final int WIDTH = 176;
    public static final int HEIGHT = 192;

    public HornMenu(int id, Inventory inventory, int hotbarSlot, boolean server, boolean sculk) {
        super(SoundHorn.MENU.get(), id);
        this.hotbarSlot = hotbarSlot;
        this.sculk = sculk;
        horn = inventory.getItem(hotbarSlot);
        SimpleContainer parts = new SimpleContainer(2) {
            @Override
            public void setChanged() {
                if (!server) return;
                for (int slot = 0; slot < getContainerSize(); slot++) {
                    HornParts.set(horn, slot, getItem(slot));
                }
                inventory.setChanged();
            }
        };
        if (server) {
            var module = HornParts.get(horn, 0);
            var tape = HornParts.get(horn, 1);
            parts.getItems().set(0, module);
            parts.getItems().set(1, tape);
        }
        addSlot(partSlot(parts, 0, 71));
        addSlot(partSlot(parts, 1, 89));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, 9 + row * 9 + col, 8 + col * 18, 110 + row * 18));
        }
        int hotbarY = 168;
        for (int col = 0; col < 9; col++) {
            if (col == hotbarSlot) {
                addSlot(new Slot(inventory, col, 8 + col * 18, hotbarY) {
                    @Override public boolean mayPickup(Player player) { return false; }
                    @Override public boolean mayPlace(ItemStack stack) { return false; }
                });
            } else {
                addSlot(new Slot(inventory, col, 8 + col * 18, hotbarY));
            }
        }
    }

    private Slot partSlot(SimpleContainer parts, int slot, int x) {
        return new Slot(parts, slot, x, 77) {
            @Override public boolean mayPlace(ItemStack stack) { return HornParts.accepts(slot, stack); }
            @Override public int getMaxStackSize() { return 1; }
        };
    }

    public ItemStack copyHorn() {
        // The opening packet can arrive before the client inventory syncs the selected stack.
        return getSlot(29 + hotbarSlot).getItem().copy();
    }

    public boolean isSculk() { return sculk; }

    @Override
    public boolean stillValid(Player player) {
        return player.isAlive() && player.getInventory().getSelectedSlot() == hotbarSlot
                && player.getMainHandItem() == horn && horn.is(SoundHorn.HORN.get());
    }

    boolean canWriteRecording(ServerPlayer player) {
        var tape = getSlot(HornParts.TAPE_SLOT);
        return stillValid(player) && tape.getItem().is(SoundHorn.BLANK.get());
    }

    boolean writeRecording(ServerPlayer player, UUID id) {
        Slot tape = getSlot(HornParts.TAPE_SLOT);
        if (!canWriteRecording(player)) return false;
        tape.set(RecordedTapeItem.create(id));
        broadcastChanges();
        HornManual.discover(player, tape.getItem());
        HornAdvancements.recorded(player);
        return true;
    }

    @Override
    public void clicked(int slot, int button, ContainerInput type, Player player) {
        if (type == ContainerInput.SWAP && button == hotbarSlot) return;
        super.clicked(slot, button, type, player);
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.index != 29 + hotbarSlot && super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack contents = slot.getItem();
        ItemStack copy = contents.copy();
        boolean moved = index < 2 ? moveItemStackTo(contents, 2, slots.size(), true)
                : moveItemStackTo(contents, 0, 2, false);
        if (!moved) return ItemStack.EMPTY;
        if (contents.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, contents);
        return copy;
    }
}
