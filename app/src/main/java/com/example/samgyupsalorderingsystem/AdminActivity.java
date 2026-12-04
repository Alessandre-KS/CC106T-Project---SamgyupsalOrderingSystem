/*
 * Project: Samgyupsal Ordering System
 * Package: com.example.samgyupsalorderingsystem
 * Course: CC106 Application Development & Emerging Technologies
 * Description: Restaurant admin management console for revenue metrics, pricing, accounts, and reports.
 * Author: Maew
 */

package com.example.samgyupsalorderingsystem;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Admin Activity providing executive overview:
 * - Real-time Gross Revenue calculation and active dining tables counter
 * - Dynamic package pricing configuration (Set Meal A, B, C)
 * - Staff and Admin passkey management
 * - Daily sales and popular food item consumption reports
 * - End-of-day restaurant database reset
 * 
 * @author Maew
 */
public class AdminActivity extends AppCompatActivity {

    // ==============================================================================
    // UI VIEW REFERENCES AND STATE ATTRIBUTES
    // ==============================================================================

    // EXECUTIVE DASHBOARD METRIC LABELS
    private TextView tvAdminSales;               // TOTAL GROSS SALES DISPLAY (₱)
    private TextView tvAdminRevenueSubtitle;     // TABLES & GUESTS SUMMARY UNDER REVENUE
    private TextView tvAdminActiveTables;        // COUNT OF ACTIVE OCCUPIED TABLES
    private TextView tvAdminCompletedOrders;     // COUNT OF COMPLETED & DELIVERED ORDERS
    private TextView tvAdminOutOfStock;          // COUNT OF OUT-OF-STOCK INGREDIENTS

    // TILE SUBTITLE BADGES
    private TextView tvCardTimersSub;
    private TextView tvCardAvailSub;
    private TextView tvCardPricingSub;
    private TextView tvCardCustomSub;
    private TextView tvCardTablesSub;

    // BACKGROUND POLLING HANDLERS
    private Handler pollHandler;                 // HANDLER FOR 3-SECOND METRICS REFRESH
    private Runnable pollRunnable;               // RUNNABLE EXECUTING ORDERS & TIMERS SYNC

    // ==============================================================================
    // ACTIVITY LIFECYCLE METHODS
    // ==============================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        RestaurantConfigManager.getInstance().init(getApplicationContext());
        
