package io.github.nekogenix.gameplay;

import io.github.nekogenix.Nekogenix;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerDataHolder;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.player.TradeWithVillagerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = Nekogenix.ID)
public final class VillagerGifts {
    private static final String TRADE_XP = Nekogenix.ID + ":trade_xp";
    private static final String POPPY_CHECKED = Nekogenix.ID + ":poppy_checked";
    private static final int MASTER = VillagerData.MAX_VILLAGER_LEVEL;
    private static final int MASTER_XP = VillagerData.getMaxXpPerLevel(MASTER - 1);
    private static final int RANGE = 4;
    private static final int MEAL_INTERVAL = 40;
    private static final int OFFER_INTERVAL = 3 * MEAL_INTERVAL;
    private static final int POPPY_DELAY = 6;
    private static final int POPPY_CHANCE = 5;
    private static final Map<ServerPlayer, Jump> JUMPS = new WeakHashMap<>();
    private record Jump(int childId, double startY, int throwAt) {}
    private record Meal(Item item, int chance) {}
    private static final Meal[] MEALS = {
            new Meal(Items.TROPICAL_FISH, 5),
            new Meal(Items.BREAD, 15),
            new Meal(Items.COOKED_COD, 35),
            new Meal(Items.COOKED_SALMON, 65),
            new Meal(Items.COOKED_BEEF, 100)
    };

    @SubscribeEvent
    public static void trade(TradeWithVillagerEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || !(event.getAbstractVillager() instanceof Villager villager) || !employed(villager)) return;
        int xp = Math.min(MASTER_XP, event.getMerchantOffer().getXp());
        if (xp <= 0) return;
        var data = villager.getPersistentData();
        var trades = data.getCompound(TRADE_XP);
        String id = player.getStringUUID();
        trades.putInt(id, Math.min(MASTER_XP, trades.getInt(id) + xp));
        data.put(TRADE_XP, trades);
    }

    @SubscribeEvent
    public static void convert(LivingConversionEvent.Post event) {
        if (!(event.getEntity() instanceof VillagerDataHolder) || !(event.getOutcome() instanceof VillagerDataHolder)
                || event.getEntity().level().isClientSide) return;
        var data = event.getEntity().getPersistentData();
        if (data.get(TRADE_XP) instanceof CompoundTag trades) {
            event.getOutcome().getPersistentData().put(TRADE_XP, trades.copy());
        }
        if (data.getBoolean(POPPY_CHECKED)) event.getOutcome().getPersistentData().putBoolean(POPPY_CHECKED, true);
    }

    private static int personalLevel(Villager villager, ServerPlayer player) {
        int level = VillagerData.MIN_VILLAGER_LEVEL;
        int actual = Math.min(MASTER, villager.getVillagerData().getLevel());
        if (actual <= level || !(villager.getPersistentData().get(TRADE_XP) instanceof CompoundTag trades)) return level;
        int xp = trades.getInt(player.getStringUUID());
        while (level < actual && xp >= VillagerData.getMaxXpPerLevel(level)) level++;
        return level;
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Jump jump = JUMPS.get(player);
        if (jump != null && player.tickCount >= jump.throwAt()) {
            JUMPS.remove(player);
            if (canReceive(player)) throwPoppy(player, jump);
        }
        if (player.tickCount % MEAL_INTERVAL != 0 || !canReceive(player)) return;
        boolean hungry = player.getFoodData().needsFood() && player.getUseItem().getUseAnimation() != UseAnim.EAT;
        boolean regularOffer = player.tickCount % OFFER_INTERVAL == 0;
        Villager feeder = null;
        int best = 0;
        for (var villager : player.serverLevel().getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(RANGE))) {
            double distance = villager.distanceToSqr(player);
            if (distance > RANGE * RANGE) continue;
            if (villager.isBaby()) {
                if (!JUMPS.containsKey(player)) tryJump(villager, player);
            } else if (hungry && employed(villager)) {
                int level = personalLevel(villager, player);
                if (level < best || level < MASTER && !regularOffer) continue;
                if (level == best && distance >= feeder.distanceToSqr(player)) continue;
                if (!available(villager, player)) continue;
                feeder = villager;
                best = level;
            }
        }
        if (feeder != null) feed(feeder, player, MEALS[best - 1]);
    }

    private static boolean canReceive(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isSleeping() && CatForm.active(player);
    }

    private static boolean employed(Villager villager) {
        var job = villager.getVillagerData().getProfession();
        return !villager.isBaby() && job != VillagerProfession.NONE && job != VillagerProfession.NITWIT;
    }

    private static boolean available(Villager villager, ServerPlayer player) {
        return villager.isAlive() && !villager.isNoAi() && !villager.isSleeping()
                && (!villager.isTrading() || villager.getTradingPlayer() == player)
                && !villager.getBrain().isActive(Activity.PANIC) && villager.hasLineOfSight(player);
    }

    private static void greet(Villager villager, ServerPlayer player) {
        villager.getLookControl().setLookAt(player);
        player.serverLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER, villager.getX(), villager.getEyeY() + .3,
                villager.getZ(), 3, .15, .1, .15, 0);
    }

    private static void feed(Villager villager, ServerPlayer player, Meal meal) {
        if (meal.chance() < 100 && villager.getRandom().nextInt(100) >= meal.chance()) return;
        var stack = new ItemStack(meal.item());
        var food = NekoDiet.food(player, stack);
        if (food == null) return;
        greet(villager, player);
        var level = player.serverLevel();
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, stack.copy()), player.getX(), player.getEyeY() - .15,
                player.getZ(), 6, .15, .1, .15, .02);
        player.eat(level, stack, food);
    }

    private static void tryJump(Villager child, ServerPlayer player) {
        if (!child.onGround() || child.isPassenger() || child.isInWaterOrBubble()
                || child.getPersistentData().getBoolean(POPPY_CHECKED) || !available(child, player)) return;
        child.getPersistentData().putBoolean(POPPY_CHECKED, true);
        if (child.getRandom().nextInt(100) >= POPPY_CHANCE) return;
        greet(child, player);
        child.jumpFromGround();
        JUMPS.put(player, new Jump(child.getId(), child.getY(), player.tickCount + POPPY_DELAY));
    }

    private static void throwPoppy(ServerPlayer player, Jump jump) {
        if (player.serverLevel().getEntity(jump.childId()) instanceof Villager child
                && child.isBaby() && child.getY() > jump.startY()
                && player.distanceToSqr(child.getX(), jump.startY(), child.getZ()) <= RANGE * RANGE
                && available(child, player)) {
            BehaviorUtils.throwItem(child, new ItemStack(Items.POPPY), player.position().add(0, .5, 0));
        }
    }

    private VillagerGifts() {}
}
