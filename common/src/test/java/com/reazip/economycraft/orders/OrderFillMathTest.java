package com.reazip.economycraft.orders;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrderFillMathTest {
    private static final long MAX_PRICE = 1_000_000_000_000_000_000L;

    private static OrderRequest order(int amount, long price) {
        OrderRequest order = new OrderRequest();
        order.amount = amount;
        order.price = price;
        order.escrow = price;
        return order;
    }

    @Test
    void partFillsRoundDown() {
        OrderRequest order = order(2304, 1000);
        assertEquals(0, OrderManager.partialPayment(order, 2));
        assertEquals(1, OrderManager.partialPayment(order, 3));
        assertEquals(27, OrderManager.partialPayment(order, 64));
        assertEquals(1000, OrderManager.partialPayment(order, 2304));
        assertEquals(1000, OrderManager.partialPayment(order, 5000));

        OrderRequest normal = order(3, 100);
        assertEquals(33, OrderManager.partialPayment(normal, 1));
        assertEquals(66, OrderManager.partialPayment(normal, 2));
    }

    @Test
    void hugeOrdersDoNotOverflow() {
        OrderRequest order = order(Integer.MAX_VALUE, MAX_PRICE);
        int give = Integer.MAX_VALUE - 1;
        long expected = BigInteger.valueOf(MAX_PRICE).multiply(BigInteger.valueOf(give))
                .divide(BigInteger.valueOf(Integer.MAX_VALUE)).longValue();
        assertEquals(expected, OrderManager.partialPayment(order, give));
        assertTrue(OrderManager.partialPayment(order, give) < MAX_PRICE);
        assertEquals(1, OrderManager.minFill(order));
    }

    @Test
    void minFillIsTheSmallestPartThatPays() {
        assertEquals(1, OrderManager.minFill(order(64, 64)));
        assertEquals(1, OrderManager.minFill(order(64, 1000)));
        assertEquals(1, OrderManager.minFill(order(1, 0)));
        assertEquals(2, OrderManager.minFill(order(3, 2)));
        assertEquals(3, OrderManager.minFill(order(2304, 1000)));
        assertEquals(7, OrderManager.minFill(order(64, 10)));
        assertEquals(10, OrderManager.minFill(order(10, 0)));
        assertEquals(Integer.MAX_VALUE, OrderManager.minFill(order(Integer.MAX_VALUE, 1)));

        Random random = new Random(42);
        for (int i = 0; i < 20_000; i++) {
            int amount = 1 + random.nextInt(i % 2 == 0 ? 5_000 : Integer.MAX_VALUE);
            long price = 1 + (long) (random.nextDouble() * (i % 3 == 0 ? MAX_PRICE : amount * 3L));
            OrderRequest order = order(amount, price);
            int min = OrderManager.minFill(order);
            assertTrue(min >= 1 && min <= amount);
            assertTrue(min == amount || OrderManager.partialPayment(order, min) >= 1, () -> amount + " for " + price);
            if (min > 1) {
                assertEquals(0, OrderManager.partialPayment(order, min - 1), () -> amount + " for " + price);
            }
        }
    }

    @Test
    void partFillsNeverDrainAnOrder() {
        Random random = new Random(7);
        for (int i = 0; i < 300; i++) {
            int amount = 1 + random.nextInt(200_000);
            long price = 1 + (long) (random.nextDouble() * amount * (i % 2 == 0 ? 0.6 : 3.0));
            boolean greedy = i % 3 == 0;
            fillCompletely(order(amount, price), random, greedy);
        }
        fillCompletely(order(50_000, 20_000), random, true);
        fillCompletely(order(2304, 1000), random, true);
        fillCompletely(order(3, 2), random, true);
    }

    private static void fillCompletely(OrderRequest order, Random random, boolean greedy) {
        long startPrice = order.price;
        int startAmount = order.amount;
        long paid = 0;
        int min = OrderManager.minFill(order);
        while (order.amount > 0) {
            int give = greedy ? min : Math.min(order.amount, min + random.nextInt(2368));
            long payment = OrderManager.partialPayment(order, give);
            if (give < order.amount) {
                assertTrue(payment >= 1, () -> startAmount + " for " + startPrice);
            }
            order.amount -= give;
            order.price -= payment;
            paid += payment;
            if (order.amount > 0) {
                assertTrue(order.price >= 1, () -> startAmount + " for " + startPrice);
                int next = OrderManager.minFill(order);
                assertTrue(next <= min, () -> startAmount + " for " + startPrice);
                min = next;
            }
        }
        assertEquals(startPrice, paid);
        assertEquals(0, order.price);
    }

    @Test
    void minPriceKeepsAPayingPartInOneInventory() {
        int[] amounts = {1, 36, 37, 576, 577, 2304, 2305, 1_000_000, 123_456_789, Integer.MAX_VALUE};
        for (int stackSize : new int[]{64, 16, 1}) {
            int perFill = 36 * stackSize;
            for (int amount : amounts) {
                long min = OrderManager.minPrice(stackSize, amount);
                assertTrue(OrderManager.minFill(order(amount, min)) <= perFill, () -> stackSize + " x" + amount);
                if (amount <= perFill) {
                    assertEquals(1, min, () -> stackSize + " x" + amount);
                } else {
                    assertTrue(OrderManager.minFill(order(amount, min - 1)) > perFill, () -> stackSize + " x" + amount);
                }
            }
        }
        assertEquals(932_068, OrderManager.minPrice(64, Integer.MAX_VALUE));
        assertEquals(27_778, OrderManager.minPrice(1, 1_000_000));
        assertEquals(435, OrderManager.minPrice(64, 1_000_000));
    }
}
