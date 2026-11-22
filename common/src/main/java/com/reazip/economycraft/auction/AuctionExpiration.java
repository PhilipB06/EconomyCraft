package com.reazip.economycraft.auction;

import com.reazip.economycraft.DeliveryManager;
import com.reazip.economycraft.EconomyManager;
import com.reazip.economycraft.util.ExpirationUtil;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.world.item.ItemStack;

public final class AuctionExpiration {
    private AuctionExpiration() {}

    public static void expireOverdue(EconomyManager eco) {
        AuctionManager auctions = eco.getAuctions();
        DeliveryManager deliveries = eco.getDeliveries();
        long now = System.currentTimeMillis();
        boolean anyExpired = false;
        for (AuctionListing listing : auctions.getListings()) {
            if (!ExpirationUtil.isExpired(listing.expiresAt, now)) continue;

            AuctionListing removed = auctions.removeListing(listing.id, false);
            if (removed == null) continue;
            anyExpired = true;

            ItemStack stack = removed.item.copy();
            deliveries.addDelivery(removed.seller, stack, false);
            notifyExpired(eco, removed, stack);
        }
        if (anyExpired) {
            auctions.save();
            deliveries.save();
        }
        eco.getNotifications().flush();
    }

    private static void notifyExpired(EconomyManager eco, AuctionListing listing, ItemStack stack) {
        eco.getNotifications().notifyTranslated(listing.seller, "economycraft.auction.notify.expired",
                stack.getCount(), Translations.itemName(stack));
    }

    public static int clearAll(EconomyManager eco) {
        AuctionManager auctions = eco.getAuctions();
        DeliveryManager deliveries = eco.getDeliveries();
        int cleared = 0;
        for (AuctionListing listing : auctions.getListings()) {
            AuctionListing removed = auctions.removeListing(listing.id, false);
            if (removed == null) continue;
            cleared++;

            ItemStack stack = removed.item.copy();
            deliveries.addDelivery(removed.seller, stack, false);
            notifyCleared(eco, removed, stack);
        }
        if (cleared > 0) {
            auctions.save();
            deliveries.save();
        }
        eco.getNotifications().flush();
        return cleared;
    }

    private static void notifyCleared(EconomyManager eco, AuctionListing listing, ItemStack stack) {
        eco.getNotifications().notifyTranslated(listing.seller, "economycraft.auction.notify.cleared",
                stack.getCount(), Translations.itemName(stack));
    }
}