        // ENABLE MODERN EDGE-TO-EDGE DISPLAY
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_admin);

        // SETUP WINDOW PADDING AND INSETS
        View adminRoot = findViewById(R.id.adminRoot);
        View headerContent = findViewById(R.id.adminHeaderContent);
        View scrollView = findViewById(R.id.adminScrollView);

        int baseHeaderTopPadding = headerContent.getPaddingTop();
        int baseBottomPadding = scrollView.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(adminRoot, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, 0, systemBars.right, 0);
            headerContent.setPadding(
                    headerContent.getPaddingLeft(),
                    baseHeaderTopPadding + systemBars.top,
                    headerContent.getPaddingRight(),
                    headerContent.getPaddingBottom()
            );
            scrollView.setPadding(
                    scrollView.getPaddingLeft(),
                    scrollView.getPaddingTop(),
                    scrollView.getPaddingRight(),
                    baseBottomPadding + systemBars.bottom
            );
            return insets;
        });

        // CONFIGURE STATUS BAR THEME
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) {
            controller.setAppearanceLightStatusBars(false);
            controller.setAppearanceLightNavigationBars(true);
        }

        // INITIALIZE ALL UI VIEWS AND LISTENERS
        initViews();
        updateMetrics();
    }

    @Override
    protected void onResume() {
        super.onResume();
        
        // REFRESH FULL SUITE OF DATA FROM SERVER
        syncAllData();
        
        // START 3-SECOND RECURRING POLLING
        startPolling();
    }

    @Override
    protected void onPause() {
        super.onPause();
        
        // STOP BACKGROUND POLLING THREAD
        stopPolling();
    }

    // ==============================================================================
    // SERVER SYNCHRONIZATION & RECURRING POLLING
    // ==============================================================================

    // TO SYNC PRICING, MENU CONFIG, PASSKEYS, ORDERS, AND TIMERS CASCADE FROM BACKEND
    private void syncAllData() {
        BackendSyncManager.getInstance().syncPricing(() -> {
            BackendSyncManager.getInstance().syncMenuConfig(() -> {
                BackendSyncManager.getInstance().syncAuth(() -> {
                    BackendSyncManager.getInstance().syncOrders(() -> {
                        BackendSyncManager.getInstance().syncAllTimers(this::updateMetrics);
                    });
                });
            });
        });
    }

    // TO START 3-SECOND BACKGROUND POLLING FOR LIVE REVENUE AND TABLE UPDATES
    private void startPolling() {
        if (pollHandler == null) pollHandler = new Handler(Looper.getMainLooper());
        if (pollRunnable == null) {
            pollRunnable = new Runnable() {
                @Override
                public void run() {
                    BackendSyncManager.getInstance().syncOrders(() -> {
                        BackendSyncManager.getInstance().syncAllTimers(AdminActivity.this::updateMetrics);
                    });
                    if (pollHandler != null) {
                        pollHandler.postDelayed(this, 3000);
                    }
                }
            };
        }
        pollHandler.postDelayed(pollRunnable, 3000);
    }

    // TO STOP 3-SECOND BACKGROUND POLLING
    private void stopPolling() {
        if (pollHandler != null && pollRunnable != null) {
            pollHandler.removeCallbacks(pollRunnable);
        }
    }

    // ==============================================================================
    // UI INITIALIZATION & BINDING
    // ==============================================================================

    // TO BIND COMPONENT REFERENCES FROM XML LAYOUT
    private void initViews() {
        tvAdminSales = findViewById(R.id.tvAdminSales);
        tvAdminRevenueSubtitle = findViewById(R.id.tvAdminRevenueSubtitle);
        tvAdminActiveTables = findViewById(R.id.tvAdminActiveTables);
        tvAdminCompletedOrders = findViewById(R.id.tvAdminCompletedOrders);
        tvAdminOutOfStock = findViewById(R.id.tvAdminOutOfStock);

        tvCardTimersSub = findViewById(R.id.tvCardTimersSub);
        tvCardAvailSub = findViewById(R.id.tvCardAvailSub);
        tvCardPricingSub = findViewById(R.id.tvCardPricingSub);
        tvCardCustomSub = findViewById(R.id.tvCardCustomSub);
        tvCardTablesSub = findViewById(R.id.tvCardTablesSub);

        MaterialButton btnAdminLogout = findViewById(R.id.btnAdminLogout);
        MaterialButton btnReports = findViewById(R.id.btnReports);
        View btnActiveTables = findViewById(R.id.btnActiveTables);
        View btnManageMenu = findViewById(R.id.btnManageMenu);
        View btnManageAvailability = findViewById(R.id.btnManageAvailability);
        View btnAddPackageOrDish = findViewById(R.id.btnAddPackageOrDish);
        View btnManageTables = findViewById(R.id.btnManageTables);
        View btnManageStaff = findViewById(R.id.btnManageStaff);
        View btnAdminResetDb = findViewById(R.id.btnAdminResetDb);

        // ATTACH ACTION DIALOG LISTENERS
        btnActiveTables.setOnClickListener(v -> showActiveTablesDialog());
        btnManageMenu.setOnClickListener(v -> showMenuPricingDialog());
        btnManageAvailability.setOnClickListener(v -> showIngredientAvailabilityDialog());
        btnAddPackageOrDish.setOnClickListener(v -> showAddPackageOrDishDialog());
        btnManageTables.setOnClickListener(v -> showManageTablesDialog());
        btnManageStaff.setOnClickListener(v -> showStaffAccountsDialog());
        btnReports.setOnClickListener(v -> showSalesReportDialog());
        btnAdminResetDb.setOnClickListener(v -> showResetDatabaseDialog());

        // LOGOUT ACTION
        btnAdminLogout.setOnClickListener(v -> {
            Toast.makeText(this, "Admin signed out", Toast.LENGTH_SHORT).show();
            finish();
        });

        // DISPLAY APP VERSION
        TextView tvAdminAppVersion = findViewById(R.id.tvAdminAppVersion);
        if (tvAdminAppVersion != null) {
            try {
                String v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
                tvAdminAppVersion.setText("Samgyupsal Ordering System • v" + v);
            } catch (Exception ignored) {
                tvAdminAppVersion.setText("Samgyupsal Ordering System • v1.0.8");
            }
        }
    }

    // ==============================================================================
    // EXECUTIVE REVENUE & ACTIVE TABLES METRICS CALCULATION
    // ==============================================================================

    // TO RECALCULATE GROSS REVENUE, ACTIVE TABLES, AND COMPLETED ORDER COUNTS
    // Formula: Total Sales = Sum of (Guests * Package Price) + Accumulated Time Extension Fees
    private void updateMetrics() {
        List<BacksiteOrder> orders = OrderRepository.getInstance().getAllOrders();
        Set<String> activeTables = new HashSet<>();
        int completedOrders = 0;
        int totalSales = 0;
        int totalPax = 0;
        int totalPwdSrDiscount = 0;

        // CALCULATE REVENUE FROM DISTINCT BILLED TABLES
        Set<String> billedTables = new HashSet<>();
        for (BacksiteOrder order : orders) {
            // COUNT ACTIVE OCCUPIED TABLES (Currently dining and not yet checked out)
            if (!TableTimerManager.getInstance().isTableCheckedOut(order.getTableCode()) && !order.isCheckedOut()) {
                activeTables.add(order.getTableCode());
            }

            // COUNT COMPLETED FOOD TICKETS (Served to tables or checked out)
            if (order.isServed() || order.isCheckedOut()) {
                completedOrders++;
            }

            // CALCULATE FINANCIAL SALES FROM STARTER PACKAGE (MINUS PWD/SR DISCOUNT) AND EXTENSION CHARGES
            if (!order.isAddon() && !billedTables.contains(order.getTableCode())) {
                billedTables.add(order.getTableCode());
                int pricePerPax = RestaurantConfigManager.getInstance().getSetPricePerPax(order.getSetMeal());
                int extFee = TableTimerManager.getInstance().getExtensionFee(order.getTableCode());
                totalPax += order.getHeadCount();
                totalPwdSrDiscount += RestaurantConfigManager.calculatePwdSeniorDiscount(
                        order.getHeadCount(), order.getDiscountCount(), pricePerPax);
                totalSales += RestaurantConfigManager.calculateFinalBill(
                        order.getHeadCount(), order.getDiscountCount(), pricePerPax, extFee);
            }
        }

        int pausedCount = 0;
        for (String table : activeTables) {
            if (TableTimerManager.getInstance().isTimerPaused(table)) {
                pausedCount++;
            }
        }

        RestaurantConfigManager cfg = RestaurantConfigManager.getInstance();
        int totalIngredients = cfg.getAllIngredientNames().size();
        int outOfStockCount = cfg.getUnavailableItems().size();
        int customSetsCount = cfg.getCustomSets().size();
        int customItemsCount = cfg.getCustomItems().size();
        int tableCount = cfg.getTableConfigs().size();

        // UPDATE EXECUTIVE SCORECARD & LIVE CARD SUBTITLES
        if (tvAdminSales != null) {
            tvAdminSales.setText("₱" + String.format(java.util.Locale.US, "%,d", totalSales));
        }
        if (tvAdminRevenueSubtitle != null) {
            String revSub = billedTables.size() + (billedTables.size() == 1 ? " table" : " tables")
                    + " • " + totalPax + (totalPax == 1 ? " guest" : " guests");
            if (totalPwdSrDiscount > 0) {
                revSub += " • -₱" + String.format(java.util.Locale.US, "%,d", totalPwdSrDiscount) + " PWD/Sr";
            }
            tvAdminRevenueSubtitle.setText(revSub);
        }
        if (tvAdminActiveTables != null) {
            tvAdminActiveTables.setText(activeTables.size() + " Active");
        }
        if (tvAdminCompletedOrders != null) {
            tvAdminCompletedOrders.setText(String.valueOf(completedOrders));
        }
        if (tvAdminOutOfStock != null) {
            tvAdminOutOfStock.setText(outOfStockCount + (outOfStockCount == 1 ? " Item" : " Items"));
        }
        if (tvCardTimersSub != null) {
            if (activeTables.isEmpty()) {
                tvCardTimersSub.setText("All tables free");
            } else if (pausedCount > 0) {
                tvCardTimersSub.setText(activeTables.size() + " dining • " + pausedCount + " paused");
            } else {
                tvCardTimersSub.setText(activeTables.size() + " active session(s)");
            }
        }
        if (tvCardAvailSub != null) {
            tvCardAvailSub.setText(outOfStockCount == 0
                    ? "All " + totalIngredients + " in stock"
                    : outOfStockCount + " marked Not Available");
        }
        if (tvCardPricingSub != null) {
            tvCardPricingSub.setText("₱" + SetMeal.getPriceSetA() + " / ₱" + SetMeal.getPriceSetB() + " / ₱" + SetMeal.getPriceSetC());
        }
        if (tvCardCustomSub != null) {
            tvCardCustomSub.setText(customSetsCount + " custom sets • " + customItemsCount + " dishes");
        }
        if (tvCardTablesSub != null) {
            tvCardTablesSub.setText(tableCount + " tables • Indoor/Outdoor/VIP");
        }
    }

    // ==============================================================================
    // ACTIVE TABLES & LIVE TIMER STATUS MODAL
    // ==============================================================================

    // TO SHOW ACTIVE TABLE SESSIONS AND ALLOW ADMIN TO FORCE-CHECKOUT A TABLE
    private void showActiveTablesDialog() {
        List<BacksiteOrder> orders = OrderRepository.getInstance().getAllOrders();
        Set<String> tables = new HashSet<>();
        for (BacksiteOrder o : orders) {
            if (!TableTimerManager.getInstance().isTableCheckedOut(o.getTableCode()) && !o.isCheckedOut()) {
                tables.add(o.getTableCode());
            }
        }

        if (tables.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Active Table Sessions")
                    .setMessage("No active dining sessions.\nAll tables are currently available.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }

        StringBuilder sb = new StringBuilder();
        for (String table : tables) {
            boolean started = TableTimerManager.getInstance().isTimerStarted(table);
            boolean paused = TableTimerManager.getInstance().isTimerPaused(table);
            String time = TableTimerManager.getInstance().getFormattedRemainingTime(table);
            int extFee = TableTimerManager.getInstance().getExtensionFee(table);
            BacksiteOrder initOrder = OrderRepository.getInstance().getActiveInitialOrder(table);
            String plan = initOrder != null ? " (" + initOrder.getHeadCount() + " Pax • " + initOrder.getSetMeal() + ")" : "";
            String displayName = RestaurantConfigManager.getInstance().getTableDisplayName(table);

            String timerState;
            if (!started) {
                timerState = "⏳ Waiting for food delivery";
            } else if (paused) {
                timerState = "⏸️ PAUSED at " + time + " (Accident / Hold)";
            } else {
                timerState = "⏱️ " + time + " remaining";
            }

            sb.append("• ").append(displayName).append(plan).append(":\n  ").append(timerState);
            if (extFee > 0) {
                sb.append(" (+₱").append(extFee).append(" extension)");
            }
            sb.append("\n\n");
        }

        new AlertDialog.Builder(this)
                .setTitle("Active Table Timers (" + tables.size() + " Active)")
                .setMessage(sb.toString().trim())
                .setPositiveButton("OK", null)
                .setNegativeButton("Pause / Resume Timer", (d, w) -> {
                    String[] tableArr = tables.toArray(new String[0]);
                    String[] labels = new String[tableArr.length];
                    for (int i = 0; i < tableArr.length; i++) {
                        boolean p = TableTimerManager.getInstance().isTimerPaused(tableArr[i]);
                        labels[i] = RestaurantConfigManager.getInstance().getTableDisplayName(tableArr[i])
                                + (p ? " [PAUSED -> Tap to Resume]" : " [Tap to Pause]");
                    }
                    new AlertDialog.Builder(this)
                            .setTitle("Pause or Resume Table Timer")
                            .setItems(labels, (dialog, idx) -> {
                                String selected = tableArr[idx];
                                if (!TableTimerManager.getInstance().isTimerStarted(selected)) {
                                    Toast.makeText(this, selected + " timer has not started yet.", Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                if (TableTimerManager.getInstance().isTimerPaused(selected)) {
                                    TableTimerManager.getInstance().resumeTimer(selected);
                                    BackendSyncManager.getInstance().resumeTimer(selected, null);
                                    updateMetrics();
                                    Toast.makeText(this, selected + " timer resumed!", Toast.LENGTH_SHORT).show();
                                } else {
                                    TableTimerManager.getInstance().pauseTimer(selected);
                                    BackendSyncManager.getInstance().pauseTimer(selected, null);
                                    updateMetrics();
                                    Toast.makeText(this, selected + " timer paused!", Toast.LENGTH_SHORT).show();
                                }
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .setNeutralButton("Checkout a Table", (d, w) -> {
                    String[] tableArr = tables.toArray(new String[0]);
                    new AlertDialog.Builder(this)
                            .setTitle("Select Table to Checkout")
                            .setItems(tableArr, (dialog, idx) -> {
                                String selected = tableArr[idx];
                                OrderRepository.getInstance().checkoutTable(selected);
                                TableTimerManager.getInstance().checkoutTable(selected);
                                BackendSyncManager.getInstance().checkoutTableOnBackend(selected, this::updateMetrics);
                                Toast.makeText(this, selected + " checked out by Admin!", Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .show();
    }

    // ==============================================================================
    // MENU PRICING MANAGEMENT DIALOG
    // ==============================================================================

    // TO DISPLAY MENU PRICING MANAGEMENT DIALOG FOR SET A, B, AND C
    private void showMenuPricingDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_manage_pricing, null);
        TextInputEditText etA = view.findViewById(R.id.etPriceA);
        TextInputEditText etB = view.findViewById(R.id.etPriceB);
        TextInputEditText etC = view.findViewById(R.id.etPriceC);

        // PRELOAD CURRENT PRICES
        etA.setText(String.valueOf(SetMeal.getPriceSetA()));
        etB.setText(String.valueOf(SetMeal.getPriceSetB()));
        etC.setText(String.valueOf(SetMeal.getPriceSetC()));

        new AlertDialog.Builder(this)
                .setTitle("Manage Menu Pricing")
                .setView(view)
                .setPositiveButton("Save & Update Prices", (d, w) -> {
                    try {
                        int priceA = Integer.parseInt(etA.getText() != null ? etA.getText().toString().trim() : "0");
                        int priceB = Integer.parseInt(etB.getText() != null ? etB.getText().toString().trim() : "0");
                        int priceC = Integer.parseInt(etC.getText() != null ? etC.getText().toString().trim() : "0");
                        if (priceA > 0 && priceB > 0 && priceC > 0) {
                            BackendSyncManager.getInstance().updatePricing(priceA, priceB, priceC, this::updateMetrics);
                            Toast.makeText(this, "Prices updated! Set A: ₱" + priceA + ", Set B: ₱" + priceB + ", Set C: ₱" + priceC, Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(this, "Prices must be greater than zero", Toast.LENGTH_SHORT).show();
                        }
                    } catch (Exception e) {
                        Toast.makeText(this, "Please enter valid numeric prices", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ==============================================================================
    // STAFF & ADMIN PASSKEYS MANAGEMENT DIALOG
    // ==============================================================================

    // TO DISPLAY PASSKEYS CONFIGURATION DIALOG
    private void showStaffAccountsDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_manage_staff, null);
        TextInputEditText etStaff = view.findViewById(R.id.etStaffPass);
        TextInputEditText etAdmin = view.findViewById(R.id.etAdminPass);

        // PRELOAD CURRENT PASSKEYS
        etStaff.setText(AuthManager.getStaffPasskey());
        etAdmin.setText(AuthManager.getAdminPasskey());

        new AlertDialog.Builder(this)
                .setTitle("Staff Passkeys & Accounts")
                .setView(view)
                .setPositiveButton("Save Passkeys", (d, w) -> {
                    String sPass = etStaff.getText() != null ? etStaff.getText().toString().trim() : "";
                    String aPass = etAdmin.getText() != null ? etAdmin.getText().toString().trim() : "";
                    if (!sPass.isEmpty() && !aPass.isEmpty()) {
                        BackendSyncManager.getInstance().updateAuth(sPass, aPass, null);
                        Toast.makeText(this, "Passkeys saved successfully!", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "Passkeys cannot be empty", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ==============================================================================
    // DAILY SALES & INVENTORY CONSUMPTION REPORT
    // ==============================================================================

    // TO GENERATE AND DISPLAY COMPREHENSIVE FINANCIAL AND INVENTORY AUDIT REPORT
    private void showSalesReportDialog() {
        List<BacksiteOrder> orders = OrderRepository.getInstance().getAllOrders();
        if (orders.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Daily Sales & Consumption Report")
                    .setMessage("No sales recorded yet today.\nTotal Revenue: ₱0\nNo items ordered.")
                    .setPositiveButton("Close", null)
                    .show();
            return;
        }

        StringBuilder sb = new StringBuilder();
        int grandTotal = 0;
        int totalPax = 0;
        Set<String> billedTables = new HashSet<>();
        Map<String, Integer> itemConsumption = new LinkedHashMap<>();

        // 1. AGGREGATE FOOD ITEM CONSUMPTIONS ACROSS ALL TICKETS (STARTERS + REFILLS)
        for (BacksiteOrder order : orders) {
            if (order.getItems() != null) {
                for (String itemStr : order.getItems()) {
                    if (itemStr == null || itemStr.trim().isEmpty()) continue;
                    int qty = 1;
                    String name = itemStr.trim();
                    if (name.contains("x ")) {
                        String[] parts = name.split("x ", 2);
                        try {
                            qty = Integer.parseInt(parts[0].trim());
                            name = parts[1].trim();
                        } catch (NumberFormatException ignored) {}
                    }
                    itemConsumption.put(name, itemConsumption.getOrDefault(name, 0) + qty);
                }
            }
        }

        // 2. AGGREGATE FINANCIAL BILLING BREAKDOWN PER TABLE
        for (BacksiteOrder order : orders) {
            if (!order.isAddon() && !billedTables.contains(order.getTableCode())) {
                billedTables.add(order.getTableCode());
                int price = RestaurantConfigManager.getInstance().getSetPricePerPax(order.getSetMeal());
                int discount = RestaurantConfigManager.calculatePwdSeniorDiscount(
                        order.getHeadCount(), order.getDiscountCount(), price);
                int extFee = TableTimerManager.getInstance().getExtensionFee(order.getTableCode());
                int subtotal = RestaurantConfigManager.calculateFinalBill(
                        order.getHeadCount(), order.getDiscountCount(), price, extFee);
                grandTotal += subtotal;
                totalPax += order.getHeadCount();

                String tableDisplay = RestaurantConfigManager.getInstance().getTableDisplayName(order.getTableCode());
                sb.append("• ").append(tableDisplay)
                  .append(" (").append(order.getHeadCount()).append(" Pax • ").append(order.getSetMeal()).append(")\n")
                  .append("  Base: ₱").append(price).append(" × ").append(order.getHeadCount()).append(" = ₱").append(String.format(java.util.Locale.US, "%,d", order.getHeadCount() * price));
                if (discount > 0) {
                    sb.append("\n  PWD/Sr Discount (20% × ").append(order.getDiscountCount()).append("): -₱")
                      .append(String.format(java.util.Locale.US, "%,d", discount));
                }
                if (extFee > 0) {
                    sb.append("\n  Extension Fee: +₱").append(extFee);
                }
                sb.append("\n  Subtotal: ₱").append(String.format(java.util.Locale.US, "%,d", subtotal)).append("\n\n");
            }
        }

        // 3. FINANCIAL SUMMARY SECTION
        sb.append("=============================\n");
        sb.append("📊 FINANCIAL OVERVIEW:\n");
        sb.append("• Total Tables Billed: ").append(billedTables.size()).append("\n");
        sb.append("• Total Guests (Pax): ").append(totalPax).append("\n");
        sb.append("• Total Gross Revenue: ₱").append(String.format(java.util.Locale.US, "%,d", grandTotal)).append("\n");

        // 4. POPULAR DISHES AND CONSUMPTION RANKINGS
        if (!itemConsumption.isEmpty()) {
            sb.append("\n=============================\n");
            sb.append("🥩 DAILY FOOD CONSUMPTION:\n");
            List<Map.Entry<String, Integer>> sorted = new ArrayList<>(itemConsumption.entrySet());
            sorted.sort((a, b) -> b.getValue().compareTo(a.getValue()));
            for (Map.Entry<String, Integer> entry : sorted) {
                sb.append("• ").append(entry.getKey()).append(": ").append(entry.getValue()).append(" ordered\n");
            }
        }

        // DISPLAY SALES & CONSUMPTION REPORT MODAL
        new AlertDialog.Builder(this)
                .setTitle("Daily Sales & Consumption Report")
                .setMessage(sb.toString().trim())
                .setPositiveButton("Close", null)
                .show();
    }

    // ==============================================================================
    // END-OF-DAY RESTAURANT DATABASE RESET
    // ==============================================================================

    // TO DISPLAY CONFIRMATION DIALOG BEFORE CLEARING ALL RESTAURANT SESSIONS & METRICS
    private void showResetDatabaseDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Reset Entire Restaurant Data")
                .setMessage("This will clear all orders, reset table dining sessions, and wipe the database clean (0 customers / ₱0 sales).\n\nProceed?")
                .setPositiveButton("Reset Everything", (dialog, which) -> {
                    OrderRepository.getInstance().clearAll();
                    TableTimerManager.getInstance().resetAll();
                    ServiceRequestManager.getInstance().clearAll();
                    BackendSyncManager.getInstance().resetBackend(null);
                    updateMetrics();
                    Toast.makeText(this, "Restaurant data reset! 0 orders, ₱0 sales.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ==============================================================================
    // INGREDIENT AVAILABILITY MANAGEMENT (NOT AVAILABLE TOGGLE)
    // ==============================================================================

    // TO DISPLAY LIST OF ALL INGREDIENTS WITH "NOT AVAILABLE" / "AVAILABLE" TOGGLE BUTTONS
    private void showIngredientAvailabilityDialog() {
        RestaurantConfigManager cfg = RestaurantConfigManager.getInstance();
        List<String> allIngredients = cfg.getAllIngredientNames();
        float density = getResources().getDisplayMetrics().density;

        android.widget.ScrollView scrollView = new android.widget.ScrollView(this);
        android.widget.LinearLayout listLayout = new android.widget.LinearLayout(this);
        listLayout.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (16 * density);
        listLayout.setPadding(pad, (int) (8 * density), pad, pad);

        for (String name : allIngredients) {
            android.widget.LinearLayout row = new android.widget.LinearLayout(this);
            row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setPadding(0, (int) (6 * density), 0, (int) (6 * density));

            android.widget.LinearLayout textCol = new android.widget.LinearLayout(this);
            textCol.setOrientation(android.widget.LinearLayout.VERTICAL);
            textCol.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                    0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvName = new TextView(this);
            tvName.setText(name);
            tvName.setTextColor(getColor(R.color.text_main));
            tvName.setTextSize(13);
            tvName.setTypeface(null, android.graphics.Typeface.BOLD);
            textCol.addView(tvName);

            TextView tvState = new TextView(this);
            tvState.setTextSize(11);
            textCol.addView(tvState);
            row.addView(textCol);

            MaterialButton btnToggle = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btnToggle.setAllCaps(false);
            btnToggle.setTextSize(11);
            btnToggle.setInsetTop(0);
            btnToggle.setInsetBottom(0);
            btnToggle.setCornerRadius((int) (8 * density));
            android.widget.LinearLayout.LayoutParams btnP = new android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, (int) (34 * density));
            btnP.setMarginStart((int) (8 * density));
            btnToggle.setLayoutParams(btnP);

            Runnable refreshRow = () -> {
                boolean avail = cfg.isItemAvailable(name);
                tvState.setText(avail ? "● Available" : "✕ Not Available (Disabled)");
                tvState.setTextColor(getColor(avail ? R.color.status_ready : R.color.primary));
                btnToggle.setText(avail ? "Not Available" : "Set Available");
                btnToggle.setTextColor(getColor(avail ? R.color.primary : R.color.status_ready));
                btnToggle.setStrokeColor(android.content.res.ColorStateList.valueOf(
                        getColor(avail ? R.color.primary : R.color.status_ready)));
            };
            refreshRow.run();

            btnToggle.setOnClickListener(v -> {
                boolean currentlyAvail = cfg.isItemAvailable(name);
                cfg.setItemAvailable(name, !currentlyAvail);
                refreshRow.run();
                BackendSyncManager.getInstance().updateMenuConfig(null);
            });

            row.addView(btnToggle);
            listLayout.addView(row);

            View div = new View(this);
            div.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT, (int) density));
            div.setBackgroundColor(getColor(R.color.divider_color));
            listLayout.addView(div);
        }

        scrollView.addView(listLayout);

        new AlertDialog.Builder(this)
                .setTitle("Ingredient Availability")
                .setView(scrollView)
                .setPositiveButton("Done", (d, w) -> updateMetrics())
                .setNeutralButton("Reset All Available", (d, w) -> {
                    for (String name : allIngredients) {
                        cfg.setItemAvailable(name, true);
                    }
                    BackendSyncManager.getInstance().updateMenuConfig(null);
                    updateMetrics();
                    Toast.makeText(this, "All ingredients marked Available!", Toast.LENGTH_SHORT).show();
                })
                .setOnDismissListener(d -> updateMetrics())
                .show();
    }

    // ==============================================================================
    // OWNER PACKAGE & SIDE DISH BUILDER
    // ==============================================================================

    // TO SHOW OPTIONS FOR ADDING OR REMOVING CUSTOM DISHES AND SET PACKAGES
    private void showAddPackageOrDishDialog() {
        String[] options = new String[] {
                "Add New Side Dish / Meat",
                "Add New Set Meal Package",
                "Remove Custom Side Dish / Meat",
                "Remove Custom Set Package"
        };
        new AlertDialog.Builder(this)
                .setTitle("Owner Menu Builder")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        showAddCustomDishDialog();
                    } else if (which == 1) {
                        showAddCustomSetDialog();
                    } else if (which == 2) {
                        showRemoveCustomDishDialog();
                    } else {
                        showRemoveCustomSetDialog();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAddCustomDishDialog() {
        float density = getResources().getDisplayMetrics().density;
        android.widget.LinearLayout form = new android.widget.LinearLayout(this);
        form.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (18 * density);
        form.setPadding(pad, (int) (8 * density), pad, pad);

        android.widget.EditText etName = new android.widget.EditText(this);
        etName.setHint("Dish / Side Name (e.g. Fish Cake)");
        form.addView(etName);

        android.widget.EditText etDesc = new android.widget.EditText(this);
        etDesc.setHint("Short Description (e.g. Savory Korean Odeng)");
        form.addView(etDesc);

        TextView tvCatLbl = new TextView(this);
        tvCatLbl.setText("Category:");
        tvCatLbl.setPadding(0, (int) (8 * density), 0, 0);
        form.addView(tvCatLbl);

        android.widget.Spinner spCat = new android.widget.Spinner(this);
        String[] catLabels = new String[] { "Side Dish & Banchan", "Signature Meat", "Rice & Dips / Extras" };
        String[] catKeys = new String[] { "SIDE", "MEAT", "EXTRA" };
        spCat.setAdapter(new android.widget.ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, catLabels));
        form.addView(spCat);

        TextView tvReqLbl = new TextView(this);
        tvReqLbl.setText("Included In:");
        tvReqLbl.setPadding(0, (int) (8 * density), 0, 0);
        form.addView(tvReqLbl);

        android.widget.Spinner spReq = new android.widget.Spinner(this);
        String[] reqLabels = new String[] { "All Sets (Set A & Up)", "Set Meal B & Up", "Set Meal C & Up" };
        String[] reqKeys = new String[] { "ALL", "SET_B", "SET_C" };
        spReq.setAdapter(new android.widget.ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, reqLabels));
        form.addView(spReq);

        new AlertDialog.Builder(this)
                .setTitle("Add New Side Dish / Meat")
                .setView(form)
                .setPositiveButton("Add to Menu", (d, w) -> {
                    String name = etName.getText().toString().trim();
                    String desc = etDesc.getText().toString().trim();
                    if (name.isEmpty()) {
                        Toast.makeText(this, "Dish name is required", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String cat = catKeys[spCat.getSelectedItemPosition()];
                    String req = reqKeys[spReq.getSelectedItemPosition()];
                    RestaurantConfigManager.getInstance().addCustomItem(
                            new RestaurantConfigManager.CustomMenuItem(name, desc, cat, req));
                    BackendSyncManager.getInstance().updateMenuConfig(null);
                    updateMetrics();
                    Toast.makeText(this, "Added \"" + name + "\" to menu!", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAddCustomSetDialog() {
        float density = getResources().getDisplayMetrics().density;
        android.widget.LinearLayout form = new android.widget.LinearLayout(this);
        form.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (18 * density);
        form.setPadding(pad, (int) (8 * density), pad, pad);

        android.widget.EditText etCode = new android.widget.EditText(this);
        etCode.setHint("Package Code (e.g. SET MEAL D)");
        form.addView(etCode);

        android.widget.EditText etTitle = new android.widget.EditText(this);
        etTitle.setHint("Package Title (e.g. Seafood & Wagyu)");
        form.addView(etTitle);

        android.widget.EditText etDesc = new android.widget.EditText(this);
        etDesc.setHint("Included Items Description");
        form.addView(etDesc);

        android.widget.EditText etPrice = new android.widget.EditText(this);
        etPrice.setHint("Price Per Guest (PHP, e.g. 699)");
        etPrice.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        form.addView(etPrice);

        android.widget.CheckBox cbCheese = new android.widget.CheckBox(this);
        cbCheese.setText("Includes Unlimited Cheese Dip");
        cbCheese.setChecked(true);
        form.addView(cbCheese);

        android.widget.CheckBox cbBeef = new android.widget.CheckBox(this);
        cbBeef.setText("Includes Premium Beef Cuts");
        cbBeef.setChecked(true);
        form.addView(cbBeef);

        new AlertDialog.Builder(this)
                .setTitle("Add New Set Meal Package")
                .setView(form)
                .setPositiveButton("Create Package", (d, w) -> {
                    String code = etCode.getText().toString().trim();
                    String title = etTitle.getText().toString().trim();
                    String desc = etDesc.getText().toString().trim();
                    int price = 0;
                    try {
                        price = Integer.parseInt(etPrice.getText().toString().trim());
                    } catch (NumberFormatException ignored) {}

                    if (code.isEmpty() || price <= 0) {
                        Toast.makeText(this, "Valid package code and price required", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    int nextRank = 4 + RestaurantConfigManager.getInstance().getCustomSets().size();
                    RestaurantConfigManager.getInstance().addCustomSet(
                            new RestaurantConfigManager.CustomSetPackage(
                                    code, title.isEmpty() ? code : title, desc, price,
                                    cbCheese.isChecked(), cbBeef.isChecked(), nextRank));
                    BackendSyncManager.getInstance().updateMenuConfig(null);
                    updateMetrics();
                    Toast.makeText(this, "Created package " + code + " (₱" + price + "/pax)!", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showRemoveCustomDishDialog() {
        List<RestaurantConfigManager.CustomMenuItem> items = RestaurantConfigManager.getInstance().getCustomItems();
        if (items.isEmpty()) {
            Toast.makeText(this, "No custom dishes added yet.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[items.size()];
        for (int i = 0; i < items.size(); i++) names[i] = items.get(i).name;
        new AlertDialog.Builder(this)
                .setTitle("Remove Custom Dish")
                .setItems(names, (d, i) -> {
                    RestaurantConfigManager.getInstance().removeCustomItem(names[i]);
                    BackendSyncManager.getInstance().updateMenuConfig(null);
                    updateMetrics();
                    Toast.makeText(this, "Removed " + names[i], Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showRemoveCustomSetDialog() {
        List<RestaurantConfigManager.CustomSetPackage> sets = RestaurantConfigManager.getInstance().getCustomSets();
        if (sets.isEmpty()) {
            Toast.makeText(this, "No custom packages added yet.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] codes = new String[sets.size()];
        for (int i = 0; i < sets.size(); i++) codes[i] = sets.get(i).code;
        new AlertDialog.Builder(this)
                .setTitle("Remove Custom Package")
                .setItems(codes, (d, i) -> {
                    RestaurantConfigManager.getInstance().removeCustomSet(codes[i]);
                    BackendSyncManager.getInstance().updateMenuConfig(null);
                    updateMetrics();
                    Toast.makeText(this, "Removed " + codes[i], Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ==============================================================================
    // TABLE ZONES (INDOOR / OUTDOOR / VIP) & GUEST LIMITS CONFIGURATION
    // ==============================================================================

    // TO CONFIGURE ZONE NAMES AND PER-TABLE MAX GUEST LIMITS
    private void showManageTablesDialog() {
        RestaurantConfigManager cfg = RestaurantConfigManager.getInstance();
        List<RestaurantConfigManager.TableConfig> tables = cfg.getTableConfigs();
        String[] items = new String[tables.size()];
        for (int i = 0; i < tables.size(); i++) {
            RestaurantConfigManager.TableConfig t = tables.get(i);
            items[i] = t.tableCode + " • " + t.zone + " (Max " + t.maxGuests + " Guests)";
        }

        new AlertDialog.Builder(this)
                .setTitle("Table Zones & Guest Limits")
                .setItems(items, (dialog, idx) -> {
                    RestaurantConfigManager.TableConfig selected = tables.get(idx);
                    float density = getResources().getDisplayMetrics().density;
                    android.widget.LinearLayout form = new android.widget.LinearLayout(this);
                    form.setOrientation(android.widget.LinearLayout.VERTICAL);
                    int pad = (int) (18 * density);
                    form.setPadding(pad, (int) (8 * density), pad, pad);

                    TextView tvZone = new TextView(this);
                    tvZone.setText("Table Zone:");
                    form.addView(tvZone);

                    android.widget.Spinner spZone = new android.widget.Spinner(this);
                    String[] zones = new String[] { "Indoor", "Outdoor", "VIP" };
                    spZone.setAdapter(new android.widget.ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, zones));
                    for (int z = 0; z < zones.length; z++) {
                        if (zones[z].equalsIgnoreCase(selected.zone)) spZone.setSelection(z);
                    }
                    form.addView(spZone);

                    TextView tvLimit = new TextView(this);
                    tvLimit.setText("Max Guests Per Table:");
                    tvLimit.setPadding(0, (int) (10 * density), 0, 0);
                    form.addView(tvLimit);

                    android.widget.EditText etMax = new android.widget.EditText(this);
                    etMax.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
                    etMax.setText(String.valueOf(selected.maxGuests));
                    form.addView(etMax);

                    new AlertDialog.Builder(this)
                            .setTitle("Edit " + selected.tableCode)
                            .setView(form)
                            .setPositiveButton("Save Table", (d2, w2) -> {
                                String newZone = zones[spZone.getSelectedItemPosition()];
                                int newMax = selected.maxGuests;
                                try {
                                    newMax = Integer.parseInt(etMax.getText().toString().trim());
                                } catch (NumberFormatException ignored) {}
                                if (newMax < 1) newMax = 1;
                                cfg.updateTableConfig(selected.tableCode, newZone, newMax);
                                BackendSyncManager.getInstance().updateMenuConfig(null);
                                updateMetrics();
                                Toast.makeText(this, selected.tableCode + " set to " + newZone + " (Max " + newMax + " Pax)", Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .setNegativeButton("Close", null)
                .show();
    }
}
