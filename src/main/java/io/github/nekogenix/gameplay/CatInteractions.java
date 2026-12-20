package io.github.nekogenix.gameplay;

import io.github.nekogenix.Content;
import io.github.nekogenix.Nekogenix;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = Nekogenix.ID)
public final class CatInteractions {
    private static final String REACTION_UNTIL = "nekogenix_flee_until";
    private static final String FLEE_FROM = "nekogenix_flee_from";

    @SubscribeEvent
    public static void interact(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Cat cat) || !event.getItemStack().is(Content.COTTON_SWAB)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if (event.getLevel().isClientSide || !cat.isAlive() || !event.getEntity().isAlive()
                || event.getEntity().isSpectator() || !event.getEntity().canInteractWithEntity(cat, 0)) return;
        Player player = event.getEntity();
        if (cat.isOwnedBy(player)) {
            if (fleeTarget(cat) != null) return;
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                SalivaCollection.start(serverPlayer, cat, event.getHand());
            }
        } else if (cat.getPersistentData().getLong(REACTION_UNTIL) <= cat.level().getGameTime()) {
            var data = cat.getPersistentData();
            data.putLong(REACTION_UNTIL, cat.level().getGameTime() + 120);
            if (staysSeated(cat)) data.remove(FLEE_FROM);
            else data.putUUID(FLEE_FROM, player.getUUID());
            cat.doHurtTarget(player);
            cat.setTarget(null);
            cat.level().playSound(null, cat.blockPosition(), SoundEvents.CAT_HISS, SoundSource.NEUTRAL, 1F, 1.1F);
        }
    }

    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) return;
        if (event.getEntity() instanceof Creeper creeper) {
            creeper.goalSelector.addGoal(3, new AvoidEntityGoal<>(creeper, Player.class, 6F, 1.0, 1.2, TransformationHandler::isNeko));
        }
        if (event.getEntity() instanceof Cat cat) {
            adjustAvoidance(cat);
            cat.goalSelector.addGoal(4, new AvoidEntityGoal<Player>(cat, Player.class, 16F, 0.8, 1.33,
                    entity -> !TransformationHandler.isNeko(entity)) {
                @Override
                public boolean canUse() { return !cat.isTame() && super.canUse(); }

                @Override
                public boolean canContinueToUse() {
                    return !cat.isTame() && toAvoid != null && !TransformationHandler.isNeko(toAvoid) && super.canContinueToUse();
                }

                @Override
                public void stop() { cat.getNavigation().stop(); super.stop(); }
            });
            cat.goalSelector.addGoal(3, new NekoBreeding.CatPartnerGoal(cat));
            cat.goalSelector.addGoal(0, new AvoidEntityGoal<Player>(cat, Player.class, 16F, 1.8, 1.8,
                    entity -> entity.getUUID().equals(fleeTarget(cat))) {
                @Override
                public boolean canUse() {
                    return fleeTarget(cat) != null && super.canUse();
                }

                @Override
                public boolean canContinueToUse() {
                    return toAvoid != null && toAvoid.getUUID().equals(fleeTarget(cat)) && super.canContinueToUse();
                }

                @Override
                public void stop() {
                    cat.getNavigation().stop();
                    super.stop();
                }
            });
        }
    }

    private static void adjustAvoidance(Cat cat) {
        var vanilla = cat.goalSelector.getAvailableGoals().stream()
                .map(net.minecraft.world.entity.ai.goal.WrappedGoal::getGoal)
                .filter(goal -> goal.getClass().getName().equals("net.minecraft.world.entity.animal.Cat$CatAvoidEntityGoal"))
                .toList();
        vanilla.forEach(cat.goalSelector::removeGoal);
    }

    private static boolean staysSeated(Cat cat) {
        return cat.isTame() && (cat.isOrderedToSit() || cat.isInSittingPose());
    }

    @Nullable
    private static UUID fleeTarget(Cat cat) {
        var data = cat.getPersistentData();
        if (!data.hasUUID(FLEE_FROM)) return null;
        if (staysSeated(cat) || data.getLong(REACTION_UNTIL) <= cat.level().getGameTime()) {
            data.remove(FLEE_FROM);
            return null;
        }
        return data.getUUID(FLEE_FROM);
    }

    @SubscribeEvent
    public static void target(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof Creeper && event.getNewAboutToBeSetTarget() != null
                && TransformationHandler.isNeko(event.getNewAboutToBeSetTarget())) event.setNewAboutToBeSetTarget(null);
    }

    @SubscribeEvent
    public static void tick(EntityTickEvent.Pre event) {
        if (!event.getEntity().level().isClientSide && event.getEntity() instanceof Cat cat && cat.tickCount % 20 == 0) {
            adjustAvoidance(cat);
        }
        if (!event.getEntity().level().isClientSide && event.getEntity() instanceof Creeper creeper
                && creeper.getTarget() != null && TransformationHandler.isNeko(creeper.getTarget())) {
            creeper.setTarget(null);
        }
    }

    private CatInteractions() {}
}
