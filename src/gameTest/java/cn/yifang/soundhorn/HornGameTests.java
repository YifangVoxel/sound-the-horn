package cn.yifang.soundhorn;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import java.util.Properties;

@GameTestHolder(SoundHorn.ID)
@PrefixGameTestTemplate(false)
public final class HornGameTests {
    @GameTest(template = "empty", batch = "handbook_and_commands")
    public static void handbookRecipeAndPvpCommandPermissions(GameTestHelper helper) {
        var player = player(helper);
        var grid = new TransientCraftingContainer(new CraftingMenu(1, player.getInventory()), 3, 3);
        grid.setItem(2, new ItemStack(Items.NOTE_BLOCK));
        grid.setItem(7, new ItemStack(Items.BOOK));
        var level = helper.getLevel();
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
        helper.assertTrue(recipe.getId().equals(SoundHorn.id("guide_book"))
                && recipe.assemble(grid, level.registryAccess()).is(SoundHorn.GUIDE.get()),
                "Book and note block in non-adjacent slots should craft a handbook");

        var server = level.getServer();
        var commands = server.getCommands().getDispatcher().getRoot().getChild("soundhorn");
        var pvp = commands.getChild("pvp");
        var cooldown = commands.getChild("cooldown");
        var playerSource = player.createCommandSourceStack().withMaximumPermission(0);
        var adminSource = server.createCommandSourceStack().withPermission(2);
        helper.assertTrue(pvp.canUse(playerSource), "Players should be able to query horn PvP");
        for (String action : new String[]{"0", "1", "2", "on", "off", "reset"}) {
            var node = pvp.getChild(action);
            helper.assertTrue(!node.canUse(playerSource) && node.canUse(adminSource),
                    "Changing horn PvP should require operator permissions: " + action);
        }
        helper.assertTrue(cooldown.canUse(playerSource), "Players should be able to query the cooldown switch");
        for (String action : new String[]{"on", "off"}) {
            var node = cooldown.getChild(action);
            helper.assertTrue(!node.canUse(playerSource) && node.canUse(adminSource),
                    "Toggling the cooldown switch should require operator permissions: " + action);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "horn_server_policy")
    public static void pvpModesReadLegacyValuesAndCooldownBypassesAllHorns(GameTestHelper helper) {
        var legacy = new Properties();
        helper.assertTrue(HornSettingsFiles.pvpMode(legacy, 2) == 2, "New worlds default to full horn PvP");
        legacy.setProperty("allowPvp", "false");
        helper.assertTrue(HornSettingsFiles.pvpMode(legacy, 2) == 0, "The old off setting should remain off");
        legacy.setProperty("allowPvp", "true");
        legacy.setProperty("allowPvpKnockback", "false");
        helper.assertTrue(HornSettingsFiles.pvpMode(legacy, 2) == 1, "Legacy damage without knockback should become mode 1");
        legacy.setProperty("allowPvpKnockback", "true");
        helper.assertTrue(HornSettingsFiles.pvpMode(legacy, 2) == 2, "Legacy damage with knockback should become mode 2");
        legacy.setProperty("allowPvp", "1");
        helper.assertTrue(HornSettingsFiles.pvpMode(legacy, 2) == 1, "Explicit modes should take precedence over legacy knockback");

        var level = helper.getLevel();
        var horn = new ItemStack(SoundHorn.HORN.get());
        var unused = horn.copy();
        HornItem.startCooldown(horn, level, 100);
        var dispatcher = level.getServer().getCommands().getDispatcher();
        var source = level.getServer().createCommandSourceStack().withPermission(2);
        try {
            dispatcher.execute("soundhorn cooldown off", source);
            helper.assertTrue(HornItem.cooldownRemaining(horn, level) == 0, "Off should bypass an existing timer");
            HornItem.startCooldown(unused, level, 100);
            dispatcher.execute("soundhorn cooldown on", source);
            helper.assertTrue(HornItem.cooldownRemaining(horn, level) > 0, "On should respect an unexpired timer");
            helper.assertTrue(HornItem.cooldownRemaining(unused, level) == 0, "A horn sounded while off should not acquire a timer");
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException error) {
            throw new IllegalStateException(error);
        } finally {
            HornServerPolicy.setCooldownEnabled(true);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "recorded_tapes", timeoutTicks = 80)
    public static void multiplayerRecordedTapesPersistAndPlay(GameTestHelper helper) throws java.io.IOException {
        ServerPlayer recorder = player(helper);
        ServerPlayer listener = player(helper);
        var horn = giveHorn(recorder);
        HornParts.set(horn, HornParts.TAPE_SLOT, new ItemStack(SoundHorn.BLANK.get()));
        var menu = new HornMenu(1, recorder.getInventory(), 0, true, false);
        recorder.containerMenu = menu;
        UUID id = UUID.randomUUID();
        byte[] pcm = new byte[TapePackets.AUDIO_BYTES];
        new java.util.Random(0).nextBytes(pcm);
        var parts = new java.util.ArrayList<TapePackets.Upload>();
        TapePackets.upload(menu.containerId, id, pcm, parts::add);
        var acknowledgments = new java.util.ArrayList<UUID>();
        var errors = new java.util.ArrayList<String>();
        var path = helper.getLevel().getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                .resolve("soundhorn-recordings").resolve(id + ".pcm");

        for (var part : parts) {
            var buffer = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            try {
                part.write(buffer);
                helper.assertTrue(buffer.readableBytes() < 32_767, "Upload must fit a Fabric serverbound packet");
                HornRecordings.receive(recorder, TapePackets.Upload.read(buffer), acknowledgments::add, errors::add);
            } finally {
                buffer.release();
            }
        }
        try {
            helper.assertTrue(acknowledgments.equals(java.util.List.of(id)) && errors.isEmpty(), "Upload should succeed once");
            helper.assertTrue(id.equals(RecordedTapeItem.id(menu.getSlot(HornParts.TAPE_SLOT).getItem())),
                    "Upload should convert the blank tape");
            helper.assertTrue(java.util.Arrays.equals(pcm, java.nio.file.Files.readAllBytes(path)),
                    "The server world should store the original PCM");
            // Read after clearing connection state, as a reopened world does.
            HornRecordings.clear();
            var recipients = new java.util.ArrayList<ServerPlayer>();
            HornRecordings.play(recorder, id, HornParts.Module.BASIC, 1F, 16, java.util.List.of(recorder, listener),
                    (recipient, audio) -> {
                        helper.assertTrue(java.util.Arrays.equals(pcm, audio.data()), "Listeners should receive the recorded PCM");
                        recipients.add(recipient);
                    });
            helper.assertTrue(recipients.equals(java.util.List.of(recorder, listener)),
                    "A nearby second player should hear the custom tape");

            var legacyHorn = giveHorn(listener);
            UUID legacy = UUID.randomUUID();
            HornParts.set(legacyHorn, HornParts.TAPE_SLOT, RecordedTapeItem.create(legacy));
            TapePackets.upload(TapePackets.Upload.IMPORT, legacy, pcm,
                    part -> HornRecordings.receive(listener, part, acknowledgments::add, errors::add));
            try {
                helper.assertTrue(acknowledgments.equals(java.util.List.of(id, legacy)), "A held legacy tape should import");
                HornRecordings.preview(listener, new TapePackets.Preview(1, legacy), audio ->
                        helper.assertTrue(java.util.Arrays.equals(pcm, audio.data()), "Legacy audio should play after import"));
            } finally {
                java.nio.file.Files.deleteIfExists(path.resolveSibling(legacy + ".pcm"));
            }
        } finally {
            java.nio.file.Files.deleteIfExists(path);
            helper.getLevel().getServer().getPlayerList().remove(listener);
        }
        finish(helper, recorder);
    }

    @GameTest(template = "empty", timeoutTicks = 30)
    public static void hornAdvancementsTrackInventoryKillsAndRecording(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        var copper = giveHorn(player);
        var sculk = copper.copy();
        HornParts.applySculk(sculk);
        player.setItemInHand(InteractionHand.MAIN_HAND, sculk);
        player.inventoryMenu.broadcastChanges();
        assertAdvancement(helper, player, "root", false);
        assertAdvancement(helper, player, "who_watches_wardens", false);
        player.getInventory().setItem(3, new ItemStack(SoundHorn.SCULK_TRIM.get()));
        player.inventoryMenu.broadcastChanges();
        assertAdvancement(helper, player, "who_watches_wardens", true);

        player.setItemInHand(InteractionHand.MAIN_HAND, copper);
        player.inventoryMenu.broadcastChanges();
        assertAdvancement(helper, player, "root", true);
        assertAdvancement(helper, player, "mystic_music_festival", false);
        copper.enchant(Enchantments.UNBREAKING, 1);
        player.getInventory().setItem(1, new ItemStack(SoundHorn.STEEL.get()));
        player.getInventory().setItem(2, RecordedTapeItem.create(UUID.randomUUID()));
        player.inventoryMenu.broadcastChanges();
        assertAdvancement(helper, player, "mystic_music_festival", true);
        assertAdvancement(helper, player, "you_found_my_playlist", false);
        assertAdvancement(helper, player, "the_human_radio", false);
        player.getInventory().setItem(1, new ItemStack(net.minecraftforge.registries.ForgeRegistries.ITEMS
                .getValue(SoundHorn.id("sample_114_tape"))));
        player.inventoryMenu.broadcastChanges();
        assertAdvancement(helper, player, "you_found_my_playlist", true);

        Zombie meleeVictim = zombie(helper, 4.5, 1.5);
        meleeVictim.hurt(player.damageSources().playerAttack(player), 30);
        assertAdvancement(helper, player, "names_ibuki", false);
        Zombie hornVictim = zombie(helper, 2.5, 3.5);
        hornVictim.setHealth(1);
        begin(player, copper);
        helper.runAfterDelay(10, () -> {
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 1000);
            assertAdvancement(helper, player, "names_ibuki", true);
            assertAdvancement(helper, player, "noise_marine", false);
            assertAdvancement(helper, player, "sotoa_impressed", false);

            HornMenu menu = new HornMenu(1, player.getInventory(), 0, true, false);
            helper.assertTrue(!menu.writeRecording(player, UUID.randomUUID()), "An empty tape slot cannot record");
            assertAdvancement(helper, player, "the_human_radio", false);
            menu.getSlot(HornParts.TAPE_SLOT).set(new ItemStack(SoundHorn.BLANK.get()));
            helper.assertTrue(menu.writeRecording(player, UUID.randomUUID()), "A blank tape should record successfully");
            assertAdvancement(helper, player, "the_human_radio", true);
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", batch = "horn_advancements_blast", timeoutTicks = 60)
    public static void hornAdvancementsTrackSuccessfulReleases(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        player.setXRot(-90);
        ItemStack horn = giveHorn(player);
        HornParts.set(horn, HornParts.MODULE_SLOT, new ItemStack(SoundHorn.BLAST_ROAR.get()));
        HornParts.set(horn, HornParts.TAPE_SLOT, new ItemStack(SoundHorn.STEEL.get()));
        begin(player, horn);
        helper.runAfterDelay(10, () -> {
            HornUse.cancel(player, session(player));
            assertAdvancement(helper, player, "noise_marine", false);
            assertAdvancement(helper, player, "one_million_voices", false);
            begin(player, horn);
        });
        helper.runAfterDelay(20, () -> {
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 799);
            assertAdvancement(helper, player, "noise_marine", true);
            assertAdvancement(helper, player, "one_million_voices", false);
            HornItem.startCooldown(horn, player.level(), 0);
            begin(player, horn);
        });
        helper.runAfterDelay(30, () -> {
            player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
            player.setOnGround(false);
            player.startFallFlying();
            player.releaseUsingItem();
            player.stopFallFlying();
            HornUse.complete(player, session(player), 800);
            assertAdvancement(helper, player, "one_million_voices", true);
            assertAdvancement(helper, player, "sotoa_impressed", true);
            finish(helper, player);
        });
    }

    private static void assertAdvancement(GameTestHelper helper, ServerPlayer player, String name, boolean done) {
        var advancement = player.serverLevel().getServer().getAdvancements().getAdvancement(SoundHorn.id(name));
        helper.assertTrue(advancement != null, "Missing advancement " + name);
        helper.assertTrue(player.getAdvancements().getOrStartProgress(advancement).isDone() == done,
                "Expected " + name + " completion to be " + done);
    }

    @GameTest(template = "empty")
    public static void coreEnablesShriekerOnce(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        var pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos, Blocks.SCULK_SHRIEKER);
        var target = helper.absolutePos(pos);
        var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(target),
                net.minecraft.core.Direction.UP, target, false);
        var hand = InteractionHand.MAIN_HAND;
        var stack = new ItemStack(SoundHorn.SCULK_TRIM.get(), 2);
        player.setItemInHand(hand, stack);
        var context = new net.minecraft.world.item.context.UseOnContext(player, hand, hit);
        var summon = net.minecraft.world.level.block.SculkShriekerBlock.CAN_SUMMON;
        helper.assertTrue(!helper.getBlockState(pos).getValue(summon), "Placed shrieker should start inactive");
        helper.assertTrue(stack.useOn(context).consumesAction() && stack.getCount() == 1
                        && helper.getBlockState(pos).getValue(summon),
                "One core should enable native warden summoning");
        helper.assertTrue(!stack.useOn(context).consumesAction() && stack.getCount() == 1,
                "Using a core on an enabled shrieker should not consume it");
        finish(helper, player);
    }

    @GameTest(template = "empty")
    public static void wardenDropsExactlyOneSculkCore(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        var warden = helper.spawn(EntityType.WARDEN, new BlockPos(2, 2, 3));
        warden.setNoAi(true);
        warden.setHealth(1F);
        warden.hurt(player.damageSources().playerAttack(player), 10F);
        helper.assertTrue(!warden.isAlive(), "The player must kill the warden");
        var drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, warden.getBoundingBox().inflate(2),
                item -> item.getItem().is(SoundHorn.SCULK_TRIM.get()) || item.getItem().is(Items.SCULK_CATALYST));
        helper.assertTrue(drops.stream().filter(item -> item.getItem().is(SoundHorn.SCULK_TRIM.get()))
                        .mapToInt(item -> item.getItem().getCount()).sum() == 1,
                "A warden should drop exactly one sculk shriek core");
        helper.assertTrue(drops.stream().anyMatch(item -> item.getItem().is(Items.SCULK_CATALYST)),
                "The vanilla sculk catalyst should still drop");
        drops.forEach(ItemEntity::discard);
        finish(helper, player);
    }

