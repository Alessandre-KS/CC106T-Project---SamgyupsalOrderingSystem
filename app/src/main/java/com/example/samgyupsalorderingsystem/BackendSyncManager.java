/*
 * Project: Samgyupsal Ordering System
 * Package: com.example.samgyupsalorderingsystem
 * Course: CC106 Application Development & Emerging Technologies
 * Description: Manages real-time synchronization with Firebase Cloud Firestore.
 * Author: Maew
 */

package com.example.samgyupsalorderingsystem;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.WriteBatch;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages real-time cloud synchronization with Firebase Cloud Firestore.
 * Provides graceful fallback to local in-memory state if Firestore is unavailable.
 *
 * @author Maew
 */
public class BackendSyncManager {

    // ==============================================================================
    // CONFIGURATION & FIRESTORE COLLECTION CONSTANTS
    // ==============================================================================
    private static final String TAG = "BackendSyncManager";

    // LEGACY URL CONSTANT RETAINED FOR COMPATIBILITY
    public static String BASE_URL = "firebase://firestore";

    private static final String COL_ORDERS = "orders";
    private static final String COL_TABLE_SESSIONS = "table_sessions";
    private static final String COL_SERVICE_REQUESTS = "service_requests";
    private static final String COL_CONFIG = "config";

    private static final String DOC_PRICING = "pricing";
    private static final String DOC_AUTH = "auth";
    private static final String DOC_MENU = "menu";

    // ==============================================================================
    // SINGLETON INSTANCE & MAIN THREAD DISPATCHER
    // ==============================================================================
    private static BackendSyncManager instance;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Set<String> pendingOrderIds = Collections.newSetFromMap(new ConcurrentHashMap<>());

    private BackendSyncManager() {}

    // TO GET THE SINGLETON INSTANCE OF BACKEND SYNC MANAGER
    public static synchronized BackendSyncManager getInstance() {
        if (instance == null) {
            instance = new BackendSyncManager();
        }
        return instance;
    }

    // RETAINED COMPATIBILITY STUB
    public static void setBaseUrl(String url) {
        if (url != null && !url.trim().isEmpty()) {
            BASE_URL = url.trim();
        }
    }

    // SAFELY RETRIEVE FIRESTORE INSTANCE
    private FirebaseFirestore getDb() {
        try {
            return FirebaseFirestore.getInstance();
        } catch (Exception e) {
            Log.w(TAG, "Firestore unavailable: " + e.getMessage());
            return null;
        }
    }

    // NORMALIZE TABLE CODE TO A VALID FIRESTORE DOCUMENT ID
    private String tableDocId(String tableCode) {
        String norm = AuthManager.formatTableCode(tableCode);
        if (norm == null) norm = tableCode != null ? tableCode.trim() : "TABLE 1";
        return norm.trim().replace("/", "-").toUpperCase(Locale.US);
    }

    private void postComplete(Runnable onComplete) {
        if (onComplete != null) {
            mainHandler.post(onComplete);
        }
    }

    private long getLongValue(DocumentSnapshot doc, String field, long defaultVal) {
        Object val = doc.get(field);
        if (val instanceof Number) {
            return ((Number) val).longValue();
        }
        return defaultVal;
    }

    private int getIntValue(DocumentSnapshot doc, String field, int defaultVal) {
        Object val = doc.get(field);
        if (val instanceof Number) {
            return ((Number) val).intValue();
        }
        return defaultVal;
    }

    private boolean getBoolValue(DocumentSnapshot doc, String field, boolean defaultVal) {
        Boolean val = doc.getBoolean(field);
        return val != null ? val : defaultVal;
    }

    // ==============================================================================
    // ASYNCHRONOUS CALLBACK INTERFACES
    // ==============================================================================

    // CALLBACK FOR TABLE TIMER SYNCHRONIZATION
    public interface TimerCallback {
        void onTimerSync(boolean started, long remainingMillis, String formattedTime, boolean expired);
    }

    // CALLBACK FOR SINGLE TABLE OCCUPANCY VERIFICATION
    public interface TableOccupiedCallback {
        void onResult(boolean isOccupied);
    }

    // CALLBACK FOR RETRIEVING ALL CURRENTLY OCCUPIED TABLES
    public interface OccupiedTablesCallback {
        void onResult(Set<String> occupiedTables);
    }

    // ==============================================================================
    // TABLE OCCUPANCY VERIFICATION
    // ==============================================================================

