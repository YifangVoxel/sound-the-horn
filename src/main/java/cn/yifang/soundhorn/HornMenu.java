package cn.yifang.soundhorn;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;

public final class HornMenu extends AbstractContainerMenu {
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
        ItemStackHandler parts = new ItemStackHandler(2) {
            @Override public int getSlotLimit(int slot) { return 1; }
            @Override public boolean isItemValid(int slot, ItemStack stack) { return HornParts.accepts(slot, stack); }
            @Override protected void onContentsChanged(int slot) {
                if (server) {
                    HornParts.set(horn, slot, getStackInSlot(slot));
                    inventory.setChanged();
                }
            }
        };
        if (server) {
            for (int slot = 0; slot < 2; slot++) parts.setStackInSlot(slot, HornParts.get(horn, slot));
        }
        addSlot(new SlotItemHandler(parts, 0, 71, 77));
        addSlot(new SlotItemHandler(parts, 1, 89, 77));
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

    public ItemStack copyHorn() {
        // The opening packet can arrive before the client inventory syncs the selected stack.
        return getSlot(29 + hotbarSlot).getItem().copy();
    }

    public boolean isSculk() { return sculk; }

    @Override
    public boolean stillValid(Player player) {
        return player.isAlive() && player.getInventory().selected == hotbarSlot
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
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (type == ClickType.SWAP && button == hotbarSlot) return;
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
