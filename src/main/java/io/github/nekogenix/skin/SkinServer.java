package io.github.nekogenix.skin;

import io.github.nekogenix.Nekogenix;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = Nekogenix.ID)
public final class SkinServer {
    private static State state;
    private static final class Session {
        final ServerGamePacketListenerImpl connection;
        long nextApply, requestWindow;
        int requests;
        CatSkin skin = CatSkin.DEFAULT;

        Session(ServerPlayer player) { connection = player.connection; }
    }

    private static final class State {
        final MinecraftServer server;
        final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(64), runnable -> {
            var thread = new Thread(runnable, "Cat skin storage"); thread.setDaemon(true); return thread;
        });
        final Map<UUID, Session> sessions = new HashMap<>();
        SkinStore store;
        long nextClean;
        State(MinecraftServer server) { this.server = server; }
        Session session(ServerPlayer player) {
            var session = sessions.get(player.getUUID());
            return session != null && session.connection == player.connection ? session : null;
        }
        ServerPlayer owner(UUID id, Session session) {
            if (state != this || sessions.get(id) != session) return null;
            var player = server.getPlayerList().getPlayer(id);
            return player != null && player.connection == session.connection && !player.hasDisconnected() ? player : null;
        }
        boolean work(Runnable task) {
            try { worker.execute(task); return true; }
            catch (java.util.concurrent.RejectedExecutionException ignored) { return false; }
        }
    }

    @SubscribeEvent public static void start(ServerStartedEvent event) {
        var current = new State(event.getServer()); state = current;
        current.work(() -> {
            try {
                current.store = new SkinStore(current.server.getWorldPath(LevelResource.ROOT).resolve("data/nekogenix/cat_skins"));
                current.store.clean(System.currentTimeMillis());
            } catch (IOException e) { Nekogenix.LOGGER.warn("Cat skin storage unavailable: {}", e.getClass().getSimpleName()); }
        });
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent event) {
        var current = state;
        if (current == null || current.server != event.getServer()) return;
        state = null; current.worker.shutdown();
        try { if (!current.worker.awaitTermination(3, TimeUnit.SECONDS)) current.worker.shutdownNow(); }
        catch (InterruptedException e) { current.worker.shutdownNow(); Thread.currentThread().interrupt(); }
        current.sessions.clear();
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        var current = state;
        if (!(event.getEntity() instanceof ServerPlayer player) || current == null || current.server != player.server
                || !SkinPackets.supported(player.connection)) return;
        UUID id = player.getUUID();
        var session = new Session(player);
        current.sessions.put(id, session);
        if (!current.work(() -> {
            if (current.store == null) return;
            try {
                current.store.seen(id, System.currentTimeMillis());
                var saved = current.store.get(id);
                if (saved.variant().equals("default")) return;
                current.server.execute(() -> {
                    var owner = current.owner(id, session);
                    if (owner == null) return;
                    session.skin = saved;
                    broadcast(current, owner, session);
                });
            } catch (IOException e) { Nekogenix.LOGGER.warn("Could not load cat skin for {}", id); }
        })) Nekogenix.LOGGER.warn("Cat skin storage busy while loading {}", id);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (state != null && event.getEntity() instanceof ServerPlayer player && state.session(player) != null)
            state.sessions.remove(player.getUUID());
    }
    @SubscribeEvent public static void clean(ServerTickEvent.Post event) {
        var current = state;
        if (current == null || System.currentTimeMillis() < current.nextClean) return;
        current.nextClean = System.currentTimeMillis() + TimeUnit.HOURS.toMillis(24);
        var active = List.copyOf(current.sessions.keySet());
        current.work(() -> {
            if (current.store == null) return;
            try {
                long now = System.currentTimeMillis();
                current.store.seen(active, now);
                current.store.clean(now);
            } catch (IOException e) { Nekogenix.LOGGER.warn("Cat skin cleanup could not complete"); }
        });
    }

    public static void apply(Player entity, CatSkin skin) {
        var current = state;
        if (!(entity instanceof ServerPlayer player) || current == null) return;
        var session = current.session(player);
        if (session == null) return;
        long now = System.currentTimeMillis();
        if (now < session.nextApply) {
            PacketDistributor.sendToPlayer(player, SkinPackets.Result.WAIT);
            return;
        }
        session.nextApply = now + 2000;
        UUID id = player.getUUID();
        if (!current.work(() -> {
            try {
                if (current.store == null) throw new IOException("storage_unavailable");
                CatSkin valid = skin.validated();
                current.store.put(id, valid, System.currentTimeMillis());
                current.server.execute(() -> {
                    var owner = current.owner(id, session);
                    if (owner == null) return;
                    session.skin = valid;
                    broadcast(current, owner, session);
                    PacketDistributor.sendToPlayer(owner, SkinPackets.Result.APPLIED);
                });
            } catch (IOException e) {
                current.server.execute(() -> {
                    var owner = current.owner(id, session);
                    if (owner != null) PacketDistributor.sendToPlayer(owner, SkinPackets.Result.UPLOAD_FAILED);
                });
            }
        })) PacketDistributor.sendToPlayer(player, SkinPackets.Result.UPLOAD_FAILED);
    }

    public static void request(Player entity, UUID target, boolean texture) {
        if (!(entity instanceof ServerPlayer player) || state == null) return;
        var session = state.session(player);
        if (session == null) return;
        long now = System.currentTimeMillis();
        if (now - session.requestWindow >= 1000) { session.requests = 0; session.requestWindow = now; }
        if (++session.requests > 16) return;
        var owner = state.server.getPlayerList().getPlayer(target);
        if (owner == null) return;
        var skin = state.session(owner);
        if (skin != null && owner.serverLevel() == player.serverLevel()
                && owner.distanceToSqr(player) < 192 * 192) {
            if (texture) PacketDistributor.sendToPlayer(player, new SkinPackets.Update(target, skin.skin));
            else PacketDistributor.sendToPlayer(player, offer(target, skin.skin));
        }
    }

    private static void broadcast(State current, ServerPlayer owner, Session skin) {
        for (var player : current.server.getPlayerList().getPlayers()) {
            if (player != owner && current.session(player) != null && player.serverLevel() == owner.serverLevel()
                    && player.distanceToSqr(owner) < 192 * 192)
                PacketDistributor.sendToPlayer(player, offer(owner.getUUID(), skin.skin));
        }
    }
    private static SkinPackets.Offer offer(UUID player, CatSkin skin) { return new SkinPackets.Offer(player, skin.variant(), skin.hash()); }
    private SkinServer() {}
}
