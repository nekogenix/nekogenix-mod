package io.github.nekogenix.gameplay;

import io.github.nekogenix.Content;
import io.github.nekogenix.Nekogenix;
import io.github.nekogenix.integration.sable.FelineOrientation;
import io.github.nekogenix.state.NekoState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.MaceItem;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.StatAwardEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = Nekogenix.ID)
public final class FelineJump {
    private static final int MAX_AIR_TICKS = 20;
    private static final double EXTRA_JUMP_STRENGTH = .12722065;
    private static final float CRITICAL_BONUS = 1.2F;
    private static final double IMPACT_RADIUS = 3;
    private static final double IMPACT_STRENGTH = .9;

    public static final class Session {
        private boolean ready, used;
        private int pending = -1, grounded = -1, airborne = -1;
        private int impactTarget = -1, impactTick;
        private DamageSource impactSource;

        private void clearImpact() {
            impactTarget = -1;
            impactSource = null;
        }
    }

    private static boolean eligible(Player player) {
        boolean agility = player.level().isClientSide ? player.hasEffect(Content.AGILITY)
                : player.getData(Content.NEKO).has(NekoState.AGILITY);
        return agility && player.isAlive() && !player.isSpectator() && !player.getAbilities().flying
                && (player.getAbilities().mayfly || player.getFoodData().getFoodLevel() > 6)
                && !player.isPassenger() && !player.isFallFlying() && !player.onClimbable()
                && !player.isInWaterOrBubble() && !player.isInLava();
    }

    @SubscribeEvent
    public static void groundJump(LivingEvent.LivingJumpEvent event) {
        if (event.getEntity() instanceof Player player && player.onGround() && eligible(player)) {
            arm(player);
        }
    }

    @SubscribeEvent
    public static void jumpStat(StatAwardEvent event) {
        Player player = event.getEntity();
        if (!(player instanceof ServerPlayer) || event.getStat() != Stats.CUSTOM.get(Stats.JUMP)
                || event.getValue() <= 0 || !eligible(player)) return;
        Session session = player.getData(Content.FELINE_JUMP);
        if (player.onGround() || !session.used && session.grounded >= 0 && player.tickCount - session.grounded <= 4) arm(player);
    }

    public static void groundInput(Player player) {
        if (player.level().isClientSide && player.onGround() && eligible(player)) {
            Session session = player.getData(Content.FELINE_JUMP);
            if (session.pending < 0) session.pending = player.tickCount;
        }
    }

    private static void arm(Player player) {
        Session session = player.getData(Content.FELINE_JUMP);
        session.ready = true;
        session.used = false;
        session.clearImpact();
        session.pending = -1;
        if (session.airborne < 0 || player.onGround() && player.verticalCollisionBelow) session.airborne = player.tickCount;
    }

    public static boolean jump(Player player) {
        Session session = player.getData(Content.FELINE_JUMP);
        if (expired(player, session)) session.ready = false;
        if (!session.ready || player.onGround() || !eligible(player)) return false;
        session.ready = false;
        session.used = true;
        var velocity = player.getDeltaMovement();
        double power = player.getAttributeValue(Attributes.JUMP_STRENGTH)
                + Math.max(.2F, player.getJumpBoostPower()) + EXTRA_JUMP_STRENGTH;
        var up = FelineOrientation.up(player);
        player.setDeltaMovement(velocity.add(up.scale(power - velocity.dot(up))));
        player.fallDistance = 0;
        player.hasImpulse = true;
        return true;
    }

