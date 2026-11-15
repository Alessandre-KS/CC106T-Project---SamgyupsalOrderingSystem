/*
 * Project: Samgyupsal Ordering System
 * Package: com.example.samgyupsalorderingsystem
 * Course: CC106 Application Development & Emerging Technologies
 * Description: Enumeration defining Samgyupsal set meal packages, tiers, starter platters, and pricing.
 * Author: Maew
 */

package com.example.samgyupsalorderingsystem;

import java.util.ArrayList;
import java.util.List;

public enum SetMeal {

    // ==============================================================================
    // SET MEAL PACKAGE DEFINITIONS
    // ==============================================================================
    SET_A("SET MEAL A", "Typical Pork", "Contains the typical pork cuts (Pork Belly, Spicy Bulgogi, Banchan, Rice, Lettuce)", false, false),
    SET_B("SET MEAL B", "Typical Pork + Unli Cheese", "Contains the typical pork + Unlimited Cheese Dip", true, false),
    SET_C("SET MEAL C", "Pork & Beef + Unli Cheese", "Contains premium beef brisket & pork cuts + Unlimited Cheese Dip", true, true);

    // ==============================================================================
    // PACKAGE ATTRIBUTES
    // ==============================================================================
    private final String code;          // PACKAGE CODE IDENTIFIER (e.g. "SET MEAL A")
    private final String title;         // FRIENDLY TITLE
    private final String description;   // PACKAGE DESCRIPTION OF INCLUDED FOOD
    private final boolean includesCheese; // WHETHER PACKAGE INCLUDES UNLIMITED CHEESE DIP
    private final boolean includesBeef;   // WHETHER PACKAGE INCLUDES PREMIUM BEEF CUTS

    // ==============================================================================
    // CONSTRUCTOR
    // ==============================================================================
    SetMeal(String code, String title, String description, boolean includesCheese, boolean includesBeef) {
        this.code = code;
        this.title = title;
        this.description = description;
        this.includesCheese = includesCheese;
        this.includesBeef = includesBeef;
    }

    // ==============================================================================
    // PACKAGE PROPERTY GETTERS
    // ==============================================================================

    public String getCode() {
        return code;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public boolean hasCheese() {
        return includesCheese;
    }

    public boolean hasBeef() {
        return includesBeef;
    }

    // ==============================================================================
    // DYNAMIC PRICING CONFIGURATION (DEFAULT RATES)
    // ==============================================================================
    private static int priceSetA = 499; // DEFAULT PRICE FOR SET A (PHP 499)
    private static int priceSetB = 549; // DEFAULT PRICE FOR SET B (PHP 549)
    private static int priceSetC = 599; // DEFAULT PRICE FOR SET C (PHP 599)

    // TO UPDATE BASE PRICES DYNAMICALLY FROM ADMIN DASHBOARD
    public static void updatePrices(int a, int b, int c) {
        if (a > 0) priceSetA = a;
        if (b > 0) priceSetB = b;
        if (c > 0) priceSetC = c;
    }

    public static int getPriceSetA() { return priceSetA; }
    public static int getPriceSetB() { return priceSetB; }
    public static int getPriceSetC() { return priceSetC; }

    // TO RETRIEVE THE PRICE PER PAX FOR THE CURRENT SET
    public int getPricePerPax() {
        switch (this) {
            case SET_A: return priceSetA;
            case SET_B: return priceSetB;
            case SET_C: return priceSetC;
            default: return priceSetA;
        }
    }

    // ==============================================================================
    // PACKAGE RANKING & VALIDATION (PREVENT DOWNGRADING)
    // ==============================================================================

    // TO GET TIER RANK (1 = Set A, 2 = Set B, 3 = Set C)
    public int getRank() {
        switch (this) {
            case SET_A: return 1;
            case SET_B: return 2;
            case SET_C: return 3;
            default: return 1;
        }
    }

    // TO PREVENT ILLEGAL DOWNGRADES DURING ACTIVE DINING
    public boolean isDowngradeFrom(SetMeal other) {
        if (other == null) return false;
        return this.getRank() < other.getRank();
    }

    // ==============================================================================
    // STARTER PLATTER GENERATION
    // ==============================================================================

    /**
     * TO GENERATE INITIAL FOOD SERVING PLATTERS BASED ON HEADCOUNT (PAX)
     * Automatically adjusts portions based on party size.
     */
    public List<String> getInitialStarterItems(int headCount) {
        int pax = Math.max(1, headCount);
        List<String> items = new ArrayList<>();
        items.add(pax + "x Plain Pork Belly (Samgyupsal)");
        items.add(pax + "x Spicy Pork (Yangnyeom Bulgogi)");
        items.add(pax + "x Sweet Soy Marinated Pork");
        if (hasBeef()) {
            items.add(pax + "x Plain Beef Samgyup (Woosamgyup)");
            items.add(pax + "x Sweet Marinated Beef (Bulgogi)");
        }
        if (hasCheese()) {
            items.add("1x Cheese Dip");
        }
        items.add("1x Fresh Lettuce Basket (Sangchu)");
        items.add("1x Kimchi");
        items.add(pax + "x Steamed White Rice (Bap)");
        items.add("1x Ssamjang & Sesame Oil Dip");
        return items;
    }

    // ==============================================================================
    // UTILITY: PARSE ENUM FROM STRING
    // ==============================================================================
    public static SetMeal fromString(String val) {
        if (val == null) return SET_A;
        for (SetMeal set : values()) {
            if (set.name().equalsIgnoreCase(val) || set.code.equalsIgnoreCase(val)) {
                return set;
            }
        }
        return SET_A;
    }
}
