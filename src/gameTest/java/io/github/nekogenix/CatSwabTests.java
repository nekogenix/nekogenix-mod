package io.github.nekogenix;

import io.github.nekogenix.gameplay.NekoBreeding;
import io.github.nekogenix.gameplay.SalivaCollection;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Nekogenix.ID)
@PrefixGameTestTemplate(false)
public final class CatSwabTests {
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void seatedCatBitesAndHissesWithoutFleeing(GameTestHelper helper) {
        var owner = GameplayTests.player(helper);
        var stranger = GameplayTests.player(helper);
        var cat = pet(helper, owner, stranger, 220, 6);
        owner.interactOn(cat, InteractionHand.MAIN_HAND);
        stranger.setItemInHand(InteractionHand.MAIN_HAND, Content.COTTON_SWAB.toStack(2));
        helper.runAfterDelay(65, () -> {
            helper.assertTrue(cat.isOrderedToSit() && cat.isInSittingPose(), "The cat is sitting before the attempt");
            var position = cat.position();
            float before = stranger.getHealth();
            int[] hisses = {0};
            Consumer<PlayLevelSoundEvent.AtPosition> listener = event -> {
                if (event.getLevel() == cat.level() && event.getPosition().distanceToSqr(position) < 1
                        && event.getSound() != null && event.getSound().value() == SoundEvents.CAT_HISS) hisses[0]++;
            };
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, PlayLevelSoundEvent.AtPosition.class, listener);
            try {
                stranger.interactOn(cat, InteractionHand.MAIN_HAND);
                helper.assertTrue(stranger.getHealth() < before && hisses[0] == 1, "The stranger gets one bite and hiss");
                helper.assertTrue(cat.isInSittingPose() && cat.isOrderedToSit(), "The bite must not make the cat stand up");
                float after = stranger.getHealth();
                stranger.invulnerableTime = 0;
                stranger.interactOn(cat, InteractionHand.MAIN_HAND);
                helper.assertTrue(stranger.getHealth() == after && hisses[0] == 1, "Repeated attempts respect the cooldown");
                helper.assertTrue(stranger.getMainHandItem().getCount() == 2 && !SalivaCollection.active(stranger)
                        && stranger.getInventory().countItem(Content.SALIVA_SWAB.get()) == 0, "The stranger gets no sample");
            } finally {
                NeoForge.EVENT_BUS.unregister(listener);
            }
            helper.runAfterDelay(25, () -> {
                try {
                    helper.assertTrue(cat.isInSittingPose() && cat.isOrderedToSit() && cat.position().equals(position)
                            && cat.getNavigation().isDone(), "The cat stays put after its AI has had time to react");
                    owner.setItemInHand(InteractionHand.MAIN_HAND, Content.COTTON_SWAB.toStack());
                    owner.interactOn(cat, InteractionHand.MAIN_HAND);
                    helper.assertTrue(SalivaCollection.active(owner), "A stranger cannot block the owner's collection");
                    SalivaCollection.abort(owner);
                    helper.assertTrue(cat.isInSittingPose() && cat.isOrderedToSit(), "The original sit order survives collection");
                } finally {
                    remove(cat, owner, stranger);
                }
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty")
    public static void strangerCannotInterruptTemporaryCollectionPose(GameTestHelper helper) {
        var owner = GameplayTests.player(helper);
        var stranger = GameplayTests.player(helper);
        var cat = pet(helper, owner, stranger, 240, 2);
        try {
            owner.setItemInHand(InteractionHand.MAIN_HAND, Content.COTTON_SWAB.toStack());
            owner.interactOn(cat, InteractionHand.MAIN_HAND);
            helper.assertTrue(cat.isInSittingPose() && !cat.isOrderedToSit(), "Only collection is keeping the cat seated");
            stranger.setItemInHand(InteractionHand.OFF_HAND, Content.COTTON_SWAB.toStack());
            stranger.interactOn(cat, InteractionHand.OFF_HAND);
            helper.assertTrue(cat.isInSittingPose() && SalivaCollection.active(owner) && !SalivaCollection.active(stranger),
                    "An offhand swab cannot displace the owner's session or unseat the cat");
            SalivaCollection.abort(owner);
            helper.assertFalse(cat.isOrderedToSit() || cat.isInSittingPose(), "Aborting restores a standing pet");
            owner.interactOn(cat, InteractionHand.MAIN_HAND);
            helper.assertTrue(SalivaCollection.active(owner), "The temporary pose must not leave a pending escape");
        } finally {
            remove(cat, owner, stranger);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void sitOrderStopsAnActiveEscape(GameTestHelper helper) {
        var owner = GameplayTests.player(helper);
        var stranger = GameplayTests.player(helper);
        var cat = pet(helper, owner, stranger, 250, 16);
        stranger.setItemInHand(InteractionHand.MAIN_HAND, Content.COTTON_SWAB.toStack());
        stranger.interactOn(cat, InteractionHand.MAIN_HAND);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(cat.goalSelector.getAvailableGoals().stream()
                        .anyMatch(goal -> goal.getGoal() instanceof AvoidEntityGoal<?> && goal.isRunning()),
                "A standing pet flees from a stranger")).thenExecute(() -> owner.interactOn(cat, InteractionHand.MAIN_HAND))
                .thenExecuteAfter(12, () -> {
                    helper.assertTrue(cat.isOrderedToSit() && cat.isInSittingPose() && cat.getNavigation().isDone(),
                            "An active escape yields to the owner's sit command");
                    owner.interactOn(cat, InteractionHand.MAIN_HAND);
                }).thenExecuteAfter(8, () -> {
                    try {
                        helper.assertFalse(cat.isOrderedToSit() || cat.isInSittingPose(), "The owner can release the pet");
                        owner.teleportTo(cat.getX() - 1.5, cat.getY(), cat.getZ());
                        owner.setItemInHand(InteractionHand.MAIN_HAND, Content.COTTON_SWAB.toStack());
                        owner.interactOn(cat, InteractionHand.MAIN_HAND);
                        helper.assertTrue(SalivaCollection.active(owner), "Standing up does not restart the escape");
                    } finally {
                        remove(cat, owner, stranger);
                    }
                }).thenSucceed();
    }

    @GameTest(template = "empty")
    public static void collectionPausesCourtshipMovement(GameTestHelper helper) {
        var owner = GameplayTests.player(helper);
        var partner = GameplayTests.player(helper);
        var cat = pet(helper, owner, partner, 270, 6);
        try {
            partner.teleportTo(cat.getX() + 5, cat.getY(), cat.getZ());
            CatTransformationTests.cat(partner);
            NekoBreeding.feed(partner, owner.getUUID());
            cat.setInLove(owner);
            cat.setOnGround(true);
            var goal = new NekoBreeding.CatPartnerGoal(cat);
            helper.assertTrue(goal.canUse(), "A standing pet can approach its partner");
            goal.start();
            goal.tick();
            helper.assertFalse(cat.getNavigation().isDone(), "The pet starts walking");
            owner.setItemInHand(InteractionHand.MAIN_HAND, Content.COTTON_SWAB.toStack());
            owner.interactOn(cat, InteractionHand.MAIN_HAND);
            helper.assertTrue(SalivaCollection.active(owner), "The owner starts collecting");
            goal.tick();
            helper.assertTrue(cat.getNavigation().isDone() && !goal.canContinueToUse(),
                    "Courtship cannot move the seated cat between AI checks");
            goal.stop();
            helper.assertFalse(goal.canUse(), "The cat stays seated while the owner collects");
            SalivaCollection.abort(owner);
            helper.assertTrue(goal.canUse(), "Courtship can resume when the pet stands up");
        } finally {
            remove(cat, owner, partner);
        }
        helper.succeed();
    }

    private static Cat pet(GameTestHelper helper, ServerPlayer owner, ServerPlayer stranger, int y, int radius) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(2, 2, 2)).atY(y);
        for (var pos : BlockPos.betweenClosed(center.offset(-radius, -1, -radius), center.offset(radius, -1, radius))) {
            level.setBlockAndUpdate(pos, Blocks.GRASS_BLOCK.defaultBlockState());
        }
        var cat = EntityType.CAT.create(level);
        cat.moveTo(center.getX() + .5, y, center.getZ() + .5);
        owner.teleportTo(cat.getX() - 1.5, y, cat.getZ());
        stranger.teleportTo(cat.getX() + 1.5, y, cat.getZ());
        cat.tame(owner);
        level.addFreshEntity(cat);
        return cat;
    }

    private static void remove(Cat cat, ServerPlayer owner, ServerPlayer stranger) {
        SalivaCollection.abort(owner);
        cat.discard();
        GameplayTests.remove(owner);
        GameplayTests.remove(stranger);
    }
}
