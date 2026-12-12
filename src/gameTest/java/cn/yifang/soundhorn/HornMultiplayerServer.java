package cn.yifang.soundhorn;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = SoundHorn.ID)
public final class HornMultiplayerServer {
    private static ServerPlayer shooter;
    private static ServerPlayer observer;
    private static Zombie target;
    private static int tick;
    private static int blasts;
    private static int observedDamage;
    private static long started;

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !"server".equals(System.getProperty("soundhorn.multiplayerSmoke"))) return;
        var server = event.getServer();
        if (shooter == null) {
            var players = server.getPlayerList();
            ServerPlayer a = players.getPlayerByName("HornTestA");
            ServerPlayer b = players.getPlayerByName("HornTestB");
            if (a == null || b == null) return;
            shooter = a;
            observer = b;
            started = System.nanoTime();
            var level = server.overworld();
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
            level.setDayTime(18000);
            a.setGameMode(GameType.SURVIVAL);
            b.setGameMode(GameType.SURVIVAL);
            a.teleportTo(level, 0.5, -60, 0.5, 0, 0);
            b.teleportTo(level, 0.5, -60, 2.5, 180, 0);
            ItemStack horn = new ItemStack(SoundHorn.HORN.get());
            HornParts.set(horn, HornParts.MODULE_SLOT, new ItemStack(SoundHorn.ELECTRIC.get()));
            HornParts.set(horn, HornParts.TAPE_SLOT, new ItemStack(SoundHorn.STEEL.get()));
            HornParts.applySculk(horn);
            a.setItemInHand(InteractionHand.MAIN_HAND, horn);
            target = EntityType.ZOMBIE.create(level);
            if (target == null) throw new IllegalStateException("Missing multiplayer target");
            target.setBaby(false);
            target.setNoAi(true);
            target.setPersistenceRequired();
            target.moveTo(0.5, -60, 4.5, 180, 0);
            level.addFreshEntity(target);
        }
        int damage = shooter.getMainHandItem().getDamageValue();
        if (damage != observedDamage) {
            if (damage != observedDamage + 2 || target.getHealth() >= 12 || observer.getHealth() != 20) {
                throw new IllegalStateException("Unexpected horn result: " + damage + ", " + target.getHealth()
                        + ", " + observer.getHealth());
            }
            observedDamage = damage;
            blasts++;
            target.setHealth(target.getMaxHealth());
            target.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            target.teleportTo(0.5, -60, 4.5);
            target.invulnerableTime = 0;
            if (blasts == 12) LogUtils.getLogger().info("SOUNDHORN_MULTIPLAYER_SERVER_OK blasts={} ticks={} seconds={}",
                    blasts, tick, (System.nanoTime() - started) / 1.0e9);
        }
        if (++tick > 2500 && blasts < 12) {
            LogUtils.getLogger().error("SOUNDHORN_MULTIPLAYER_SERVER_FAILED target={} observer={} horn={}",
                    target.getHealth(), observer.getHealth(), shooter.getMainHandItem().getDamageValue());
            server.halt(false);
        } else if ((blasts >= 12 && server.getPlayerList().getPlayerCount() == 0) || tick > 2800) {
            server.halt(false);
        }
    }
}
