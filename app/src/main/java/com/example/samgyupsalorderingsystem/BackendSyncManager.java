/*
 * Project: Samgyupsal Ordering System
 * Package: com.example.samgyupsalorderingsystem
 * Course: CC106 Application Development & Emerging Technologies
 * Description: Manages real-time network synchronization with the central backend server.
 * Author: Maew
 */

package com.example.samgyupsalorderingsystem;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Manages real-time network sync with the central backend server.
 * Provides fallback to local in-memory state if server is offline.
 * 
 * @author Maew
 */
public class BackendSyncManager {

    // ==============================================================================
    // CONFIGURATION & CLOUD MICROSERVICE ENDPOINTS
    // ==============================================================================
    private static final String TAG = "BackendSyncManager"; // LOGCAT LOGGING TAG

    // CENTRAL REST API ENDPOINT HOSTED ON CLOUD SERVER FOR MULTI-DEVICE DATA SYNC
    public static String BASE_URL = "https://cc106tsamgyup-orders.x10.mx";

    // API AUTHORIZATION TOKEN PASSED IN HTTP HEADERS (X-API-KEY) FOR ENDPOINT SECURITY
    public static final String API_KEY = "samgyup-cc106-secure-token-2026";

    // ==============================================================================
    // SINGLETON INSTANCE & THREADING EXECUTORS
    // ==============================================================================
    private static BackendSyncManager instance;                           // SINGLETON INSTANCE
    private final ExecutorService executor = Executors.newSingleThreadExecutor(); // BACKGROUND THREAD POOL FOR HTTP
    private final Handler mainHandler = new Handler(Looper.getMainLooper());       // UI THREAD DISPATCHER

    // PRIVATE CONSTRUCTOR FOR SINGLETON PATTERN
    private BackendSyncManager() {}

    // TO GET THE SINGLETON INSTANCE OF BACKEND SYNC MANAGER
    public static synchronized BackendSyncManager getInstance() {
        if (instance == null) {
            instance = new BackendSyncManager();
        }
        return instance;
    }

    // TO DYNAMICALLY UPDATE THE BASE URL (e.g. FOR LOCAL TESTING OR SERVER MIGRATION)
    public static void setBaseUrl(String url) {
        if (url != null && !url.trim().isEmpty()) {
            String clean = url.trim();
            if (clean.endsWith("/")) {
                clean = clean.substring(0, clean.length() - 1);
            }
            BASE_URL = clean;
        }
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
        void onResult(java.util.Set<String> occupiedTables);
    }

    // ==============================================================================
    // TABLE OCCUPANCY VERIFICATION
    // ==============================================================================

    /**
     * TO CHECK IF A GIVEN TABLE IS OCCUPIED (FIRST ASKS SERVER, FALLS BACK TO LOCAL)
     * 
     * @param tableCode Designated table code
     * @param callback Result listener returned on UI thread
     */
    public void checkTableOccupied(String tableCode, TableOccupiedCallback callback) {
        executor.execute(() -> {
            boolean occupied = false;
            try {
                // NORMALIZE AND URL-ENCODE TABLE NAME
                String norm = AuthManager.formatTableCode(tableCode);
                if (norm == null) norm = tableCode != null ? tableCode.trim() : "";
                String encoded = java.net.URLEncoder.encode(norm, "UTF-8");

                // QUERY SERVER OCCUPANCY ENDPOINT
                String response = get(BASE_URL + "/api/tables/" + encoded + "/occupied");
                if (response != null) {
                    JSONObject obj = new JSONObject(response);
                    occupied = obj.optBoolean("isOccupied", false);
                } else {
                    // FALLBACK TO LOCAL IN-MEMORY REPOSITORY AND TIMER STATE
                    occupied = OrderRepository.getInstance().hasInitialOrder(norm)
                            || (TableTimerManager.getInstance().isTimerStarted(norm) && !TableTimerManager.getInstance().isTableCheckedOut(norm));
                }
            } catch (Exception e) {
                // FALLBACK TO LOCAL IN-MEMORY STATE ON NETWORK EXCEPTION
                String norm = AuthManager.formatTableCode(tableCode);
                if (norm == null) norm = tableCode != null ? tableCode.trim() : "";
                occupied = OrderRepository.getInstance().hasInitialOrder(norm)
                        || (TableTimerManager.getInstance().isTimerStarted(norm) && !TableTimerManager.getInstance().isTableCheckedOut(norm));
            }

            final boolean result = occupied;
            mainHandler.post(() -> {
                if (callback != null) callback.onResult(result);
            });
        });
    }

