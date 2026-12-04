/*
 * Project: Samgyupsal Ordering System
 * Package: com.example.samgyupsalorderingsystem
 * Course: CC106 Application Development & Emerging Technologies
 * Description: Central dynamic configuration for ingredient availability, custom packages/dishes,
 *              table zones (Indoor/Outdoor/VIP), per-table guest limits, and PWD/Senior discounts.
 * Author: Maew
 */

package com.example.samgyupsalorderingsystem;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Singleton managing restaurant operational configurations:
 * - Ingredient availability (Admin can mark any dish/ingredient Not Available)
 * - Custom side dishes / meats and custom Set Meal packages added by Owner/Admin
 * - Named table zones (Indoor, Outdoor, VIP) and max guest limits per table
 * - PWD / Senior Citizen 20% discount computation helpers
 *
 * @author Maew
 */
public class RestaurantConfigManager {

    // ==============================================================================
    // CONSTANTS & BUILT-IN MENU DEFINITIONS
    // ==============================================================================
    private static final String PREFS_NAME = "samgyup_restaurant_config";
    private static final String PREFS_KEY_JSON = "config_json";

    public static final List<String> DEFAULT_INGREDIENTS = Collections.unmodifiableList(Arrays.asList(
            "Plain Pork Belly (Samgyupsal)",
            "Spicy Pork (Yangnyeom Bulgogi)",
            "Sweet Soy Marinated Pork",
            "Plain Beef Samgyup (Woosamgyup)",
            "Sweet Marinated Beef (Bulgogi)",
            "Fresh Lettuce Basket (Sangchu)",
            "Kimchi",
            "Sweet Marble Potatoes (Gamja Jorim)",
            "Korean Japchae (Glass Noodles)",
            "Scallion Green Onion Salad (Pamuchim)",
            "Steamed White Rice (Bap)",
            "Ssamjang & Sesame Oil Dip",
            "Cheese Dip"
    ));

    // ==============================================================================
    // DATA MODELS
    // ==============================================================================

    // CUSTOM SIDE DISH OR MEAT ADDED BY OWNER/ADMIN
    public static class CustomMenuItem {
        public final String name;
        public final String description;
        public final String category;   // "MEAT", "SIDE", or "EXTRA"
        public final String minSetCode; // "ALL", "SET_B", "SET_C", or custom set code

        public CustomMenuItem(String name, String description, String category, String minSetCode) {
            this.name = name != null ? name.trim() : "";
            this.description = description != null ? description.trim() : "";
            this.category = (category != null && !category.trim().isEmpty())
                    ? category.trim().toUpperCase(Locale.US) : "SIDE";
            this.minSetCode = (minSetCode != null && !minSetCode.trim().isEmpty())
                    ? minSetCode.trim() : "ALL";
        }
    }

    // CUSTOM SET MEAL PACKAGE ADDED BY OWNER/ADMIN
    public static class CustomSetPackage {
        public final String code;        // e.g. "SET MEAL D"
        public final String title;       // e.g. "Seafood & Wagyu Unlimited"
        public final String description; // Included dishes description
        public final int pricePerPax;    // Price per person in PHP
        public final boolean includesCheese;
        public final boolean includesBeef;
        public final int rank;           // 4+ (higher than SET_C rank 3)

        public CustomSetPackage(String code, String title, String description,
                                int pricePerPax, boolean includesCheese, boolean includesBeef, int rank) {
            this.code = code != null ? code.trim() : "";
            this.title = title != null ? title.trim() : "";
            this.description = description != null ? description.trim() : "";
            this.pricePerPax = Math.max(1, pricePerPax);
            this.includesCheese = includesCheese;
            this.includesBeef = includesBeef;
            this.rank = Math.max(4, rank);
        }
    }

    // NAMED TABLE ZONE & GUEST LIMIT CONFIGURATION
    public static class TableConfig {
        public final String tableCode;
        public String zone;    // "Indoor", "Outdoor", "VIP"
        public int maxGuests;  // Limit per table

        public TableConfig(String tableCode, String zone, int maxGuests) {
            this.tableCode = tableCode;
            this.zone = (zone != null && !zone.trim().isEmpty()) ? zone.trim() : "Indoor";
            this.maxGuests = Math.max(1, maxGuests);
        }
    }

    // ==============================================================================
    // SINGLETON STATE
    // ==============================================================================
    private static RestaurantConfigManager instance;

    private final Set<String> unavailableItems = new LinkedHashSet<>();
    private final List<CustomMenuItem> customItems = new ArrayList<>();
    private final List<CustomSetPackage> customSets = new ArrayList<>();
    private final Map<String, TableConfig> tableConfigs = new LinkedHashMap<>();

    private Context appContext;

    private RestaurantConfigManager() {
        loadDefaultTables();
    }

