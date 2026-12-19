package io.github.nekogenix.gameplay;

import io.github.nekogenix.Content;
import io.github.nekogenix.Nekogenix;
import io.github.nekogenix.network.SalivaPackets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.monster.Monster;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = Nekogenix.ID)
public final class SalivaCollection {
    private static final String COOLDOWN = "nekogenix_saliva_cooldown_until";
    private static final int SUCCESS_COOLDOWN_TICKS = 20 * 60 * 2;
    private static final int FAILURE_COOLDOWN_TICKS = 20 * 60;
    private static final int REQUIRED_COLLECTION_TICKS = 20 * 35;
    private static final int IRRITATION_GRACE_TICKS = 20 * 2;
    private static final int JAW_GRACE_TICKS = 20;
    private static final int JAW_GREEN_TICKS = 36;
    private static final int JAW_FAILURE_TICKS = 60;
    private static final float ABORT_FAILURE_IRRITATION = 50;
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final float[][] ROUTE = {{54, 46}, {56, 68}, {62, 88}, {70, 104}, {80, 114},
            {88, 118}, {96, 114}, {106, 104}, {114, 88}, {120, 68}, {122, 46}};
    private static final float[][] TONGUE_TARGETS = {{62, 88}, {114, 88}, {72, 105}, {104, 105}};

    private static final class Session {
        final Cat cat;
        final InteractionHand hand;
        float x = 54, y = 46, previousX = 54, previousY = 46;
        float collected, irritation, effort;
        int ticks, nextTongue, tongueTicks, tongueTarget, nextJaw, jawTicks, jawGreenTicks, jawDangerTicks;
        boolean input, effortHeld, jawActive;

        Session(Cat cat, InteractionHand hand) {
            this.cat = cat;
            this.hand = hand;
            nextTongue = 105 + cat.getRandom().nextInt(55);
            nextJaw = 180 + cat.getRandom().nextInt(120);
        }
    }

