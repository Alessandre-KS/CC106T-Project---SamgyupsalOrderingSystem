/*
 * Project: Samgyupsal Ordering System
 * Package: com.example.samgyupsalorderingsystem
 * Course: CC106 Application Development & Emerging Technologies
 * Description: Manages the 1-hour dining countdown timer, session extensions, and checkout state.
 * Author: Maew
 */

package com.example.samgyupsalorderingsystem;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class TableTimerManager {

    // ==============================================================================
    // TIME CONSTANTS
    // ==============================================================================
    public static final long ONE_HOUR_MILLIS = 60 * 60 * 1000L; // STANDARD DINING SESSION: 1 HOUR (3,600,000 MS)

    // ==============================================================================
    // SINGLETON INSTANCE & THREAD-SAFE SESSION MAPS
    // ==============================================================================
    private static TableTimerManager instance;

    // MAPS STORAGE BY TABLE CODE KEY (e.g. "TABLE 1")
    private final Map<String, Long> tableExpiryTimes = new ConcurrentHashMap<>();
    private final Map<String, Long> pausedRemainingMillis = new ConcurrentHashMap<>();
    private final Map<String, Long> pendingExtensionMillis = new ConcurrentHashMap<>();
    private final Map<String, Integer> tableExtensionFees = new ConcurrentHashMap<>();
    private final Set<String> checkedOutTables = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    private TableTimerManager() {}

    // TO GET THE SINGLETON INSTANCE
    public static synchronized TableTimerManager getInstance() {
        if (instance == null) {
            instance = new TableTimerManager();
        }
        return instance;
    }

    // ==============================================================================
    // HELPER LOOKUPS (NULL-SAFE UNBOXING)
    // ==============================================================================

    // TO SAFELY GET PENDING EXTENSION TIME WITHOUT NULL-POINTER WARNINGS
    private long getPendingMillis(String key) {
        Long extra = pendingExtensionMillis.get(key);
        return extra != null ? extra : 0L;
    }

    // TO SAFELY GET ACCUMULATED EXTENSION FEE
    private int getTableFee(String key) {
        Integer fee = tableExtensionFees.get(key);
        return fee != null ? fee : 0;
    }

    // TO NORMALIZE TABLE CODE FOR MAP KEY LOOKUPS
    private String normalizeKey(String tableCode) {
        if (tableCode == null || tableCode.trim().isEmpty()) {
            return "";
        }
        String formatted = AuthManager.formatTableCode(tableCode);
        return (formatted != null ? formatted : tableCode).trim().toUpperCase(Locale.US);
    }

    // ==============================================================================
    // TIMER ACTIVATION & SYNCHRONIZATION
    // ==============================================================================

    /**
     * TO OFFICIALLY START 1-HOUR DINING TIMER
     * Triggered when floor staff delivers the first food platter to the customer.
     * Subsequent calls for the same table are ignored to prevent timer resets.
     */
    public synchronized boolean startTimer(String tableCode) {
        String key = normalizeKey(tableCode);
        if (key.isEmpty()) {
            return false;
        }
        if (!tableExpiryTimes.containsKey(key)) {
            checkedOutTables.remove(key);
            pausedRemainingMillis.remove(key);
            long pendingExtra = getPendingMillis(key);
            tableExpiryTimes.put(key, System.currentTimeMillis() + ONE_HOUR_MILLIS + pendingExtra);
            pendingExtensionMillis.remove(key);
            return true;
        }
        return false;
    }

    // TO SYNCHRONIZE TIMER EXPIRY FROM CENTRAL BACKEND DATABASE
    public synchronized void syncTimer(String tableCode, long remainingMillis) {
        syncTimer(tableCode, remainingMillis, false);
    }

    // TO SYNCHRONIZE TIMER EXPIRY AND PAUSE STATE FROM CENTRAL BACKEND DATABASE
    public synchronized void syncTimer(String tableCode, long remainingMillis, boolean isPaused) {
        String key = normalizeKey(tableCode);
        if (key.isEmpty()) {
            return;
        }
        checkedOutTables.remove(key);
        long safeRemaining = Math.max(0L, remainingMillis);
        tableExpiryTimes.put(key, System.currentTimeMillis() + safeRemaining);
        if (isPaused) {
            pausedRemainingMillis.put(key, safeRemaining);
        } else {
            pausedRemainingMillis.remove(key);
        }
        pendingExtensionMillis.remove(key);
    }

    // TO PAUSE A RUNNING TABLE TIMER (e.g. IN CASE OF ACCIDENT OR EMERGENCY)
    public synchronized boolean pauseTimer(String tableCode) {
        String key = normalizeKey(tableCode);
        if (key.isEmpty() || checkedOutTables.contains(key) || !tableExpiryTimes.containsKey(key)) {
            return false;
        }
        if (pausedRemainingMillis.containsKey(key)) {
            return false;
        }
        long remaining = getRemainingMillis(tableCode);
        pausedRemainingMillis.put(key, remaining);
        return true;
    }

    // TO RESUME A PAUSED TABLE TIMER WITH ITS PRESERVED REMAINING TIME
    public synchronized boolean resumeTimer(String tableCode) {
        String key = normalizeKey(tableCode);
        if (key.isEmpty()) {
            return false;
        }
        Long remaining = pausedRemainingMillis.remove(key);
        if (remaining == null) {
            return false;
        }
        tableExpiryTimes.put(key, System.currentTimeMillis() + Math.max(0L, remaining));
        return true;
    }

    // TO CHECK IF TIMER IS CURRENTLY PAUSED FOR A TABLE
    public boolean isTimerPaused(String tableCode) {
        String key = normalizeKey(tableCode);
        return !key.isEmpty() && pausedRemainingMillis.containsKey(key);
    }

    // TO CHECK IF TIMER HAS BEEN STARTED FOR A TABLE
    public boolean isTimerStarted(String tableCode) {
        String key = normalizeKey(tableCode);
        if (key.isEmpty()) return false;
        return tableExpiryTimes.containsKey(key);
    }

    // ==============================================================================
    // TIME EXTENSION METHODS (+15m, +30m, +1h)
    // ==============================================================================

    /**
     * TO EXTEND DINING TIME FOR A GIVEN TABLE
     * If active: adds additionalMillis to remaining countdown.
     * If expired: grants additionalMillis starting from now.
     * If not yet started: queues additionalMillis to add when food is delivered.
     */
    public synchronized void extendTime(String tableCode, long additionalMillis) {
        String key = normalizeKey(tableCode);
        if (key.isEmpty() || additionalMillis <= 0) {
            return;
        }
        if (!tableExpiryTimes.containsKey(key)) {
            long currentPending = getPendingMillis(key);
            pendingExtensionMillis.put(key, currentPending + additionalMillis);
        } else if (pausedRemainingMillis.containsKey(key)) {
            Long pausedLeft = pausedRemainingMillis.get(key);
            long basePaused = pausedLeft != null ? pausedLeft : 0L;
            pausedRemainingMillis.put(key, basePaused + additionalMillis);
        } else {
            long now = System.currentTimeMillis();
            Long exp = tableExpiryTimes.get(key);
            long currentExpiry = exp != null ? exp : 0L;
            long base = Math.max(now, currentExpiry);
            tableExpiryTimes.put(key, base + additionalMillis);
        }
    }

    // TO EXTEND DINING TIME AND ACCUMULATE THE ASSOCIATED EXTENSION FEE
    public synchronized void extendTime(String tableCode, long additionalMillis, int fee) {
        extendTime(tableCode, additionalMillis);
        if (fee > 0) {
            String key = normalizeKey(tableCode);
            if (!key.isEmpty()) {
                int currentFee = getTableFee(key);
                tableExtensionFees.put(key, currentFee + fee);
            }
        }
    }

    // TO GET TOTAL ACCUMULATED EXTENSION CHARGES FOR BILLING
    public int getExtensionFee(String tableCode) {
        String key = normalizeKey(tableCode);
        if (key.isEmpty()) return 0;
        return getTableFee(key);
    }

    // ==============================================================================
    // TIME COUNTDOWN & FORMATTING
    // ==============================================================================

    // TO CALCULATE REMAINING MILLISECONDS LEFT IN DINING SESSION
    public long getRemainingMillis(String tableCode) {
        String key = normalizeKey(tableCode);
        if (pausedRemainingMillis.containsKey(key)) {
            Long pausedLeft = pausedRemainingMillis.get(key);
            return pausedLeft != null ? Math.max(0L, pausedLeft) : 0L;
        }
        if (!tableExpiryTimes.containsKey(key)) {
            long pendingExtra = getPendingMillis(key);
            return ONE_HOUR_MILLIS + pendingExtra;
        }
        Long expiry = tableExpiryTimes.get(key);
        if (expiry == null) {
            return ONE_HOUR_MILLIS;
        }
        return Math.max(0, expiry - System.currentTimeMillis());
    }

    // TO CHECK IF TABLE HAS EXCEEDED ITS DINING TIME LIMIT
    public boolean isExpired(String tableCode) {
        return !isTimerPaused(tableCode) && isTimerStarted(tableCode) && getRemainingMillis(tableCode) <= 0;
    }

    // TO FORMAT REMAINING TIME INTO DIGITAL CLOCK (MM:SS)
    public String getFormattedRemainingTime(String tableCode) {
        long remaining = getRemainingMillis(tableCode);
        long totalSeconds = remaining / 1000;
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        return String.format(Locale.US, "%02d:%02d", minutes, seconds);
    }

    // ==============================================================================
    // CHECKOUT & TABLE RESET
    // ==============================================================================

    // TO COMPLETE CHECKOUT FOR A TABLE AND END ITS SESSION
    public synchronized void checkoutTable(String tableCode) {
        String key = normalizeKey(tableCode);
        if (!key.isEmpty()) {
            tableExpiryTimes.remove(key);
            pausedRemainingMillis.remove(key);
            pendingExtensionMillis.remove(key);
            tableExtensionFees.remove(key);
            checkedOutTables.add(key);
        }
    }

    // TO CHECK IF TABLE IS CURRENTLY CHECKED OUT
    public boolean isTableCheckedOut(String tableCode) {
        String key = normalizeKey(tableCode);
        return !key.isEmpty() && checkedOutTables.contains(key);
    }

    // TO RESET A TABLE SO NEW DINERS CAN OCCUPY IT
    public synchronized void resetTable(String tableCode) {
        String key = normalizeKey(tableCode);
        if (!key.isEmpty()) {
            tableExpiryTimes.remove(key);
            pausedRemainingMillis.remove(key);
            pendingExtensionMillis.remove(key);
            tableExtensionFees.remove(key);
            checkedOutTables.remove(key);
        }
    }

    // TO RESET ALL TABLES (END OF DAY CLEANUP)
    public synchronized void resetAll() {
        tableExpiryTimes.clear();
        pausedRemainingMillis.clear();
        pendingExtensionMillis.clear();
        tableExtensionFees.clear();
        checkedOutTables.clear();
    }
}
