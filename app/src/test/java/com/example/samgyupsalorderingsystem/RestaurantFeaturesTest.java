package com.example.samgyupsalorderingsystem;

import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.*;

public class RestaurantFeaturesTest {

    private RestaurantConfigManager configManager;
    private TableTimerManager timerManager;

    @Before
    public void setUp() {
        configManager = RestaurantConfigManager.getInstance();
        configManager.resetToDefaultsForTesting();
        timerManager = TableTimerManager.getInstance();
        timerManager.resetAll();
    }

    @Test
    public void testIngredientAvailabilityToggle() {
        assertTrue(configManager.isItemAvailable("Kimchi"));
        configManager.setItemAvailable("Kimchi", false);
        assertFalse(configManager.isItemAvailable("Kimchi"));
        assertFalse(configManager.isItemAvailable("  kimchi "));

        configManager.setItemAvailable("Kimchi", true);
        assertTrue(configManager.isItemAvailable("Kimchi"));
    }

    @Test
    public void testTableZonesAndPerTableGuestLimits() {
        assertEquals("Indoor", configManager.getTableZone("Table 1"));
        assertEquals("Outdoor", configManager.getTableZone("Table 2"));
        assertEquals("VIP", configManager.getTableZone("Table 3"));

        assertEquals("Table 1 (Indoor)", configManager.getTableDisplayName("Table 1"));
        assertEquals("Table 2 (Outdoor)", configManager.getTableDisplayName("Table 2"));
        assertEquals("Table 3 (VIP)", configManager.getTableDisplayName("Table 3"));

        assertEquals(4, configManager.getMaxGuestsForTable("Table 1"));
        assertEquals(6, configManager.getMaxGuestsForTable("Table 2"));
        assertEquals(10, configManager.getMaxGuestsForTable("Table 3"));

        // Admin updates Table 1 zone and capacity
        configManager.updateTableConfig("Table 1", "VIP", 12);
        assertEquals("VIP", configManager.getTableZone("Table 1"));
        assertEquals("Table 1 (VIP)", configManager.getTableDisplayName("Table 1"));
        assertEquals(12, configManager.getMaxGuestsForTable("Table 1"));
    }

    @Test
    public void testPwdAndSeniorDiscountCalculations() {
        // 4 guests at 500 each = 2000; 1 PWD/Senior = 20% off 500 = 100 discount -> 1900
        assertEquals(100, RestaurantConfigManager.calculatePwdSeniorDiscount(4, 1, 500));
        assertEquals(1900, RestaurantConfigManager.calculateFinalBill(4, 1, 500, 0));

        // Clamp discount count if input exceeds headCount; add extension fee
        assertEquals(200, RestaurantConfigManager.calculatePwdSeniorDiscount(2, 5, 500));
        assertEquals(900, RestaurantConfigManager.calculateFinalBill(2, 5, 500, 100));

        // Zero discounts
        assertEquals(0, RestaurantConfigManager.calculatePwdSeniorDiscount(3, 0, 499));
        assertEquals(1497, RestaurantConfigManager.calculateFinalBill(3, 0, 499, 0));
    }

    @Test
    public void testOrderStoresDiscountCount() {
        BacksiteOrder order = new BacksiteOrder("ORD-T1-001", "Table 1", 4, "SET MEAL A",
                Arrays.asList("4x Plain Pork Belly (Samgyupsal)"), false, 2);
        assertEquals(2, order.getDiscountCount());
        assertEquals("Table 1 (4 Pax)", order.getTableDisplay());
        assertEquals("Table 1 (Indoor) (4 Pax)", order.getRichTableDisplay());

        // Excess discount count clamped to headCount
        BacksiteOrder clamped = new BacksiteOrder("ORD-T2-002", "Table 2", 2, "SET MEAL B",
                Arrays.asList("1x Cheese Dip"), false, 10);
        assertEquals(2, clamped.getDiscountCount());
    }

