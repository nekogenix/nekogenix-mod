package io.github.nekogenix;

import com.mojang.logging.LogUtils;
import io.github.nekogenix.network.InjectionInput;
import io.github.nekogenix.network.AirJumpInput;
import io.github.nekogenix.config.ClientConfig;
import io.github.nekogenix.config.ModFiles;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.Logger;

@Mod(Nekogenix.ID)
public final class Nekogenix {
    public static final String ID = "nekogenix";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Nekogenix(IEventBus bus, ModContainer container) {
        Content.register(bus);
        io.github.nekogenix.gameplay.FelineAdvancements.register(bus);
        io.github.nekogenix.recipe.ProcessingRecipes.register(bus);
        VoiceSounds.register(bus);
        InjectionSounds.register(bus);
        ModFiles.prepare();
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC, ModFiles.CLIENT_CONFIG);
        bus.addListener(Nekogenix::network);
        bus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) -> {
            event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                    Content.CENTRIFUGE_ENTITY.get(), (machine, side) ->
                            new net.neoforged.neoforge.items.wrapper.SidedInvWrapper(machine,
                                    side == null ? net.minecraft.core.Direction.DOWN : side));
            event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                    Content.PNEUMATIC_ENTITY.get(), (stand, side) ->
                            new net.neoforged.neoforge.items.wrapper.SidedInvWrapper(stand,
                                    side == null ? net.minecraft.core.Direction.DOWN : side));
        });
    }

    private static void network(RegisterPayloadHandlersEvent event) {
        io.github.nekogenix.skin.SkinPackets.register(event);
        io.github.nekogenix.network.SalivaPackets.register(event);
        event.registrar("1").playToServer(io.github.nekogenix.network.FelineVisionInput.TYPE,
                io.github.nekogenix.network.FelineVisionInput.STREAM_CODEC,
                (payload, context) -> io.github.nekogenix.gameplay.FelineVisionControl.receive(context.player(), payload.automatic(), payload.enabled()));
        event.registrar("2").playToServer(io.github.nekogenix.network.CameraViewInput.TYPE,
                io.github.nekogenix.network.CameraViewInput.STREAM_CODEC,
                (payload, context) -> io.github.nekogenix.gameplay.CameraProjectiles.receive(context.player(), payload.height(), payload.preference()));
        event.registrar("1").playToServer(AirJumpInput.TYPE, AirJumpInput.STREAM_CODEC,
                (payload, context) -> io.github.nekogenix.gameplay.FelineJump.jump(context.player()));
        event.registrar("1").playToServer(io.github.nekogenix.network.PassageInput.TYPE, io.github.nekogenix.network.PassageInput.STREAM_CODEC,
                (payload, context) -> {
                    if (payload.entering()) io.github.nekogenix.gameplay.CameraPosture.enterPassage(context.player());
                    else io.github.nekogenix.gameplay.CameraPosture.preparePassageJump(context.player(),
                            new net.minecraft.world.phys.Vec3(payload.x(), 0, payload.z()));
                });
        event.registrar("2").playToServer(InjectionInput.TYPE, InjectionInput.STREAM_CODEC,
                (payload, context) -> {
                    if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) {
                        io.github.nekogenix.gameplay.InjectionHandler.input(player, payload.held(), payload.offHeld());
                    }
                });
    }
}
