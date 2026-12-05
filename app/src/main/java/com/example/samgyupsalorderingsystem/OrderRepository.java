/*
 * Project: Samgyupsal Ordering System
 * Package: com.example.samgyupsalorderingsystem
 * Course: CC106 Application Development & Emerging Technologies
 * Description: Central in-memory repository managing orders, statuses, and kitchen tickets.
 * Author: Maew
 */

package com.example.samgyupsalorderingsystem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Central repository managing restaurant orders.
 * Starts fresh with 0 orders.
 * Supports adding real orders from MenuActivity and live state changes from StaffActivity.
 * 
 * @author Maew
 */
public class OrderRepository {

    // ==============================================================================
    // SINGLETON INSTANCE & THREAD-SAFE STORAGE (LOCAL REPOSITORY)
    // ==============================================================================
    private static OrderRepository instance;                             // SINGLETON INSTANCE

    // CopyOnWriteArrayList ensures thread-safety when kitchen and floor staff update orders concurrently
    // Serves as high-speed in-memory database cache and offline fallback
    private final List<BacksiteOrder> orders = new CopyOnWriteArrayList<>(); // THREAD-SAFE ORDER LIST
    private final AtomicInteger orderCounter = new AtomicInteger(1);      // ATOMIC COUNTER FOR ORDER IDS

    // PRIVATE CONSTRUCTOR FOR SINGLETON PATTERN
    private OrderRepository() {}

    // ==============================================================================
    // SINGLETON ACCESS METHOD
    // ==============================================================================

    // TO GET THE SINGLETON INSTANCE OF ORDER REPOSITORY
    public static synchronized OrderRepository getInstance() {
        if (instance == null) {
            instance = new OrderRepository();
        }
        return instance;
    }

    // ==============================================================================
    // ORDER CREATION AND MANAGEMENT METHODS
    // ==============================================================================

    /**
     * TO CREATE A NEW ORDER WITH AUTOMATICALLY GENERATED ORDER ID
     * 
     * @param tableCode Designated table (e.g. "Table 1")
     * @param headCount Number of diners at the table
     * @param setMeal Selected package (e.g. "SET MEAL A")
     * @param items List of food and side dish items
     * @param isAddon True if this is an additional refill order, false if starter
     * @return The newly created BacksiteOrder object
     */
    public synchronized BacksiteOrder createOrder(String tableCode, int headCount, String setMeal, List<String> items, boolean isAddon) {
        return createOrder(tableCode, headCount, setMeal, items, isAddon, 0);
    }

    public synchronized BacksiteOrder createOrder(String tableCode, int headCount, String setMeal, List<String> items, boolean isAddon, int discountCount) {
        // CLEAN TABLE CODE TO ALPHANUMERIC STRING FOR ORDER ID PREFIX (CAPPED TO FIT FIRESTORE 64-CHAR LIMIT)
        String cleanTable = (tableCode != null && !tableCode.trim().isEmpty())
                ? tableCode.replaceAll("[^a-zA-Z0-9]", "")
                : "T1";
        if (cleanTable.isEmpty()) cleanTable = "T1";
        if (cleanTable.length() > 20) cleanTable = cleanTable.substring(0, 20);

        // GENERATE GLOBALLY UNIQUE ORDER ID SO NEW GUESTS NEVER COLLIDE WITH CHECKED-OUT FIRESTORE HISTORY
        String uniqueToken = java.util.UUID.randomUUID().toString()
                .replace("-", "").substring(0, 8).toUpperCase(java.util.Locale.US);
        String orderId = String.format(java.util.Locale.US, "ORD-%s-%s-%03d",
                cleanTable, uniqueToken, orderCounter.getAndIncrement());

        // CREATE NEW ORDER OBJECT AND STORE IN REPOSITORY
        BacksiteOrder order = new BacksiteOrder(orderId, tableCode, headCount, setMeal, new ArrayList<>(items), isAddon, discountCount);
        orders.add(order);
        return order;
    }

    /**
     * TO CREATE AN ORDER WITH AN EXPLICIT ORDER ID (USED DURING SERVER SYNC)
     * 
     * @param orderId Existing order identifier
     * @param tableCode Designated table
     * @param headCount Number of diners
     * @param setMeal Selected package
     * @param items List of food items
     * @param isAddon Addon refill flag
     * @return Existing or newly created BacksiteOrder
     */
    public synchronized BacksiteOrder createOrderWithId(String orderId, String tableCode, int headCount, String setMeal, List<String> items, boolean isAddon) {
        return createOrderWithId(orderId, tableCode, headCount, setMeal, items, isAddon, 0);
    }

    public synchronized BacksiteOrder createOrderWithId(String orderId, String tableCode, int headCount, String setMeal, List<String> items, boolean isAddon, int discountCount) {
        // CHECK IF ORDER ALREADY EXISTS IN MEMORY
        BacksiteOrder existing = findById(orderId);
        if (existing != null) {
            return existing;
        }

        // CREATE ORDER WITH SPECIFIED ID AND STORE
        BacksiteOrder order = new BacksiteOrder(orderId, tableCode, headCount, setMeal, new ArrayList<>(items), isAddon, discountCount);
        orders.add(order);
        return order;
    }

    /**
     * TO REMOVE AN ORDER BY ORDER ID
     * 
     * @param orderId Identifier of the order to remove
     */
    public synchronized void removeOrder(String orderId) {
        if (orderId == null) return;
        orders.removeIf(order -> orderId.equalsIgnoreCase(order.getOrderId()));
    }