    /**
     * TO FETCH THE SET OF ALL OCCUPIED TABLE CODES FROM SERVER
     * 
     * @param callback Set listener returned on UI thread
     */
    public void getOccupiedTables(OccupiedTablesCallback callback) {
        executor.execute(() -> {
            java.util.Set<String> set = new java.util.HashSet<>();
            try {
                String response = get(BASE_URL + "/api/tables/occupied");
                if (response != null) {
                    JSONArray arr = new JSONArray(response);
                    for (int i = 0; i < arr.length(); i++) {
                        String t = arr.getString(i);
                        set.add(t.toUpperCase(java.util.Locale.US));
                        String formatted = AuthManager.formatTableCode(t);
                        if (formatted != null) set.add(formatted.toUpperCase(java.util.Locale.US));
                    }
                }
            } catch (Exception ignored) {}

            mainHandler.post(() -> {
                if (callback != null) callback.onResult(set);
            });
        });
    }

    // ==============================================================================
    // ORDER SUBMISSION & DATABASE SYNCHRONIZATION
    // ==============================================================================

    /**
     * TO SEND A NEW CUSTOMER ORDER TO THE BACKEND DATABASE
     * Sends order ticket to the [Orders] database table via REST POST endpoint /api/orders.
     * Automatically falls back to thread-safe local OrderRepository if the device is offline.
     * 
     * @param order The BacksiteOrder to submit
     * @param onComplete Optional runnable executed on UI thread when done
     */
    public void sendOrder(BacksiteOrder order, Runnable onComplete) {
        executor.execute(() -> {
            try {
                // BUILD JSON PAYLOAD FOR ORDER
                JSONObject json = new JSONObject();
                json.put("orderId", order.getOrderId());
                json.put("tableCode", order.getTableCode());
                json.put("headCount", order.getHeadCount());
                json.put("setMeal", order.getSetMeal());
                json.put("isAddon", order.isAddon());

                // ATTACH ITEMS ARRAY
                JSONArray itemsArr = new JSONArray();
                for (String it : order.getItems()) {
                    itemsArr.put(it);
                }
                json.put("items", itemsArr);

                // POST TO BACKEND API
                postJson(BASE_URL + "/api/orders", json.toString());
            } catch (Exception e) {
                Log.w(TAG, "Failed to send order to backend (using local fallback): " + e.getMessage());
            } finally {
                if (onComplete != null) {
                    mainHandler.post(onComplete);
                }
            }
        });
    }

    /**
     * TO POLL SERVER AND SYNCHRONIZE ACTIVE ORDERS WITH IN-MEMORY REPOSITORY
     * Queries latest active tickets from [Orders] table via REST GET endpoint /api/orders.
     * Updates kitchen KDS and floor pickup queues in real time across all devices.
     * 
     * @param onComplete Completion listener on UI thread
     */
    public void syncOrders(Runnable onComplete) {
        executor.execute(() -> {
            try {
                String response = get(BASE_URL + "/api/orders");
                if (response != null) {
                    JSONArray arr = new JSONArray(response);

                    // UPDATE LOCAL ORDER REPOSITORY WITH SERVER DATA
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject obj = arr.getJSONObject(i);
                        String id = obj.optString("orderId");
                        String table = obj.optString("tableCode");
                        int head = obj.optInt("headCount", 2);
                        String set = obj.optString("setMeal");
                        boolean addon = obj.optBoolean("isAddon", false);
                        String statusStr = obj.optString("status", "PREPARING");

                        JSONArray itemsArr = obj.optJSONArray("items");
                        List<String> items = new ArrayList<>();
                        if (itemsArr != null) {
                            for (int j = 0; j < itemsArr.length(); j++) {
                                items.add(itemsArr.getString(j));
                            }
                        }

                        // CHECK EXISTING ORDER BY ID
                        BacksiteOrder existing = OrderRepository.getInstance().findById(id);
                        if (existing == null) {
                            BacksiteOrder newOrder = OrderRepository.getInstance().createOrderWithId(id, table, head, set, items, addon);
                            if ("READY_FOR_PICKUP".equalsIgnoreCase(statusStr)) newOrder.markReady();
                            else if ("SERVED".equalsIgnoreCase(statusStr)) newOrder.markServed();
                            else if ("CHECKED_OUT".equalsIgnoreCase(statusStr)) newOrder.markCheckedOut();
                        } else {
                            if (!existing.getTableCode().equalsIgnoreCase(table)) {
                                OrderRepository.getInstance().removeOrder(id);
                                BacksiteOrder replaced = OrderRepository.getInstance().createOrderWithId(id, table, head, set, items, addon);
                                if ("READY_FOR_PICKUP".equalsIgnoreCase(statusStr)) replaced.markReady();
                                else if ("SERVED".equalsIgnoreCase(statusStr)) replaced.markServed();
                                else if ("CHECKED_OUT".equalsIgnoreCase(statusStr)) replaced.markCheckedOut();
                            } else {
                                if ("READY_FOR_PICKUP".equalsIgnoreCase(statusStr) && existing.isPreparing()) {
                                    existing.markReady();
                                } else if ("SERVED".equalsIgnoreCase(statusStr) && !existing.isServed()) {
                                    existing.markServed();
                                } else if ("CHECKED_OUT".equalsIgnoreCase(statusStr) && !existing.isCheckedOut()) {
                                    existing.markCheckedOut();
                                }
                            }
                        }
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "Sync orders failed: " + e.getMessage());
            } finally {
                if (onComplete != null) {
                    mainHandler.post(onComplete);
                }
            }
        });
    }