    public static boolean canStartFlight(Player player) {
        return !player.onGround() && eligible(player) && player.getData(Content.FELINE_JUMP).used;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void attack(CriticalHitEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.hasData(Content.FELINE_JUMP)) return;
        Session session = player.getData(Content.FELINE_JUMP);
        session.clearImpact();
        if (!session.used || player.fallDistance <= 0 || player.onGround() || !eligible(player)
                || !(event.getTarget() instanceof LivingEntity target) || !enemy(player, target)) return;
        if (event.isCriticalHit()) event.setDamageMultiplier(event.getDamageMultiplier() * CRITICAL_BONUS);
        if (player.getWeaponItem().getItem() instanceof MaceItem && MaceItem.canSmashAttack(player)) return;
        session.impactTarget = target.getId();
        session.impactTick = player.tickCount;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void incoming(LivingIncomingDamageEvent event) {
        var source = event.getSource();
        if (!(source.getEntity() instanceof ServerPlayer player) || source.getDirectEntity() != player
                || !source.is(DamageTypes.PLAYER_ATTACK) || !player.hasData(Content.FELINE_JUMP)) return;
        Session session = player.getData(Content.FELINE_JUMP);
        if (session.impactTarget != event.getEntity().getId() || session.impactTick != player.tickCount
                || session.impactSource != null) return;
        session.impactSource = source;
    }

    @SubscribeEvent
    public static void impact(LivingDamageEvent.Post event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || !player.hasData(Content.FELINE_JUMP)) return;
        Session session = player.getData(Content.FELINE_JUMP);
        if (session.impactSource != event.getSource() || session.impactTick != player.tickCount
                || session.impactTarget != event.getEntity().getId()) return;
        session.clearImpact();
        if (event.getNewDamage() <= 0) return;
        LivingEntity target = event.getEntity();
        var area = target.getBoundingBox().inflate(IMPACT_RADIUS);
        for (var other : target.level().getEntitiesOfClass(LivingEntity.class, area)) {
            if (other == target || !enemy(player, other)) continue;
            double distance = target.distanceTo(other);
            if (distance >= IMPACT_RADIUS || !target.hasLineOfSight(other)) continue;
            double force = IMPACT_STRENGTH * (1 - distance / IMPACT_RADIUS);
            var before = other.getDeltaMovement();
            other.knockback(force, target.getX() - other.getX(), target.getZ() - other.getZ());
            if (other instanceof ServerPlayer && !before.equals(other.getDeltaMovement())) other.hurtMarked = true;
        }
    }

    private static boolean enemy(ServerPlayer player, LivingEntity other) {
        if (other == player || !other.canBeSeenAsEnemy() || !other.isAttackable()
                || player.isAlliedTo(other) || other.isAlliedTo(player)) return false;
        if (other instanceof Player opponent) return opponent.canHarmPlayer(player);
        return other instanceof Enemy || other.getType().getCategory() == MobCategory.MONSTER
                || other instanceof Mob mob && mob.getTarget() == player;
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        boolean eligible = eligible(player);
        if (!player.hasData(Content.FELINE_JUMP) && !eligible) return;
        Session session = player.getData(Content.FELINE_JUMP);
        if (player.onGround() && player.verticalCollisionBelow) session.airborne = -1;
        else if (session.airborne < 0) session.airborne = player.tickCount;
        if (!eligible) {
            reset(session);
        } else if (session.pending >= 0 && player.tickCount - session.pending <= 4
                && player.getDeltaMovement().dot(FelineOrientation.up(player)) > 0) {
            if (!player.onGround()) arm(player);
        } else if (player.onGround()) {
            reset(session);
        } else {
            session.pending = -1;
        }
        if (eligible && player.onGround()) session.grounded = player.tickCount;
        if (expired(player, session)) session.ready = false;
    }

    @SubscribeEvent
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        Session session = event.getEntity().getData(Content.FELINE_JUMP);
        reset(session);
        session.airborne = -1;
    }

    private static boolean expired(Player player, Session session) {
        return session.airborne >= 0 && player.tickCount - session.airborne > MAX_AIR_TICKS;
    }

    private static void reset(Session session) {
        session.ready = session.used = false;
        session.clearImpact();
        session.pending = session.grounded = -1;
    }

    private FelineJump() {}
}
