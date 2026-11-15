/*
 * Project: Samgyupsal Ordering System
 * Package: com.example.samgyupsalorderingsystem
 * Course: CC106 Application Development & Emerging Technologies
 * Description: Staff management interface with dual Chef KDS and Floor Service stations.
 * Author: Maew
 */

package com.example.samgyupsalorderingsystem;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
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
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Staff Activity providing dual-view operations:
 * 1. Chef Station: Kitchen Display System (KDS) showing pending tickets to prepare and mark ready.
 * 2. Floor Station: Pickup queue to serve dishes, start timers, attend calls, and confirm checkouts.
 * 
 * @author Maew
 */
public class StaffActivity extends AppCompatActivity {

    // ==============================================================================
    // UI VIEW REFERENCES AND STATE ATTRIBUTES
    // ==============================================================================

    // STATION LAYOUT CONTAINERS
    private LinearLayout layoutChefView;         // CHEF KITCHEN DISPLAY PANEL
    private LinearLayout layoutFloorView;        // FLOOR SERVICE PANEL

    // EMPTY QUEUE PLACEHOLDERS
    private TextView tvChefEmptyState;           // PLACEHOLDER WHEN NO CHEF ORDERS
    private TextView tvFloorEmptyState;          // PLACEHOLDER WHEN NO PICKUP ORDERS
    private TextView tvNoActiveTimers;           // PLACEHOLDER WHEN NO ACTIVE TIMERS

    // DYNAMIC CARD CONTAINERS
    private LinearLayout containerChefOrders;     // SCROLLABLE CONTAINER FOR CHEF ORDER CARDS
    private LinearLayout containerFloorOrders;    // SCROLLABLE CONTAINER FOR FLOOR PICKUP CARDS
    private LinearLayout containerAssistanceAlerts; // CONTAINER FOR CUSTOMER HELP & CHECKOUT ALERTS
    private LinearLayout containerTableTimers;   // CONTAINER FOR LIVE TABLE DINING TIMERS

    // BACKGROUND POLLING AND TIMER REFRESH HANDLERS
    private Handler pollHandler;                 // HANDLER FOR SERVER POLLING LOOP (2 SECONDS)
    private Runnable pollRunnable;               // RUNNABLE EXECUTING ORDERS & REQUESTS SYNC
    private Handler timerTickerHandler;          // HANDLER FOR TABLE TIMERS TICK LOOP (1 SECOND)
    private Runnable timerTickerRunnable;        // RUNNABLE TICKING TIMER COUNTDOWNS