    public static boolean start(ServerPlayer player, Cat cat, InteractionHand hand) {
        if (SESSIONS.containsKey(player.getUUID())) return false;
        long now = player.serverLevel().getGameTime();
        if (cat.getPersistentData().getLong(COOLDOWN) > now) {
            player.displayClientMessage(Component.translatable("minigame.nekogenix.saliva.cooldown"), true);
            return false;
        }
        boolean danger = !player.serverLevel().getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(8, 5, 8),
                monster -> monster.isAlive() && monster.isPreventingPlayerRest(player)).isEmpty();
        if (danger) {
            player.displayClientMessage(Component.translatable("minigame.nekogenix.saliva.monsters"), true);
            return false;
        }
        var session = new Session(cat, hand);
        SESSIONS.put(player.getUUID(), session);
        cat.getNavigation().stop();
        cat.setInSittingPose(true);
        PacketDistributor.sendToPlayer(player, new SalivaPackets.Start(cat.getId()));
        sendState(player, session);
        return true;
    }

    public static void input(net.minecraft.world.entity.player.Player entity, int x, int y, boolean effort) {
        if (!(entity instanceof ServerPlayer player)) return;
        var session = SESSIONS.get(player.getUUID());
        if (session == null) return;
        session.previousX = session.x;
        session.previousY = session.y;
        session.x = Mth.clamp(x, 0, 1000) * 176F / 1000F;
        session.y = Mth.clamp(y, 0, 1000) * 144F / 1000F;
        session.input = true;
        session.effortHeld = effort;
    }

    public static void abort(net.minecraft.world.entity.player.Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        var session = SESSIONS.get(serverPlayer.getUUID());
        if (session == null) return;
        boolean failed = valid(serverPlayer, session) && session.irritation >= ABORT_FAILURE_IRRITATION;
        end(serverPlayer, failed ? 2 : 0, failed);
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var session = SESSIONS.get(player.getUUID());
        if (session == null) return;
        if (!valid(player, session)) {
            end(player, 0, false);
            return;
        }
        session.ticks++;
        boolean jawBlocked = session.jawActive;
        if (updateEvent(session)) {
            end(player, 2, true);
            return;
        }
        jawBlocked |= session.jawActive;
        if (!jawBlocked) {
            if (session.input) score(session);
            else session.irritation += .08F;
        }
        session.input = false;
        session.irritation = session.ticks <= IRRITATION_GRACE_TICKS ? 0 : Mth.clamp(session.irritation, 0, 100);
        if (session.collected >= REQUIRED_COLLECTION_TICKS) {
            succeed(player, session);
            return;
        }
        if (session.irritation >= 100) {
            end(player, 2, true);
            return;
        }
        if ((session.ticks & 1) == 0) sendState(player, session);
    }

    private static boolean valid(ServerPlayer player, Session session) {
        return player.isAlive() && !player.isSpectator() && session.cat.isAlive()
                && session.cat.level() == player.level() && player.distanceToSqr(session.cat) <= 25
                && player.getItemInHand(session.hand).is(Content.COTTON_SWAB);
    }

    private static boolean updateEvent(Session session) {
        if (session.jawActive) return updateJaw(session);
        if (session.tongueTicks > 0) {
            if (--session.tongueTicks == 0) session.nextTongue = session.ticks + 115 + session.cat.getRandom().nextInt(65);
        } else if (session.ticks >= session.nextJaw) {
            session.jawActive = true;
            session.jawTicks = session.jawGreenTicks = session.jawDangerTicks = 0;
            session.effort = .08F;
        } else if (session.ticks >= session.nextTongue) {
            session.tongueTarget = session.cat.getRandom().nextInt(TONGUE_TARGETS.length);
            session.tongueTicks = 62;
        }
        session.effort = Math.max(0, session.effort - .025F);
        return false;
    }

    private static boolean updateJaw(Session session) {
        session.jawTicks++;
        boolean holding = session.input && session.effortHeld;
        session.effort = Mth.clamp(session.effort + (holding ? .01F : -.008F), 0, 1);
        if (session.jawTicks <= JAW_GRACE_TICKS) return false;
        if (session.effort >= .39F && session.effort <= .62F) {
            session.jawGreenTicks++;
            session.jawDangerTicks = Math.max(0, session.jawDangerTicks - 2);
        } else {
            session.jawGreenTicks = Math.max(0, session.jawGreenTicks - 1);
            if (session.effort < .20F || session.effort > .82F) session.jawDangerTicks++;
            else session.jawDangerTicks = Math.max(0, session.jawDangerTicks - 1);
        }
        if (session.jawGreenTicks >= JAW_GREEN_TICKS) {
            session.jawActive = false;
            session.effort = 0;
            session.nextJaw = session.ticks + 200 + session.cat.getRandom().nextInt(160);
            session.nextTongue = Math.max(session.nextTongue, session.ticks + 50);
        }
        return session.jawDangerTicks >= JAW_FAILURE_TICKS;
    }

    private static void score(Session session) {
        float movement = Mth.sqrt(square(session.x - session.previousX) + square(session.y - session.previousY));
        float routeDistance = routeDistance(session.x, session.y);
        boolean careful = movement >= .12F && movement <= 3.5F && routeDistance <= 9F;
        if (tongueActive(session)) {
            float[] target = TONGUE_TARGETS[session.tongueTarget];
            float progress = tongueProgress(session);
            if (SalivaTongueMotion.touches(session.x, session.y, target[0], target[1], progress)) {
                session.irritation += 2.2F;
                careful = false;
            }
        }
        if (careful) {
            session.collected += 1;
            session.irritation = Math.max(0, session.irritation - .15F);
        } else if (movement > 3.5F) session.irritation += 1.2F;
        else if (routeDistance > 13F) session.irritation += .42F;
    }

    private static float routeDistance(float x, float y) {
        float best = Float.MAX_VALUE;
        for (int i = 1; i < ROUTE.length; i++) {
            float ax = ROUTE[i - 1][0], ay = ROUTE[i - 1][1], bx = ROUTE[i][0], by = ROUTE[i][1];
            float dx = bx - ax, dy = by - ay;
            float t = Mth.clamp(((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy), 0, 1);
            best = Math.min(best, Mth.sqrt(square(x - (ax + dx * t)) + square(y - (ay + dy * t))));
        }
        return best;
    }

    private static boolean tongueWarning(Session session) { return session.tongueTicks > 32; }
    private static boolean tongueActive(Session session) { return session.tongueTicks > 0 && session.tongueTicks <= 32; }
    private static float tongueProgress(Session session) {
        if (!tongueActive(session)) return 0;
        float outward = (32 - session.tongueTicks) / 16F;
        return Mth.clamp(outward <= 1 ? outward : 2 - outward, 0, 1);
    }
    private static void sendState(ServerPlayer player, Session session) {
        int event = session.jawActive ? 3 : tongueWarning(session) ? 1 : tongueActive(session) ? 2 : 0;
        float[] target = TONGUE_TARGETS[session.tongueTarget];
        float progress = session.jawActive ? session.jawDangerTicks / (float)JAW_FAILURE_TICKS : tongueProgress(session);
        PacketDistributor.sendToPlayer(player, new SalivaPackets.State(
                session.collected / REQUIRED_COLLECTION_TICKS, session.irritation / 100F, session.effort,
                event, target[0] / 176F, target[1] / 144F, progress));
    }

    private static void succeed(ServerPlayer player, Session session) {
        player.getItemInHand(session.hand).consume(1, player);
        var sample = Content.SALIVA_SWAB.toStack();
        if (!player.addItem(sample)) player.drop(sample, false);
        player.level().playSound(null, session.cat.blockPosition(), SoundEvents.CAT_PURREOW, SoundSource.NEUTRAL, 1, 1.1F);
        end(player, 1, false);
    }

    private static void end(ServerPlayer player, int result, boolean hurt) {
        var session = SESSIONS.remove(player.getUUID());
        if (session == null) return;
        if (result != 0) {
            var data = session.cat.getPersistentData();
            int cooldown = result == 1 ? SUCCESS_COOLDOWN_TICKS : FAILURE_COOLDOWN_TICKS;
            long availableAt = session.cat.level().getGameTime() + cooldown;
            data.putLong(COOLDOWN, Math.max(data.getLong(COOLDOWN), availableAt));
        }
        session.cat.setInSittingPose(session.cat.isOrderedToSit());
        PacketDistributor.sendToPlayer(player, new SalivaPackets.End(result));
        if (hurt && player.isAlive()) {
            player.level().playSound(null, session.cat.blockPosition(), SoundEvents.CAT_HISS, SoundSource.NEUTRAL, 1, 1.1F);
            player.hurt(player.damageSources().mobAttack(session.cat), 4F);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void hurt(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && SESSIONS.containsKey(player.getUUID())) end(player, 0, false);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        SESSIONS.remove(event.getEntity().getUUID());
    }

    public static boolean active(ServerPlayer player) { return SESSIONS.containsKey(player.getUUID()); }
    private static float square(float value) { return value * value; }
    private SalivaCollection() {}
}
