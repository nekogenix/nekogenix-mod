package io.github.nekogenix;

import io.github.nekogenix.gameplay.CameraProjectiles;
import io.github.nekogenix.gameplay.VillagerGifts;
import io.github.nekogenix.state.NekoState;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Nekogenix.ID)
@PrefixGameTestTemplate(false)
public final class VillagerGiftsTests {
    @GameTest(template = "empty")
    public static void villagersRememberEachTradersOwnContribution(GameTestHelper helper) {
        var first = GameplayTests.player(helper);
        var second = GameplayTests.player(helper);
        var farmer = farmer(first);
        try {
            trade(farmer, first, 10);
            trade(farmer, second, 240);
            var saved = farmer.saveWithoutId(new CompoundTag());
            farmer.discard();
            farmer = EntityType.VILLAGER.create(helper.getLevel());
            farmer.load(saved);
            helper.getLevel().addFreshEntity(farmer);
            CatTransformationTests.cat(first);
            CatTransformationTests.cat(second);
            hungry(first);
            hungry(second);
            roll(farmer, 0);
            tick(first, 120);
            roll(farmer, 0);
            tick(second, 120);
            helper.assertTrue(food(first) == 2 && food(second) == 6,
                    "After reload the first trader gets bread and the second gets salmon");
            trade(farmer, second, 10);
            tick(first, 160);
            tick(second, 160);
            helper.assertTrue(food(first) == 2 && food(second) == 14,
                    "Trading with an existing master can earn the last ten XP for just one cat");
            farmer.discard();
            farmer = farmer(second);
            roll(farmer, 5);
            tick(second, 240);
            helper.assertTrue(food(second) == 14, "Another master does not inherit the previous villager's trust");
        } finally {
            farmer.discard();
            GameplayTests.remove(first);
            GameplayTests.remove(second);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void curingPreservesContributionAndTheCurrentJobLimitsMeals(GameTestHelper helper) {
        var player = GameplayTests.player(helper);
        var farmer = farmer(player);
        try {
            CatTransformationTests.cat(player);
            hungry(player);
            farmer.setVillagerData(farmer.getVillagerData().setLevel(4));
            trade(farmer, player, 250);
            tick(player, 40);
            helper.assertTrue(food(player) == 0, "A pending promotion cannot unlock master meals early");
            farmer.setVillagerData(farmer.getVillagerData().setLevel(5));
            var zombie = farmer.convertTo(EntityType.ZOMBIE_VILLAGER, false);
            zombie.setVillagerData(farmer.getVillagerData());
            EventHooks.onLivingConvert(farmer, zombie);
            farmer = zombie.convertTo(EntityType.VILLAGER, false);
            farmer.setVillagerData(zombie.getVillagerData());
            EventHooks.onLivingConvert(zombie, farmer);
            tick(player, 80);
            helper.assertTrue(food(player) == 8, "The cured master remembers the same cat");
        } finally {
            farmer.discard();
            GameplayTests.remove(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void personalTradeTiersImproveChanceNutritionAndSaturation(GameTestHelper helper) {
        var player = GameplayTests.player(helper);
        var farmer = farmer(player);
        try {
            CatTransformationTests.cat(player);
            int[] earned = {0, 10, 60, 80, 100};
            int[] chances = {5, 15, 35, 65, 100};
            int[] nutrition = {1, 2, 5, 6, 8};
            float[] saturation = {.1F, 3F, 6F, 9.6F, 12.8F};
            for (int i = 0; i < earned.length; i++) {
                trade(farmer, player, earned[i]);
                player.getFoodData().setFoodLevel(10);
                player.getFoodData().setSaturation(0);
                if (chances[i] < 100) {
                    roll(farmer, chances[i]);
                    tick(player, i * 240 + 120);
                    helper.assertTrue(food(player) == 10, "The first losing roll must fail at tier " + (i + 1));
                }
                roll(farmer, chances[i] - 1);
                tick(player, i * 240 + 240);
                helper.assertTrue(food(player) == 10 + nutrition[i] && Math.abs(player.getFoodData().getSaturationLevel()
                        - saturation[i]) < .001F, "The cat diet applies at tier " + (i + 1));
            }
            helper.assertFalse(player.getData(Content.BREEDING).inLove(), "Villager meals never start breeding");
        } finally {
            farmer.discard();
            GameplayTests.remove(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aCrowdOffersOneMealAndTheMasterStopsAtFullHunger(GameTestHelper helper) {
        var player = GameplayTests.player(helper);
        var novice = farmer(player);
        var master = farmer(player);
        try {
            novice.moveTo(player.getX() + 1, player.getY(), player.getZ());
            trade(master, player, 250);
            CatTransformationTests.cat(player);
            CameraProjectiles.receive(player, .43F, 0);
            hungry(player);
            roll(novice, 0);
            tick(player, 120);
            helper.assertTrue(food(player) == 8, "Only the best visible trader feeds the quadruped cat");
            tick(player, 159);
            helper.assertTrue(food(player) == 8, "One meal per interval");
            CameraProjectiles.receive(player, 1.62F, 100);
            tick(player, 160);
            helper.assertTrue(food(player) == 16, "The upright cat keeps the same relationship");
            tick(player, 200);
            helper.assertTrue(food(player) == 20, "The master finishes feeding the cat");
            player.getFoodData().setSaturation(0);
            tick(player, 240);
            helper.assertTrue(player.getFoodData().getSaturationLevel() == 0, "No extra meal for a full cat");
        } finally {
            novice.discard();
            master.discard();
            GameplayTests.remove(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void giftsRequireTheRightFormJobAndLineOfSight(GameTestHelper helper) {
        var player = GameplayTests.player(helper);
        var villager = farmer(player);
        try {
            trade(villager, player, 250);
            hungry(player);
            tick(player, 120);
            player.getData(Content.NEKO).setPhase(NekoState.Phase.NEKO);
            tick(player, 240);
            CatTransformationTests.cat(player);
            for (var job : new VillagerProfession[] {VillagerProfession.NONE, VillagerProfession.NITWIT}) {
                villager.setVillagerData(villager.getVillagerData().setProfession(job));
                tick(player, player.tickCount + 120);
            }
            villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.FARMER));
            villager.setBaby(true);
            tick(player, 600);
            villager.setBaby(false);
            var wall = player.blockPosition().east();
            helper.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            helper.getLevel().setBlockAndUpdate(wall.above(), Blocks.STONE.defaultBlockState());
            tick(player, 720);
            helper.getLevel().removeBlock(wall, false);
            helper.getLevel().removeBlock(wall.above(), false);
            villager.moveTo(player.getX() + 4.1, player.getY(), player.getZ());
            tick(player, 840);
            helper.assertTrue(food(player) == 0, "No meals for humans, nekos, blocked or distant cats or from ineligible villagers");
            villager.moveTo(player.getX() + 4, player.getY(), player.getZ());
            tick(player, 960);
            helper.assertTrue(food(player) == 8, "A visible adult master can feed a cat at the edge of the range");
        } finally {
            villager.discard();
            GameplayTests.remove(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void childJumpsBeforeThrowingOnePoppy(GameTestHelper helper) {
        var player = GameplayTests.player(helper);
        CatTransformationTests.cat(player);
        var child = farmer(player);
        child.setBaby(true);
        child.moveTo(player.getX() + 3.9, player.getY(), player.getZ() + .1);
        child.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        helper.getLevel().setBlockAndUpdate(child.blockPosition().below(), Blocks.STONE.defaultBlockState());
        child.setOnGround(true);
        double ground = child.getY();
        roll(child, 4);
        tick(player, 120);
        helper.assertTrue(child.getDeltaMovement().y > 0 && poppies(child) == 0, "The jump starts before the flower appears");
        helper.runAfterDelay(6, () -> {
            try {
                tick(player, 126);
                helper.assertTrue(child.getY() > ground && poppies(child) == 1, "The child tosses one poppy after leaving the ground");
                child.setOnGround(true);
                child.setDeltaMovement(0, 0, 0);
                roll(child, 0);
                tick(player, 240);
                tick(player, 246);
                helper.assertTrue(child.getDeltaMovement().y == 0 && poppies(child) == 1, "The same child cannot farm more flowers");
            } finally {
                child.discard();
                GameplayTests.remove(player);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void childrenDoNotRerollOnEveryVisit(GameTestHelper helper) {
        var player = GameplayTests.player(helper);
        var child = farmer(player);
        try {
            child.setBaby(true);
            child.setOnGround(true);
            roll(child, 0);
            tick(player, 120);
            helper.assertTrue(child.getDeltaMovement().y == 0, "A human does not trigger a child's gift");
            CatTransformationTests.cat(player);
            roll(child, 5);
            tick(player, 240);
            roll(child, 0);
            tick(player, 360);
            helper.assertTrue(child.getDeltaMovement().y == 0 && poppies(child) == 0, "A failed first roll stays final");
        } finally {
            child.discard();
            GameplayTests.remove(player);
        }
        helper.succeed();
    }

    private static Villager farmer(ServerPlayer player) {
        var villager = EntityType.VILLAGER.create(player.serverLevel());
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.FARMER).setLevel(5));
        villager.moveTo(player.getX() + 2.5, player.getY(), player.getZ() + .5);
        player.serverLevel().addFreshEntity(villager);
        return villager;
    }

    private static void trade(Villager villager, ServerPlayer player, int xp) {
        villager.setTradingPlayer(player);
        villager.notifyTrade(new MerchantOffer(new ItemCost(Items.WHEAT), new ItemStack(Items.EMERALD), 1, xp, 0));
        villager.setTradingPlayer(null);
    }

    private static void roll(Villager villager, int value) {
        var random = villager.getRandom();
        for (int seed = 0; seed < 10000; seed++) {
            random.setSeed(seed);
            if (random.nextInt(100) == value) {
                random.setSeed(seed);
                return;
            }
        }
        throw new AssertionError("Could not prepare roll " + value);
    }

    private static void hungry(ServerPlayer player) {
        player.getFoodData().setFoodLevel(0);
        player.getFoodData().setSaturation(0);
    }

    private static int food(ServerPlayer player) { return player.getFoodData().getFoodLevel(); }

    private static int poppies(Villager child) {
        return child.level().getEntitiesOfClass(ItemEntity.class, child.getBoundingBox().inflate(5),
                item -> item.getOwner() == child && item.getItem().is(Items.POPPY)).size();
    }

    private static void tick(ServerPlayer player, int time) {
        player.tickCount = time;
        VillagerGifts.tick(new PlayerTickEvent.Post(player));
    }
}
