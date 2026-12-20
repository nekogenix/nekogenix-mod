package io.github.nekogenix;

import io.github.nekogenix.gameplay.FelineJump;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Nekogenix.ID)
@PrefixGameTestTemplate(false)
public final class FelineImpactTests {
    @GameTest(template = "empty")
    public static void onlyTheDescentAfterAnAirJumpBoostsCriticalHits(GameTestHelper helper) {
        var player = fighter(helper);
        try {
            for (boolean cat : new boolean[] {false, true}) {
                if (cat) CatTransformationTests.cat(player);
                player.setOnGround(true);
                FelineJump.tick(new PlayerTickEvent.Post(player));
                player.jumpFromGround();
                player.setOnGround(false);
                player.fallDistance = .5F;
                float ordinary = strike(helper, player);
                helper.assertTrue(Math.abs(ordinary - 7.5F) < .001F, "The first jump keeps the normal critical multiplier");
                helper.assertTrue(FelineJump.jump(player), "The agility jump succeeds");
                helper.assertTrue(strike(helper, player) == 5, "The ascent gives no bonus");
                player.doCheckFallDamage(0, -.5, 0, false);
                helper.assertTrue(Math.abs(strike(helper, player) - ordinary * 1.2F) < .001F,
                        "An air jump adds twenty percent to the ordinary critical hit in both forms");
                player.setOnGround(true);
                FelineJump.tick(new PlayerTickEvent.Post(player));
                player.setOnGround(false);
                player.fallDistance = 1;
                helper.assertTrue(strike(helper, player) == ordinary, "Walking off a ledge after landing gives no bonus");
            }
        } finally {
            GameplayTests.remove(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void knockbackSpreadsFromTheVictimWithoutSplashDamage(GameTestHelper helper) {
        var player = fighter(helper);
        try {
            var target = helper.spawnWithNoFreeWill(EntityType.SKELETON, 3, 3, 3);
            var left = helper.spawnWithNoFreeWill(EntityType.SKELETON, 2, 3, 3);
            var right = helper.spawnWithNoFreeWill(EntityType.SKELETON, 5, 3, 3);
            var behind = helper.spawnWithNoFreeWill(EntityType.SKELETON, 3, 3, 5);
            var outside = helper.spawnWithNoFreeWill(EntityType.SKELETON, 7, 3, 3);
            var resistant = helper.spawnWithNoFreeWill(EntityType.SKELETON, 4, 3, 4);
            resistant.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            descend(helper, player);
            var momentum = player.getDeltaMovement();
            player.attack(target);
            helper.assertTrue(left.getDeltaMovement().x < 0 && right.getDeltaMovement().x > 0
                    && behind.getDeltaMovement().z > 0, "Surrounding enemies move away from the target on all sides");
            helper.assertTrue(-left.getDeltaMovement().x > right.getDeltaMovement().x,
                    "The knockback weakens with distance from the hit");
            helper.assertTrue(still(resistant) && still(outside), "Resistance and the three-block limit are respected");
            helper.assertTrue(left.getHealth() == left.getMaxHealth() && right.getHealth() == right.getMaxHealth()
                    && behind.getHealth() == behind.getMaxHealth(), "Only the victim takes damage");
            helper.assertTrue(player.getDeltaMovement().equals(momentum), "The wave does not launch the attacker");
        } finally {
            GameplayTests.remove(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void failedHitsDoNotScatterEnemiesOrLeaveAChargedStrike(GameTestHelper helper) {
        var player = fighter(helper);
        try {
            var target = helper.spawnWithNoFreeWill(EntityType.SKELETON, 3, 3, 3);
            var other = helper.spawnWithNoFreeWill(EntityType.SKELETON, 4, 3, 3);
            descend(helper, player);
            target.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(20);
            target.setAbsorptionAmount(20);
            player.attack(target);
            helper.assertTrue(target.getAbsorptionAmount() < 20 && target.getHealth() == target.getMaxHealth() && still(other),
                    "A fully absorbed hit has no impact wave");
            player.attack(target);
            target.invulnerableTime = 0;
            target.setAbsorptionAmount(0);
            target.hurt(player.damageSources().playerAttack(player), 1);
            helper.assertTrue(still(other), "A rejected attack cannot trigger a scripted damage wave in the same tick");
            target.invulnerableTime = 0;
            player.setSprinting(true);
            float health = target.getHealth();
            player.attack(target);
            helper.assertTrue(health - target.getHealth() == 5 && !still(other),
                    "A falling sprint hit pushes enemies without forcing a critical hit");
        } finally {
            GameplayTests.remove(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void impactRespectsWallsPetsBystandersAndPvp(GameTestHelper helper) {
        var player = fighter(helper);
        var other = GameplayTests.player(helper);
        try {
            var target = helper.spawnWithNoFreeWill(EntityType.SKELETON, 3, 3, 3);
            var blocked = helper.spawnWithNoFreeWill(EntityType.SKELETON, 5, 3, 3);
            helper.setBlock(4, 4, 3, Blocks.STONE);
            var villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, 2, 3, 3);
            var pet = helper.spawnWithNoFreeWill(EntityType.WOLF, 2, 3, 4);
            pet.tame(player);
            pet.setTarget(player);
            other.setPos(target.position().add(0, 0, 1));
            other.hurtMarked = false;
            descend(helper, player);
            player.attack(target);
            helper.assertTrue(still(blocked) && still(villager) && still(pet), "Walls, bystanders and pets are protected");
            boolean pvp = other.canHarmPlayer(player);
            helper.assertTrue(other.hurtMarked == pvp && (other.getDeltaMovement().z > 0) == pvp,
                    "Player motion sync follows server PvP permissions");
        } finally {
            GameplayTests.remove(other);
            GameplayTests.remove(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aMaceSmashKeepsItsOwnKnockback(GameTestHelper helper) {
        var player = fighter(helper);
        try {
            var target = helper.spawnWithNoFreeWill(EntityType.SKELETON, 3, 3, 3);
            var nearby = helper.spawnWithNoFreeWill(EntityType.SKELETON, 4, 3, 3);
            player.setItemInHand(InteractionHand.MAIN_HAND, Items.MACE.getDefaultInstance());
            descend(helper, player);
            player.fallDistance = 2;
            player.attack(target);
            helper.assertTrue(Math.abs(nearby.getDeltaMovement().x - 1.75) < .001,
                    "A mace slam has exactly its own vanilla radial impulse");
        } finally {
            GameplayTests.remove(player);
        }
        helper.succeed();
    }

    private static ServerPlayer fighter(GameTestHelper helper) {
        var player = GameplayTests.player(helper);
        TransformationTests.setState(player, 4);
        player.setPos(helper.absolutePos(new BlockPos(3, 3, 1)).getBottomCenter());
        player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(5);
        player.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(100);
        return player;
    }

    private static void descend(GameTestHelper helper, ServerPlayer player) {
        player.setOnGround(true);
        player.jumpFromGround();
        player.setOnGround(false);
        helper.assertTrue(FelineJump.jump(player), "The server accepts the double jump");
        player.doCheckFallDamage(0, -.2, 0, false);
        player.setKnownMovement(new Vec3(0, -.2, 0));
    }

    private static boolean still(LivingEntity entity) {
        return entity.getDeltaMovement().horizontalDistanceSqr() == 0;
    }

    private static float strike(GameTestHelper helper, ServerPlayer player) {
        var target = helper.spawnWithNoFreeWill(EntityType.SKELETON, 3, 3, 3);
        float before = target.getHealth();
        player.attack(target);
        target.discard();
        return before - target.getHealth();
    }
}
