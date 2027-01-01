package com.genecore.genecore;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/**
 * A lightweight {@link Merchant} backed by any living entity carrying the villager-trade gene.
 * Offers are generated deterministically from the entity UUID so they stay stable between sessions.
 */
public final class HybridMerchant implements Merchant {
    private static final List<Item> POOL = List.of(
            Items.BREAD, Items.WHEAT_SEEDS, Items.COOKIE, Items.APPLE, Items.IRON_INGOT, Items.GOLD_NUGGET,
            Items.COAL, Items.BONE, Items.LEATHER, Items.EGG, Items.SUGAR, Items.WHITE_WOOL, Items.MELON_SLICE);

    private final MerchantOffers offers;
    @Nullable
    private Player tradingPlayer;

    public HybridMerchant(LivingEntity entity) {
        this.offers = new MerchantOffers();
        generateOffers(entity);
    }

    private void generateOffers(LivingEntity entity) {
        RandomSource random = RandomSource.create(entity.getUUID().getLeastSignificantBits() * 31L + entity.getId());
        int count = 3 + random.nextInt(3);
        for (int i = 0; i < count; i++) {
            Item item = POOL.get(random.nextInt(POOL.size()));
            boolean valuable = item == Items.IRON_INGOT || item == Items.GOLD_NUGGET;
            int resultCount = 1 + random.nextInt(valuable ? 3 : 6);
            int emeraldCost = 1 + random.nextInt(3) + (resultCount > 4 ? 1 : 0);
            MerchantOffer offer = new MerchantOffer(
                    new ItemCost(Items.EMERALD, emeraldCost),
                    new ItemStack(item, resultCount),
                    8 + random.nextInt(8),
                    1 + random.nextInt(3),
                    0.05f);
            this.offers.add(offer);
        }
    }

    @Override
    public void setTradingPlayer(@Nullable Player player) {
        this.tradingPlayer = player;
    }

    @Override
    @Nullable
    public Player getTradingPlayer() {
        return this.tradingPlayer;
    }

    @Override
    public MerchantOffers getOffers() {
        return this.offers;
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {
        this.offers.clear();
        this.offers.addAll(offers);
    }

    @Override
    public void notifyTrade(MerchantOffer offer) {
        // offer.increaseUses() is handled by the merchant result slot; nothing else to do.
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {
    }

    @Override
    public int getVillagerXp() {
        return 0;
    }

    @Override
    public void overrideXp(int xp) {
    }

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return SoundEvents.VILLAGER_YES;
    }

    @Override
    public boolean isClientSide() {
        return false;
    }
}
