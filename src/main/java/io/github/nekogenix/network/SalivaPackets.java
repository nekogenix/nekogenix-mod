package io.github.nekogenix.network;

import io.github.nekogenix.Content;
import io.github.nekogenix.client.SalivaCollectionScreen;
import io.github.nekogenix.gameplay.SalivaCollection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class SalivaPackets {
    public record Start(int catId) implements CustomPacketPayload {
        public static final Type<Start> TYPE = new Type<>(Content.id("saliva_start"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Start> CODEC = StreamCodec.of(
                (buffer, packet) -> buffer.writeVarInt(packet.catId), buffer -> new Start(buffer.readVarInt()));
        @Override public Type<Start> type() { return TYPE; }
    }

    public record State(float saliva, float irritation, float effort, int event, float tongueX,
                        float tongueY, float eventProgress) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(Content.id("saliva_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.of((buffer, packet) -> {
            buffer.writeFloat(packet.saliva); buffer.writeFloat(packet.irritation); buffer.writeFloat(packet.effort);
            buffer.writeByte(packet.event); buffer.writeFloat(packet.tongueX); buffer.writeFloat(packet.tongueY);
            buffer.writeFloat(packet.eventProgress);
        }, buffer -> new State(buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readByte(),
                buffer.readFloat(), buffer.readFloat(), buffer.readFloat()));
        @Override public Type<State> type() { return TYPE; }
    }

    public record End(int result) implements CustomPacketPayload {
        public static final Type<End> TYPE = new Type<>(Content.id("saliva_end"));
        public static final StreamCodec<RegistryFriendlyByteBuf, End> CODEC = StreamCodec.of(
                (buffer, packet) -> buffer.writeByte(packet.result), buffer -> new End(buffer.readByte()));
        @Override public Type<End> type() { return TYPE; }
    }

    public record Input(int x, int y, boolean effort) implements CustomPacketPayload {
        public static final Type<Input> TYPE = new Type<>(Content.id("saliva_input"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Input> CODEC = StreamCodec.of((buffer, packet) -> {
            buffer.writeShort(packet.x); buffer.writeShort(packet.y); buffer.writeBoolean(packet.effort);
        }, buffer -> new Input(buffer.readUnsignedShort(), buffer.readUnsignedShort(), buffer.readBoolean()));
        @Override public Type<Input> type() { return TYPE; }
    }

    public record Abort() implements CustomPacketPayload {
        public static final Type<Abort> TYPE = new Type<>(Content.id("saliva_abort"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Abort> CODEC = StreamCodec.unit(new Abort());
        @Override public Type<Abort> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("saliva_minigame_1").optional();
        registrar.playToClient(Start.TYPE, Start.CODEC, (packet, context) -> SalivaCollectionScreen.start(packet.catId));
        registrar.playToClient(State.TYPE, State.CODEC, (packet, context) -> SalivaCollectionScreen.update(packet));
        registrar.playToClient(End.TYPE, End.CODEC, (packet, context) -> SalivaCollectionScreen.finish(packet.result));
        registrar.playToServer(Input.TYPE, Input.CODEC, (packet, context) ->
                SalivaCollection.input(context.player(), packet.x, packet.y, packet.effort));
        registrar.playToServer(Abort.TYPE, Abort.CODEC, (packet, context) -> SalivaCollection.abort(context.player()));
    }

    private SalivaPackets() {}
}