    public static synchronized RestaurantConfigManager getInstance() {
        if (instance == null) {
            instance = new RestaurantConfigManager();
        }
        return instance;
    }

    // INITIALIZE WITH APPLICATION CONTEXT TO PERSIST LOCALLY
    public synchronized void init(Context context) {
        if (context == null) return;
        this.appContext = context.getApplicationContext();
        try {
            SharedPreferences prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String saved = prefs.getString(PREFS_KEY_JSON, null);
            if (saved != null && !saved.trim().isEmpty()) {
                loadFromJson(new JSONObject(saved));
            }
        } catch (Exception ignored) {}
    }

    // RESET STATE TO DEFAULTS FOR ISOLATED UNIT TESTS
    public synchronized void resetToDefaultsForTesting() {
        unavailableItems.clear();
        customItems.clear();
        customSets.clear();
        loadDefaultTables();
    }

    private void loadDefaultTables() {
        tableConfigs.clear();
        tableConfigs.put("TABLE 1", new TableConfig("Table 1", "Indoor", 4));
        tableConfigs.put("TABLE 2", new TableConfig("Table 2", "Outdoor", 6));
        tableConfigs.put("TABLE 3", new TableConfig("Table 3", "VIP", 10));
        tableConfigs.put("TABLE 4", new TableConfig("Table 4", "Indoor", 4));
        tableConfigs.put("TABLE 5", new TableConfig("Table 5", "VIP", 8));
    }

    private void saveToPrefs() {
        if (appContext == null) return;
        try {
            SharedPreferences prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            prefs.edit().putString(PREFS_KEY_JSON, toJson().toString()).apply();
        } catch (Exception ignored) {}
    }

    // ==============================================================================
    // 1. INGREDIENT AVAILABILITY (MARK NOT AVAILABLE)
    // ==============================================================================

    private String normalizeItemKey(String name) {
        return name == null ? "" : name.trim().toLowerCase(Locale.US);
    }

    public synchronized boolean isItemAvailable(String itemName) {
        String key = normalizeItemKey(itemName);
        if (key.isEmpty()) return true;
        return !unavailableItems.contains(key);
    }

    public synchronized void setItemAvailable(String itemName, boolean available) {
        String key = normalizeItemKey(itemName);
        if (key.isEmpty()) return;
        if (available) {
            unavailableItems.remove(key);
        } else {
            unavailableItems.add(key);
        }
        saveToPrefs();
    }

    public synchronized Set<String> getUnavailableItems() {
        return new LinkedHashSet<>(unavailableItems);
    }

    public synchronized List<String> getAllIngredientNames() {
        List<String> all = new ArrayList<>(DEFAULT_INGREDIENTS);
        for (CustomMenuItem item : customItems) {
            boolean exists = false;
            for (String existing : all) {
                if (existing.equalsIgnoreCase(item.name)) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                all.add(item.name);
            }
        }
        return all;
    }

    // ==============================================================================
    // 2. CUSTOM SIDE DISHES & PACKAGES (OWNER MENU BUILDER)
    // ==============================================================================

    public synchronized List<CustomMenuItem> getCustomItems() {
        return new ArrayList<>(customItems);
    }

    public synchronized void addCustomItem(CustomMenuItem item) {
        if (item == null || item.name.isEmpty()) return;
        customItems.removeIf(existing -> existing.name.equalsIgnoreCase(item.name));
        customItems.add(item);
        saveToPrefs();
    }

    public synchronized void removeCustomItem(String name) {
        if (name == null) return;
        customItems.removeIf(existing -> existing.name.equalsIgnoreCase(name.trim()));
        unavailableItems.remove(normalizeItemKey(name));
        saveToPrefs();
    }

    public synchronized List<CustomSetPackage> getCustomSets() {
        return new ArrayList<>(customSets);
    }

    public synchronized void addCustomSet(CustomSetPackage pkg) {
        if (pkg == null || pkg.code.isEmpty()) return;
        customSets.removeIf(existing -> existing.code.equalsIgnoreCase(pkg.code));
        customSets.add(pkg);
        saveToPrefs();
    }

    public synchronized void removeCustomSet(String code) {
        if (code == null) return;
        customSets.removeIf(existing -> existing.code.equalsIgnoreCase(code.trim()));
        saveToPrefs();
    }

    public synchronized CustomSetPackage findCustomSet(String setCode) {
        if (setCode == null || setCode.trim().isEmpty()) return null;
        String target = setCode.trim();
        for (CustomSetPackage pkg : customSets) {
            if (pkg.code.equalsIgnoreCase(target)) {
                return pkg;
            }
        }
        return null;
    }

    // UNIFIED SET PACKAGE LOOKUPS (HANDLES BOTH BUILT-IN AND CUSTOM PACKAGES)
    public synchronized String getSetDisplayCode(String setCode) {
        CustomSetPackage custom = findCustomSet(setCode);
        if (custom != null) return custom.code;
        return SetMeal.fromString(setCode).getCode();
    }