    /**
     * TO CHECK IF A GIVEN TABLE IS OCCUPIED (FIRST QUERIES FIRESTORE, FALLS BACK TO LOCAL)
     */
    public void checkTableOccupied(String tableCode, TableOccupiedCallback callback) {
        String norm = AuthManager.formatTableCode(tableCode);
        if (norm == null) norm = tableCode != null ? tableCode.trim() : "";
        final String targetNorm = norm;
        final String docId = tableDocId(norm);

        FirebaseFirestore db = getDb();
        if (db == null) {
            boolean localOccupied = isLocallyOccupied(targetNorm);
            mainHandler.post(() -> {
                if (callback != null) callback.onResult(localOccupied);
            });
            return;
        }

        db.collection(COL_TABLE_SESSIONS).document(docId).get()
                .addOnSuccessListener(sessDoc -> {
                    boolean timerStarted = sessDoc.exists() && getBoolValue(sessDoc, "timerStarted", false);
                    boolean isCheckedOut = sessDoc.exists() && getBoolValue(sessDoc, "isCheckedOut", false);
                    if (isCheckedOut) {
                        mainHandler.post(() -> {
                            if (callback != null) callback.onResult(false);
                        });
                        return;
                    }
                    db.collection(COL_ORDERS).get()
                            .addOnSuccessListener(orderSnap -> {
                                int activeOrders = 0;
                                for (DocumentSnapshot doc : orderSnap.getDocuments()) {
                                    String t = doc.getString("tableCode");
                                    String st = doc.getString("status");
                                    if (t != null && t.trim().equalsIgnoreCase(targetNorm)
                                            && !"CHECKED_OUT".equalsIgnoreCase(st)) {
                                        activeOrders++;
                                    }
                                }
                                boolean occupied = activeOrders > 0 || timerStarted;
                                mainHandler.post(() -> {
                                    if (callback != null) callback.onResult(occupied);
                                });
                            })
                            .addOnFailureListener(e -> {
                                boolean occupied = timerStarted || isLocallyOccupied(targetNorm);
                                mainHandler.post(() -> {
                                    if (callback != null) callback.onResult(occupied);
                                });
                            });
                })
                .addOnFailureListener(e -> {
                    boolean localOccupied = isLocallyOccupied(targetNorm);
                    mainHandler.post(() -> {
                        if (callback != null) callback.onResult(localOccupied);
                    });
                });
    }

    private boolean isLocallyOccupied(String norm) {
        return OrderRepository.getInstance().hasInitialOrder(norm)
                || (TableTimerManager.getInstance().isTimerStarted(norm)
                && !TableTimerManager.getInstance().isTableCheckedOut(norm));
    }

    /**
     * TO FETCH THE SET OF ALL OCCUPIED TABLE CODES FROM CLOUD FIRESTORE
     */
    public void getOccupiedTables(OccupiedTablesCallback callback) {
        FirebaseFirestore db = getDb();
        if (db == null) {
            mainHandler.post(() -> {
                if (callback != null) callback.onResult(new HashSet<>());
            });
            return;
        }

        Set<String> occupied = new HashSet<>();
        db.collection(COL_ORDERS).get()
                .addOnSuccessListener(orderSnap -> {
                    for (DocumentSnapshot doc : orderSnap.getDocuments()) {
                        String st = doc.getString("status");
                        String t = doc.getString("tableCode");
                        if (t != null && !"CHECKED_OUT".equalsIgnoreCase(st)) {
                            addTableVariants(occupied, t);
                        }
                    }
                    db.collection(COL_TABLE_SESSIONS).get()
                            .addOnSuccessListener(sessSnap -> {
                                for (DocumentSnapshot doc : sessSnap.getDocuments()) {
                                    boolean started = getBoolValue(doc, "timerStarted", false);
                                    boolean checkedOut = getBoolValue(doc, "isCheckedOut", false);
                                    String t = doc.getString("tableCode");
                                    if (started && !checkedOut && t != null) {
                                        addTableVariants(occupied, t);
                                    }
                                }
                                mainHandler.post(() -> {
                                    if (callback != null) callback.onResult(occupied);
                                });
                            })
                            .addOnFailureListener(e -> mainHandler.post(() -> {
                                if (callback != null) callback.onResult(occupied);
                            }));
                })
                .addOnFailureListener(e -> mainHandler.post(() -> {
                    if (callback != null) callback.onResult(occupied);
                }));
    }

    private void addTableVariants(Set<String> set, String tableCode) {
        set.add(tableCode.trim().toUpperCase(Locale.US));
        String formatted = AuthManager.formatTableCode(tableCode);
        if (formatted != null) set.add(formatted.toUpperCase(Locale.US));
    }

    // ==============================================================================
    // ORDER SUBMISSION & DATABASE SYNCHRONIZATION
    // ==============================================================================

