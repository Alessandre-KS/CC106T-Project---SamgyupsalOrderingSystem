/*
 * Project: Samgyupsal Ordering System
 * Package: com.example.samgyupsalorderingsystem
 * Course: CC106 Application Development & Emerging Technologies
 * Description: Data model representing an active kitchen order ticket.
 * Author: Maew
 */

package com.example.samgyupsalorderingsystem;

import java.util.List;

public class BacksiteOrder {

    // ==============================================================================
    // ENUMERATION: ORDER STATUS IN KITCHEN WORKFLOW
    // ==============================================================================
    public enum Status {
        PREPARING("Preparing in Kitchen"),
        READY_FOR_PICKUP("Ready for Pickup 🔔"),
        SERVED("Served to Customer ✓"),
        CHECKED_OUT("Officially Checked Out 🏁");

        private final String displayLabel;

        Status(String displayLabel) {
            this.displayLabel = displayLabel;
        }

        // TO GET HUMAN-READABLE STATUS TEXT
        public String getDisplayLabel() {
            return displayLabel;
        }
    }

    // ==============================================================================
    // ORDER TICKET ATTRIBUTES & STATE VARIABLES
    // ==============================================================================
    private final String orderId;     // UNIQUE IDENTIFIER (e.g. "ORD-Table1-001")
    private final String tableCode;   // TABLE ASSIGNMENT (e.g. "Table 1")
    private final int headCount;      // NUMBER OF DINERS / HEADCOUNT
    private int discountCount;        // NUMBER OF VERIFIED PWD / SENIOR CITIZEN GUESTS
    private final String setMeal;     // MEAL PACKAGE NAME (e.g. "SET MEAL A")
    private final List<String> items; // LIST OF MEAT CUTS, SIDES, AND DRINKS
    private final boolean isAddon;    // TRUE IF REFILL/ADDON, FALSE IF INITIAL MEAL
    private Status status;            // CURRENT ORDER LIFECYCLE STATUS

    // ==============================================================================
    // CONSTRUCTORS
    // ==============================================================================

    // CONSTRUCTOR FOR BASIC INITIAL ORDER (DEFAULT 2 PAX)
    public BacksiteOrder(String orderId, String tableCode, String setMeal, List<String> items) {
        this(orderId, tableCode, 2, setMeal, items, false);
    }

    // CONSTRUCTOR WITH SPECIFIED ADD-ON FLAG
    public BacksiteOrder(String orderId, String tableCode, String setMeal, List<String> items, boolean isAddon) {
        this(orderId, tableCode, 2, setMeal, items, isAddon);
    }

    // FULL CONSTRUCTOR WITH HEADCOUNT, SET, ITEMS, AND ORDER TYPE
    public BacksiteOrder(String orderId, String tableCode, int headCount, String setMeal, List<String> items, boolean isAddon) {
        this(orderId, tableCode, headCount, setMeal, items, isAddon, 0);
    }

    // FULL CONSTRUCTOR WITH PWD / SENIOR DISCOUNT GUEST COUNT
    public BacksiteOrder(String orderId, String tableCode, int headCount, String setMeal, List<String> items, boolean isAddon, int discountCount) {
        this.orderId = orderId;
        this.tableCode = tableCode;
        this.headCount = Math.max(1, headCount);
        this.discountCount = Math.max(0, Math.min(this.headCount, discountCount));
        this.setMeal = setMeal;
        this.items = items;
        this.isAddon = isAddon;
        this.status = Status.PREPARING;
    }

    // ==============================================================================
    // GETTERS AND STATUS INSPECTION METHODS
    // ==============================================================================

    // TO GET TOTAL DINERS / HEADCOUNT
    public int getHeadCount() {
        return headCount;
    }

    // TO GET NUMBER OF PWD / SENIOR CITIZEN GUESTS ELIGIBLE FOR 20% DISCOUNT
    public int getDiscountCount() {
        return discountCount;
    }

    // TO ALLOW STAFF TO ADJUST OR REJECT UNVERIFIED PWD / SENIOR DISCOUNT CLAIMS AT CHECKOUT
    public void setDiscountCount(int discountCount) {
        this.discountCount = Math.max(0, Math.min(this.headCount, discountCount));
    }

    // TO GET FORMATTED TABLE BANNER STRING
    public String getTableDisplay() {
        return tableCode + " (" + headCount + " Pax)";
    }

    // TO GET ZONE-ENRICHED TABLE BANNER STRING FOR STAFF/ADMIN DISPLAY
    public String getRichTableDisplay() {
        String zoneName = RestaurantConfigManager.getInstance().getTableDisplayName(tableCode);
        return zoneName + " (" + headCount + " Pax)";
    }

    // TO CHECK IF THIS TICKET IS A REFILL ADD-ON
    public boolean isAddon() {
        return isAddon;
    }

    // TO GET DISPLAY LABEL FOR ORDER TYPE
    public String getOrderTypeLabel() {
        return isAddon ? "ADD-ON" : "INITIAL ORDER";
    }

    // TO GET UNIQUE ORDER TICKET ID
    public String getOrderId() {
        return orderId;
    }

    // TO GET TABLE NUMBER
    public String getTableCode() {
        return tableCode;
    }

    // TO GET CHOSEN SET MEAL TITLE
    public String getSetMeal() {
        return setMeal;
    }

    // TO GET ORDERED ITEMS LIST
    public List<String> getItems() {
        return items;
    }

    // TO GET CURRENT STATUS ENUM
    public Status getStatus() {
        return status;
    }

    // ==============================================================================
    // STATUS TRANSITION ACTIONS
    // ==============================================================================

    // TO MARK ORDER AS READY FOR PICKUP BY WAITERS
    public void markReady() {
        this.status = Status.READY_FOR_PICKUP;
    }

    // TO MARK ORDER AS SERVED TO THE DINING TABLE
    public void markServed() {
        this.status = Status.SERVED;
    }

    // TO MARK ORDER AS SETTLED AND CHECKED OUT
    public void markCheckedOut() {
        this.status = Status.CHECKED_OUT;
    }

    // ==============================================================================
    // STATUS BOOLEAN CHECKS
    // ==============================================================================

    public boolean isPreparing() {
        return status == Status.PREPARING;
    }

    public boolean isReadyForPickup() {
        return status == Status.READY_FOR_PICKUP;
    }

    public boolean isServed() {
        return status == Status.SERVED;
    }

    public boolean isCheckedOut() {
        return status == Status.CHECKED_OUT;
    }

    // TO FORMAT ORDER ITEMS LIST WITH BULLET POINTS FOR DISPLAY
    public String getFormattedItems() {
        StringBuilder sb = new StringBuilder();
        for (String item : items) {
            if (sb.length() > 0) sb.append("\n");
            sb.append("• ").append(item);
        }
        return sb.toString();
    }
}
