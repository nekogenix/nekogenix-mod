package io.github.nekogenix.skin;

import io.github.nekogenix.Content;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.common.extensions.ICommonPacketListener;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class SkinPackets {
    public enum Result implements CustomPacketPayload {
        APPLIED, WAIT, UPLOAD_FAILED;

        public static final Type<Result> TYPE = new Type<>(Content.id("skin_result"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Result> CODEC = StreamCodec.of(
                (buffer, result) -> buffer.writeEnum(result), buffer -> buffer.readEnum(Result.class));
        @Override public Type<Result> type() { return TYPE; }
    }
    public record Apply(CatSkin skin) implements CustomPacketPayload {
        public static final Type<Apply> TYPE = new Type<>(Content.id("skin_apply"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Apply> CODEC = StreamCodec.of((b, p) -> write(b, p.skin), b -> new Apply(read(b)));
        @Override public Type<Apply> type() { return TYPE; }
    }
    public record Request(UUID player, boolean texture) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(Content.id("skin_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of((b, p) -> { b.writeUUID(p.player); b.writeBoolean(p.texture); }, b -> new Request(b.readUUID(), b.readBoolean()));
        @Override public Type<Request> type() { return TYPE; }
    }
    public record Offer(UUID player, String variant, String hash) implements CustomPacketPayload {
        public static final Type<Offer> TYPE = new Type<>(Content.id("skin_offer"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Offer> CODEC = StreamCodec.of((b, p) -> {
            b.writeUUID(p.player); b.writeUtf(p.variant, 24); b.writeUtf(p.hash, 64);
        }, b -> new Offer(b.readUUID(), b.readUtf(24), b.readUtf(64)));
        @Override public Type<Offer> type() { return TYPE; }
    }
    public record Update(UUID player, CatSkin skin) implements CustomPacketPayload {
        public static final Type<Update> TYPE = new Type<>(Content.id("skin_update"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Update> CODEC = StreamCodec.of((b, p) -> { b.writeUUID(p.player); write(b, p.skin); }, b -> new Update(b.readUUID(), read(b)));
        @Override public Type<Update> type() { return TYPE; }
    }
    private static void write(RegistryFriendlyByteBuf buffer, CatSkin skin) { buffer.writeUtf(skin.variant(), 24); buffer.writeByteArray(skin.png()); }
    private static CatSkin read(RegistryFriendlyByteBuf buffer) { return new CatSkin(buffer.readUtf(24), buffer.readByteArray(CatSkin.MAX_BYTES)); }

    public static boolean supported(ICommonPacketListener connection) {
        return connection.hasChannel(Result.TYPE) && connection.hasChannel(Apply.TYPE)
                && connection.hasChannel(Request.TYPE) && connection.hasChannel(Offer.TYPE) && connection.hasChannel(Update.TYPE);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("cat_skins_1").optional();
        registrar.playToServer(Apply.TYPE, Apply.CODEC, (p, c) -> SkinServer.apply(c.player(), p.skin));
        registrar.playToServer(Request.TYPE, Request.CODEC, (p, c) -> SkinServer.request(c.player(), p.player, p.texture));
        registrar.playToClient(Offer.TYPE, Offer.CODEC, (p, c) -> io.github.nekogenix.client.skin.CatSkins.offer(p.player, p.variant, p.hash));
        registrar.playToClient(Result.TYPE, Result.CODEC, (p, c) -> io.github.nekogenix.client.skin.CatSkins.result(p));
        registrar.playToClient(Update.TYPE, Update.CODEC, (p, c) -> io.github.nekogenix.client.skin.CatSkins.receive(p.player, p.skin));
    }
    private SkinPackets() {}
}