    /**
     * TO SEND A NEW CUSTOMER ORDER TO CLOUD FIRESTORE [orders] COLLECTION
     */
    public void sendOrder(BacksiteOrder order, Runnable onComplete) {
        FirebaseFirestore db = getDb();
        if (db == null || order == null) {
            postComplete(onComplete);
            return;
        }

        Map<String, Object> data = new HashMap<>();
        data.put("orderId", order.getOrderId());
        data.put("tableCode", order.getTableCode());
        data.put("headCount", order.getHeadCount());
        data.put("discountCount", order.getDiscountCount());
        data.put("setMeal", order.getSetMeal());
        data.put("items", order.getItems() != null ? new ArrayList<>(order.getItems()) : new ArrayList<>());
        data.put("isAddon", order.isAddon());
        data.put("status", "PREPARING");
        data.put("createdAt", System.currentTimeMillis());

        final String pendingKey = order.getOrderId() != null
                ? order.getOrderId().trim().toUpperCase(Locale.US) : "";
        if (!pendingKey.isEmpty()) pendingOrderIds.add(pendingKey);

        db.collection(COL_ORDERS).document(order.getOrderId()).set(data)
                .addOnCompleteListener(task -> {
                    if (!pendingKey.isEmpty()) pendingOrderIds.remove(pendingKey);
                    if (!task.isSuccessful()) {
                        Log.w(TAG, "sendOrder failed: " + task.getException());
                    } else if (!order.isAddon() && order.getTableCode() != null && !order.getTableCode().trim().isEmpty()) {
                        clearSessionAndRequestsInFirestore(db, order.getTableCode(), null);
                        postComplete(onComplete);
                        return;
                    }
                    postComplete(onComplete);
                });
    }

