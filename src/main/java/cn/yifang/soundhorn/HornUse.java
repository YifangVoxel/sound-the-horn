package cn.yifang.soundhorn;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.AnvilUpdateEvent;
import net.minecraftforge.event.GrindstoneEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = SoundHorn.ID)
public final class HornUse {
    private static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, SoundHorn.id("sound_wave"));
    private static final ResourceKey<DamageType> SCULK_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, SoundHorn.id("sculk_wave"));
    private static final Map<UUID, Charge> CHARGES = new HashMap<>();
    private static final Map<ServerPlayer, ServerLevel> DARK_SKY = new HashMap<>();
    private static final Map<UUID, Start> STARTS = new HashMap<>();
    private static final int RELEASE_GRACE_TICKS = 5;
    private static final ThreadLocal<LivingEntity> SUPPRESS_KNOCKBACK = new ThreadLocal<>();

    private HornUse() {}

    static void start(ServerPlayer player, ItemStack horn) {
        var level = player.serverLevel();
        Start start = STARTS.get(player.getUUID());
        if (start == null || start.used || start.level != level || level.getGameTime() - start.tick > RELEASE_GRACE_TICKS
                || start.horn != horn) {
            player.stopUsingItem();
            return;
        }
        start.used = true;
        var charge = new Charge(level, horn, level.getGameTime(), start.session);
        CHARGES.put(player.getUUID(), charge);
        if (charge.darkensSky) syncSky(level.getServer());
    }

    static void expectStart(ServerPlayer player, long session) {
        if (session <= 0 || player.isUsingItem() || !player.getMainHandItem().is(SoundHorn.HORN.get())) return;
        Start previous = STARTS.get(player.getUUID());
        if (previous != null && session <= previous.session) return;
        var level = player.serverLevel();
        STARTS.put(player.getUUID(), new Start(session, level, level.getGameTime(), player.getMainHandItem()));
    }

    static void released(ServerPlayer player, ItemStack horn) {
        Charge charge = CHARGES.get(player.getUUID());
        if (charge == null || charge.horn != horn || charge.releaseTime >= 0) return;
        long now = player.serverLevel().getGameTime();
        long ticks = now - charge.startedAt;
        if (!valid(player, charge)) {
            endCharge(player, charge);
            return;
        }
        charge.ticks = (int) Math.min(ticks, Integer.MAX_VALUE);
        charge.look = player.getLookAngle();
        charge.fallFlying = player.isFallFlying();
        charge.releaseTime = now;
    }

    static void complete(ServerPlayer player, long session, int intensity) {
        Charge charge = CHARGES.get(player.getUUID());
        if (charge == null || charge.session != session || charge.releaseTime < 0 || intensity < -1 || intensity > 1000
                || player.serverLevel().getGameTime() - charge.releaseTime > RELEASE_GRACE_TICKS) return;
        finish(player, charge, intensity);
    }

    private static void finish(ServerPlayer player, Charge charge, int intensity) {
        try {
            if (!valid(player, charge) || HornItem.cooldownRemaining(charge.horn, player.level()) > 0) return;
            float output = intensity == -1 || !HornRules.ALLOW_MIC.get()
                    ? HornEnchantments.automaticOutput(charge.horn, charge.ticks)
                    : HornEnchantments.output(charge.horn, HornRules.microphoneOutput(intensity / 1000F));
            fire(player, charge, output);
        } finally {
            endCharge(player, charge);
        }
    }

    private static void endCharge(ServerPlayer player, Charge charge) {
        if (CHARGES.remove(player.getUUID(), charge) && charge.darkensSky) syncSky(player.serverLevel().getServer());
    }

    @SubscribeEvent
    public static void skyTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        int tick = event.getServer().getTickCount();
        if (tick % 4 == 0) HornNetwork.tickReleaseAudio(tick);
        if (tick % 5 == 0) syncSky(event.getServer());
    }

    private static void syncSky(net.minecraft.server.MinecraftServer server) {
        var players = server.getPlayerList();
        Map<ServerLevel, List<ServerPlayer>> casters = null;
        for (var entry : CHARGES.entrySet()) {
            if (!entry.getValue().darkensSky) continue;
            ServerPlayer caster = players.getPlayer(entry.getKey());
            if (caster == null) continue;
            if (casters == null) casters = new HashMap<>();
            casters.computeIfAbsent(caster.serverLevel(), level -> new ArrayList<>()).add(caster);
        }
        if (casters == null && DARK_SKY.isEmpty()) return;
        for (ServerPlayer viewer : players.getPlayers()) {
            ServerLevel current = viewer.serverLevel();
            boolean dark = false;
            var nearbyCasters = casters == null ? null : casters.get(current);
            if (nearbyCasters != null) {
                for (ServerPlayer caster : nearbyCasters) {
                    if (caster.distanceToSqr(viewer) <= 96 * 96) {
                        dark = true;
                        break;
                    }
                }
            }
            if (dark) {
                if (DARK_SKY.put(viewer, current) != current) HornNetwork.blastSky(viewer, true);
            } else if (DARK_SKY.remove(viewer) != null) {
                HornNetwork.blastSky(viewer, false);
            }
        }
    }

    private static boolean valid(ServerPlayer player, Charge charge) {
        return player.isAlive() && !player.isSpectator()
                && player.containerMenu == player.inventoryMenu && player.serverLevel() == charge.level
                && player.getMainHandItem() == charge.horn && !charge.horn.isEmpty();
    }

    static void cancel(ServerPlayer player, long session) {
        var start = STARTS.get(player.getUUID());
        if (start != null && start.session == session) start.used = true;
        var charge = CHARGES.get(player.getUUID());
        if (charge != null && charge.session == session) cancel(player);
    }

    private static void cancel(ServerPlayer player) {
        Charge charge = CHARGES.get(player.getUUID());
        if (charge != null) {
            endCharge(player, charge);
            if (player.isUsingItem() && player.getUseItem() == charge.horn) player.stopUsingItem();
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Charge charge = CHARGES.get(player.getUUID());
        if (charge == null) return;
        long now = player.serverLevel().getGameTime();
        if (!valid(player, charge)) {
            cancel(player);
            DARK_SKY.remove(player);
            return;
        }
        if (charge.releaseTime >= 0) {
            if (now - charge.releaseTime > RELEASE_GRACE_TICKS) finish(player, charge, 0);
            return;
        }
        if (!player.isUsingItem()) cancel(player);
    }

    @SubscribeEvent
    public static void reduceReverseFall(net.minecraftforge.event.entity.living.LivingHurtEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            event.setAmount(ReverseFallProtection.damage(player, event.getSource(), event.getAmount()));
        }
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancel(player);
            STARTS.remove(player.getUUID());
        }
    }

    @SubscribeEvent public static void stopped(ServerStoppedEvent event) {
        CHARGES.clear();
        DARK_SKY.clear();
        STARTS.clear();
        HornNetwork.clearReleaseAudio();
    }

    @SubscribeEvent public static void anvil(AnvilUpdateEvent event) {
        if (event.getLeft().is(SoundHorn.HORN.get()) && event.getRight().is(SoundHorn.HORN.get())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent public static void grindstone(GrindstoneEvent.OnPlaceItem event) {
        if (event.getTopItem().is(SoundHorn.HORN.get()) && event.getBottomItem().is(SoundHorn.HORN.get())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent public static void entityInteraction(PlayerInteractEvent.EntityInteract event) {
        prioritizeHorn(event);
    }

    @SubscribeEvent public static void entityInteractionSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        prioritizeHorn(event);
    }

    private static void prioritizeHorn(PlayerInteractEvent event) {
        if (event.getHand() == InteractionHand.MAIN_HAND && event.getItemStack().is(SoundHorn.HORN.get())) {
            event.setCancellationResult(net.minecraft.world.InteractionResult.PASS);
            event.setCanceled(true);
        }
    }

    private static void fire(ServerPlayer player, Charge release, float volume) {
        ServerLevel level = player.serverLevel();
        ItemStack horn = release.horn;
        float charge = HornMath.charge(release.ticks);
        HornParts.Module module = HornParts.module(horn);
        HornParts.Tape tape = HornParts.tape(horn);
        if (!HornRules.enabled(module)) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.soundhorn.disabled"), true);
            return;
        }
        boolean sculk = HornParts.isSculk(horn);
        if (sculk && module == HornParts.Module.BASIC) {
            sculkWave(player, release.look, volume);
        } else if (module == HornParts.Module.GARDEN) {
            double radius = HornMath.gardenRadius(volume, sculk);
            Vec3 origin = player.getEyePosition();
            AABB area = new AABB(origin, origin).inflate(radius);
            DamageSource source = waveDamage(player);
            int impacts = 0;
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, e -> eligible(player, e))) {
                Vec3 center = target.getBoundingBox().getCenter();
                if (origin.distanceToSqr(center) <= radius * radius && visible(player, origin, center)
                        && hurt(target, source, HornMath.damage(module, charge, volume), false) && impacts < 6) {
                    impact(level, center, center.subtract(origin).normalize(), module.color(), volume);
                    impacts++;
                }
            }
            GardenWave.use(player, radius);
            for (int i = 0; i < 24; i++) {
                double angle = i * Math.PI / 12;
                level.sendParticles(dust(module, 0.75F), player.getX() + radius * Math.cos(angle),
                        player.getY() + 0.15, player.getZ() + radius * Math.sin(angle), 1, 0, 0, 0, 0);
            }
        } else if (module == HornParts.Module.REVERSE) {
            player.heal(HornMath.scaled(5, 10, volume, sculk));
            ReverseFallProtection.grant(player, volume);
            recoil(player, release.look, HornMath.reverseSpeed(volume, sculk));
            level.sendParticles(dust(module, 0.9F), player.getX(), player.getY() + 0.7, player.getZ(), 14, 0.3, 0.45, 0.3, 0);
        } else if (module == HornParts.Module.BLAST_ROAR) {
            BlastRoar.fire(player, release.look, volume, sculk);
            recoil(player, release.look, HornMath.reverseSpeed(HornMath.blastPower(volume), sculk) * 0.5);
        } else {
            attack(player, release.look, charge, volume, module, sculk);
        }
        playRelease(player, horn, module, tape, volume);
        HornAdvancements.released(player, module, tape, volume, release.fallFlying);
        int cooldown = HornEnchantments.cooldown(horn, HornRules.cooldown(module));
        HornItem.startCooldown(horn, level, cooldown);
        horn.hurtAndBreak(HornRules.durability(module), player, owner -> {
            owner.broadcastBreakEvent(InteractionHand.MAIN_HAND);
            for (int slot = 0; slot < 2; slot++) {
                ItemStack part = HornParts.get(horn, slot);
                if (!part.isEmpty() && !owner.getInventory().add(part)) owner.drop(part, false);
            }
        });
    }

    private static void recoil(ServerPlayer player, Vec3 forward, double speed) {
        Entity mount = player.getVehicle();
        Entity target = mount == null ? player : mount;
        target.setDeltaMovement(forward.scale(-speed));
        target.hasImpulse = true;
        // Client-controlled vehicles simulate movement on the controlling player's client.
        if (target instanceof ServerPlayer movedPlayer) {
            movedPlayer.connection.send(new ClientboundSetEntityMotionPacket(target));
        } else if (target.getControllingPassenger() instanceof ServerPlayer driver) {
            driver.connection.send(new ClientboundSetEntityMotionPacket(target));
        }
    }

    static void sculkWave(ServerPlayer player, Vec3 forward, float volume) {
        ServerLevel level = player.serverLevel();
        Vec3 origin = player.getEyePosition();
        double length = HornMath.sculkLength(volume);
        var cylinder = new WaveCylinder(origin, forward, HornMath.sculkRadius(volume), length);
        var source = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(SCULK_DAMAGE), player);
        int impacts = 0;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, cylinder.bounds(),
                entity -> eligible(player, entity))) {
            Vec3 hit = cylinder.hitPoint(target.getBoundingBox());
            if (hit != null && hurt(target, source, HornMath.sculkDamage(volume), false)) {
                if (target.isDeadOrDying()) HornAdvancements.sculkKill(player, target);
                if (impacts < 6) {
                    impact(level, hit, forward, HornMath.SCULK_COLOR, volume);
                    impacts++;
                }
            }
        }
        int steps = (int) Math.ceil(length / 0.65);
        for (int step = 1; step <= steps; step++) {
            Vec3 point = origin.add(forward.scale(length * step / steps));
            level.sendParticles(ParticleTypes.SONIC_BOOM, point.x, point.y, point.z, 1, 0, 0, 0, 0);
        }
    }

    private static void attack(ServerPlayer player, Vec3 forward, float charge, float volume, HornParts.Module module,
                               boolean sculk) {
        ServerLevel level = player.serverLevel();
        boolean beam = module == HornParts.Module.ELECTRIC;
        boolean bass = module == HornParts.Module.BASS;
        double range = HornMath.range(module, charge);
        double halfAngle = HornMath.halfAngle(module, charge);
        Vec3 origin = player.getEyePosition();
        Vec3 end = origin.add(forward.scale(range));
        List<Target> targets = beam ? beamTargets(player, origin, end)
                : coneTargets(player, origin, forward, range, Math.cos(halfAngle));
        DamageSource source = waveDamage(player);
        float damage = HornMath.damage(module, charge, volume, sculk);
        double push = switch (module) {
            case BASIC -> 0.38 + 0.57 * charge;
            case WHALE -> HornMath.scaled(0.70F, 2.70F, volume, sculk);
            case ELECTRIC -> 0.20 + 0.18 * charge;
            case BASS -> 0.48 + 0.62 * charge;
            case GARDEN, REVERSE, BLAST_ROAR -> 0;
        };
        int limit = Math.min(targets.size(), beam ? 2 : bass ? 8 : 6);
        for (int i = 0; i < limit; i++) {
            Target impact = targets.get(i);
            LivingEntity target = impact.entity;
            float hit = beam && i == 1 ? damage * 0.70F : damage;
            boolean knockback = !(target instanceof Player) || HornServerPolicy.allowsPvpKnockback();
            if (!hurt(target, source, hit, knockback)) continue;
            impact(level, impact.point, forward, module.color(), volume);
            if (bass && knockback) {
                int amplifier = Math.min(4, (int) (HornMath.unit(volume) * 5));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, amplifier), player);
            }
            if (knockback) {
                target.knockback(push, player.getX() - target.getX(), player.getZ() - target.getZ());
            }
        }
        effects(level, player, origin, forward, range, halfAngle, module, volume);
    }

    static DamageSource waveDamage(ServerPlayer player) {
        return new DamageSource(player.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(DAMAGE), player);
    }

    static boolean hurt(LivingEntity target, DamageSource source, float damage, boolean knockback) {
        if (knockback) return target.hurt(source, damage);
        SUPPRESS_KNOCKBACK.set(target);
        try {
            return target.hurt(source, damage);
        } finally {
            SUPPRESS_KNOCKBACK.remove();
        }
    }

    @SubscribeEvent
    public static void knockback(LivingKnockBackEvent event) {
        if (event.getEntity() == SUPPRESS_KNOCKBACK.get()) event.setCanceled(true);
    }

    private static List<Target> coneTargets(ServerPlayer player, Vec3 origin, Vec3 forward, double range, double minDot) {
        AABB bounds = new AABB(origin, origin).inflate(range);
        List<Target> hits = new ArrayList<>();
        for (LivingEntity entity : player.level().getEntitiesOfClass(LivingEntity.class, bounds, e -> eligible(player, e))) {
            Vec3 center = entity.getBoundingBox().getCenter();
            double middle = entity.getBbHeight() * 0.31;
            for (Vec3 point : List.of(center, center.add(0, middle, 0), center.add(0, -middle, 0))) {
                Vec3 offset = point.subtract(origin);
                double distance = offset.length();
                if (distance <= range && (distance < 1.0e-5 || offset.dot(forward) >= minDot * distance)
                        && visible(player, origin, point)) {
                    hits.add(new Target(entity, distance, point));
                    break;
                }
            }
        }
        hits.sort(Comparator.comparingDouble(Target::distance).thenComparingInt(hit -> hit.entity.getId()));
        return hits;
    }

    private static List<Target> beamTargets(ServerPlayer player, Vec3 origin, Vec3 end) {
        Vec3 stop = clip(player, origin, end).getLocation();
        List<Target> hits = new ArrayList<>();
        AABB bounds = new AABB(origin, stop).inflate(0.45);
        for (LivingEntity entity : player.level().getEntitiesOfClass(LivingEntity.class, bounds, e -> eligible(player, e))) {
            AABB box = entity.getBoundingBox().inflate(0.28);
            Vec3 hit = box.contains(origin) ? origin : box.clip(origin, stop).orElse(null);
            if (hit != null && visible(player, origin, entity.getBoundingBox().getCenter())) {
                hits.add(new Target(entity, origin.distanceTo(hit), hit));
            }
        }
        hits.sort(Comparator.comparingDouble(Target::distance).thenComparingInt(hit -> hit.entity.getId()));
        return hits;
    }

    static boolean eligible(ServerPlayer player, LivingEntity target) {
        if (target == player || !target.isAlive() || target.isSpectator()) return false;
        if (target instanceof Player other) {
            return HornServerPolicy.allowsPvpDamage() && player.serverLevel().getServer().isPvpAllowed()
                    && !player.isAlliedTo(other) && player.canHarmPlayer(other);
        }
        if (HornRules.ALLOW_FRIENDLY_MOBS.get() && target instanceof Mob) return true;
        if (player.isAlliedTo(target)) return false;
        if (target instanceof TamableAnimal pet && pet.isTame()) return false;
        return target instanceof Enemy || target.getType().is(HornRules.extraTargets());
    }

    private static boolean visible(ServerPlayer player, Vec3 from, Vec3 to) {
        return clip(player, from, to).getType() == HitResult.Type.MISS;
    }

    private static HitResult clip(ServerPlayer player, Vec3 from, Vec3 to) {
        return player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
    }

    private static void effects(ServerLevel level, ServerPlayer player, Vec3 origin, Vec3 forward, double range,
                                double halfAngle, HornParts.Module module, float volume) {
        DustParticleOptions dust = dust(module, 0.85F + 0.5F * volume);
        boolean beam = module == HornParts.Module.ELECTRIC;
        Vec3 right = forward.cross(new Vec3(0, 1, 0)).normalize();
        if (right.lengthSqr() < 0.1) right = new Vec3(1, 0, 0);
        int waves = beam ? (int) Math.ceil(range) : 3;
        int halfSteps = beam ? 0 : 6;
        for (int wave = 1; wave <= waves; wave++) {
            double distance = range * wave / waves;
            for (int step = -halfSteps; step <= halfSteps; step++) {
                double radians = beam ? 0 : halfAngle * step / halfSteps;
                Vec3 point = origin.add(forward.scale(distance * Math.cos(radians))).add(right.scale(distance * Math.sin(radians)));
                if (visible(player, origin, point)) level.sendParticles(dust, point.x, point.y, point.z, 1, 0, 0, 0, 0);
            }
        }
    }

    static void impact(ServerLevel level, Vec3 point, Vec3 forward, int color, float volume) {
        var dust = new DustParticleOptions(Vec3.fromRGB24(color).toVector3f(), 0.85F + 0.35F * volume);
        level.sendParticles(ParticleTypes.FLASH, point.x, point.y, point.z, 1, 0, 0, 0, 0);
        level.sendParticles(dust, point.x, point.y, point.z, 8, 0.18, 0.18, 0.18, 0);
        ring(level, point, forward, dust, 0.33 + 0.32 * volume, 10);
    }

    private static void ring(ServerLevel level, Vec3 center, Vec3 forward, DustParticleOptions dust, double radius,
                             int points) {
        Vec3 right = forward.cross(new Vec3(0, 1, 0)).normalize();
        if (right.lengthSqr() < 0.1) right = new Vec3(1, 0, 0);
        Vec3 up = right.cross(forward);
        for (int i = 0; i < points; i++) {
            double angle = i * (2 * Math.PI / points);
            Vec3 point = center.add(right.scale(radius * Math.cos(angle))).add(up.scale(radius * Math.sin(angle)));
            level.sendParticles(dust, point.x, point.y, point.z, 1, 0, 0, 0, 0);
        }
    }

    private static void playRelease(ServerPlayer player, ItemStack horn, HornParts.Module module, HornParts.Tape tape, float volume) {
        float pitch = HornParts.isSculk(horn) && tape == HornParts.Tape.DEFAULT ? 1F : 0.94F + 0.10F * volume;
        int distance = HornMath.soundDistance(module, volume);
        if (tape == HornParts.Tape.RECORDED) {
            UUID recording = RecordedTapeItem.id(HornParts.get(horn, HornParts.TAPE_SLOT));
            if (recording != null) {
                HornNetwork.playRecording(player, recording, module, pitch, distance);
            }
            return;
        }
        if (tape == HornParts.Tape.BLANK) return;
        HornNetwork.playRelease(player, module, tape, HornParts.isSculk(horn), pitch, distance);
    }

    private static DustParticleOptions dust(HornParts.Module module, float size) {
        return new DustParticleOptions(Vec3.fromRGB24(module.color()).toVector3f(), size);
    }

    private record Target(LivingEntity entity, double distance, Vec3 point) {}

    private static final class Charge {
        final ServerLevel level;
        final ItemStack horn;
        final long startedAt;
        final long session;
        final boolean darkensSky;
        boolean fallFlying;
        long releaseTime = -1;
        int ticks;
        Vec3 look;

        Charge(ServerLevel level, ItemStack horn, long startedAt, long session) {
            this.level = level;
            this.horn = horn;
            this.startedAt = startedAt;
            this.session = session;
            this.darkensSky = HornParts.module(horn) == HornParts.Module.BLAST_ROAR
                    && HornRules.enabled(HornParts.Module.BLAST_ROAR);
        }
    }

    private static final class Start {
        final long session;
        final ServerLevel level;
        final long tick;
        final ItemStack horn;
        boolean used;

        Start(long session, ServerLevel level, long tick, ItemStack horn) {
            this.session = session;
            this.level = level;
            this.tick = tick;
            this.horn = horn;
        }
    }
}