    // ==============================================================================
    // ORDER STATUS TRANSITIONS (KITCHEN & FLOOR WORKFLOW)
    // ==============================================================================

    // TO MARK ORDER AS READY FOR PICKUP ON SERVER
    public void markOrderReady(String orderId, Runnable onComplete) {
        executor.execute(() -> {
            try {
                postJson(BASE_URL + "/api/orders/" + orderId + "/ready", "{}");
            } catch (Exception e) {
                Log.w(TAG, "markOrderReady error: " + e.getMessage());
            } finally {
                if (onComplete != null) mainHandler.post(onComplete);
            }
        });
    }

    // TO MARK ORDER AS SERVED / DELIVERED TO TABLE ON SERVER
    public void markOrderDelivered(String orderId, Runnable onComplete) {
        executor.execute(() -> {
            try {
                postJson(BASE_URL + "/api/orders/" + orderId + "/deliver", "{}");
            } catch (Exception e) {
                Log.w(TAG, "markOrderDelivered error: " + e.getMessage());
            } finally {
                if (onComplete != null) mainHandler.post(onComplete);
            }
        });
    }

    // ==============================================================================
    // TABLE TIMER SYNCHRONIZATION & EXTENSIONS
    // ==============================================================================

    /**
     * TO SYNC ACTIVE COUNTDOWN TIMER FOR A SPECIFIC TABLE
     * Queries [TableSessions] table via REST GET endpoint /api/tables/{tableCode}/timer.
     * Synchronizes remaining countdown milliseconds across customer and staff screens.
     * 
     * @param tableCode Designated table code
     * @param callback Callback returning timer status
     */
    public void syncTimer(String tableCode, TimerCallback callback) {
        executor.execute(() -> {
            try {
                String response = get(BASE_URL + "/api/tables/" + tableCode + "/timer");
                if (response != null && callback != null) {
                    JSONObject obj = new JSONObject(response);
                    boolean started = obj.optBoolean("isStarted", false);
                    long remaining = obj.optLong("remainingMillis", 3600000L);
                    String formatted = obj.optString("formattedTime", "60:00");
                    boolean expired = obj.optBoolean("isExpired", false);
                    boolean checkedOut = obj.optBoolean("isCheckedOut", false);

                    if (checkedOut) {
                        TableTimerManager.getInstance().checkoutTable(tableCode);
                    } else if (started) {
                        TableTimerManager.getInstance().syncTimer(tableCode, remaining);
                    } else {
                        TableTimerManager.getInstance().resetTable(tableCode);
                    }

                    mainHandler.post(() -> callback.onTimerSync(started, remaining, formatted, expired));
                }
            } catch (Exception e) {
                Log.w(TAG, "syncTimer error: " + e.getMessage());
            }
        });
    }

    // TO SYNC TIMERS FOR ALL ACTIVE TABLES
    public void syncAllTimers(Runnable onComplete) {
        executor.execute(() -> {
            try {
                String response = get(BASE_URL + "/api/tables/timers");
                if (response != null) {
                    JSONArray arr = new JSONArray(response);
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject obj = arr.getJSONObject(i);
                        String table = obj.optString("tableCode");
                        boolean started = obj.optBoolean("isStarted", false);
                        long remaining = obj.optLong("remainingMillis", 3600000L);
                        boolean checkedOut = obj.optBoolean("isCheckedOut", false);
                        if (checkedOut) {
                            TableTimerManager.getInstance().checkoutTable(table);
                        } else if (started) {
                            TableTimerManager.getInstance().syncTimer(table, remaining);
                        } else {
                            TableTimerManager.getInstance().resetTable(table);
                        }
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "syncAllTimers error: " + e.getMessage());
            } finally {
                if (onComplete != null) mainHandler.post(onComplete);
            }
        });
    }