    /**
     * TO SYNC ALL ORDERS FROM CLOUD FIRESTORE INTO IN-MEMORY REPOSITORY
     */
    public void syncOrders(Runnable onComplete) {
        FirebaseFirestore db = getDb();
        if (db == null) {
            postComplete(onComplete);
            return;
        }

        db.collection(COL_ORDERS).orderBy("createdAt", Query.Direction.ASCENDING).get()
                .addOnSuccessListener(snapshot -> {
                    Set<String> serverIds = new HashSet<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        String id = doc.getString("orderId");
                        if (id == null || id.isEmpty()) id = doc.getId();
                        serverIds.add(id.toUpperCase(Locale.US));

                        String table = doc.getString("tableCode");
                        if (table == null) table = "Table 1";
                        int head = getIntValue(doc, "headCount", 2);
                        int discount = getIntValue(doc, "discountCount", 0);
                        String set = doc.getString("setMeal");
                        if (set == null) set = "SET MEAL A";
                        boolean addon = getBoolValue(doc, "isAddon", false);
                        String statusStr = doc.getString("status");
                        if (statusStr == null) statusStr = "PREPARING";

                        List<String> items = new ArrayList<>();
                        Object rawItems = doc.get("items");
                        if (rawItems instanceof List<?>) {
                            for (Object entry : (List<?>) rawItems) {
                                if (entry != null) items.add(String.valueOf(entry));
                            }
                        }

                        BacksiteOrder existing = OrderRepository.getInstance().findById(id);
                        if (existing == null) {
                            BacksiteOrder newOrder = OrderRepository.getInstance()
                                    .createOrderWithId(id, table, head, set, items, addon, discount);
                            applyStatusString(newOrder, statusStr);
                        } else if (!existing.getTableCode().equalsIgnoreCase(table)) {
                            OrderRepository.getInstance().removeOrder(id);
                            BacksiteOrder replaced = OrderRepository.getInstance()
                                    .createOrderWithId(id, table, head, set, items, addon, discount);
                            applyStatusString(replaced, statusStr);
                        } else {
                            existing.setDiscountCount(discount);
                            if ("READY_FOR_PICKUP".equalsIgnoreCase(statusStr) && existing.isPreparing()) {
                                existing.markReady();
                            } else if ("SERVED".equalsIgnoreCase(statusStr) && !existing.isServed() && !existing.isCheckedOut()) {
                                existing.markServed();
                            } else if ("CHECKED_OUT".equalsIgnoreCase(statusStr) && !existing.isCheckedOut()) {
                                existing.markCheckedOut();
                            }
                        }
                    }

                    // Remove local orders no longer on server (preserving in-flight creates)
                    List<String> toRemove = new ArrayList<>();
                    for (BacksiteOrder local : OrderRepository.getInstance().getAllOrders()) {
                        String localKey = local.getOrderId().toUpperCase(Locale.US);
                        if (!serverIds.contains(localKey) && !pendingOrderIds.contains(localKey)) {
                            toRemove.add(local.getOrderId());
                        }
                    }
                    for (String remId : toRemove) {
                        OrderRepository.getInstance().removeOrder(remId);
                    }

                    postComplete(onComplete);
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "syncOrders failed: " + e.getMessage());
                    postComplete(onComplete);
                });
    }

    private void applyStatusString(BacksiteOrder order, String statusStr) {
        if ("READY_FOR_PICKUP".equalsIgnoreCase(statusStr)) order.markReady();
        else if ("SERVED".equalsIgnoreCase(statusStr)) order.markServed();
        else if ("CHECKED_OUT".equalsIgnoreCase(statusStr)) order.markCheckedOut();
    }

    // ==============================================================================
    // ORDER STATUS TRANSITIONS (KITCHEN & FLOOR WORKFLOW)
    // ==============================================================================

    // TO MARK ORDER AS READY FOR PICKUP IN FIRESTORE
    public void markOrderReady(String orderId, Runnable onComplete) {
        FirebaseFirestore db = getDb();
        if (db == null || orderId == null) {
            postComplete(onComplete);
            return;
        }
        db.collection(COL_ORDERS).document(orderId)
                .update("status", "READY_FOR_PICKUP")
                .addOnCompleteListener(t -> postComplete(onComplete));
    }

    // TO MARK ORDER AS SERVED / DELIVERED & START 1-HOUR TABLE TIMER IN FIRESTORE
    public void markOrderDelivered(String orderId, Runnable onComplete) {
        FirebaseFirestore db = getDb();
        if (db == null || orderId == null) {
            postComplete(onComplete);
            return;
        }
        db.collection(COL_ORDERS).document(orderId).get()
                .addOnSuccessListener(doc -> {
                    String tableCode = doc.exists() ? doc.getString("tableCode") : null;
                    boolean isAddon = doc.exists() && getBoolValue(doc, "isAddon", false);

                    db.collection(COL_ORDERS).document(orderId).update("status", "SERVED")
                            .addOnCompleteListener(updTask -> {
                                if (tableCode != null && !tableCode.trim().isEmpty()) {
                                    String docId = tableDocId(tableCode);
                                    db.collection(COL_TABLE_SESSIONS).document(docId).get()
                                            .addOnSuccessListener(sessDoc -> {
                                                boolean alreadyRunning = sessDoc.exists()
                                                        && getBoolValue(sessDoc, "timerStarted", false)
                                                        && !getBoolValue(sessDoc, "isCheckedOut", false);
                                                if (!alreadyRunning) {
                                                    startFreshTableSession(db, docId, onComplete);
                                                } else {
                                                    postComplete(onComplete);
                                                }
                                            })
                                            .addOnFailureListener(e -> {
                                                if (!isAddon) {
                                                    startFreshTableSession(db, docId, onComplete);
                                                } else {
                                                    postComplete(onComplete);
                                                }
                                            });
                                } else {
                                    postComplete(onComplete);
                                }
                            });
                })
                .addOnFailureListener(e -> postComplete(onComplete));
    }

    private void startFreshTableSession(FirebaseFirestore db, String docId, Runnable onComplete) {
        long now = System.currentTimeMillis();
        Map<String, Object> session = new HashMap<>();
        session.put("tableCode", docId);
        session.put("timerStarted", true);
        session.put("startTime", now);
        session.put("expiryTime", now + TableTimerManager.ONE_HOUR_MILLIS);
        session.put("isCheckedOut", false);
        session.put("isPaused", false);
        session.put("pausedRemainingMs", 0L);

        db.collection(COL_TABLE_SESSIONS).document(docId).set(session)
                .addOnCompleteListener(t -> postComplete(onComplete));
    }

    // ==============================================================================
    // TABLE TIMER SYNCHRONIZATION, PAUSE/RESUME & EXTENSIONS
    // ==============================================================================

    /**
     * TO SYNC ACTIVE COUNTDOWN TIMER FOR A SPECIFIC TABLE FROM FIRESTORE
     */
    public void syncTimer(String tableCode, TimerCallback callback) {
        FirebaseFirestore db = getDb();
        if (db == null) return;

        String docId = tableDocId(tableCode);
        db.collection(COL_TABLE_SESSIONS).document(docId).get()
                .addOnSuccessListener(doc -> {
                    long now = System.currentTimeMillis();
                    boolean started = doc.exists() && getBoolValue(doc, "timerStarted", false);
                    boolean checkedOut = doc.exists() && getBoolValue(doc, "isCheckedOut", false);
                    boolean isPaused = doc.exists() && getBoolValue(doc, "isPaused", false);
                    long expiry = doc.exists() ? getLongValue(doc, "expiryTime", now + TableTimerManager.ONE_HOUR_MILLIS) : 0L;
                    long pausedRem = doc.exists() ? getLongValue(doc, "pausedRemainingMs", 0L) : 0L;

                    long remaining = doc.exists()
                            ? (isPaused ? Math.max(0L, pausedRem) : Math.max(0L, expiry - now))
                            : TableTimerManager.ONE_HOUR_MILLIS;
                    boolean expired = !isPaused && started && remaining <= 0;
                    long totalSecs = remaining / 1000L;
                    String formatted = String.format(Locale.US, "%02d:%02d", totalSecs / 60L, totalSecs % 60L);

                    if (checkedOut) {
                        TableTimerManager.getInstance().checkoutTable(tableCode);
                    } else if (started) {
                        TableTimerManager.getInstance().syncTimer(tableCode, remaining, isPaused);
                    } else {
                        TableTimerManager.getInstance().resetTable(tableCode);
                    }

                    if (callback != null) {
                        mainHandler.post(() -> callback.onTimerSync(started, remaining, formatted, expired));
                    }
                })
                .addOnFailureListener(e -> Log.w(TAG, "syncTimer error: " + e.getMessage()));
    }

    // TO SYNC TIMERS FOR ALL ACTIVE TABLES FROM FIRESTORE
    public void syncAllTimers(Runnable onComplete) {
        FirebaseFirestore db = getDb();
        if (db == null) {
            postComplete(onComplete);
            return;
        }

        db.collection(COL_TABLE_SESSIONS).get()
                .addOnSuccessListener(snapshot -> {
                    long now = System.currentTimeMillis();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        String table = doc.getString("tableCode");
                        if (table == null) table = doc.getId();
                        boolean started = getBoolValue(doc, "timerStarted", false);
                        boolean checkedOut = getBoolValue(doc, "isCheckedOut", false);
                        boolean isPaused = getBoolValue(doc, "isPaused", false);
                        long expiry = getLongValue(doc, "expiryTime", now + TableTimerManager.ONE_HOUR_MILLIS);
                        long pausedRem = getLongValue(doc, "pausedRemainingMs", 0L);
                        long remaining = isPaused ? Math.max(0L, pausedRem) : Math.max(0L, expiry - now);

                        if (checkedOut) {
                            TableTimerManager.getInstance().checkoutTable(table);
                        } else if (started) {
                            TableTimerManager.getInstance().syncTimer(table, remaining, isPaused);
                        } else {
                            TableTimerManager.getInstance().resetTable(table);
                        }
                    }
                    postComplete(onComplete);
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "syncAllTimers error: " + e.getMessage());
                    postComplete(onComplete);
                });
    }

    // TO RESET A TABLE SESSION LOCALLY AND IN FIRESTORE
    public void resetTableSession(String tableCode, Runnable onComplete) {
        TableTimerManager.getInstance().resetTable(tableCode);
        FirebaseFirestore db = getDb();
        if (db == null) {
            postComplete(onComplete);
            return;
        }
        clearSessionAndRequestsInFirestore(db, tableCode, () -> postComplete(onComplete));
    }

    private void clearSessionAndRequestsInFirestore(FirebaseFirestore db, String tableCode, Runnable done) {
        String docId = tableDocId(tableCode);
        db.collection(COL_TABLE_SESSIONS).document(docId).delete()
                .addOnCompleteListener(t -> {
                    db.collection(COL_SERVICE_REQUESTS).get()
                            .addOnSuccessListener(reqSnap -> {
                                WriteBatch batch = db.batch();
                                for (DocumentSnapshot doc : reqSnap.getDocuments()) {
                                    String tCode = doc.getString("tableCode");
                                    if (tCode != null && tCode.trim().equalsIgnoreCase(docId)) {
                                        batch.delete(doc.getReference());
                                    }
                                }
                                batch.commit().addOnCompleteListener(bt -> {
                                    if (done != null) done.run();
                                });
                            })
                            .addOnFailureListener(e -> {
                                if (done != null) done.run();
                            });
                });
    }

    // TO CHECK OUT A TABLE IN CLOUD FIRESTORE
    public void checkoutTableOnBackend(String tableCode, Runnable onComplete) {
        checkoutTableOnBackend(tableCode, -1, onComplete);
    }

    // TO CHECK OUT A TABLE WITH STAFF-VERIFIED PWD/SENIOR DISCOUNT COUNT
    public void checkoutTableOnBackend(String tableCode, int verifiedDiscountCount, Runnable onComplete) {
        FirebaseFirestore db = getDb();
        if (db == null) {
            postComplete(onComplete);
            return;
        }

        String docId = tableDocId(tableCode);
        long now = System.currentTimeMillis();
        Map<String, Object> session = new HashMap<>();
        session.put("tableCode", docId);
        session.put("timerStarted", true);
        session.put("startTime", now);
        session.put("expiryTime", 0L);
        session.put("isCheckedOut", true);
        session.put("isPaused", false);
        session.put("pausedRemainingMs", 0L);

        db.collection(COL_TABLE_SESSIONS).document(docId).set(session)
                .addOnCompleteListener(sessTask -> {
                    db.collection(COL_ORDERS).get()
                            .addOnSuccessListener(orderSnap -> {
                                WriteBatch batch = db.batch();
                                for (DocumentSnapshot doc : orderSnap.getDocuments()) {
                                    String t = doc.getString("tableCode");
                                    if (t != null && t.trim().equalsIgnoreCase(docId)) {
                                        if (verifiedDiscountCount >= 0) {
                                            int head = getIntValue(doc, "headCount", 2);
                                            int safeDiscount = Math.max(0, Math.min(head, verifiedDiscountCount));
                                            batch.update(doc.getReference(),
                                                    "status", "CHECKED_OUT",
                                                    "discountCount", safeDiscount);
                                        } else {
                                            batch.update(doc.getReference(), "status", "CHECKED_OUT");
                                        }
                                    }
                                }
                                db.collection(COL_SERVICE_REQUESTS).get()
                                        .addOnSuccessListener(reqSnap -> {
                                            for (DocumentSnapshot doc : reqSnap.getDocuments()) {
                                                String t = doc.getString("tableCode");
                                                if (t != null && t.trim().equalsIgnoreCase(docId)) {
                                                    batch.delete(doc.getReference());
                                                }
                                            }
                                            batch.commit().addOnCompleteListener(bt -> postComplete(onComplete));
                                        })
                                        .addOnFailureListener(e -> batch.commit().addOnCompleteListener(bt -> postComplete(onComplete)));
                            })
                            .addOnFailureListener(e -> postComplete(onComplete));
                });
    }

    // TO EXTEND TABLE DINING TIME (+15m, +30m, +1h) IN FIRESTORE
    public void extendTimer(String tableCode, long additionalMillis, Runnable onComplete) {
        FirebaseFirestore db = getDb();
        if (db == null) {
            postComplete(onComplete);
            return;
        }

        String docId = tableDocId(tableCode);
        long now = System.currentTimeMillis();
        db.collection(COL_TABLE_SESSIONS).document(docId).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        boolean isPaused = getBoolValue(doc, "isPaused", false);
                        if (isPaused) {
                            long pausedRem = getLongValue(doc, "pausedRemainingMs", 0L);
                            db.collection(COL_TABLE_SESSIONS).document(docId)
                                    .update("pausedRemainingMs", Math.max(0L, pausedRem) + additionalMillis)
                                    .addOnCompleteListener(t -> postComplete(onComplete));
                        } else {
                            long currExp = getLongValue(doc, "expiryTime", now);
                            long newExp = Math.max(now, currExp) + additionalMillis;
                            db.collection(COL_TABLE_SESSIONS).document(docId)
                                    .update("expiryTime", newExp)
                                    .addOnCompleteListener(t -> postComplete(onComplete));
                        }
                    } else {
                        Map<String, Object> session = new HashMap<>();
                        session.put("tableCode", docId);
                        session.put("timerStarted", true);
                        session.put("startTime", now);
                        session.put("expiryTime", now + TableTimerManager.ONE_HOUR_MILLIS + additionalMillis);
                        session.put("isCheckedOut", false);
                        session.put("isPaused", false);
                        session.put("pausedRemainingMs", 0L);
                        db.collection(COL_TABLE_SESSIONS).document(docId).set(session)
                                .addOnCompleteListener(t -> postComplete(onComplete));
                    }
                })
                .addOnFailureListener(e -> postComplete(onComplete));
    }

    // TO PAUSE A TABLE TIMER IN FIRESTORE (ACCIDENT / EMERGENCY HOLD)
    public void pauseTimer(String tableCode, Runnable onComplete) {
        FirebaseFirestore db = getDb();
        if (db == null) {
            postComplete(onComplete);
            return;
        }

        String docId = tableDocId(tableCode);
        long now = System.currentTimeMillis();
        db.collection(COL_TABLE_SESSIONS).document(docId).get()
                .addOnSuccessListener(doc -> {
                    if (!doc.exists()) {
                        postComplete(onComplete);
                        return;
                    }
                    boolean alreadyPaused = getBoolValue(doc, "isPaused", false);
                    long rem = alreadyPaused
                            ? getLongValue(doc, "pausedRemainingMs", 0L)
                            : Math.max(0L, getLongValue(doc, "expiryTime", now) - now);
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("isPaused", true);
                    updates.put("pausedRemainingMs", Math.max(0L, rem));
                    db.collection(COL_TABLE_SESSIONS).document(docId).update(updates)
                            .addOnCompleteListener(t -> postComplete(onComplete));
                })
                .addOnFailureListener(e -> postComplete(onComplete));
    }

    // TO RESUME A PAUSED TABLE TIMER IN FIRESTORE
    public void resumeTimer(String tableCode, Runnable onComplete) {
        FirebaseFirestore db = getDb();
        if (db == null) {
            postComplete(onComplete);
            return;
        }

        String docId = tableDocId(tableCode);
        long now = System.currentTimeMillis();
        db.collection(COL_TABLE_SESSIONS).document(docId).get()
                .addOnSuccessListener(doc -> {
                    if (!doc.exists()) {
                        postComplete(onComplete);
                        return;
                    }
                    long rem = Math.max(0L, getLongValue(doc, "pausedRemainingMs", 0L));
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("isPaused", false);
                    updates.put("pausedRemainingMs", 0L);
                    updates.put("expiryTime", now + rem);
                    db.collection(COL_TABLE_SESSIONS).document(docId).update(updates)
                            .addOnCompleteListener(t -> postComplete(onComplete));
                })
                .addOnFailureListener(e -> postComplete(onComplete));
    }

    // ==============================================================================
    // SERVICE REQUESTS & FLOOR CALLS
    // ==============================================================================

    // TO SEND A CUSTOMER SERVICE CALL OR BILL-OUT REQUEST TO FIRESTORE
    public void sendRequest(String tableCode, String message, boolean isCheckout, int totalBill, Runnable onComplete) {
        FirebaseFirestore db = getDb();
        if (db == null) {
            postComplete(onComplete);
            return;
        }

        long now = System.currentTimeMillis();
        String id = "REQ-" + now + "-" + UUID.randomUUID().toString()
                .replace("-", "").substring(0, 6).toUpperCase(Locale.US);
        Map<String, Object> req = new HashMap<>();
        req.put("id", id);
        req.put("tableCode", tableCode != null ? tableCode : "Table 1");
        req.put("message", message != null ? message : "");
        req.put("isCheckout", isCheckout);
        req.put("totalBill", Math.max(0, totalBill));
        req.put("createdAt", now);

        db.collection(COL_SERVICE_REQUESTS).document(id).set(req)
                .addOnCompleteListener(t -> postComplete(onComplete));
    }

    // TO SYNC ACTIVE SERVICE REQUESTS FROM FIRESTORE
    public void syncRequests(Runnable onComplete) {
        FirebaseFirestore db = getDb();
        if (db == null) {
            postComplete(onComplete);
            return;
        }

        db.collection(COL_SERVICE_REQUESTS).orderBy("createdAt", Query.Direction.ASCENDING).get()
                .addOnSuccessListener(snapshot -> {
                    List<ServiceRequestManager.Request> list = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        String id = doc.getString("id");
                        if (id == null || id.isEmpty()) id = doc.getId();
                        String table = doc.getString("tableCode");
                        String msg = doc.getString("message");
                        boolean isCo = getBoolValue(doc, "isCheckout", false);
                        int tb = getIntValue(doc, "totalBill", 0);
                        long ts = getLongValue(doc, "createdAt", System.currentTimeMillis());
                        list.add(new ServiceRequestManager.Request(id, table, msg, isCo, tb, ts));
                    }
                    ServiceRequestManager.getInstance().setRequests(list);
                    postComplete(onComplete);
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "syncRequests error: " + e.getMessage());
                    postComplete(onComplete);
                });
    }

    // TO DISMISS A COMPLETED SERVICE REQUEST IN FIRESTORE
    public void dismissRequest(String id, Runnable onComplete) {
        ServiceRequestManager.getInstance().dismissRequest(id);
        FirebaseFirestore db = getDb();
        if (db == null || id == null || id.trim().isEmpty()) {
            postComplete(onComplete);
            return;
        }
        db.collection(COL_SERVICE_REQUESTS).document(id).delete()
                .addOnCompleteListener(t -> postComplete(onComplete));
    }

    // ==============================================================================
    // PRICING, AUTH & DYNAMIC MENU CONFIGURATION SYNCHRONIZATION
    // ==============================================================================

    // TO SYNC SET MEAL PRICING FROM FIRESTORE
    public void syncPricing(Runnable onComplete) {
        FirebaseFirestore db = getDb();
        if (db == null) {
            postComplete(onComplete);
            return;
        }

        db.collection(COL_CONFIG).document(DOC_PRICING).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        int a = getIntValue(doc, "setA", 499);
                        int b = getIntValue(doc, "setB", 549);
                        int c = getIntValue(doc, "setC", 599);
                        SetMeal.updatePrices(a, b, c);
                    }
                    postComplete(onComplete);
                })
                .addOnFailureListener(e -> postComplete(onComplete));
    }

    // TO UPDATE SET MEAL PRICING IN FIRESTORE
    public void updatePricing(int a, int b, int c, Runnable onComplete) {
        SetMeal.updatePrices(a, b, c);
        FirebaseFirestore db = getDb();
        if (db == null) {
            postComplete(onComplete);
            return;
        }

        Map<String, Object> data = new HashMap<>();
        data.put("setA", a);
        data.put("setB", b);
        data.put("setC", c);
        db.collection(COL_CONFIG).document(DOC_PRICING).set(data)
                .addOnCompleteListener(t -> postComplete(onComplete));
    }

    // TO SYNC STAFF AND ADMIN PASSKEYS FROM FIRESTORE
    public void syncAuth(Runnable onComplete) {
        FirebaseFirestore db = getDb();
        if (db == null) {
            postComplete(onComplete);
            return;
        }

        db.collection(COL_CONFIG).document(DOC_AUTH).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        String staff = doc.getString("staffPasskey");
                        String admin = doc.getString("adminPasskey");
                        AuthManager.updatePasskeys(
                                staff != null ? staff : "123",
                                admin != null ? admin : "123");
                    }
                    postComplete(onComplete);
                })
                .addOnFailureListener(e -> postComplete(onComplete));
    }

    // TO UPDATE STAFF AND ADMIN PASSKEYS IN FIRESTORE
    public void updateAuth(String staffPass, String adminPass, Runnable onComplete) {
        AuthManager.updatePasskeys(staffPass, adminPass);
        FirebaseFirestore db = getDb();
        if (db == null) {
            postComplete(onComplete);
            return;
        }

        Map<String, Object> data = new HashMap<>();
        data.put("staffPasskey", staffPass);
        data.put("adminPasskey", adminPass);
        db.collection(COL_CONFIG).document(DOC_AUTH).set(data)
                .addOnCompleteListener(t -> postComplete(onComplete));
    }

    // TO SYNC DYNAMIC MENU AVAILABILITY, CUSTOM PACKAGES/DISHES, AND TABLE CONFIGS
    public void syncMenuConfig(Runnable onComplete) {
        FirebaseFirestore db = getDb();
        if (db == null) {
            postComplete(onComplete);
            return;
        }

        db.collection(COL_CONFIG).document(DOC_MENU).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists() && doc.getData() != null) {
                        try {
                            JSONObject json = new JSONObject(doc.getData());
                            RestaurantConfigManager.getInstance().loadFromJson(json);
                        } catch (Exception e) {
                            Log.w(TAG, "syncMenuConfig parse error: " + e.getMessage());
                        }
                    }
                    postComplete(onComplete);
                })
                .addOnFailureListener(e -> postComplete(onComplete));
    }

    // TO PUSH DYNAMIC MENU CONFIGURATION UPDATES TO FIRESTORE
    public void updateMenuConfig(Runnable onComplete) {
        FirebaseFirestore db = getDb();
        if (db == null) {
            postComplete(onComplete);
            return;
        }

        JSONObject json = RestaurantConfigManager.getInstance().toJson();
        Map<String, Object> data = new HashMap<>();
        data.put("unavailableItems", jsonArrayToList(json.optJSONArray("unavailableItems")));
        data.put("customItems", jsonArrayToList(json.optJSONArray("customItems")));
        data.put("customSets", jsonArrayToList(json.optJSONArray("customSets")));
        data.put("tableConfigs", jsonArrayToList(json.optJSONArray("tableConfigs")));

        db.collection(COL_CONFIG).document(DOC_MENU).set(data)
                .addOnCompleteListener(t -> postComplete(onComplete));
    }

    private List<Object> jsonArrayToList(JSONArray arr) {
        List<Object> list = new ArrayList<>();
        if (arr == null) return list;
        for (int i = 0; i < arr.length(); i++) {
            Object item = arr.opt(i);
            if (item instanceof JSONObject) {
                list.add(jsonObjectToMap((JSONObject) item));
            } else if (item != null) {
                list.add(item);
            }
        }
        return list;
    }

    private Map<String, Object> jsonObjectToMap(JSONObject obj) {
        Map<String, Object> map = new HashMap<>();
        if (obj == null) return map;
        java.util.Iterator<String> keys = obj.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object val = obj.opt(key);
            if (val instanceof JSONArray) {
                map.put(key, jsonArrayToList((JSONArray) val));
            } else if (val instanceof JSONObject) {
                map.put(key, jsonObjectToMap((JSONObject) val));
            } else if (val != null) {
                map.put(key, val);
            }
        }
        return map;
    }

    // ==============================================================================
    // END-OF-DAY RESTAURANT DATABASE RESET
    // ==============================================================================

    // TO RESET ORDERS, TABLE SESSIONS, AND SERVICE REQUESTS IN FIRESTORE
    public void resetBackend(Runnable onComplete) {
        FirebaseFirestore db = getDb();
        if (db == null) {
            postComplete(onComplete);
            return;
        }

        db.collection(COL_ORDERS).get()
                .addOnSuccessListener(ordersSnap -> {
                    db.collection(COL_TABLE_SESSIONS).get()
                            .addOnSuccessListener(sessSnap -> {
                                db.collection(COL_SERVICE_REQUESTS).get()
                                        .addOnSuccessListener(reqSnap -> {
                                            WriteBatch batch = db.batch();
                                            for (DocumentSnapshot d : ordersSnap.getDocuments()) batch.delete(d.getReference());
                                            for (DocumentSnapshot d : sessSnap.getDocuments()) batch.delete(d.getReference());
                                            for (DocumentSnapshot d : reqSnap.getDocuments()) batch.delete(d.getReference());
                                            batch.commit().addOnCompleteListener(t -> postComplete(onComplete));
                                        })
                                        .addOnFailureListener(e -> postComplete(onComplete));
                            })
                            .addOnFailureListener(e -> postComplete(onComplete));
                })
                .addOnFailureListener(e -> postComplete(onComplete));
    }
}
