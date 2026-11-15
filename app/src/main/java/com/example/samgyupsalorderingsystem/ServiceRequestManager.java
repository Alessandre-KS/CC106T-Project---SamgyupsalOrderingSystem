/*
 * Project: Samgyupsal Ordering System
 * Package: com.example.samgyupsalorderingsystem
 * Course: CC106 Application Development & Emerging Technologies
 * Description: Manages customer table service bell calls and checkout assistance requests.
 * Author: Maew
 */

package com.example.samgyupsalorderingsystem;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

public class ServiceRequestManager {

    // ==============================================================================
    // DATA MODEL: SERVICE REQUEST TICKET
    // ==============================================================================
    public static class Request {
        private final String id;         // UNIQUE REQUEST ID (e.g. "REQ-1")
        private final String tableCode;  // ORIGINATING DINING TABLE (e.g. "Table 1")
        private final String message;    // REQUEST DESCRIPTION
        private final boolean isCheckout;// TRUE IF CHECKOUT REQUEST, FALSE IF GENERAL CALL
        private final int totalBill;     // FINAL TOTAL BILL AMOUNT IF CHECKOUT
        private final long timestamp;    // CREATION TIMESTAMP

        // CONSTRUCTOR FOR GENERAL ASSISTANCE CALL
        public Request(String id, String tableCode, String message, long timestamp) {
            this(id, tableCode, message, false, 0, timestamp);
        }

        // CONSTRUCTOR FOR CHECKOUT REQUEST WITH FINAL BILL
        public Request(String id, String tableCode, String message, boolean isCheckout, int totalBill, long timestamp) {
            this.id = id;
            this.tableCode = tableCode;
            this.message = message;
            this.isCheckout = isCheckout;
            this.totalBill = totalBill;
            this.timestamp = timestamp;
        }

        public String getId() { return id; }
        public String getTableCode() { return tableCode; }
        public String getMessage() { return message; }
        public boolean isCheckout() { return isCheckout; }
        public int getTotalBill() { return totalBill; }
        public long getTimestamp() { return timestamp; }
    }

    // ==============================================================================
    // SINGLETON INSTANCE & THREAD-SAFE STORAGE
    // ==============================================================================
    private static ServiceRequestManager instance;
    private final List<Request> requests = new CopyOnWriteArrayList<>();
    private final AtomicInteger counter = new AtomicInteger(1);

    private ServiceRequestManager() {}

    // TO GET THE SINGLETON INSTANCE
    public static synchronized ServiceRequestManager getInstance() {
        if (instance == null) {
            instance = new ServiceRequestManager();
        }
        return instance;
    }

    // ==============================================================================
    // SERVICE CALL DISPATCH METHODS
    // ==============================================================================

    // TO DISPATCH A GENERAL ASSISTANCE CALL FROM TABLE TO STAFF
    public synchronized Request requestAssistance(String tableCode, String message) {
        String id = "REQ-" + counter.getAndIncrement();
        Request req = new Request(id, tableCode, message, false, 0, System.currentTimeMillis());
        requests.add(req);
        return req;
    }

    // TO DISPATCH A CHECKOUT REQUEST WITH BILL SUMMARY
    public synchronized Request requestCheckout(String tableCode, int totalBill) {
        String id = "REQ-" + counter.getAndIncrement();
        Request req = new Request(id, tableCode, "Table requesting checkout", true, totalBill, System.currentTimeMillis());
        requests.add(req);
        return req;
    }

    // ==============================================================================
    // REQUEST QUEUE MANAGEMENT
    // ==============================================================================

    // TO SYNCHRONIZE ACTIVE REQUESTS FROM BACKEND SERVER
    public synchronized void setRequests(List<Request> newRequests) {
        requests.clear();
        if (newRequests != null) {
            requests.addAll(newRequests);
        }
    }

    // TO RETRIEVE ALL ACTIVE REQUESTS FOR THE FLOOR STAFF STATION
    public List<Request> getActiveRequests() {
        return requests;
    }

    // TO DISMISS AN ATTENDED REQUEST WHEN STAFF SERVES THE TABLE
    public synchronized void dismissRequest(String id) {
        if (id == null) return;
        requests.removeIf(r -> id.equals(r.getId()));
    }

    // TO CLEAR ALL SERVICE CALLS (SYSTEM RESET)
    public synchronized void clearAll() {
        requests.clear();
        counter.set(1);
    }
}
