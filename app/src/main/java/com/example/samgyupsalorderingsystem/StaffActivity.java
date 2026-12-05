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
        RestaurantConfigManager.getInstance().init(getApplicationContext());
        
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
        
        // SYNC ORDERS, TIMERS, MENU CONFIG, AND REQUESTS FROM BACKEND SERVER
        BackendSyncManager.getInstance().syncMenuConfig(() -> {
            BackendSyncManager.getInstance().syncOrders(() -> {
                BackendSyncManager.getInstance().syncAllTimers(() -> {
                    BackendSyncManager.getInstance().syncRequests(this::refreshOrders);
                });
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
        tvTitle.setText(order.getRichTableDisplay() + " • " + order.getSetMeal());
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

        if (order.getDiscountCount() > 0) {
            TextView tvPriority = new TextView(this);
            tvPriority.setText("♿ Priority Assistance: " + order.getDiscountCount() + " PWD / Senior Guest");
            tvPriority.setTextColor(getColor(R.color.role_staff));
            tvPriority.setTextSize(12);
            tvPriority.setTypeface(null, android.graphics.Typeface.BOLD);
            tvPriority.setPadding(0, (int) (4 * getResources().getDisplayMetrics().density), 0, 0);
            content.addView(tvPriority);
        }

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
        tvTitle.setText(order.getRichTableDisplay() + " • " + order.getSetMeal());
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

        if (order.getDiscountCount() > 0) {
            TextView tvPriority = new TextView(this);
            tvPriority.setText("♿ Priority Assistance & 20% Discount ID Check (" + order.getDiscountCount() + " PWD/Sr)");
            tvPriority.setTextColor(getColor(R.color.role_staff));
            tvPriority.setTextSize(12);
            tvPriority.setTypeface(null, android.graphics.Typeface.BOLD);
            tvPriority.setPadding(0, (int) (4 * getResources().getDisplayMetrics().density), 0, 0);
            content.addView(tvPriority);
        }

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
        boolean timerAlreadyRunning = TableTimerManager.getInstance().isTimerStarted(order.getTableCode())
                && !TableTimerManager.getInstance().isTableCheckedOut(order.getTableCode());
        boolean shouldStartTimer = !timerAlreadyRunning;
        btnDeliver.setText(shouldStartTimer ? "Serve & Start Timer" : "Serve to Table");
        btnDeliver.setAllCaps(false);
        btnDeliver.setTypeface(null, android.graphics.Typeface.BOLD);
        btnDeliver.setBackgroundColor(getColor(shouldStartTimer ? R.color.status_ready : R.color.primary));
        btnDeliver.setTextColor(getColor(R.color.white));
        btnDeliver.setCornerRadius((int) (8 * getResources().getDisplayMetrics().density));
        btnDeliver.setOnClickListener(v -> {
            order.markServed();
            BackendSyncManager.getInstance().markOrderDelivered(order.getOrderId(), null);
            if (shouldStartTimer) {
                // START 1-HOUR DINING TIMER UPON FIRST MEAT DELIVERY (IF NOT ALREADY RUNNING)
                TableTimerManager.getInstance().startTimer(order.getTableCode());
                Toast.makeText(this, order.getTableCode() + " delivered! 1-hour dining timer officially started ⏱️", Toast.LENGTH_SHORT).show();
            } else {
                // Subsequent deliveries keep the existing active table timer running undisturbed
                Toast.makeText(this, "Order delivered to " + order.getTableCode() + "!", Toast.LENGTH_SHORT).show();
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
                btnConfirmCheckout.setOnClickListener(v -> showVerifiedCheckoutDialog(req.getTableCode(), req.getId()));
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
            boolean isPaused = TableTimerManager.getInstance().isTimerPaused(table);
            boolean isExpired = TableTimerManager.getInstance().isExpired(table);
            long remaining = TableTimerManager.getInstance().getRemainingMillis(table);
            String timeStr = TableTimerManager.getInstance().getFormattedRemainingTime(table);
            String tableDisplayName = RestaurantConfigManager.getInstance().getTableDisplayName(table);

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
            if (isPaused) {
                strokeColor = getColor(R.color.status_pending);
            } else if (isExpired) {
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
            tvTitle.setText(tableDisplayName + (setInfo.isEmpty() ? "" : " • " + setInfo) + (extFee > 0 ? " (Extra: +₱" + extFee + ")" : ""));
            tvTitle.setTextColor(getColor(R.color.secondary));
            tvTitle.setTextSize(14);
            tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
            textCol.addView(tvTitle);

            TextView tvTimerStatus = new TextView(this);
            if (!isStarted) {
                tvTimerStatus.setText("⏳ Waiting for initial delivery (60:00 limit)");
                tvTimerStatus.setTextColor(getColor(R.color.text_muted));
            } else if (isPaused) {
                tvTimerStatus.setText("⏸️ PAUSED (Accident / Hold) • " + timeStr + " frozen");
                tvTimerStatus.setTextColor(getColor(R.color.status_pending));
                tvTimerStatus.setTypeface(null, android.graphics.Typeface.BOLD);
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

            // ACTION STACK: PAUSE / RESUME (IF STARTED) + QUICK CHECKOUT
            LinearLayout btnCol = new LinearLayout(this);
            btnCol.setOrientation(LinearLayout.VERTICAL);
            btnCol.setGravity(android.view.Gravity.END);

            if (isStarted && !isExpired) {
                MaterialButton btnPauseResume = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
                btnPauseResume.setText(isPaused ? "Resume" : "Pause");
                btnPauseResume.setAllCaps(false);
                btnPauseResume.setTextSize(11);
                btnPauseResume.setInsetTop(0);
                btnPauseResume.setInsetBottom(0);
                btnPauseResume.setCornerRadius((int) (6 * getResources().getDisplayMetrics().density));
                LinearLayout.LayoutParams prParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, (int) (32 * getResources().getDisplayMetrics().density));
                prParams.bottomMargin = (int) (4 * getResources().getDisplayMetrics().density);
                btnPauseResume.setLayoutParams(prParams);

                if (isPaused) {
                    btnPauseResume.setBackgroundColor(getColor(R.color.status_ready));
                    btnPauseResume.setTextColor(getColor(R.color.white));
                    btnPauseResume.setStrokeWidth(0);
                    btnPauseResume.setOnClickListener(v -> {
                        TableTimerManager.getInstance().resumeTimer(table);
                        BackendSyncManager.getInstance().resumeTimer(table, null);
                        populateTableTimers();
                        Toast.makeText(this, tableDisplayName + " timer resumed!", Toast.LENGTH_SHORT).show();
                    });
                } else {
                    btnPauseResume.setStrokeColor(android.content.res.ColorStateList.valueOf(getColor(R.color.status_pending)));
                    btnPauseResume.setTextColor(getColor(R.color.status_pending));
                    btnPauseResume.setOnClickListener(v -> {
                        new AlertDialog.Builder(this)
                                .setTitle("Pause Timer • " + tableDisplayName)
                                .setMessage("Pause the dining countdown timer for " + tableDisplayName + " due to an accident or table issue?\n\nTime remaining (" + timeStr + ") will be frozen until resumed.")
                                .setPositiveButton("Pause Timer", (d, w) -> {
                                    TableTimerManager.getInstance().pauseTimer(table);
                                    BackendSyncManager.getInstance().pauseTimer(table, null);
                                    populateTableTimers();
                                    Toast.makeText(this, tableDisplayName + " timer paused at " + timeStr, Toast.LENGTH_SHORT).show();
                                })
                                .setNegativeButton("Cancel", null)
                                .show();
                    });
                }
                btnCol.addView(btnPauseResume);
            }

            // QUICK CHECKOUT BUTTON FOR FLOOR STAFF
            MaterialButton btnCheckoutQuick = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btnCheckoutQuick.setText("Checkout");
            btnCheckoutQuick.setAllCaps(false);
            btnCheckoutQuick.setTextSize(11);
            btnCheckoutQuick.setInsetTop(0);
            btnCheckoutQuick.setInsetBottom(0);
            btnCheckoutQuick.setStrokeColor(android.content.res.ColorStateList.valueOf(getColor(R.color.primary)));
            btnCheckoutQuick.setTextColor(getColor(R.color.primary));
            btnCheckoutQuick.setCornerRadius((int) (6 * getResources().getDisplayMetrics().density));
            LinearLayout.LayoutParams coParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, (int) (32 * getResources().getDisplayMetrics().density));
            btnCheckoutQuick.setLayoutParams(coParams);
            btnCheckoutQuick.setOnClickListener(v -> showVerifiedCheckoutDialog(table, null));
            btnCol.addView(btnCheckoutQuick);
            content.addView(btnCol);

            card.addView(content);
            containerTableTimers.addView(card);
        }
    }

    // ==============================================================================
    // STAFF MANUAL TIME EXTENSION & CHECKOUT DIALOGS
    // ==============================================================================

    // TO SHOW TABLE SELECTION DIALOG FOR STAFF-INITIATED TIME EXTENSIONS
    private void showStaffExtendTimeDialog() {
        List<RestaurantConfigManager.TableConfig> cfgs = RestaurantConfigManager.getInstance().getTableConfigs();
        String[] labels = new String[cfgs.size()];
        for (int i = 0; i < cfgs.size(); i++) {
            labels[i] = cfgs.get(i).tableCode + " (" + cfgs.get(i).zone + ")";
        }
        new AlertDialog.Builder(this)
                .setTitle("Select Table to Extend")
                .setItems(labels, (dialog, tableIdx) -> {
                    String selectedTable = cfgs.get(tableIdx).tableCode;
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
        List<RestaurantConfigManager.TableConfig> cfgs = RestaurantConfigManager.getInstance().getTableConfigs();
        String[] labels = new String[cfgs.size()];
        for (int i = 0; i < cfgs.size(); i++) {
            labels[i] = cfgs.get(i).tableCode + " (" + cfgs.get(i).zone + ")";
        }
        new AlertDialog.Builder(this)
                .setTitle("Select Table to Checkout")
                .setItems(labels, (dialog, tableIdx) -> {
                    String selectedTable = cfgs.get(tableIdx).tableCode;
                    showVerifiedCheckoutDialog(selectedTable, null);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // TO VERIFY PHYSICAL PWD/SENIOR IDS AND PREVENT DISCOUNT FRAUD BEFORE FINALIZING CHECKOUT
    private void showVerifiedCheckoutDialog(String tableCode, String requestId) {
        String displayName = RestaurantConfigManager.getInstance().getTableDisplayName(tableCode);
        BacksiteOrder initOrder = OrderRepository.getInstance().getActiveInitialOrder(tableCode);

        if (initOrder != null && initOrder.getDiscountCount() > 0) {
            int claimed = initOrder.getDiscountCount();
            int headCount = initOrder.getHeadCount();
            int price = RestaurantConfigManager.getInstance().getSetPricePerPax(initOrder.getSetMeal());
            int extFee = TableTimerManager.getInstance().getExtensionFee(tableCode);
            int discountedBill = RestaurantConfigManager.calculateFinalBill(headCount, claimed, price, extFee);
            int fullBill = RestaurantConfigManager.calculateFinalBill(headCount, 0, price, extFee);

            String fmtDisc = String.format(java.util.Locale.US, "%,d", discountedBill);
            String fmtFull = String.format(java.util.Locale.US, "%,d", fullBill);

            String msg = "Customer declared " + claimed + " of " + headCount + " Pax as PWD / Senior Citizen.\n\n"
                    + "• Verified Discounted Total: ₱" + fmtDisc + "\n"
                    + "• Full Regular Total (No Valid ID): ₱" + fmtFull + "\n\n"
                    + "Please inspect physical OSCA / PWD ID card(s) before confirming checkout.";

            new AlertDialog.Builder(this)
                    .setTitle("Verify PWD / Senior ID • " + displayName)
                    .setMessage(msg)
                    .setPositiveButton("Approve IDs (₱" + fmtDisc + ")", (d, w) ->
                            finalizeStaffCheckout(tableCode, requestId, claimed, discountedBill, false))
                    .setNeutralButton("Reject / Adjust ID", (d, w) -> {
                        String[] options = new String[claimed + 1];
                        options[0] = "0 Valid IDs (Reject All) • Charge Full ₱" + fmtFull;
                        for (int k = 1; k <= claimed; k++) {
                            int billK = RestaurantConfigManager.calculateFinalBill(headCount, k, price, extFee);
                            options[k] = k + (k == 1 ? " Valid ID" : " Valid IDs") + " • Charge ₱"
                                    + String.format(java.util.Locale.US, "%,d", billK);
                        }
                        new AlertDialog.Builder(this)
                                .setTitle("Select Verified Valid IDs • " + displayName)
                                .setItems(options, (d2, verifiedCount) -> {
                                    int verifiedBill = RestaurantConfigManager.calculateFinalBill(
                                            headCount, verifiedCount, price, extFee);
                                    finalizeStaffCheckout(tableCode, requestId, verifiedCount, verifiedBill, true);
                                })
                                .setNegativeButton("Back", null)
                                .show();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }

        // NO DISCOUNT CLAIMED: STANDARD CHECKOUT CONFIRMATION
        int computedBill = 0;
        if (initOrder != null) {
            int price = RestaurantConfigManager.getInstance().getSetPricePerPax(initOrder.getSetMeal());
            int extFee = TableTimerManager.getInstance().getExtensionFee(tableCode);
            computedBill = RestaurantConfigManager.calculateFinalBill(initOrder.getHeadCount(), 0, price, extFee);
        }
        final int finalBill = computedBill;
        String billNote = finalBill > 0
                ? "\n\nTotal Bill: ₱" + String.format(java.util.Locale.US, "%,d", finalBill)
                : "";

        new AlertDialog.Builder(this)
                .setTitle("Checkout " + displayName)
                .setMessage("Confirm payment and officially checkout " + displayName + "?" + billNote
                        + "\n\nThis will stop the dining timer and free the table for new customers.")
                .setPositiveButton("Confirm Paid & Checkout", (d, w) ->
                        finalizeStaffCheckout(tableCode, requestId, -1, finalBill, false))
                .setNegativeButton("Cancel", null)
                .show();
    }

    // TO COMMIT CHECKOUT LOCALLY AND TO FIRESTORE WITH VERIFIED DISCOUNT COUNT
    private void finalizeStaffCheckout(String tableCode, String requestId, int verifiedDiscountCount, int finalBill, boolean wasAdjusted) {
        if (verifiedDiscountCount >= 0) {
            OrderRepository.getInstance().setTableDiscountCount(tableCode, verifiedDiscountCount);
        }
        OrderRepository.getInstance().checkoutTable(tableCode);
        TableTimerManager.getInstance().checkoutTable(tableCode);
        BackendSyncManager.getInstance().checkoutTableOnBackend(tableCode, verifiedDiscountCount, null);
        if (requestId != null) {
            BackendSyncManager.getInstance().dismissRequest(requestId, null);
            ServiceRequestManager.getInstance().dismissRequest(requestId);
        }
        refreshOrders();

        String displayName = RestaurantConfigManager.getInstance().getTableDisplayName(tableCode);
        String billText = finalBill > 0 ? " (Final Bill: ₱" + String.format(java.util.Locale.US, "%,d", finalBill) + ")" : "";
        String prefix = wasAdjusted ? "Discount adjusted (" + verifiedDiscountCount + " valid ID). " : "";
        Toast.makeText(this, prefix + displayName + " checked out!" + billText, Toast.LENGTH_LONG).show();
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
