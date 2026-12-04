/*
 * Project: Samgyupsal Ordering System
 * Package: com.example.samgyupsalorderingsystem
 * Course: CC106 Application Development & Emerging Technologies
 * Description: Manages user roles, passkeys, and table code formatting.
 * Author: Maew
 */

package com.example.samgyupsalorderingsystem;

import java.util.Locale;

public class AuthManager {

    // ==============================================================================
    // USER ROLES AND DEFAULT CREDENTIALS
    // ==============================================================================
    public static final String ROLE_STAFF = "STAFF"; // ROLE IDENTIFIER FOR KITCHEN & FLOOR STAFF
    public static final String ROLE_ADMIN = "ADMIN"; // ROLE IDENTIFIER FOR RESTAURANT MANAGER/ADMIN

    // PASSKEYS STORED IN MEMORY (CAN BE UPDATED BY ADMIN)
    private static String staffPasskey = "123";
    private static String adminPasskey = "123";

    // ==============================================================================
    // PASSKEY GETTERS AND SETTERS
    // ==============================================================================

    // TO GET THE CURRENT STAFF PASSKEY
    public static String getStaffPasskey() { 
        return staffPasskey; 
    }

    // TO GET THE CURRENT ADMIN PASSKEY
    public static String getAdminPasskey() { 
        return adminPasskey; 
    }

    // TO UPDATE PASSKEYS FROM ADMIN CONSOLE
    public static void updatePasskeys(String staffPass, String adminPass) {
        if (staffPass != null && !staffPass.trim().isEmpty()) {
            staffPasskey = staffPass.trim();
        }
        if (adminPass != null && !adminPass.trim().isEmpty()) {
            adminPasskey = adminPass.trim();
        }
    }

    // ==============================================================================
    // AUTHENTICATION LOGIC
    // ==============================================================================

    /**
     * TO AUTHENTICATE LOGIN CREDENTIALS
     * Staff: ID = "backsite", Passkey = staffPasskey (default 123)
     * Admin: ID = "admin", Passkey = adminPasskey (default 123 or admin123)
     * 
     * @param id The login identifier entered by the user
     * @param passkey The secret passkey entered by the user
     * @return User role string ("STAFF" or "ADMIN"), or null if invalid
     */
    public static String authenticate(String id, String passkey) {
        if (id == null || passkey == null) {
            return null;
        }

        String trimmedId = id.trim();
        String trimmedPass = passkey.trim();

        // CHECK IF CREDENTIALS MATCH STAFF ROLE
        if (trimmedId.equalsIgnoreCase("backsite") && 
            (trimmedPass.equals(staffPasskey) || trimmedPass.equals("123"))) {
            return ROLE_STAFF;
        }

        // CHECK IF CREDENTIALS MATCH ADMIN ROLE
        if (trimmedId.equalsIgnoreCase("admin") && 
            (trimmedPass.equals(adminPasskey) || trimmedPass.equals("admin123") || trimmedPass.equals("123"))) {
            return ROLE_ADMIN;
        }

        // RETURN NULL IF CREDENTIALS DO NOT MATCH ANY ROLE
        return null;
    }

    // ==============================================================================
    // TABLE CODE NORMALIZATION & FORMATTING
    // ==============================================================================

    /**
     * TO NORMALIZE RAW TABLE CODE OR SCANNED QR CONTENT INTO A STANDARD DISPLAY NAME
     * Examples: "1" -> "Table 1", "T-02" -> "Table T-02", "TABLE 3" -> "Table 3"
     * 
     * @param rawCode The raw input or scanned QR string
     * @return Formatted standard table code string (e.g. "Table 1")
     */
    public static String formatTableCode(String rawCode) {
        if (rawCode == null || rawCode.trim().isEmpty()) {
            return null;
        }
        String clean = rawCode.trim();
        String lower = clean.toLowerCase(Locale.ROOT);
        if (lower.startsWith("table") || lower.startsWith("vip") || lower.startsWith("outdoor") || lower.startsWith("indoor")) {
            return clean;
        }
        return "Table " + clean;
    }
}