    public synchronized String getSetTitle(String setCode) {
        CustomSetPackage custom = findCustomSet(setCode);
        if (custom != null) return custom.title;
        return SetMeal.fromString(setCode).getTitle();
    }

    public synchronized int getSetPricePerPax(String setCode) {
        CustomSetPackage custom = findCustomSet(setCode);
        if (custom != null) return custom.pricePerPax;
        return SetMeal.fromString(setCode).getPricePerPax();
    }

    public synchronized boolean setIncludesCheese(String setCode) {
        CustomSetPackage custom = findCustomSet(setCode);
        if (custom != null) return custom.includesCheese;
        return SetMeal.fromString(setCode).hasCheese();
    }

    public synchronized boolean setIncludesBeef(String setCode) {
        CustomSetPackage custom = findCustomSet(setCode);
        if (custom != null) return custom.includesBeef;
        return SetMeal.fromString(setCode).hasBeef();
    }

    public synchronized int getSetRank(String setCode) {
        CustomSetPackage custom = findCustomSet(setCode);
        if (custom != null) return custom.rank;
        return SetMeal.fromString(setCode).getRank();
    }

    public synchronized boolean isSetDowngrade(String targetSetCode, String currentSetCode) {
        if (currentSetCode == null || currentSetCode.trim().isEmpty()) return false;
        return getSetRank(targetSetCode) < getSetRank(currentSetCode);
    }

    public synchronized boolean isItemAllowedForSet(String minSetCode, String activeSetCode) {
        if (minSetCode == null || minSetCode.trim().isEmpty() || "ALL".equalsIgnoreCase(minSetCode.trim())) {
            return true;
        }
        return getSetRank(activeSetCode) >= getSetRank(minSetCode);
    }

    // ==============================================================================
    // 3. NAMED TABLE ZONES (INDOOR / OUTDOOR / VIP) & GUEST LIMITS
    // ==============================================================================

    private String normalizeTableKey(String tableCode) {
        if (tableCode == null || tableCode.trim().isEmpty()) return "";
        String formatted = AuthManager.formatTableCode(tableCode);
        return (formatted != null ? formatted : tableCode).trim().toUpperCase(Locale.US);
    }

    public synchronized List<TableConfig> getTableConfigs() {
        return new ArrayList<>(tableConfigs.values());
    }

    public synchronized void updateTableConfig(String tableCode, String zone, int maxGuests) {
        String key = normalizeTableKey(tableCode);
        if (key.isEmpty()) return;
        String displayCode = AuthManager.formatTableCode(tableCode);
        if (displayCode == null) displayCode = tableCode.trim();
        TableConfig existing = tableConfigs.get(key);
        if (existing != null) {
            existing.zone = (zone != null && !zone.trim().isEmpty()) ? zone.trim() : existing.zone;
            existing.maxGuests = Math.max(1, maxGuests);
        } else {
            tableConfigs.put(key, new TableConfig(displayCode, zone, maxGuests));
        }
        saveToPrefs();
    }

    public synchronized String getTableZone(String tableCode) {
        String key = normalizeTableKey(tableCode);
        TableConfig cfg = tableConfigs.get(key);
        if (cfg != null) return cfg.zone;
        if (key.contains("VIP")) return "VIP";
        if (key.contains("OUTDOOR")) return "Outdoor";
        return "Indoor";
    }

    public synchronized String getTableDisplayName(String tableCode) {
        if (tableCode == null || tableCode.trim().isEmpty()) return "Table 1 (Indoor)";
        String formatted = AuthManager.formatTableCode(tableCode);
        String base = formatted != null ? formatted : tableCode.trim();
        String zone = getTableZone(base);
        if (base.toUpperCase(Locale.US).contains(zone.toUpperCase(Locale.US))) {
            return base;
        }
        return base + " (" + zone + ")";
    }

    public synchronized int getMaxGuestsForTable(String tableCode) {
        String key = normalizeTableKey(tableCode);
        TableConfig cfg = tableConfigs.get(key);
        if (cfg != null) return cfg.maxGuests;
        if (key.contains("VIP")) return 10;
        if (key.contains("OUTDOOR")) return 6;
        if (key.contains("INDOOR")) return 4;
        return 6;
    }

    // ==============================================================================
    // 4. PWD & SENIOR CITIZEN 20% DISCOUNT CALCULATIONS
    // ==============================================================================