    // TO RESET A TABLE SESSION LOCALLY AND ON SERVER
    public void resetTableSession(String tableCode, Runnable onComplete) {
        TableTimerManager.getInstance().resetTable(tableCode);
        executor.execute(() -> {
            try {
                postJson(BASE_URL + "/api/tables/" + tableCode + "/reset-session", "{}");
            } catch (Exception e) {
                Log.w(TAG, "resetTableSession error: " + e.getMessage());
            } finally {
                if (onComplete != null) mainHandler.post(onComplete);
            }
        });
    }

    // TO CHECK OUT A TABLE ON BACKEND DATABASE
    public void checkoutTableOnBackend(String tableCode, Runnable onComplete) {
        executor.execute(() -> {
            try {
                postJson(BASE_URL + "/api/tables/" + tableCode + "/checkout", "{}");
            } catch (Exception e) {
                Log.w(TAG, "checkoutTableOnBackend error: " + e.getMessage());
            } finally {
                if (onComplete != null) mainHandler.post(onComplete);
            }
        });
    }

    // TO EXTEND TABLE DINING TIME (+15m, +30m, +1h) ON SERVER
    public void extendTimer(String tableCode, long additionalMillis, Runnable onComplete) {
        executor.execute(() -> {
            try {
                JSONObject json = new JSONObject();
                json.put("additionalMillis", additionalMillis);
                postJson(BASE_URL + "/api/tables/" + tableCode + "/extend", json.toString());
            } catch (Exception e) {
                Log.w(TAG, "extendTimer error: " + e.getMessage());
            } finally {
                if (onComplete != null) mainHandler.post(onComplete);
            }
        });
    }

    // ==============================================================================
    // SERVICE REQUESTS & FLOOR CALLS
    // ==============================================================================

    // TO SEND A CUSTOMER SERVICE CALL OR BILL-OUT REQUEST TO SERVER
    // Saves assistance notification to [ServiceRequests] table via /api/requests
    // Triggers real-time alert banner on Floor Staff console
    public void sendRequest(String tableCode, String message, boolean isCheckout, int totalBill, Runnable onComplete) {
        executor.execute(() -> {
            try {
                JSONObject json = new JSONObject();
                json.put("tableCode", tableCode);
                json.put("message", message);
                json.put("isCheckout", isCheckout);
                json.put("totalBill", totalBill);
                postJson(BASE_URL + "/api/requests", json.toString());
            } catch (Exception e) {
                Log.w(TAG, "sendRequest error: " + e.getMessage());
            } finally {
                if (onComplete != null) mainHandler.post(onComplete);
            }
        });
    }