    // ==============================================================================
    // ACTIVITY LIFECYCLE METHODS
    // ==============================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        // ENABLE MODERN EDGE-TO-EDGE DISPLAY
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_staff);

        // SETUP SYSTEM WINDOW INSETS
        View staffRoot = findViewById(R.id.staffRoot);
        View headerContent = findViewById(R.id.staffHeaderContent);
        View scrollView = findViewById(R.id.staffScrollView);

        int baseHeaderTopPadding = headerContent.getPaddingTop();
        int baseBottomPadding = scrollView.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(staffRoot, (v, insets) -> {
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
        setupStationToggle();
        setupFloorExtendTime();
        setupFloorCheckout();
        refreshOrders();
    }

    @Override
    protected void onResume() {
        super.onResume();
        
        // SYNC ORDERS, TIMERS, AND REQUESTS FROM BACKEND SERVER
        BackendSyncManager.getInstance().syncOrders(() -> {
            BackendSyncManager.getInstance().syncAllTimers(() -> {
                BackendSyncManager.getInstance().syncRequests(this::refreshOrders);
            });
        });
        
        // START LIVE 2-SECOND POLLING AND 1-SECOND TIMER COUNTDOWN TICKERS
        startPolling();
        startTimerTicker();
    }

    @Override
    protected void onPause() {
        super.onPause();
        
        // STOP BACKGROUND THREADS TO PREVENT BATTERY DRAIN AND LEAKS
        stopPolling();
        stopTimerTicker();
    }

    // ==============================================================================
    // REAL-TIME BACKGROUND POLLING & TIMER TICKERS
    // ==============================================================================

    // TO START BACKGROUND RECURRING 2-SECOND SERVER POLLING
    private void startPolling() {
        if (pollHandler == null) pollHandler = new Handler(Looper.getMainLooper());
        if (pollRunnable == null) {
            pollRunnable = new Runnable() {
                @Override
                public void run() {
                    BackendSyncManager.getInstance().syncOrders(() -> {
                        BackendSyncManager.getInstance().syncAllTimers(() -> {
                            BackendSyncManager.getInstance().syncRequests(() -> {
                                refreshOrders();
                            });
                        });
                    });
                    if (pollHandler != null) pollHandler.postDelayed(this, 2000);
                }
            };
        }
        pollHandler.postDelayed(pollRunnable, 2000);
    }

    // TO STOP SERVER POLLING
    private void stopPolling() {
        if (pollHandler != null && pollRunnable != null) {
            pollHandler.removeCallbacks(pollRunnable);
        }
    }

    // TO START 1-SECOND TIMER TICKER FOR LIVE COUNTDOWNS
    private void startTimerTicker() {
        if (timerTickerHandler == null) timerTickerHandler = new Handler(Looper.getMainLooper());
        if (timerTickerRunnable == null) {
            timerTickerRunnable = new Runnable() {
                @Override
                public void run() {
                    populateTableTimers();
                    if (timerTickerHandler != null) timerTickerHandler.postDelayed(this, 1000);
                }
            };
        }
        timerTickerHandler.postDelayed(timerTickerRunnable, 1000);
    }

    // TO STOP 1-SECOND TIMER TICKER
    private void stopTimerTicker() {
        if (timerTickerHandler != null && timerTickerRunnable != null) {
            timerTickerHandler.removeCallbacks(timerTickerRunnable);
        }
    }

    // ==============================================================================
    // UI INITIALIZATION & BINDING
    // ==============================================================================

    // TO BIND COMPONENT REFERENCES FROM XML LAYOUT
    private void initViews() {
        layoutChefView = findViewById(R.id.layoutChefView);
        layoutFloorView = findViewById(R.id.layoutFloorView);

        tvChefEmptyState = findViewById(R.id.tvChefEmptyState);
        tvFloorEmptyState = findViewById(R.id.tvFloorEmptyState);
        containerChefOrders = findViewById(R.id.containerChefOrders);
        containerFloorOrders = findViewById(R.id.containerFloorOrders);
        containerAssistanceAlerts = findViewById(R.id.containerAssistanceAlerts);
        tvNoActiveTimers = findViewById(R.id.tvNoActiveTimers);
        containerTableTimers = findViewById(R.id.containerTableTimers);

        // LOGOUT BUTTON LISTENER
        MaterialButton btnStaffLogout = findViewById(R.id.btnStaffLogout);
        btnStaffLogout.setOnClickListener(v -> {
            Toast.makeText(this, "Backsite signed out", Toast.LENGTH_SHORT).show();
            finish();
        });

        // CLEAR DATABASE RESET BUTTON LISTENER
        MaterialButton btnClearDatabase = findViewById(R.id.btnClearDatabase);
        if (btnClearDatabase != null) {
            btnClearDatabase.setOnClickListener(v -> showClearDatabaseConfirmation());
        }
    }

    // ==============================================================================
    // STATION TOGGLE (CHEF KITCHEN DISPLAY VS FLOOR SERVICE)
    // ==============================================================================

    // TO CONFIGURE TOGGLE BUTTON BETWEEN CHEF KDS AND FLOOR SERVICE STATIONS
    private void setupStationToggle() {
        MaterialButtonToggleGroup toggleGroup = findViewById(R.id.toggleStationGroup);
        toggleGroup.check(R.id.btnTabChef);

        toggleGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;

            // SHOW CHEF KITCHEN DISPLAY
            if (checkedId == R.id.btnTabChef) {
                layoutChefView.setVisibility(View.VISIBLE);
                layoutFloorView.setVisibility(View.GONE);
            } 
            // SHOW FLOOR SERVICE DISPLAY
            else if (checkedId == R.id.btnTabFloor) {
                layoutChefView.setVisibility(View.GONE);
                layoutFloorView.setVisibility(View.VISIBLE);
            }
        });
    }

    // TO CONFIGURE FLOOR EXTEND TIME BUTTON SHORTCUT
    private void setupFloorExtendTime() {
        MaterialButton btnStaffExtendTime = findViewById(R.id.btnStaffExtendTime);
        if (btnStaffExtendTime != null) {
            btnStaffExtendTime.setOnClickListener(v -> showStaffExtendTimeDialog());
        }
    }

    // TO CONFIGURE FLOOR MANUAL CHECKOUT BUTTON SHORTCUT
    private void setupFloorCheckout() {
        MaterialButton btnStaffCheckout = findViewById(R.id.btnStaffCheckout);
        if (btnStaffCheckout != null) {
            btnStaffCheckout.setOnClickListener(v -> showStaffCheckoutDialog());
        }
    }

    // TO REFRESH BOTH CHEF AND FLOOR STATION ORDER LISTS
    private void refreshOrders() {
        populateChefStation();
        populateFloorStation();
    }

    // ==============================================================================
    // CHEF KITCHEN DISPLAY SYSTEM (KDS) & "MARK READY"
    // ==============================================================================

    // TO POPULATE ALL ORDERS CURRENTLY PREPARING IN THE KITCHEN
    private void populateChefStation() {
        if (containerChefOrders == null) return;
        containerChefOrders.removeAllViews();

        List<BacksiteOrder> preparingOrders = OrderRepository.getInstance().getPreparingOrders();
        if (preparingOrders.isEmpty()) {
            tvChefEmptyState.setVisibility(View.VISIBLE);
        } else {
            tvChefEmptyState.setVisibility(View.GONE);
            for (BacksiteOrder order : preparingOrders) {
                View card = createChefOrderCard(order);
                containerChefOrders.addView(card);
            }
        }
    }

    /**
     * TO CREATE A KITCHEN ORDER TICKET CARD WITH A "MARK READY" BUTTON
     * 
     * @param order BacksiteOrder to display
     * @return Formatted MaterialCardView component
     */
    private View createChefOrderCard(BacksiteOrder order) {
        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, 0, (int) (12 * getResources().getDisplayMetrics().density));
        card.setLayoutParams(params);
        card.setRadius(12 * getResources().getDisplayMetrics().density);
        card.setCardElevation(2 * getResources().getDisplayMetrics().density);
        card.setCardBackgroundColor(getColor(R.color.surface_card));
        card.setStrokeColor(getColor(R.color.divider_color));
        card.setStrokeWidth(1);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (14 * getResources().getDisplayMetrics().density);
        content.setPadding(pad, pad, pad, pad);

        // HEADER: TABLE NAME AND ORDER TYPE BADGE
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView tvTitle = new TextView(this);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tvTitle.setLayoutParams(titleParams);
        tvTitle.setText(order.getTableDisplay() + " • " + order.getSetMeal());
        tvTitle.setTextColor(getColor(R.color.secondary));
        tvTitle.setTextSize(16);
        tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        header.addView(tvTitle);

        TextView tvBadge = new TextView(this);
        tvBadge.setText(order.getOrderTypeLabel());
        tvBadge.setTextColor(getColor(order.isAddon() ? R.color.primary : R.color.status_pending));
        tvBadge.setTypeface(null, android.graphics.Typeface.BOLD);
        tvBadge.setTextSize(11);
        header.addView(tvBadge);
        content.addView(header);

        // ITEMIZED FOOD ITEMS LIST
        TextView tvItems = new TextView(this);
        tvItems.setText(order.getFormattedItems());
        tvItems.setTextColor(getColor(R.color.text_main));
        tvItems.setTextSize(13);
        LinearLayout.LayoutParams itemsParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        itemsParams.setMargins(0, (int) (8 * getResources().getDisplayMetrics().density), 0, (int) (12 * getResources().getDisplayMetrics().density));
        tvItems.setLayoutParams(itemsParams);
        content.addView(tvItems);

        // "MARK READY" ACTION BUTTON
        MaterialButton btnReady = new MaterialButton(this);
        btnReady.setText("Mark Ready");
        btnReady.setAllCaps(false);
        btnReady.setTypeface(null, android.graphics.Typeface.BOLD);
        btnReady.setBackgroundColor(getColor(R.color.role_staff));
        btnReady.setTextColor(getColor(R.color.white));
        btnReady.setCornerRadius((int) (8 * getResources().getDisplayMetrics().density));
        btnReady.setOnClickListener(v -> {
            order.markReady();
            BackendSyncManager.getInstance().markOrderReady(order.getOrderId(), null);
            refreshOrders();
            Toast.makeText(this, order.getTableCode() + " order marked ready! Moved to Floor Staff pickup.", Toast.LENGTH_SHORT).show();
        });
        content.addView(btnReady);

        card.addView(content);
        return card;
    }

    // ==============================================================================
    // FLOOR SERVICE DISPLAY & "SERVE TO TABLE"
    // ==============================================================================

    // TO POPULATE FLOOR STATION ASSISTANCE ALERTS, TIMERS, AND PICKUP QUEUE
    private void populateFloorStation() {
        populateAssistanceAlerts();
        populateTableTimers();

        if (containerFloorOrders == null) return;
        containerFloorOrders.removeAllViews();

        List<BacksiteOrder> readyOrders = OrderRepository.getInstance().getReadyOrders();
        if (readyOrders.isEmpty()) {
            tvFloorEmptyState.setVisibility(View.VISIBLE);
        } else {
            tvFloorEmptyState.setVisibility(View.GONE);
            for (BacksiteOrder order : readyOrders) {
                View card = createFloorOrderCard(order);
                containerFloorOrders.addView(card);
            }
        }
    }

    /**
     * TO CREATE A PICKUP ORDER CARD WITH A "SERVE TO TABLE" BUTTON
     * 
     * @param order BacksiteOrder to display
     * @return Formatted MaterialCardView component
     */
    private View createFloorOrderCard(BacksiteOrder order) {
        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, 0, (int) (12 * getResources().getDisplayMetrics().density));
        card.setLayoutParams(params);
        card.setRadius(12 * getResources().getDisplayMetrics().density);
        card.setCardElevation(2 * getResources().getDisplayMetrics().density);
        card.setCardBackgroundColor(getColor(R.color.surface_card));
        card.setStrokeColor(getColor(R.color.divider_color));
        card.setStrokeWidth(1);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (14 * getResources().getDisplayMetrics().density);
        content.setPadding(pad, pad, pad, pad);

        // HEADER: TABLE NAME AND READY STATUS
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView tvTitle = new TextView(this);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tvTitle.setLayoutParams(titleParams);
        tvTitle.setText(order.getTableDisplay() + " • " + order.getSetMeal());
        tvTitle.setTextColor(getColor(R.color.secondary));
        tvTitle.setTextSize(16);
        tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        header.addView(tvTitle);

        TextView tvStatus = new TextView(this);
        tvStatus.setText("Ready for Delivery");
        tvStatus.setTextColor(getColor(R.color.status_ready));
        tvStatus.setTypeface(null, android.graphics.Typeface.BOLD);
        tvStatus.setTextSize(11);
        header.addView(tvStatus);
        content.addView(header);

        // ITEMIZED FOOD ITEMS LIST
        TextView tvItems = new TextView(this);
        tvItems.setText(order.getFormattedItems());
        tvItems.setTextColor(getColor(R.color.text_main));
        tvItems.setTextSize(13);
        LinearLayout.LayoutParams itemsParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        itemsParams.setMargins(0, (int) (8 * getResources().getDisplayMetrics().density), 0, (int) (12 * getResources().getDisplayMetrics().density));
        tvItems.setLayoutParams(itemsParams);
        content.addView(tvItems);

        // "SERVE TO TABLE" / "SERVE & START TIMER" ACTION BUTTON
        MaterialButton btnDeliver = new MaterialButton(this);
        boolean isInitial = !order.isAddon();
        btnDeliver.setText(isInitial ? "Serve & Start Timer" : "Serve to Table");
        btnDeliver.setAllCaps(false);
        btnDeliver.setTypeface(null, android.graphics.Typeface.BOLD);
        btnDeliver.setBackgroundColor(getColor(isInitial ? R.color.status_ready : R.color.primary));
        btnDeliver.setTextColor(getColor(R.color.white));
        btnDeliver.setCornerRadius((int) (8 * getResources().getDisplayMetrics().density));
        btnDeliver.setOnClickListener(v -> {
            order.markServed();
            BackendSyncManager.getInstance().markOrderDelivered(order.getOrderId(), null);
            if (isInitial) {
                // START 1-HOUR DINING TIMER UPON FIRST STARTER MEAL DELIVERY
                // The 60-minute dining timer begins only when food reaches the table, ensuring guests receive their full dining time
                TableTimerManager.getInstance().startTimer(order.getTableCode());
                Toast.makeText(this, order.getTableCode() + " delivered! 1-hour dining timer officially started ⏱️", Toast.LENGTH_SHORT).show();
            } else {
                // Refill add-on orders are served without altering or resetting the active table timer
                Toast.makeText(this, "Add-on order delivered to " + order.getTableCode() + "!", Toast.LENGTH_SHORT).show();
            }
            refreshOrders();
        });
        content.addView(btnDeliver);

        card.addView(content);
        return card;
    }

    // ==============================================================================
    // SERVICE ASSISTANCE ALERTS & CHECKOUT REQUEST CONFIRMATION
    // ==============================================================================

    // TO POPULATE CUSTOMER SERVICE REQUESTS (STAFF HELP & BILL-OUT CALLS)
    private void populateAssistanceAlerts() {
        if (containerAssistanceAlerts == null) return;
        containerAssistanceAlerts.removeAllViews();

        List<ServiceRequestManager.Request> requests = ServiceRequestManager.getInstance().getActiveRequests();
        if (requests.isEmpty()) {
            containerAssistanceAlerts.setVisibility(View.GONE);
            return;
        }

        containerAssistanceAlerts.setVisibility(View.VISIBLE);
        for (ServiceRequestManager.Request req : requests) {
            MaterialCardView card = new MaterialCardView(this);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            params.setMargins(0, 0, 0, (int) (8 * getResources().getDisplayMetrics().density));
            card.setLayoutParams(params);
            card.setRadius(10 * getResources().getDisplayMetrics().density);
            card.setCardElevation(2 * getResources().getDisplayMetrics().density);
            card.setCardBackgroundColor(getColor(R.color.surface_card));
            card.setStrokeColor(getColor(R.color.primary));
            card.setStrokeWidth(2);

            LinearLayout content = new LinearLayout(this);
            content.setOrientation(LinearLayout.HORIZONTAL);
            content.setGravity(android.view.Gravity.CENTER_VERTICAL);
            int pad = (int) (12 * getResources().getDisplayMetrics().density);
            content.setPadding(pad, pad, pad, pad);

            LinearLayout textCol = new LinearLayout(this);
            textCol.setOrientation(LinearLayout.VERTICAL);
            textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvHeader = new TextView(this);
            if (req.isCheckout()) {
                tvHeader.setText("🏁 " + req.getTableCode() + " Requesting Checkout");
            } else {
                tvHeader.setText("🛎️ " + req.getTableCode() + " Calling for Help");
            }
            tvHeader.setTextColor(getColor(R.color.primary));
            tvHeader.setTextSize(14);
            tvHeader.setTypeface(null, android.graphics.Typeface.BOLD);
            textCol.addView(tvHeader);

            TextView tvMsg = new TextView(this);
            if (req.isCheckout() && req.getTotalBill() > 0) {
                tvMsg.setText("Total Bill: ₱" + String.format(java.util.Locale.US, "%,d", req.getTotalBill()) + "\nCustomer finished dining and is ready to pay.");
            } else {
                tvMsg.setText(req.getMessage() != null && !req.getMessage().isEmpty() ? req.getMessage() : "Assistance / help requested");
            }
            tvMsg.setTextColor(getColor(R.color.text_main));
            tvMsg.setTextSize(13);
            textCol.addView(tvMsg);

            content.addView(textCol);

            // CHECKOUT REQUEST ACTION BUTTON
            if (req.isCheckout()) {
                MaterialButton btnConfirmCheckout = new MaterialButton(this);
                btnConfirmCheckout.setText("Confirm Checkout");
                btnConfirmCheckout.setAllCaps(false);
                btnConfirmCheckout.setBackgroundColor(getColor(R.color.primary));
                btnConfirmCheckout.setTextColor(getColor(R.color.white));
                btnConfirmCheckout.setTextSize(11);
                btnConfirmCheckout.setCornerRadius((int) (6 * getResources().getDisplayMetrics().density));
                btnConfirmCheckout.setOnClickListener(v -> {
                    new AlertDialog.Builder(this)
                            .setTitle("Confirm Checkout for " + req.getTableCode())
                            .setMessage("Confirm customer payment and checkout for " + req.getTableCode() + "?\n\nTotal Bill: ₱"
                                    + String.format(java.util.Locale.US, "%,d", req.getTotalBill())
                                    + "\n\nThis will stop the timer and officially complete the table's dining session.")
                            .setPositiveButton("Confirm Paid & Checkout", (d, w) -> {
                                OrderRepository.getInstance().checkoutTable(req.getTableCode());
                                TableTimerManager.getInstance().checkoutTable(req.getTableCode());
                                BackendSyncManager.getInstance().checkoutTableOnBackend(req.getTableCode(), null);
                                BackendSyncManager.getInstance().dismissRequest(req.getId(), null);
                                ServiceRequestManager.getInstance().dismissRequest(req.getId());
                                populateFloorStation();
                                Toast.makeText(this, req.getTableCode() + " checkout confirmed! Payment settled.", Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                });
                content.addView(btnConfirmCheckout);
            } 
            // GENERAL ASSISTANCE ACTION BUTTON
            else {
                MaterialButton btnAttend = new MaterialButton(this);
                btnAttend.setText("Attended");
                btnAttend.setAllCaps(false);
                btnAttend.setBackgroundColor(getColor(R.color.status_ready));
                btnAttend.setTextColor(getColor(R.color.white));
                btnAttend.setTextSize(11);
                btnAttend.setCornerRadius((int) (6 * getResources().getDisplayMetrics().density));
                btnAttend.setOnClickListener(v -> {
                    BackendSyncManager.getInstance().dismissRequest(req.getId(), null);
                    ServiceRequestManager.getInstance().dismissRequest(req.getId());
                    populateFloorStation();
                    Toast.makeText(this, req.getTableCode() + " request marked attended!", Toast.LENGTH_SHORT).show();
                });
                content.addView(btnAttend);
            }

            card.addView(content);
            containerAssistanceAlerts.addView(card);
        }
    }

    // ==============================================================================
    // ACTIVE DINING TABLE TIMERS HUD
    // ==============================================================================

    // TO POPULATE REAL-TIME COUNTDOWN TIMER CARDS FOR ALL OCCUPIED TABLES
    private void populateTableTimers() {
        if (containerTableTimers == null) return;
        containerTableTimers.removeAllViews();

        List<BacksiteOrder> orders = OrderRepository.getInstance().getAllOrders();
        Set<String> processedTables = new HashSet<>();
        List<String> activeTables = new ArrayList<>();

        // IDENTIFY ALL NON-CHECKED-OUT ACTIVE TABLES
        for (BacksiteOrder o : orders) {
            String table = o.getTableCode();
            if (!processedTables.contains(table)) {
                processedTables.add(table);
                if (!TableTimerManager.getInstance().isTableCheckedOut(table)) {
                    activeTables.add(table);
                }
            }
        }

        if (activeTables.isEmpty()) {
            if (tvNoActiveTimers != null) tvNoActiveTimers.setVisibility(View.VISIBLE);
            return;
        }

        if (tvNoActiveTimers != null) tvNoActiveTimers.setVisibility(View.GONE);

        // RENDER TIMER CARD FOR EACH ACTIVE TABLE
        for (String table : activeTables) {
            String setInfo = "";
            for (BacksiteOrder o : orders) {
                if (table.equalsIgnoreCase(o.getTableCode()) && !o.isAddon()) {
                    setInfo = o.getHeadCount() + " Pax • " + o.getSetMeal();
                    break;
                }
            }

            boolean isStarted = TableTimerManager.getInstance().isTimerStarted(table);
            boolean isExpired = TableTimerManager.getInstance().isExpired(table);
            long remaining = TableTimerManager.getInstance().getRemainingMillis(table);
            String timeStr = TableTimerManager.getInstance().getFormattedRemainingTime(table);

            MaterialCardView card = new MaterialCardView(this);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            params.setMargins(0, 0, 0, (int) (8 * getResources().getDisplayMetrics().density));
            card.setLayoutParams(params);
            card.setRadius(10 * getResources().getDisplayMetrics().density);
            card.setCardElevation(2 * getResources().getDisplayMetrics().density);
            card.setCardBackgroundColor(getColor(R.color.surface_card));

            // SET BORDER STROKE COLOR ACCORDING TO TIMER WARNING LEVEL
            int strokeColor;
            if (isExpired) {
                strokeColor = getColor(R.color.primary);
            } else if (remaining <= 10 * 60 * 1000L && isStarted) {
                strokeColor = getColor(R.color.primary);
            } else if (isStarted) {
                strokeColor = getColor(R.color.status_ready);
            } else {
                strokeColor = getColor(R.color.divider_color);
            }
            card.setStrokeColor(strokeColor);
            card.setStrokeWidth(2);

            LinearLayout content = new LinearLayout(this);
            content.setOrientation(LinearLayout.HORIZONTAL);
            content.setGravity(android.view.Gravity.CENTER_VERTICAL);
            int pad = (int) (12 * getResources().getDisplayMetrics().density);
            content.setPadding(pad, pad, pad, pad);

            LinearLayout textCol = new LinearLayout(this);
            textCol.setOrientation(LinearLayout.VERTICAL);
            textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            int extFee = TableTimerManager.getInstance().getExtensionFee(table);
            TextView tvTitle = new TextView(this);
            tvTitle.setText(table + (setInfo.isEmpty() ? "" : " • " + setInfo) + (extFee > 0 ? " (Extra: +₱" + extFee + ")" : ""));
            tvTitle.setTextColor(getColor(R.color.secondary));
            tvTitle.setTextSize(14);
            tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
            textCol.addView(tvTitle);

            TextView tvTimerStatus = new TextView(this);
            if (!isStarted) {
                tvTimerStatus.setText("⏳ Waiting for initial delivery (60:00 limit)");
                tvTimerStatus.setTextColor(getColor(R.color.text_muted));
            } else if (isExpired) {
                tvTimerStatus.setText("⏰ 00:00 EXPIRED • Dining time exceeded");
                tvTimerStatus.setTextColor(getColor(R.color.primary));
                tvTimerStatus.setTypeface(null, android.graphics.Typeface.BOLD);
            } else if (remaining <= 10 * 60 * 1000L) {
                tvTimerStatus.setText("⚠️ " + timeStr + " remaining (Less than 10 mins!)");
                tvTimerStatus.setTextColor(getColor(R.color.primary));
                tvTimerStatus.setTypeface(null, android.graphics.Typeface.BOLD);
            } else {
                tvTimerStatus.setText("⏱️ " + timeStr + " remaining");
                tvTimerStatus.setTextColor(getColor(R.color.status_ready));
                tvTimerStatus.setTypeface(null, android.graphics.Typeface.BOLD);
            }
            tvTimerStatus.setTextSize(13);
            textCol.addView(tvTimerStatus);
            content.addView(textCol);

            // QUICK CHECKOUT BUTTON FOR FLOOR STAFF
            MaterialButton btnCheckoutQuick = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btnCheckoutQuick.setText("Checkout");
            btnCheckoutQuick.setAllCaps(false);
            btnCheckoutQuick.setTextSize(11);
            btnCheckoutQuick.setStrokeColor(android.content.res.ColorStateList.valueOf(getColor(R.color.primary)));
            btnCheckoutQuick.setTextColor(getColor(R.color.primary));
            btnCheckoutQuick.setCornerRadius((int) (6 * getResources().getDisplayMetrics().density));
            LinearLayout.LayoutParams coParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, (int) (36 * getResources().getDisplayMetrics().density));
            btnCheckoutQuick.setLayoutParams(coParams);
            btnCheckoutQuick.setOnClickListener(v -> {
                new AlertDialog.Builder(this)
                        .setTitle("Checkout " + table)
                        .setMessage("Officially checkout " + table + " and free the table?")
                        .setPositiveButton("Confirm Checkout", (d, w) -> {
                            OrderRepository.getInstance().checkoutTable(table);
                            TableTimerManager.getInstance().checkoutTable(table);
                            BackendSyncManager.getInstance().checkoutTableOnBackend(table, null);
                            populateFloorStation();
                            Toast.makeText(this, table + " officially checked out! Table is now free.", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            });
            content.addView(btnCheckoutQuick);

            card.addView(content);
            containerTableTimers.addView(card);
        }
    }

    // ==============================================================================
    // STAFF MANUAL TIME EXTENSION & CHECKOUT DIALOGS
    // ==============================================================================

    // TO SHOW TABLE SELECTION DIALOG FOR STAFF-INITIATED TIME EXTENSIONS
    private void showStaffExtendTimeDialog() {
        String[] tables = new String[] { "Table 1", "Table 2", "Table 3", "Table 4", "Table 5" };
        new AlertDialog.Builder(this)
                .setTitle("Select Table to Extend")
                .setItems(tables, (dialog, tableIdx) -> {
                    String selectedTable = tables[tableIdx];
                    showStaffDurationDialog(selectedTable);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // TO SHOW DURATION OPTIONS (+30m, +1h) FOR TABLE EXTENSION
    private void showStaffDurationDialog(String tableCode) {
        String[] durations = new String[] { "+30 Minutes (+₱180)", "+1 Hour (60 mins) (+₱300)" };
        long[] millis = new long[] { 30 * 60 * 1000L, 60 * 60 * 1000L };
        int[] prices = new int[] { 180, 300 };

        new AlertDialog.Builder(this)
                .setTitle("Extend " + tableCode + " Dining Time")
                .setItems(durations, (dialog, which) -> {
                    long addedMillis = millis[which];
                    int fee = prices[which];
                    String label = durations[which];

                    new AlertDialog.Builder(this)
                            .setTitle("Confirm Extension for " + tableCode)
                            .setMessage("Extend " + tableCode + " dining time by " + label.split(" ")[0] + "?\n\n"
                                    + "Additional Charge: ₱" + fee + "\n"
                                    + "This fee will be added to the customer's bill.")
                            .setPositiveButton("Confirm (+₱" + fee + ")", (d, w) -> {
                                TableTimerManager.getInstance().extendTime(tableCode, addedMillis, fee);
                                BackendSyncManager.getInstance().extendTimer(tableCode, addedMillis, null);
                                populateTableTimers();
                                String formatted = TableTimerManager.getInstance().getFormattedRemainingTime(tableCode);
                                Toast.makeText(this, tableCode + " extended by " + label.split(" ")[0] + " (+₱" + fee + " added)! (Time remaining: " + formatted + ")", Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // TO SHOW TABLE SELECTION DIALOG FOR STAFF-INITIATED DIRECT CHECKOUT
    private void showStaffCheckoutDialog() {
        String[] tables = new String[] { "Table 1", "Table 2", "Table 3", "Table 4", "Table 5" };
        new AlertDialog.Builder(this)
                .setTitle("Select Table to Checkout")
                .setItems(tables, (dialog, tableIdx) -> {
                    String selectedTable = tables[tableIdx];
                    new AlertDialog.Builder(this)
                            .setTitle("Checkout " + selectedTable)
                            .setMessage("Are you sure you want to officially checkout " + selectedTable + "?\n\nThis will stop the dining timer, mark orders as checked out, and free the table for new customers.")
                            .setPositiveButton("Confirm Checkout", (d, w) -> {
                                OrderRepository.getInstance().checkoutTable(selectedTable);
                                TableTimerManager.getInstance().checkoutTable(selectedTable);
                                BackendSyncManager.getInstance().checkoutTableOnBackend(selectedTable, null);
                                refreshOrders();
                                Toast.makeText(this, selectedTable + " officially checked out! Table is now free.", Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ==============================================================================
    // DATABASE RESET & CLEAR ACTIONS
    // ==============================================================================

    // TO DISPLAY CONFIRMATION MODAL BEFORE CLEARING ENTIRE RESTAURANT DATABASE
    private void showClearDatabaseConfirmation() {
        new AlertDialog.Builder(this)
                .setTitle("Clear Database & Sessions")
                .setMessage("Are you sure you want to reset all data?\n\nThis will remove all customer orders, reset dining timers, and return the system to a clean fresh state (0 customers / 0 orders).")
                .setPositiveButton("Reset Everything", (dialog, which) -> {
                    OrderRepository.getInstance().clearAll();
                    TableTimerManager.getInstance().resetAll();
                    ServiceRequestManager.getInstance().clearAll();
                    BackendSyncManager.getInstance().resetBackend(null);
                    refreshOrders();
                    Toast.makeText(this, "Database cleaned! 0 orders, 0 active tables.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