    /**
     * Computes 20% discount for eligible PWD / Senior Citizen guests at the table.
     * Formula: validDiscountPax * pricePerPax * 0.20 (rounded to nearest peso).
     */
    public static int calculatePwdSeniorDiscount(int headCount, int pwdSeniorCount, int pricePerPax) {
        int safeHead = Math.max(1, headCount);
        int validDiscount = Math.max(0, Math.min(safeHead, pwdSeniorCount));
        if (validDiscount == 0 || pricePerPax <= 0) return 0;
        return (int) Math.round(validDiscount * pricePerPax * 0.20);
    }

    /**
     * Computes final checkout bill after PWD/Senior discount and time extension fees.
     */
    public static int calculateFinalBill(int headCount, int pwdSeniorCount, int pricePerPax, int extensionFee) {
        int safeHead = Math.max(1, headCount);
        int baseBill = safeHead * Math.max(0, pricePerPax);
        int discount = calculatePwdSeniorDiscount(safeHead, pwdSeniorCount, pricePerPax);
        return Math.max(0, baseBill - discount + Math.max(0, extensionFee));
    }

    // ==============================================================================
    // JSON SERIALIZATION FOR BACKEND SYNC & PREFERENCES
    // ==============================================================================

    public synchronized JSONObject toJson() {
        JSONObject root = new JSONObject();
        try {
            JSONArray unavailArr = new JSONArray();
            for (String item : unavailableItems) {
                unavailArr.put(item);
            }
            root.put("unavailableItems", unavailArr);

            JSONArray customItemsArr = new JSONArray();
            for (CustomMenuItem item : customItems) {
                JSONObject obj = new JSONObject();
                obj.put("name", item.name);
                obj.put("description", item.description);
                obj.put("category", item.category);
                obj.put("minSetCode", item.minSetCode);
                customItemsArr.put(obj);
            }
            root.put("customItems", customItemsArr);

            JSONArray customSetsArr = new JSONArray();
            for (CustomSetPackage pkg : customSets) {
                JSONObject obj = new JSONObject();
                obj.put("code", pkg.code);
                obj.put("title", pkg.title);
                obj.put("description", pkg.description);
                obj.put("pricePerPax", pkg.pricePerPax);
                obj.put("includesCheese", pkg.includesCheese);
                obj.put("includesBeef", pkg.includesBeef);
                obj.put("rank", pkg.rank);
                customSetsArr.put(obj);
            }
            root.put("customSets", customSetsArr);

            JSONArray tableArr = new JSONArray();
            for (TableConfig cfg : tableConfigs.values()) {
                JSONObject obj = new JSONObject();
                obj.put("tableCode", cfg.tableCode);
                obj.put("zone", cfg.zone);
                obj.put("maxGuests", cfg.maxGuests);
                tableArr.put(obj);
            }
            root.put("tableConfigs", tableArr);
        } catch (Exception ignored) {}
        return root;
    }

    public synchronized void loadFromJson(JSONObject root) {
        if (root == null) return;
        try {
            if (root.has("unavailableItems")) {
                unavailableItems.clear();
                JSONArray arr = root.getJSONArray("unavailableItems");
                for (int i = 0; i < arr.length(); i++) {
                    String key = normalizeItemKey(arr.optString(i));
                    if (!key.isEmpty()) unavailableItems.add(key);
                }
            }
            if (root.has("customItems")) {
                customItems.clear();
                JSONArray arr = root.getJSONArray("customItems");
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.optJSONObject(i);
                    if (obj != null) {
                        String name = obj.optString("name");
                        if (!name.isEmpty()) {
                            customItems.add(new CustomMenuItem(
                                    name,
                                    obj.optString("description"),
                                    obj.optString("category", "SIDE"),
                                    obj.optString("minSetCode", "ALL")
                            ));
                        }
                    }
                }
            }
            if (root.has("customSets")) {
                customSets.clear();
                JSONArray arr = root.getJSONArray("customSets");
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.optJSONObject(i);
                    if (obj != null) {
                        String code = obj.optString("code");
                        if (!code.isEmpty()) {
                            customSets.add(new CustomSetPackage(
                                    code,
                                    obj.optString("title"),
                                    obj.optString("description"),
                                    obj.optInt("pricePerPax", 649),
                                    obj.optBoolean("includesCheese", true),
                                    obj.optBoolean("includesBeef", true),
                                    obj.optInt("rank", 4 + i)
                            ));
                        }
                    }
                }
            }
            if (root.has("tableConfigs")) {
                JSONArray arr = root.getJSONArray("tableConfigs");
                if (arr.length() > 0) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject obj = arr.optJSONObject(i);
                        if (obj != null) {
                            String code = obj.optString("tableCode");
                            String zone = obj.optString("zone", "Indoor");
                            int max = obj.optInt("maxGuests", 4);
                            if (!code.isEmpty()) {
                                String key = normalizeTableKey(code);
                                tableConfigs.put(key, new TableConfig(code, zone, max));
                            }
                        }
                    }
                }
            }
            saveToPrefs();
        } catch (Exception ignored) {}
    }
}