    @GameTest(template = "empty")
    public static void automaticChargeAndSoundDistance(GameTestHelper helper) {
        helper.assertTrue(HornMath.automaticVolume(0) == 0F && HornMath.automaticVolume(35) == 0.5F
                        && HornMath.automaticVolume(69) < 1F && HornMath.automaticVolume(70) == 1F,
                "Automatic output should fill linearly in 70 ticks");
        helper.assertTrue(HornMath.soundDistance(HornParts.Module.BASIC, 0F) == 16
                        && HornMath.soundDistance(HornParts.Module.BASIC, 0.5F) == 40
                        && HornMath.soundDistance(HornParts.Module.BASIC, 1F) == 64
                        && HornMath.soundDistance(HornParts.Module.BLAST_ROAR, 0F) == 256
                        && HornMath.soundDistance(HornParts.Module.BLAST_ROAR, 1F) == 256,
                "Release audio range should follow final output and be fixed for Blast Roar");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 70)
    public static void blastRespectsWallsAndConsumesOnce(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        Zombie clear = zombie(helper, 2.5, 4.1);
        Zombie blocked = zombie(helper, 3.5, 4.8);
        helper.setBlock(3, 2, 3, Blocks.STONE);
        helper.setBlock(3, 3, 3, Blocks.STONE);
        begin(player, horn);
        helper.runAfterDelay(33, () -> {
            helper.assertTrue(player.isUsingItem(), "Server must still be charging; remaining " + player.getUseItemRemainingTicks());
            float clearHealth = clear.getHealth();
            float blockedHealth = blocked.getHealth();
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 1000);
            float after = clear.getHealth();
            helper.assertTrue(clearHealth - after > 10, "Cone damage " + (clearHealth - after) + ", durability "
                    + horn.getDamageValue() + ", player " + player.position() + " facing " + player.getLookAngle()
                    + ", target " + clear.position() + ", health " + clearHealth);
            helper.assertTrue(blocked.getHealth() == blockedHealth, "Solid blocks must shield the other zombie");
            helper.assertTrue(clear.getDeltaMovement().z > 0.35, "Cone should push away from the player");
            HornUse.complete(player, session(player), 1000);
            helper.assertTrue(clear.getHealth() == after && horn.getDamageValue() == 1, "An attempt can fire only once");
            helper.assertTrue(HornItem.cooldownRemaining(horn, player.level()) > 0, "Firing starts this horn's cooldown");
            helper.assertTrue(HornItem.cooldownProgress(horn, player.level(), 0) == 1
                            && HornItem.cooldownProgress(horn, player.level(), 0.5F) < 1,
                    "The visual cooldown starts full and interpolates within the tick");
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void longerChargeReachesFartherAndWider(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        Zombie near = zombie(helper, 2.5, 3.4);
        Zombie wide = zombie(helper, 3.8, 3.8);
        Zombie far = zombie(helper, 2.5, 5.4);
        begin(player, horn);
        helper.runAfterDelay(7, () -> {
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 1000);
            helper.assertTrue(near.getHealth() < 20, "Quick blast must reach the center target");
            helper.assertTrue(wide.getHealth() == 20 && far.getHealth() == 20,
                    "Maximum voice must not extend a quick blast to wide or distant targets");
            HornItem.startCooldown(horn, player.level(), 0);
            begin(player, horn);
        });
        helper.runAfterDelay(40, () -> {
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 0);
            helper.assertTrue(wide.getHealth() < 20 && far.getHealth() < 20,
                    "Full charge should reach both wide and distant targets even without voice");
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void earlyReleaseFiresAndCancelDoesNot(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        Zombie target = zombie(helper, 2.5, 4.1);
        ItemStack[] secondHorn = new ItemStack[1];
        begin(player, horn);
        helper.runAfterDelay(2, () -> {
            player.releaseUsingItem();
            HornUse.complete(player, session(player), -1);
            helper.assertTrue(horn.getDamageValue() == 1 && target.getHealth() < 20, "Early release fires a basic wave once");
            secondHorn[0] = giveHorn(player);
            begin(player, secondHorn[0]);
        });
        helper.runAfterDelay(22, () -> {
            HornUse.cancel(player, session(player));
            player.releaseUsingItem();
            HornUse.complete(player, session(player), -1);
            helper.assertTrue(secondHorn[0].getDamageValue() == 0, "Canceled attempt cannot fire");
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 75)
    public static void electricBeamUsesOneDurabilityChargeForTwoTargets(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        HornParts.set(horn, 0, new ItemStack(SoundHorn.ELECTRIC.get()));
        HornParts.set(horn, 1, new ItemStack(SoundHorn.BLANK.get()));
        Zombie first = zombie(helper, 2.5, 3.2);
        Zombie second = zombie(helper, 2.5, 4.6);
        begin(player, horn);
        helper.runAfterDelay(43, () -> {
            helper.assertTrue(player.isUsingItem(), "Server must still be charging; remaining " + player.getUseItemRemainingTicks());
            player.releaseUsingItem();
            HornUse.complete(player, session(player), -1);
            helper.assertTrue(first.getHealth() < second.getHealth() && second.getHealth() < 20,
                    "Beam health " + first.getHealth() + "/" + second.getHealth() + ", durability " + horn.getDamageValue()
                            + ", player " + player.position() + " facing " + player.getLookAngle()
                            + ", targets " + first.position() + " / " + second.position());
            helper.assertTrue(horn.getDamageValue() == 2, "Electric module uses two durability per release");
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 30)
    public static void menuMovesPartsWithoutMovingHorn(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        player.getInventory().setItem(9, new ItemStack(SoundHorn.WHALE.get(), 2));
        player.getInventory().setItem(10, new ItemStack(SoundHorn.VILLAGER.get()));
        HornMenu menu = new HornMenu(1, player.getInventory(), 0, true, false);
        menu.quickMoveStack(player, 2);
        menu.quickMoveStack(player, 3);
        helper.assertTrue(HornParts.module(horn) == HornParts.Module.WHALE, "Only one module is stored");
        helper.assertTrue(player.getInventory().getItem(9).getCount() == 1, "The excess module stays in inventory");
        helper.assertTrue(HornParts.tape(horn) == HornParts.Tape.VILLAGER, "Tape is stored separately");
        menu.clicked(0, 0, ClickType.SWAP, player);
        helper.assertTrue(player.getMainHandItem() == horn && menu.stillValid(player), "Number swap cannot move the open horn");
        menu.quickMoveStack(player, 1);
        helper.assertTrue(HornParts.tape(horn) == HornParts.Tape.DEFAULT, "Taking the tape clears the stored slot");
        finish(helper, player);
    }

    @GameTest(template = "empty", timeoutTicks = 55)
    public static void wideBassAndReverseHaveDifferentUses(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        HornParts.set(horn, HornParts.MODULE_SLOT, new ItemStack(SoundHorn.BASS.get()));
        Zombie toSide = zombie(helper, 4.3, 3.3);
        Zombie addedReach = zombie(helper, 2.5, 7.4);
        Zombie tooFar = zombie(helper, 2.5, 8.5);
        helper.setBlock(2, 1, 7, Blocks.STONE);
        helper.setBlock(2, 1, 8, Blocks.STONE);
        begin(player, horn);
        helper.runAfterDelay(31, () -> {
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 1000);
            helper.assertTrue(toSide.getHealth() < 20 && addedReach.getHealth() < 20 && tooFar.getHealth() == 20,
                    "Bass reaches the side of a nearby group but not a distant target");
            var slow = addedReach.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            helper.assertTrue(slow != null && slow.getAmplifier() == 4 && slow.getDuration() == 100,
                    "Full output must apply Slowness V for 100 ticks");
            helper.assertTrue(addedReach.getDeltaMovement().z > 0
                            && tooFar.getEffect(MobEffects.MOVEMENT_SLOWDOWN) == null,
                    "Bass must knock hit targets away from the player and leave distant targets alone");
            HornItem.startCooldown(horn, player.level(), 0);
            HornParts.set(horn, HornParts.MODULE_SLOT, new ItemStack(SoundHorn.REVERSE.get()));
            player.setHealth(10);
            helper.setBlock(2, 2, 0, Blocks.STONE);
            helper.setBlock(2, 3, 0, Blocks.STONE);
            begin(player, horn);
        });
        helper.runAfterDelay(41, () -> {
            player.setOnGround(true);
            player.setXRot(30);
            Vec3 expected = player.getLookAngle().scale(-2.1);
            player.releaseUsingItem();
            player.setXRot(0);
            HornUse.complete(player, session(player), 1000);
            helper.assertTrue(player.getHealth() == 20 && player.getDeltaMovement().distanceTo(expected) < 0.001,
                    "Full output heals ten points and launches opposite the release pitch and yaw");
            helper.assertTrue(tooFar.getHealth() == 20 && horn.getDamageValue() == 3,
                    "Reverse does not hurt targets and consumes two durability");
            player.move(net.minecraft.world.entity.MoverType.SELF, player.getDeltaMovement());
            helper.assertTrue(player.horizontalCollision, "The retreat should collide with a wall behind the player");
            HornItem.startCooldown(horn, player.level(), 0);
            begin(player, horn);
        });
        helper.runAfterDelay(52, () -> {
            player.setOnGround(false);
            player.setHealth(10);
            player.setDeltaMovement(0, -0.2, 0);
            player.setXRot(90);
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 0);
            helper.assertTrue(player.getHealth() == 15 && horn.getDamageValue() == 5
                            && player.getDeltaMovement().distanceTo(new Vec3(0, 1.2, 0)) < 0.001
                            && HornItem.cooldownRemaining(horn, player.level()) > 0,
                    "Airborne downward aim must start a second jump, heal and consume durability");
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 35)
    public static void bassScalesSlownessAndKnocksAirborneTargetsAway(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        HornParts.set(horn, HornParts.MODULE_SLOT, new ItemStack(SoundHorn.BASS.get()));
        Zombie first = zombie(helper, 2.5, 3.7);
        begin(player, horn);
        helper.runAfterDelay(10, () -> {
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 0);
            var slow = first.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            helper.assertTrue(slow != null && slow.getAmplifier() == 0 && slow.getDuration() == 100,
                    "Zero volume must still apply Slowness I for five seconds");
            first.discard();
            HornItem.startCooldown(horn, player.level(), 0);
            begin(player, horn);
        });
        helper.runAfterDelay(22, () -> {
            Zombie airborne = zombie(helper, 2.5, 3.7);
            airborne.setNoGravity(true);
            airborne.setPos(airborne.getX(), airborne.getY() + 1.3, airborne.getZ());
            airborne.setDeltaMovement(0.2, 0.4, 0.3);
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 500);
            var slow = airborne.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            helper.assertTrue(slow != null && slow.getAmplifier() == 2 && slow.getDuration() == 100,
                    "Half output must apply Slowness III for five seconds");
            helper.assertTrue(airborne.getDeltaMovement().z > 0.3 && airborne.getDeltaMovement().y >= 0,
                    "Bass must push an airborne target away without reversing its vertical movement");
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", batch = "reverse_fall_protection", timeoutTicks = 170)
    public static void reverseWaveReducesFallDamageUntilProtectionExpires(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        HornParts.set(horn, HornParts.MODULE_SLOT, new ItemStack(SoundHorn.REVERSE.get()));
        var fall = player.damageSources().fall();
        var fire = player.damageSources().onFire();
        helper.runAfterDelay(65, () -> begin(player, horn));
        helper.runAfterDelay(70, () -> {
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 500);
            helper.assertTrue(ReverseFallProtection.damage(player, fire, 10F) == 10F, "Only fall damage is reduced");
            player.setInvulnerable(false);
            player.invulnerableTime = 0;
            player.setHealth(20F);
            boolean hurt = player.hurt(fall, 10F);
            helper.assertTrue(hurt && Math.abs(player.getHealth() - 18F) < 0.001F,
                    "Reverse Wave should reduce a 10-point fall to 2, got health " + player.getHealth());
        });
        helper.runAfterDelay(120, () -> helper.assertTrue(ReverseFallProtection.damage(player, fall, 10F) == 2F,
                "Half power still protects after 2.5 seconds"));
        helper.runAfterDelay(145, () -> {
            helper.assertTrue(ReverseFallProtection.damage(player, fall, 10F) == 10F,
                    "Half-power protection expires after 3.5 seconds");
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 45)
    public static void reverseWaveLaunchesCurrentMount(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        HornParts.set(horn, HornParts.MODULE_SLOT, new ItemStack(SoundHorn.REVERSE.get()));
        var boat = helper.spawn(EntityType.BOAT, new Vec3(2.5, 2, 1.5));
        begin(player, horn);
        helper.runAfterDelay(12, () -> {
            helper.assertTrue(player.startRiding(boat), "Test rider should be able to board the boat");
            player.setXRot(40);
            player.setYRot(25);
            player.setHealth(10);
            player.setDeltaMovement(Vec3.ZERO);
            Vec3 expected = player.getLookAngle().scale(-2.1);
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 1000);
            helper.assertTrue(boat.getDeltaMovement().distanceTo(expected) < 0.001 && boat.hasImpulse,
                    "Reverse Wave should propel the current mount opposite the rider's gaze");
            helper.assertTrue(player.getVehicle() == boat && player.getDeltaMovement().equals(Vec3.ZERO)
                            && player.getHealth() == 20 && horn.getDamageValue() == 2
                            && HornItem.cooldownRemaining(horn, player.level()) > 0,
                    "Rider should stay mounted, heal, and pay the normal cost");
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 45)
    public static void blastHitsPassiveNeutralAndTamedMobs(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        var villager = helper.spawn(EntityType.VILLAGER, new Vec3(1.5, 2, 3.8));
        var bee = helper.spawn(EntityType.BEE, new Vec3(3.5, 2.5, 3.8));
        var wolf = helper.spawn(EntityType.WOLF, new Vec3(2.5, 2, 4.5));
        wolf.tame(player);
        villager.setNoAi(true);
        bee.setNoAi(true);
        wolf.setNoAi(true);
        begin(player, horn);
        helper.runAfterDelay(31, () -> {
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 0);
            helper.assertTrue(villager.getHealth() < villager.getMaxHealth()
                            && bee.getHealth() < bee.getMaxHealth() && wolf.getHealth() < wolf.getMaxHealth(),
                    "A blast should hit passive, neutral and tamed mobs");
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 45)
    public static void gardenBreaksAndDropsAllowedPlants(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        HornParts.set(horn, HornParts.MODULE_SLOT, new ItemStack(SoundHorn.GARDEN.get()));
        var visible = helper.spawn(EntityType.PIG, new Vec3(3.5, 2, 1.5));
        var behindWall = helper.spawn(EntityType.PIG, new Vec3(2.5, 2, 3.5));
        visible.setNoAi(true);
        behindWall.setNoAi(true);
        helper.setBlock(2, 2, 2, Blocks.STONE);
        helper.setBlock(2, 3, 2, Blocks.STONE);
        CropBlock carrots = (CropBlock) Blocks.CARROTS;
        for (int x = 1; x <= 3; x++) {
            helper.setBlock(x, 1, 3, Blocks.FARMLAND.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7));
            helper.setBlock(x, 2, 4, Blocks.GLOWSTONE);
        }
        helper.setBlock(2, 1, 4, Blocks.WATER);
        helper.setBlock(4, 1, 2, Blocks.GRASS_BLOCK);
        helper.setBlock(4, 2, 2, Blocks.GRASS);
        helper.setBlock(4, 1, 3, Blocks.GRASS_BLOCK);
        helper.setBlock(4, 2, 3, Blocks.DANDELION);
        helper.setBlock(4, 2, 1, Blocks.OAK_LOG);
        helper.setBlock(4, 3, 1, Blocks.OAK_LEAVES);
        helper.setBlock(4, 5, 1, Blocks.CHERRY_LEAVES);
        helper.setBlock(1, 1, 1, Blocks.SAND);
        helper.setBlock(1, 2, 1, Blocks.CACTUS);
        helper.setBlock(1, 3, 1, Blocks.CACTUS);
        helper.setBlock(1, 4, 1, Blocks.CACTUS);
        helper.setBlock(0, 1, 2, Blocks.DIRT);
        helper.setBlock(0, 1, 3, Blocks.WATER);
        helper.setBlock(0, 2, 2, Blocks.SUGAR_CANE);
        helper.setBlock(0, 3, 2, Blocks.SUGAR_CANE);
        helper.setBlock(3, 1, 1, Blocks.GRASS_BLOCK);
        helper.setBlock(3, 2, 1, Blocks.TALL_GRASS);
        helper.setBlock(3, 3, 1, Blocks.TALL_GRASS.defaultBlockState()
                .setValue(net.minecraft.world.level.block.DoublePlantBlock.HALF,
                        net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        BlockPos protectedPlant = helper.absolutePos(new BlockPos(3, 2, 3));
        java.util.function.Consumer<net.minecraftforge.event.level.BlockEvent.BreakEvent> protection = event -> {
            if (event.getPlayer() == player && event.getPos().equals(protectedPlant)) event.setCanceled(true);
        };
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(protection);
        begin(player, horn);
        helper.runAfterDelay(11, () -> {
            try {
                helper.setBlock(1, 2, 3, carrots.getStateForAge(carrots.getMaxAge()));
                helper.setBlock(2, 2, 3, carrots.getStateForAge(2));
                helper.setBlock(3, 2, 3, carrots.getStateForAge(carrots.getMaxAge()));
                var wheat = (CropBlock) Blocks.WHEAT;
                for (int z = 0; z < 4; z++) helper.setBlock(5, 1, z, Blocks.FARMLAND);
                helper.setBlock(5, 2, 0, wheat.getStateForAge(wheat.getMaxAge()));
                helper.setBlock(5, 2, 1, wheat.getStateForAge(0));
                helper.setBlock(5, 2, 2, Blocks.MELON_STEM);
                helper.setBlock(5, 2, 3, Blocks.ATTACHED_PUMPKIN_STEM.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING,
                                net.minecraft.core.Direction.SOUTH));
                helper.setBlock(5, 2, 4, Blocks.PUMPKIN);
                helper.setBlock(5, 2, 5, Blocks.MELON);
                var wartAge = net.minecraft.world.level.block.NetherWartBlock.AGE;
                helper.setBlock(0, 1, 0, Blocks.SOUL_SAND);
                helper.setBlock(1, 1, 0, Blocks.SOUL_SAND);
                helper.setBlock(0, 2, 0, Blocks.NETHER_WART.defaultBlockState().setValue(wartAge, 2));
                helper.setBlock(1, 2, 0, Blocks.NETHER_WART.defaultBlockState().setValue(wartAge,
                        net.minecraft.world.level.block.NetherWartBlock.MAX_AGE));
                BlockPos mature = helper.absolutePos(new BlockPos(1, 2, 3));
                var matureState = helper.getLevel().getBlockState(mature);
                helper.assertTrue(matureState.is(Blocks.CARROTS) && carrots.isMaxAge(matureState),
                        "Fixture must contain mature carrots before firing: " + matureState);
                helper.assertTrue(matureState.canSurvive(helper.getLevel(), mature),
                        "Crop needs suitable conditions at " + mature + ": soil " + helper.getLevel().getBlockState(mature.below())
                                + ", brightness " + helper.getLevel().getRawBrightness(mature, 0));
                helper.assertTrue(player.mayInteract(helper.getLevel(), mature), "Fixture must be outside spawn protection");
                player.releaseUsingItem();
                HornUse.complete(player, session(player), 1000);
                helper.assertTrue(visible.getHealth() == 6 && behindWall.getHealth() == 10,
                        "Full Distortion should leave visible and blocked pigs at 6 and 10 HP, got "
                                + visible.getHealth() + " and " + behindWall.getHealth());
                helper.assertBlockPresent(Blocks.AIR, 1, 2, 3);
                helper.assertBlockPresent(Blocks.CARROTS, 2, 2, 3);
                helper.assertBlockPresent(Blocks.AIR, 5, 2, 0);
                helper.assertBlockPresent(Blocks.WHEAT, 5, 2, 1);
                helper.assertBlockPresent(Blocks.NETHER_WART, 0, 2, 0);
                helper.assertBlockPresent(Blocks.AIR, 1, 2, 0);
                helper.assertBlockPresent(Blocks.MELON_STEM, 5, 2, 2);
                helper.assertBlockPresent(Blocks.PUMPKIN_STEM, 5, 2, 3);
                helper.assertBlockPresent(Blocks.AIR, 5, 2, 4);
                helper.assertBlockPresent(Blocks.AIR, 5, 2, 5);
                helper.assertItemEntityPresent(Items.WHEAT, new BlockPos(5, 2, 0), 1);
                helper.assertItemEntityPresent(Items.NETHER_WART, new BlockPos(1, 2, 0), 1);
                helper.assertItemEntityPresent(Items.PUMPKIN, new BlockPos(5, 2, 4), 1);
                helper.assertItemEntityPresent(Items.MELON_SLICE, new BlockPos(5, 2, 5), 1);
                var protectedState = helper.getLevel().getBlockState(protectedPlant);
                helper.assertTrue(protectedState.is(Blocks.CARROTS) && carrots.isMaxAge(protectedState),
                        "Protection event should prevent harvesting");
                helper.assertBlockNotPresent(Blocks.DANDELION, 4, 2, 3);
                helper.assertBlockNotPresent(Blocks.GRASS, 4, 2, 2);
                helper.assertBlockPresent(Blocks.OAK_LOG, 4, 2, 1);
                helper.assertBlockPresent(Blocks.AIR, 4, 3, 1);
                helper.assertBlockPresent(Blocks.AIR, 4, 5, 1);
                helper.assertBlockPresent(Blocks.AIR, 1, 2, 1);
                helper.assertBlockPresent(Blocks.AIR, 1, 3, 1);
                helper.assertBlockPresent(Blocks.AIR, 1, 4, 1);
                helper.assertBlockPresent(Blocks.AIR, 0, 2, 2);
                helper.assertBlockPresent(Blocks.AIR, 0, 3, 2);
                helper.assertBlockPresent(Blocks.AIR, 3, 2, 1);
                helper.assertBlockPresent(Blocks.AIR, 3, 3, 1);
                helper.assertItemEntityPresent(Items.CARROT, new BlockPos(1, 2, 3), 1);
                helper.assertItemEntityPresent(Items.DANDELION, new BlockPos(4, 2, 3), 1);
                helper.assertItemEntityPresent(Items.OAK_LEAVES, new BlockPos(4, 3, 1), 1);
                helper.assertItemEntityPresent(Items.CHERRY_LEAVES, new BlockPos(4, 5, 1), 1);
                helper.assertItemEntityPresent(Items.CACTUS, new BlockPos(1, 3, 1), 1);
                helper.assertItemEntityPresent(Items.SUGAR_CANE, new BlockPos(0, 2, 2), 1);
                helper.assertItemEntityPresent(Items.GRASS, new BlockPos(3, 2, 1), 1);
            } finally {
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(protection);
            }
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 30)
    public static void treasureTapesAppearInExplorationLoot(GameTestHelper helper) {
        var level = helper.getLevel();
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .create(LootContextParamSets.CHEST);
        var tables = level.getServer().getLootData();
        var expected = java.util.Set.of("sample_114_tape", "deep_dark_tape", "no_such_tape",
                "everyone_tape", "lao_wu_tape", "big_dog_bark_tape", "classic_tape");
        for (var id : java.util.List.of(BuiltInLootTables.SHIPWRECK_SUPPLY,
                BuiltInLootTables.ANCIENT_CITY, BuiltInLootTables.VILLAGE_PLAINS_HOUSE)) {
            var found = new java.util.HashSet<String>();
            for (long seed = 1; seed <= 512; seed++) {
                var loot = tables.getLootTable(id).getRandomItems(params, seed);
                helper.assertTrue(loot.stream().filter(HornParts::copyableTape).count() <= 1,
                        "A chest should roll at most one treasure tape");
                for (ItemStack stack : loot) {
                    var key = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
                    if (key != null && key.getNamespace().equals(SoundHorn.ID)) found.add(key.getPath());
                }
            }
            boolean ancientCity = id.equals(BuiltInLootTables.ANCIENT_CITY);
            helper.assertTrue(found.remove("sculk_trim") == ancientCity, "Sculk trim should stay in ancient city chests");
            helper.assertTrue(found.equals(expected), "Unexpected tape pool in " + id + ": " + found);
        }
        var fishing = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .withParameter(LootContextParams.TOOL, new ItemStack(Items.FISHING_ROD))
                .create(LootContextParamSets.FISHING);
        var caught = new java.util.HashSet<String>();
        var fishingTable = tables.getLootTable(BuiltInLootTables.FISHING_TREASURE);
        for (long seed = 1; seed <= 512; seed++) {
            for (ItemStack stack : fishingTable.getRandomItems(fishing, seed)) {
                if (HornParts.copyableTape(stack)) caught.add(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem()).getPath());
            }
        }
        helper.assertTrue(caught.equals(expected), "All treasure tapes should be catchable with a fishing rod: " + caught);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 30)
    public static void survivalRecipesProduceTheHornAndDuplicateTapes(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        var grid = new TransientCraftingContainer(new CraftingMenu(1, player.getInventory()), 3, 3);
        var level = helper.getLevel();
        Item[] ingredients = {Items.COPPER_INGOT, Items.COPPER_INGOT, Items.COPPER_INGOT,
                Items.REDSTONE, Items.NOTE_BLOCK, Items.AMETHYST_SHARD,
                Items.COPPER_INGOT, Items.COPPER_INGOT, Items.COPPER_INGOT};
        for (int i = 0; i < ingredients.length; i++) grid.setItem(i, new ItemStack(ingredients[i]));
        ItemStack horn = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level)
                .orElseThrow().assemble(grid, level.registryAccess());
        helper.assertTrue(horn.is(SoundHorn.HORN.get()), "Copper, redstone, note block and amethyst craft the horn");
        helper.assertTrue(horn.getItem().isValidRepairItem(horn, new ItemStack(Items.COPPER_INGOT)),
                "Copper repairs the horn");
        grid.clearContent();
        grid.setItem(0, new ItemStack(SoundHorn.BLANK.get()));
        grid.setItem(1, new ItemStack(SoundHorn.STEEL.get()));
        ItemStack copies = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level)
                .orElseThrow().assemble(grid, level.registryAccess());
        helper.assertTrue(copies.is(SoundHorn.STEEL.get()) && copies.getCount() == 2,
                "A blank and a steel tape produce two identical tapes");
        UUID recording = UUID.randomUUID();
        grid.setItem(1, RecordedTapeItem.create(recording));
        ItemStack recordedCopies = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level)
                .orElseThrow().assemble(grid, level.registryAccess());
        helper.assertTrue(recordedCopies.getCount() == 2 && recording.equals(RecordedTapeItem.id(recordedCopies)),
                "Both recorded tapes must retain the same local recording reference");
        finish(helper, player);
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void missingReleaseVolumeFallsBackAndStaleSessionIsIgnored(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        Zombie target = zombie(helper, 2.5, 4.1);
        begin(player, horn);
        helper.runAfterDelay(2, () -> {
            HornUse.cancel(player, session(player));
            begin(player, horn);
        });
        helper.runAfterDelay(36, () -> {
            player.releaseUsingItem();
            player.setYRot(180);
            HornUse.complete(player, session(player) - 1, 1000);
            helper.assertTrue(target.getHealth() == 20 && horn.getDamageValue() == 0,
                    "The previous session cannot consume the current release");
        });
        helper.runAfterDelay(45, () -> {
            tickCharge(player);
            helper.assertTrue(target.getHealth() > 14 && target.getHealth() < 15 && horn.getDamageValue() == 1,
                    "Missing intensity must resolve once with silent full-charge damage, got " + target.getHealth());
            HornUse.complete(player, session(player), 1000);
            helper.assertTrue(horn.getDamageValue() == 1, "A late message cannot fire the horn twice");
            ItemStack replacement = new ItemStack(SoundHorn.HORN.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, replacement);
            begin(player, replacement);
            helper.assertTrue(player.isUsingItem() && HornItem.cooldownRemaining(replacement, player.level()) == 0,
                    "A second horn should charge while the first is cooling");
            HornUse.cancel(player, session(player));
            player.setItemInHand(InteractionHand.MAIN_HAND, horn.copy());
            begin(player, player.getMainHandItem());
            helper.assertTrue(!player.isUsingItem(), "The fired horn carries its cooldown with its item data");
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 30)
    public static void enchantsApplyThroughAnvilAndAffectRelease(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        var noise = HornEnchantments.NOISE_FLOOR.get();
        var beat = HornEnchantments.QUICK_BEAT.get();
        helper.assertTrue(horn.getEnchantmentValue() == 13 && horn.isEnchantable() && noise.canApplyAtEnchantingTable(horn)
                        && beat.canApplyAtEnchantingTable(horn) && Enchantments.UNBREAKING.canApplyAtEnchantingTable(horn)
                        && !noise.canEnchant(new ItemStack(Items.DIAMOND_SWORD)),
                "The enchantment table must accept horns and limit horn enchantments to that item");
        int[] powers = {0, 1, 9, 10, 11, 12, 16, 17, 21, 22, 23, 32, 43, 44, 45, 46};
        int[] noiseLevels = {0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 3, 3, 3, 3, 3, 0};
        int[] beatLevels = {0, 1, 1, 1, 1, 2, 2, 2, 2, 2, 3, 3, 3, 0, 0, 0};
        for (int i = 0; i < powers.length; i++) {
            var candidates = EnchantmentHelper.getAvailableEnchantmentResults(powers[i], horn, false);
            int noiseLevel = candidates.stream().filter(candidate -> candidate.enchantment == noise)
                    .mapToInt(candidate -> candidate.level).findFirst().orElse(0);
            int beatLevel = candidates.stream().filter(candidate -> candidate.enchantment == beat)
                    .mapToInt(candidate -> candidate.level).findFirst().orElse(0);
            helper.assertTrue(noiseLevel == noiseLevels[i] && beatLevel == beatLevels[i],
                    "Unexpected horn enchantment levels at adjusted power " + powers[i]);
        }
        var anvil = new AnvilMenu(2, player.getInventory());
        var book = new ItemStack(Items.ENCHANTED_BOOK);
        EnchantedBookItem.addEnchantment(book, new EnchantmentInstance(noise, 3));
        EnchantedBookItem.addEnchantment(book, new EnchantmentInstance(beat, 3));
        EnchantedBookItem.addEnchantment(book, new EnchantmentInstance(Enchantments.MENDING, 1));
        EnchantedBookItem.addEnchantment(book, new EnchantmentInstance(Enchantments.UNBREAKING, 3));
        anvil.getSlot(0).set(horn.copy());
        anvil.getSlot(1).set(book);
        ItemStack enchanted = anvil.getSlot(2).getItem().copy();
        helper.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(noise, enchanted) == 3
                        && EnchantmentHelper.getItemEnchantmentLevel(beat, enchanted) == 3
                        && EnchantmentHelper.getItemEnchantmentLevel(Enchantments.MENDING, enchanted) == 1
                        && EnchantmentHelper.getItemEnchantmentLevel(Enchantments.UNBREAKING, enchanted) == 3,
                "The four books' enchantments must coexist on the horn after anvil application");
        enchanted.setDamageValue(12);
        player.setItemInHand(InteractionHand.MAIN_HAND, enchanted);
        new ExperienceOrb(helper.getLevel(), player.getX(), player.getY(), player.getZ(), 3).playerTouch(player);
        helper.assertTrue(enchanted.getDamageValue() == 6, "Three XP must restore six durability through vanilla Mending");
        helper.assertTrue(HornEnchantments.output(enchanted, 0F) == 0.25F
                        && HornEnchantments.output(enchanted, 0.8F) == 0.8F
                        && HornEnchantments.cooldown(enchanted, 70) == 39,
                "Level III sets a 25% floor and a 39-tick basic cooldown");
        helper.assertTrue(HornEnchantments.automaticOutput(enchanted, 0) == 0.25F
                        && HornEnchantments.automaticOutput(enchanted, 1) > 0.25F
                        && HornEnchantments.automaticOutput(enchanted, 35) == 0.625F
                        && HornEnchantments.automaticOutput(enchanted, 70) == 1F,
                "Automatic charging must rise from the Noise Floor immediately and reach full at 70 ticks");
        HornParts.set(enchanted, HornParts.MODULE_SLOT, new ItemStack(SoundHorn.REVERSE.get()));
        player.setHealth(10);
        begin(player, enchanted);
        helper.runAfterDelay(7, () -> {
            player.setOnGround(true);
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 0);
            helper.assertTrue(player.getHealth() == 16.25F
                            && HornItem.cooldownRemaining(enchanted, player.level()) > 0,
                    "An actual quiet release must apply the floor and start cooldown");
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 30)
    public static void sculkTrimAndCopperRepairPreserveParts(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        horn.setDamageValue(100);
        horn.setHoverName(net.minecraft.network.chat.Component.literal("Fixture"));
        horn.enchant(HornEnchantments.NOISE_FLOOR.get(), 2);
        HornParts.set(horn, HornParts.MODULE_SLOT, new ItemStack(SoundHorn.BASS.get()));
        HornParts.set(horn, HornParts.TAPE_SLOT, new ItemStack(SoundHorn.STEEL.get()));
        horn.removeTagKey("HornPartsVersion");
        var grid = new TransientCraftingContainer(new CraftingMenu(1, player.getInventory()), 3, 3);
        grid.setItem(0, horn);
        grid.setItem(1, new ItemStack(SoundHorn.SCULK_TRIM.get()));
        var level = helper.getLevel();
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
        ItemStack upgraded = recipe.assemble(grid, level.registryAccess());
        helper.assertTrue(HornParts.isSculk(upgraded) && !HornParts.isSculk(horn) && upgraded.getDamageValue() == 100
                && upgraded.getHoverName().getString().equals("Fixture"), "Trim must preserve the original item data");
        var anvil = new AnvilMenu(2, player.getInventory());
        anvil.getSlot(0).set(upgraded);
        anvil.getSlot(1).set(new ItemStack(Items.COPPER_INGOT));
        ItemStack repaired = anvil.getSlot(2).getItem();
        helper.assertTrue(HornParts.isSculk(repaired) && repaired.getDamageValue() == 52
                        && EnchantmentHelper.getItemEnchantmentLevel(HornEnchantments.NOISE_FLOOR.get(), repaired) == 2
                        && HornParts.module(repaired) == HornParts.Module.BASS && HornParts.tape(repaired) == HornParts.Tape.STEEL,
                "One copper ingot should restore 48 durability and preserve the trim, enchantment and both parts");
        grid.setItem(1, horn.copy());
        helper.assertTrue(level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).isEmpty(),
                "Combining two damaged horns may not discard the parts");
        finish(helper, player);
    }

    @GameTest(template = "empty", timeoutTicks = 125)
    public static void longHoldFiresOnReleaseAndHotbarSwitchCancels(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        Zombie target = zombie(helper, 2.5, 4.1);
        target.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
        begin(player, horn);
        player.setShiftKeyDown(true);
        helper.runAfterDelay(85, () -> {
            tickCharge(player);
            helper.assertTrue(player.isUsingItem() && horn.getDamageValue() == 0 && target.getHealth() == 20,
                    "The horn should still be charging past three seconds while sneaking");
            player.releaseUsingItem();
            HornUse.complete(player, session(player), -1);
            helper.assertTrue(horn.getDamageValue() == 1 && target.getHealth() < 10,
                    "Releasing a long hold while sneaking should fire at full keyboard power");
            player.setShiftKeyDown(false);
            HornItem.startCooldown(horn, player.level(), 0);
            begin(player, horn);
        });
        helper.runAfterDelay(100, () -> {
            float health = target.getHealth();
            ItemStack replacement = new ItemStack(SoundHorn.HORN.get());
            player.getInventory().setItem(1, replacement);
            player.getInventory().selected = 1;
            tickCharge(player);
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 1000);
            helper.assertTrue(horn.getDamageValue() == 1 && replacement.getDamageValue() == 0 && target.getHealth() == health,
                    "Changing the selected stack ends the charge");
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 45)
    public static void aBrokenHornReturnsPartsExactlyOnce(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        HornParts.set(horn, HornParts.MODULE_SLOT, new ItemStack(SoundHorn.WHALE.get()));
        HornParts.set(horn, HornParts.TAPE_SLOT, new ItemStack(SoundHorn.VILLAGER.get()));
        horn.setDamageValue(horn.getMaxDamage() - 1);
        begin(player, horn);
        helper.runAfterDelay(31, () -> {
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 500);
            HornUse.complete(player, session(player), 500);
            helper.assertTrue(horn.isEmpty() && player.getInventory().countItem(SoundHorn.WHALE.get()) == 1
                            && player.getInventory().countItem(SoundHorn.VILLAGER.get()) == 1,
                    "An empty blast breaks the last point of durability and returns exactly one of each part");
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 35)
    public static void blastRoarDropsPartsWhenInventoryIsFull(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        HornParts.set(horn, HornParts.MODULE_SLOT, new ItemStack(SoundHorn.BLAST_ROAR.get()));
        HornParts.set(horn, HornParts.TAPE_SLOT, new ItemStack(SoundHorn.VILLAGER.get()));
        for (int slot = 1; slot < 36; slot++) player.getInventory().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        horn.setDamageValue(horn.getMaxDamage() - 30);
        player.setXRot(-90);
        begin(player, horn);
        helper.runAfterDelay(8, () -> {
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 0);
            var drops = player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(4),
                    item -> item.getItem().is(SoundHorn.BLAST_ROAR.get()) || item.getItem().is(SoundHorn.VILLAGER.get()));
            helper.assertTrue(horn.isEmpty() && drops.size() == 2
                            && drops.stream().map(item -> item.getItem().getItem()).distinct().count() == 2,
                    "A Blast Roar that uses the last 30 durability should drop one of each part if the inventory is full");
            drops.forEach(ItemEntity::discard);
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void fullChargeMatchesThePlannedDamageRange(GameTestHelper helper) {
        float charge = HornMath.charge(HornMath.FULL_TICKS);
        for (int intensity = 0; intensity <= 2; intensity++) {
            helper.assertTrue(HornMath.damage(HornParts.Module.BASIC, charge, intensity / 2F) == 6 + 3 * intensity,
                    "Full charge should produce 6, 9 and 12 raw damage at the three reference input levels");
        }
        helper.succeed();
    }

    private static void tickCharge(ServerPlayer player) {
        // Embedded test players do not run the network listener's player tick.
        HornUse.tick(new net.minecraftforge.event.TickEvent.PlayerTickEvent(
                net.minecraftforge.event.TickEvent.Phase.END, player));
    }

    @GameTest(template = "empty", batch = "blast_roar", timeoutTicks = 120)
    public static void blastRoarCarvesAtImpactAndPreservesTheDamageCylinder(GameTestHelper helper) {
        var level = helper.getLevel();
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        HornParts.set(horn, HornParts.MODULE_SLOT, new ItemStack(SoundHorn.BLAST_ROAR.get()));
        Vec3 base = helper.absoluteVec(new Vec3(2.5, 20, 2.5));
        player.teleportTo(level, base.x, base.y, base.z, 0, -90);
        player.setNoGravity(true);
        BlockPos inside = BlockPos.containing(base.add(0, 4, 0));
        BlockPos outside = inside.offset(21, 0, 0);
        BlockPos bedrock = inside.above();
        BlockPos bowl = inside.offset(3, 2, 0);
        BlockPos rim = inside.offset(19, 8, 0);
        BlockPos beyond = inside.above(17);
        BlockPos chest = inside.offset(-1, 2, 0);
        BlockPos rimSupport = inside.offset(18, 6, 0);
        BlockPos rimTorch = rimSupport.east();
        level.setBlockAndUpdate(inside, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(outside, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(bedrock, Blocks.BEDROCK.defaultBlockState());
        level.setBlockAndUpdate(bowl, Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(rim, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(beyond, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(rimSupport, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(rimTorch, Blocks.WALL_TORCH.defaultBlockState().setValue(
                net.minecraft.world.level.block.WallTorchBlock.FACING, net.minecraft.core.Direction.EAST));
        ((net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(chest))
                .setItem(0, new ItemStack(Items.DIAMOND));
        var target = helper.spawn(EntityType.PIG, new Vec3(2.5, 27, 2.5));
        var bystander = helper.spawn(EntityType.PIG, new Vec3(11.5, 27, 2.5));
        target.setNoGravity(true);
        target.setNoAi(true);
        bystander.setNoGravity(true);
        bystander.setNoAi(true);

        begin(player, horn);
        helper.runAfterDelay(8, () -> {
            float bystanderHealth = bystander.getHealth();
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 0);
            helper.assertTrue(target.getHealth() == 0 && bystander.isAlive() && bystander.getHealth() == bystanderHealth,
                    "Wrong cylinder hit: target " + target.getHealth() + " at " + target.position()
                            + ", bystander " + bystander.getHealth() + " at " + bystander.position()
                            + ", eye " + player.getEyePosition() + ", aim " + player.getLookAngle()
                            + ", durability cost " + horn.getDamageValue());
            helper.assertTrue(Math.abs(player.getDeltaMovement().y + 0.6) < 0.001,
                    "Minimum recoil should point straight down at half Reverse Wave's strength");
            helper.assertTrue(horn.getDamageValue() == 30 && HornItem.cooldownRemaining(horn, player.level()) > 0
                    && HornRules.cooldown(HornParts.Module.BLAST_ROAR) == 600,
                    "Blast Roar should spend thirty durability and apply its configured 600-tick cooldown");
            helper.assertTrue(HornMath.damage(HornParts.Module.BLAST_ROAR, 0, 0) == 20
                    && HornMath.damage(HornParts.Module.BLAST_ROAR, 0, 0.8F) == 150
                    && HornMath.blastRadius(0, false) == 8 && HornMath.blastRadius(0.8F, false) == 30
                    && HornMath.blastCraterRadius(0, false) == 20 && HornMath.blastCraterRadius(0.8F, false) == 64
                    && HornMath.blastLength(0, false) == 75 && HornMath.blastLength(0.8F, false) == 150,
                    "The volume boost should reach the configured ceilings at 80% input");
            helper.assertTrue(level.isEmptyBlock(inside) && level.isEmptyBlock(bowl) && level.isEmptyBlock(chest),
                    "The release should immediately erase the impact, the bowl interior and the container");
            helper.assertTrue(level.isEmptyBlock(rimSupport) && level.isEmptyBlock(rimTorch),
                    "An attached block outside the crater should be notified when its support is erased");
            helper.assertTrue(level.getBlockState(outside).is(Blocks.STONE) && level.getBlockState(bedrock).is(Blocks.BEDROCK)
                    && level.getBlockState(rim).is(Blocks.STONE) && level.getBlockState(beyond).is(Blocks.STONE),
                    "The rim, stone below the crater, and bedrock inside must survive");
            var area = new net.minecraft.world.phys.AABB(inside).inflate(9);
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, area,
                    item -> item.getItem().is(Items.DIRT) || item.getItem().is(Items.CHEST)
                            || item.getItem().is(Items.DIAMOND)).isEmpty(),
                    "The crater should not spawn direct block loot or spill chest contents");
            level.removeBlock(outside, false);
            level.removeBlock(bedrock, false);
            level.removeBlock(rim, false);
            level.removeBlock(beyond, false);
            bystander.discard();
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", batch = "blast_roar_sand", timeoutTicks = 120)
    public static void blastRoarOpensTheSandCraterFromAbove(GameTestHelper helper) {
        var level = helper.getLevel();
        ServerPlayer player = player(helper);
        BlockPos impact = helper.absolutePos(new BlockPos(2, 24, 2));
        Vec3 feet = Vec3.atLowerCornerOf(impact).add(0.5, 2.5, -5);
        Vec3 direction = new Vec3(0, -0.6, 0.8);
        player.teleportTo(level, feet.x, feet.y, feet.z, 0, 0);
        player.setNoGravity(true);
        // The ray first meets the side of this step, below the top of the adjacent dune.
        level.setBlockAndUpdate(impact, Blocks.STONE.defaultBlockState());
        BlockPos dune = impact.offset(5, 0, 3);
        for (int y = -6; y <= 0; y++) level.setBlockAndUpdate(dune.above(y), Blocks.STONE.defaultBlockState());
        for (int y = 1; y <= 5; y++) level.setBlockAndUpdate(dune.above(y), Blocks.SAND.defaultBlockState());
        BlockPos centerBottom = impact.below(16);
        BlockPos belowBottom = impact.below(18);
        BlockPos outside = impact.east(21);
        level.setBlockAndUpdate(centerBottom, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(belowBottom, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(outside, Blocks.STONE.defaultBlockState());
        Vec3 eye = player.getEyePosition();
        var clip = level.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(direction.scale(HornMath.blastLength(0, false))),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE,
                player));
        helper.assertTrue(clip.getBlockPos().equals(impact) && clip.getDirection() == net.minecraft.core.Direction.NORTH,
                "Fixture did not hit intended side: " + clip.getBlockPos() + " " + clip.getDirection()
                        + " expected " + impact + ", eye at " + eye);
        BlastRoar.fire(player, direction, 0);
        helper.assertTrue(level.isEmptyBlock(impact) && level.isEmptyBlock(centerBottom),
                    "A downward strike against a side face should excavate straight down: "
                            + level.getBlockState(impact) + " " + level.getBlockState(centerBottom)
                            + " from " + clip.getLocation());
        for (int y = -6; y <= 5; y++) {
            helper.assertTrue(level.isEmptyBlock(dune.above(y)), "The dune must already be open all the way to the crater floor");
        }
        helper.assertTrue(level.getBlockState(belowBottom).is(Blocks.STONE)
                && level.getBlockState(outside).is(Blocks.STONE), "The crater must stay within its depth and radius");
        helper.runAfterDelay(12, () -> {
            var area = new net.minecraft.world.phys.AABB(dune).inflate(6);
            helper.assertTrue(level.getEntitiesOfClass(FallingBlockEntity.class, area).isEmpty(),
                    "Removing a sand column should not turn its crown into falling blocks");
            level.removeBlock(belowBottom, false);
            level.removeBlock(outside, false);
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 30)
    public static void sculkWaveHitsThroughWallsAndArmor(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        var horn = giveHorn(player);
        HornParts.applySculk(horn);
        helper.setBlock(2, 3, 2, Blocks.STONE);
        helper.setBlock(2, 2, 2, Blocks.STONE);
        var armored = zombie(helper, 2.5, 3.5);
        armored.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
        var beside = zombie(helper, 5.5, 3.5);
        var behind = zombie(helper, 2.5, 0.5);
        var far = zombie(helper, 2.5, 14.5);
        for (var target : java.util.List.of(armored, beside, behind, far)) target.setNoGravity(true);
        begin(player, horn);
        helper.runAfterDelay(10, () -> {
            float sideHealth = beside.getHealth(), rearHealth = behind.getHealth(), farHealth = far.getHealth();
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 1000);
            helper.assertTrue(armored.getHealth() == 5, "Sculk wave must deal all 15 damage through the wall and armor");
            helper.assertTrue(beside.getHealth() == sideHealth && behind.getHealth() == rearHealth && far.getHealth() == farHealth,
                    "The cylinder must exclude targets to the side, behind and past its end. Health: "
                            + beside.getHealth() + ", " + behind.getHealth() + ", " + far.getHealth());
            helper.assertTrue(HornItem.cooldownRemaining(horn, helper.getLevel()) > 0, "Release must start the cooldown");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void onlyHostileKillsUnlockTheSculkAdvancement(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        var enderman = helper.spawn(EntityType.ENDERMAN, new Vec3(2.5, 2, 3.5));
        var sheep = helper.spawn(EntityType.SHEEP, new Vec3(2.5, 2, 4.5));
        for (var target : java.util.List.of(enderman, sheep)) {
            target.setNoAi(true);
            target.setHealth(1);
        }
        HornUse.sculkWave(player, player.getLookAngle(), 1F);
        helper.assertTrue(enderman.isDeadOrDying() && sheep.isDeadOrDying(), "The wave must still hit both mobs");
        assertAdvancement(helper, player, "watch_the_warden", false);

        var zombie = zombie(helper, 2.5, 3.5);
        zombie.setHealth(1);
        HornUse.sculkWave(player, player.getLookAngle(), 1F);
        helper.assertTrue(zombie.isDeadOrDying(), "The wave must kill the hostile mob");
        assertAdvancement(helper, player, "watch_the_warden", true);
        finish(helper, player);
    }

    @GameTest(template = "empty")
    public static void sculkWaveDealsBaseDamageToAnOverlappingHitbox(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        ItemStack horn = giveHorn(player);
        HornParts.applySculk(horn);
        helper.setBlock(2, 3, 2, Blocks.STONE);
        helper.setBlock(3, 2, 2, Blocks.STONE);
        var chicken = helper.spawn(EntityType.CHICKEN, new Vec3(3.45, 2, 3.5));
        chicken.setNoAi(true);
        chicken.setNoGravity(true);
        chicken.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(20);
        chicken.setHealth(20);
        var cylinder = new WaveCylinder(player.getEyePosition(), player.getLookAngle(),
                HornMath.sculkRadius(0), HornMath.sculkLength(0));
        Vec3 center = chicken.getBoundingBox().getCenter();
        helper.assertTrue(!cylinder.contains(center.x, center.y, center.z),
                "The test target's center must stay outside the cylinder");
        begin(player, horn);
        helper.runAfterDelay(10, () -> {
            player.releaseUsingItem();
            HornUse.complete(player, session(player), 0);
            helper.assertTrue(chicken.getHealth() == 16,
                    "A zero-volume sculk wave must deal 4 damage when it overlaps the hitbox through a wall");
            finish(helper, player);
        });
    }

    @GameTest(template = "empty")
    public static void sculkAmplifiesVolumeDependentPluginCaps(GameTestHelper helper) {
        helper.assertTrue(Math.abs(HornMath.blastLength(1, true) - 172.5) < 0.001
                        && Math.abs(HornMath.blastRadius(1, true) - 34.5) < 0.001
                        && Math.abs(HornMath.blastCraterRadius(1, true) - 73.6) < 0.001
                        && Math.abs(HornMath.damage(HornParts.Module.BLAST_ROAR, 1, 1, true) - 172.5) < 0.001
                        && Math.abs(HornMath.gardenRadius(1, true) - 9.2) < 0.001
                        && Math.abs(HornMath.reverseSpeed(0, true) - 1.2) < 0.001
                        && HornMath.damage(HornParts.Module.WHALE, 1, 1, true) == 5,
                "Only volume-dependent full-strength values should increase by 15%");
        helper.succeed();
    }

    private static long session(ServerPlayer player) { return player.getPersistentData().getLong("testCharge"); }

    private static void begin(ServerPlayer player, ItemStack horn) {
        long session = session(player) + 1;
        player.getPersistentData().putLong("testCharge", session);
        HornUse.expectStart(player, session);
        horn.getItem().use(player.level(), player, InteractionHand.MAIN_HAND);
    }

    private static ItemStack giveHorn(ServerPlayer player) {
        ItemStack horn = new ItemStack(SoundHorn.HORN.get());
        player.getInventory().selected = 0;
        player.setItemInHand(InteractionHand.MAIN_HAND, horn);
        return horn;
    }

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < 6; x++) for (int z = 0; z < 6; z++) helper.setBlock(x, 1, z, Blocks.STONE);
    }

    private static Zombie zombie(GameTestHelper helper, double x, double z) {
        Zombie target = helper.spawn(EntityType.ZOMBIE, new Vec3(x, 2, z));
        target.setBaby(false);
        target.setNoAi(true);
        target.setSilent(true);
        for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            if (slot.getType() == net.minecraft.world.entity.EquipmentSlot.Type.ARMOR) target.setItemSlot(slot, ItemStack.EMPTY);
        }
        target.setSecondsOnFire(0);
        return target;
    }

    static ServerPlayer player(GameTestHelper helper) {
        return player(helper, packet -> {});
    }

    private static ServerPlayer player(GameTestHelper helper, java.util.function.Consumer<Packet<?>> watch) {
        Connection connection = new Connection(PacketFlow.SERVERBOUND) {
            @Override public void send(Packet<?> packet) { watch.accept(packet); }
            @Override public void send(Packet<?> packet, PacketSendListener listener) { watch.accept(packet); }
        };
        new EmbeddedChannel(connection);
        connection.setProtocol(ConnectionProtocol.PLAY);
        var server = helper.getLevel().getServer();
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "horn-test"));
        server.getPlayerList().placeNewPlayer(connection, player);
        Vec3 pos = helper.absoluteVec(new Vec3(2.5, 2, 1.5));
        player.teleportTo(helper.getLevel(), pos.x, pos.y, pos.z, 0, 0);
        return player;
    }

    @GameTest(template = "empty", batch = "blast_sky", timeoutTicks = 40)
    public static void blastSkyStaysActiveAcrossOverlappingCharges(GameTestHelper helper) {
        var updates = new java.util.ArrayList<Boolean>();
        var viewer = player(helper, packet -> {
            if (packet instanceof net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket payload
                    && payload.getIdentifier().equals(SoundHorn.id("main"))) {
                var data = payload.getData();
                try {
                    if (data.readVarInt() == 7) {
                        helper.assertTrue(data.readResourceLocation().equals(helper.getLevel().dimension().location()),
                                "Sky packet must target the viewer's dimension");
                        updates.add(data.readBoolean());
                    }
                } finally {
                    data.release();
                }
            }
        });
        var first = player(helper);
        var second = player(helper);
        var a = giveHorn(first);
        var b = giveHorn(second);
        HornParts.set(a, HornParts.MODULE_SLOT, new ItemStack(SoundHorn.BLAST_ROAR.get()));
        HornParts.set(b, HornParts.MODULE_SLOT, new ItemStack(SoundHorn.BLAST_ROAR.get()));
        begin(first, a);
        begin(second, b);
        helper.assertTrue(updates.equals(java.util.List.of(true)), "The observer should darken once for both casters");
        HornUse.cancel(first, session(first));
        helper.assertTrue(updates.equals(java.util.List.of(true)), "Cancelling one caster must keep the sky dark");
        HornUse.cancel(second, session(second));
        helper.assertTrue(updates.equals(java.util.List.of(true, false)), "The last cancellation should start fading");
        helper.getLevel().getServer().getPlayerList().remove(first);
        helper.getLevel().getServer().getPlayerList().remove(second);
        finish(helper, viewer);
    }

    private static void finish(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }
}