    // ==============================================================================
    // TABLE OCCUPANCY AND INITIAL ORDER CHECKS
    // ==============================================================================

    /**
     * TO CHECK IF A TABLE HAS AN ACTIVE INITIAL STARTER ORDER
     * 
     * @param tableCode Designated table code
     * @return True if table has an active initial order
     */
    public boolean hasInitialOrder(String tableCode) {
        if (tableCode == null) return false;
        for (BacksiteOrder order : orders) {
            if (tableCode.equalsIgnoreCase(order.getTableCode()) && !order.isAddon() && !order.isCheckedOut()) {
                return true;
            }
        }
        return false;
    }

    /**
     * TO RETRIEVE THE ACTIVE INITIAL ORDER FOR A TABLE
     * 
     * @param tableCode Designated table code
     * @return Active initial BacksiteOrder or null if not found
     */
    public BacksiteOrder getActiveInitialOrder(String tableCode) {
        if (tableCode == null) return null;
        for (BacksiteOrder order : orders) {
            if (tableCode.equalsIgnoreCase(order.getTableCode()) && !order.isAddon() && !order.isCheckedOut()) {
                return order;
            }
        }
        return null;
    }

    /**
     * TO CHECK IF THE INITIAL ORDER FOR A TABLE HAS BEEN SERVED
     * 
     * @param tableCode Designated table code
     * @return True if starter order has reached SERVED status
     */
    public boolean hasInitialOrderBeenDelivered(String tableCode) {
        if (tableCode == null) return false;
        for (BacksiteOrder order : orders) {
            if (tableCode.equalsIgnoreCase(order.getTableCode()) && !order.isAddon() && order.isServed()) {
                return true;
            }
        }
        return false;
    }

    // ==============================================================================
    // ORDER QUERY AND STATUS FILTERING METHODS
    // ==============================================================================

    // TO GET ALL STORED ORDERS (UNMODIFIABLE VIEW)
    public List<BacksiteOrder> getAllOrders() {
        return Collections.unmodifiableList(orders);
    }

    // TO GET ALL ORDERS CURRENTLY PREPARING IN THE KITCHEN
    public List<BacksiteOrder> getPreparingOrders() {
        List<BacksiteOrder> result = new ArrayList<>();
        for (BacksiteOrder order : orders) {
            if (order.isPreparing()) {
                result.add(order);
            }
        }
        return result;
    }

    // TO GET ALL ORDERS READY FOR PICKUP AT THE KITCHEN COUNTER
    public List<BacksiteOrder> getReadyOrders() {
        List<BacksiteOrder> result = new ArrayList<>();
        for (BacksiteOrder order : orders) {
            if (order.isReadyForPickup()) {
                result.add(order);
            }
        }
        return result;
    }

    // TO GET ALL ORDERS DELIVERED AND SERVED TO TABLES
    public List<BacksiteOrder> getServedOrders() {
        List<BacksiteOrder> result = new ArrayList<>();
        for (BacksiteOrder order : orders) {
            if (order.isServed()) {
                result.add(order);
            }
        }
        return result;
    }

    // TO FIND AN ORDER BY ITS UNIQUE ORDER ID
    public BacksiteOrder findById(String orderId) {
        if (orderId == null) return null;
        for (BacksiteOrder order : orders) {
            if (orderId.equalsIgnoreCase(order.getOrderId())) {
                return order;
            }
        }
        return null;
    }

    // ==============================================================================
    // TABLE CHECKOUT AND RESET METHODS
    // ==============================================================================

    /**
     * TO MARK ALL ORDERS OF A TABLE AS CHECKED OUT
     * 
     * @param tableCode Designated table code
     */
    // TO UPDATE VERIFIED PWD / SENIOR DISCOUNT COUNT FOR A TABLE (ANTI-FRAUD ID CHECK)
    public synchronized void setTableDiscountCount(String tableCode, int verifiedDiscountCount) {
        if (tableCode == null) return;
        for (BacksiteOrder order : orders) {
            if (tableCode.equalsIgnoreCase(order.getTableCode()) && !order.isCheckedOut()) {
                order.setDiscountCount(verifiedDiscountCount);
            }
        }
    }

    public synchronized void checkoutTable(String tableCode) {
        if (tableCode == null) return;
        for (BacksiteOrder order : orders) {
            if (tableCode.equalsIgnoreCase(order.getTableCode())) {
                order.markCheckedOut();
            }
        }
    }

    /**
     * TO CHECK IF A TABLE HAS COMPLETED CHECKOUT
     * 
     * @param tableCode Designated table code
     * @return True if table had orders and all are checked out
     */
    public boolean isTableCheckedOut(String tableCode) {
        if (tableCode == null) return false;
        boolean hasOrders = false;
        for (BacksiteOrder order : orders) {
            if (tableCode.equalsIgnoreCase(order.getTableCode())) {
                hasOrders = true;
                if (!order.isCheckedOut()) {
                    return false;
                }
            }
        }
        return hasOrders;
    }

    /**
     * TO CLEAR ALL ORDERS AND RESET ORDER NUMBERING (USED AT END OF DAY / RESET)
     */
    public synchronized void clearAll() {
        orders.clear();
        orderCounter.set(1);
    }
}