    @Test
    public void testAntiFraudDiscountRejectionAndAdjustment() {
        OrderRepository repo = OrderRepository.getInstance();
        repo.clearAll();

        BacksiteOrder order = repo.createOrder("Table 1", 4, "SET MEAL A",
                Arrays.asList("4x Plain Pork Belly (Samgyupsal)"), false, 4);
        assertEquals(4, order.getDiscountCount());

        // Customer has 0 valid IDs -> Staff rejects all claimed discounts
        repo.setTableDiscountCount("Table 1", 0);
        assertEquals(0, order.getDiscountCount());
        assertEquals(2000, RestaurantConfigManager.calculateFinalBill(
                order.getHeadCount(), order.getDiscountCount(), 500, 0));

        // Customer has 1 valid ID out of 4 claimed -> Staff adjusts to 1
        repo.setTableDiscountCount("Table 1", 1);
        assertEquals(1, order.getDiscountCount());
        assertEquals(1900, RestaurantConfigManager.calculateFinalBill(
                order.getHeadCount(), order.getDiscountCount(), 500, 0));
    }

    @Test
    public void testPauseAndResumeTableTimer() throws InterruptedException {
        String table = "Table 2";
        // Cannot pause before timer starts
        assertFalse(timerManager.pauseTimer(table));

        assertTrue(timerManager.startTimer(table));
        assertFalse(timerManager.isTimerPaused(table));

        // Pause captures remaining time
        assertTrue(timerManager.pauseTimer(table));
        assertTrue(timerManager.isTimerPaused(table));
        assertFalse(timerManager.isExpired(table));

        long frozen1 = timerManager.getRemainingMillis(table);
        Thread.sleep(60);
        long frozen2 = timerManager.getRemainingMillis(table);
        assertEquals("Remaining time must stay frozen while paused", frozen1, frozen2);

        // Extending while paused adds directly to frozen time
        timerManager.extendTime(table, 15 * 60 * 1000L, 100);
        assertEquals(frozen1 + 15 * 60 * 1000L, timerManager.getRemainingMillis(table));
        assertEquals(100, timerManager.getExtensionFee(table));

        // Resume restores active countdown
        assertTrue(timerManager.resumeTimer(table));
        assertFalse(timerManager.isTimerPaused(table));
        long resumed = timerManager.getRemainingMillis(table);
        assertTrue(resumed > TableTimerManager.ONE_HOUR_MILLIS);

        // Checkout clears pause state
        assertTrue(timerManager.pauseTimer(table));
        timerManager.checkoutTable(table);
        assertFalse(timerManager.isTimerPaused(table));
    }

    @Test
    public void testOwnerCustomDishAndPackageManagement() {
        RestaurantConfigManager.CustomMenuItem dish = new RestaurantConfigManager.CustomMenuItem(
                "Fish Cake (Odeng)", "Stewed fish cake skewers", "SIDE", "ALL");
        configManager.addCustomItem(dish);
        assertEquals(1, configManager.getCustomItems().size());
        assertTrue(configManager.getAllIngredientNames().contains("Fish Cake (Odeng)"));
        assertTrue(configManager.isItemAvailable("Fish Cake (Odeng)"));

        // Mark custom dish unavailable
        configManager.setItemAvailable("Fish Cake (Odeng)", false);
        assertFalse(configManager.isItemAvailable("Fish Cake (Odeng)"));

        // Add custom set meal package
        RestaurantConfigManager.CustomSetPackage pkg = new RestaurantConfigManager.CustomSetPackage(
                "SET MEAL D", "Wagyu & Seafood", "Premium seafood + beef + cheese", 749, true, true, 4);
        configManager.addCustomSet(pkg);
        assertEquals(749, configManager.getSetPricePerPax("SET MEAL D"));
        assertTrue(configManager.setIncludesBeef("SET MEAL D"));
        assertTrue(configManager.setIncludesCheese("SET MEAL D"));
        assertTrue(configManager.isSetDowngrade("SET_C", "SET MEAL D"));
        assertFalse(configManager.isSetDowngrade("SET MEAL D", "SET_C"));

        // Removal
        configManager.removeCustomItem("Fish Cake (Odeng)");
        assertEquals(0, configManager.getCustomItems().size());
        configManager.removeCustomSet("SET MEAL D");
        assertEquals(0, configManager.getCustomSets().size());
    }
}