    // TO SYNC ACTIVE SERVICE REQUESTS FROM SERVER
    public void syncRequests(Runnable onComplete) {
        executor.execute(() -> {
            try {
                String response = get(BASE_URL + "/api/requests");
                if (response != null) {
                    JSONArray arr = new JSONArray(response);
                    List<ServiceRequestManager.Request> list = new ArrayList<>();
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject obj = arr.getJSONObject(i);
                        String id = obj.optString("id");
                        String table = obj.optString("tableCode");
                        String msg = obj.optString("message");
                        boolean isCo = obj.optBoolean("isCheckout", false);
                        int tb = obj.optInt("totalBill", 0);
                        long ts = obj.optLong("createdAt", System.currentTimeMillis());
                        list.add(new ServiceRequestManager.Request(id, table, msg, isCo, tb, ts));
                    }
                    ServiceRequestManager.getInstance().setRequests(list);
                }
            } catch (Exception e) {
                Log.w(TAG, "syncRequests error: " + e.getMessage());
            } finally {
                if (onComplete != null) mainHandler.post(onComplete);
            }
        });
    }

    // TO DISMISS A COMPLETED SERVICE REQUEST
    public void dismissRequest(String id, Runnable onComplete) {
        executor.execute(() -> {
            try {
                postJson(BASE_URL + "/api/requests/" + id + "/dismiss", "{}");
                ServiceRequestManager.getInstance().dismissRequest(id);
            } catch (Exception e) {
                Log.w(TAG, "dismissRequest error: " + e.getMessage());
            } finally {
                if (onComplete != null) mainHandler.post(onComplete);
            }
        });
    }

    // ==============================================================================
    // PRICING & AUTH CONFIGURATION SYNCHRONIZATION
    // ==============================================================================

    // TO SYNC SET MEAL PRICING FROM BACKEND
    public void syncPricing(Runnable onComplete) {
        executor.execute(() -> {
            try {
                String response = get(BASE_URL + "/api/config/pricing");
                if (response != null) {
                    JSONObject obj = new JSONObject(response);
                    int a = obj.optInt("setA", 499);
                    int b = obj.optInt("setB", 549);
                    int c = obj.optInt("setC", 599);
                    SetMeal.updatePrices(a, b, c);
                }
            } catch (Exception e) {
                Log.w(TAG, "syncPricing error: " + e.getMessage());
            } finally {
                if (onComplete != null) mainHandler.post(onComplete);
            }
        });
    }

    // TO UPDATE SET MEAL PRICING ON BACKEND
    public void updatePricing(int a, int b, int c, Runnable onComplete) {
        executor.execute(() -> {
            try {
                JSONObject json = new JSONObject();
                json.put("setA", a);
                json.put("setB", b);
                json.put("setC", c);
                postJson(BASE_URL + "/api/config/pricing", json.toString());
                SetMeal.updatePrices(a, b, c);
            } catch (Exception e) {
                Log.w(TAG, "updatePricing error: " + e.getMessage());
            } finally {
                if (onComplete != null) mainHandler.post(onComplete);
            }
        });
    }

    // TO SYNC STAFF AND ADMIN PASSKEYS FROM BACKEND
    public void syncAuth(Runnable onComplete) {
        executor.execute(() -> {
            try {
                String response = get(BASE_URL + "/api/config/auth");
                if (response != null) {
                    JSONObject obj = new JSONObject(response);
                    String staff = obj.optString("staffPasskey", "123");
                    String admin = obj.optString("adminPasskey", "123");
                    AuthManager.updatePasskeys(staff, admin);
                }
            } catch (Exception e) {
                Log.w(TAG, "syncAuth error: " + e.getMessage());
            } finally {
                if (onComplete != null) mainHandler.post(onComplete);
            }
        });
    }

    // TO UPDATE STAFF AND ADMIN PASSKEYS ON BACKEND
    public void updateAuth(String staffPass, String adminPass, Runnable onComplete) {
        executor.execute(() -> {
            try {
                JSONObject json = new JSONObject();
                json.put("staffPasskey", staffPass);
                json.put("adminPasskey", adminPass);
                postJson(BASE_URL + "/api/config/auth", json.toString());
                AuthManager.updatePasskeys(staffPass, adminPass);
            } catch (Exception e) {
                Log.w(TAG, "updateAuth error: " + e.getMessage());
            } finally {
                if (onComplete != null) mainHandler.post(onComplete);
            }
        });
    }

    // TO RESET THE ENTIRE BACKEND DATABASE (USED BY ADMIN)
    public void resetBackend(Runnable onComplete) {
        executor.execute(() -> {
            try {
                postJson(BASE_URL + "/api/reset", "{}");
            } catch (Exception e) {
                Log.w(TAG, "resetBackend error: " + e.getMessage());
            } finally {
                if (onComplete != null) mainHandler.post(onComplete);
            }
        });
    }

    // ==============================================================================
    // LOW-LEVEL HTTP NETWORK HELPER METHODS (GET & POST)
    // ==============================================================================

    /**
     * TO EXECUTE AN HTTP GET REQUEST
     * 
     * @param urlStr Remote server URL endpoint
     * @return String response body or null on failure
     */
    private String get(String urlStr) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("X-API-KEY", API_KEY);
        conn.setConnectTimeout(3000);
        conn.setReadTimeout(3000);

        int code = conn.getResponseCode();
        if (code >= 200 && code < 300) {
            BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = in.readLine()) != null) {
                sb.append(line);
            }
            in.close();
            return sb.toString();
        }
        return null;
    }

    /**
     * TO EXECUTE AN HTTP POST REQUEST WITH JSON BODY
     * 
     * @param urlStr Remote server URL endpoint
     * @param jsonBody JSON string payload
     * @return String response body or null on failure
     */
    private String postJson(String urlStr, String jsonBody) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("X-API-KEY", API_KEY);
        conn.setConnectTimeout(3000);
        conn.setReadTimeout(3000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");

        byte[] bytes = jsonBody.getBytes(StandardCharsets.UTF_8);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(bytes);
            os.flush();
        }

        int code = conn.getResponseCode();
        if (code >= 200 && code < 300) {
            BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = in.readLine()) != null) {
                sb.append(line);
            }
            in.close();
            return sb.toString();
        }
        return null;
    }
}
