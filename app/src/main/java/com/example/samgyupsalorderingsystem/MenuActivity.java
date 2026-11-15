/*
 * Project: Samgyupsal Ordering System
 * Package: com.example.samgyupsalorderingsystem
 * Course: CC106 Application Development & Emerging Technologies
 * Description: Main ordering menu screen displaying meat cuts, sides, dining timer HUD, and checkout.
 * Author: Maew
 */

package com.example.samgyupsalorderingsystem;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Menu Activity displaying the interactive food menu, real-time dining timer countdown,
 * item quantity steppers, order submission to the kitchen, staff calling, and checkout billing.
 * 
 * @author Maew
 */
public class MenuActivity extends AppCompatActivity {

    // ==============================================================================
    // INTENT EXTRAS CONSTANTS
    // ==============================================================================
    public static final String EXTRA_TABLE_CODE = "EXTRA_TABLE_CODE";     // TABLE CODE IDENTIFIER
    public static final String EXTRA_SET_MEAL = "EXTRA_SET_MEAL";         // SELECTED PACKAGE TIER
    public static final String EXTRA_HAS_ORDERED = "EXTRA_HAS_ORDERED";   // ACTIVE SESSION FLAG
    public static final String EXTRA_HEAD_COUNT = "EXTRA_HEAD_COUNT";     // NUMBER OF GUESTS

    // ==============================================================================
    // TABLE AND SESSION STATE ATTRIBUTES
    // ==============================================================================
    private String tableCode;                    // ASSIGNED TABLE (e.g. "Table 1")
    private int headCount = 2;                   // NUMBER OF DINERS AT TABLE
    private SetMeal currentSet;                  // ACTIVE PACKAGE MEAL (SET A, B, OR C)
    private boolean hasOrdered = false;          // TRUE IF AT LEAST ONE ORDER PLACED

    // ==============================================================================
    // 1-HOUR DINING TIMER HUD VIEWS & HANDLERS
    // ==============================================================================
    private TextView tvTimerIcon;                // TIMER STATUS ICON (● OR ⏳)
    private TextView tvTimerTitle;               // TIMER STATUS TITLE
    private TextView tvTimerSubtitle;            // TIMER HELPER TEXT
    private TextView tvTimerCountdown;           // REMAINING TIME FORMATTED (MM:SS)

    private Handler timerHandler;                // UI THREAD HANDLER FOR TIMER TICK
    private Runnable timerRunnable;              // RUNNABLE LOOP UPDATING TIMER EVERY SECOND

    // ==============================================================================
    // ITEM CART & ORDER ACCUMULATOR
    // ==============================================================================
    private final Map<String, Integer> cart = new LinkedHashMap<>(); // ITEM NAME -> ORDER QUANTITY
    private final List<TextView> qtyViews = new ArrayList<>();       // ALL QUANTITY TEXT LABELS

    private TextView tvOrderCount;               // TOTAL ORDER ITEMS ACCUMULATOR
    private TextView tvOrderPreview;             // ORDER ITEMS SUMMARY LIST

    private AlertDialog waitingCheckoutDialog;  // MODAL SHOWN WHILE WAITING FOR FLOOR CHECKOUT
    private boolean checkoutCompleted = false;  // PREVENTS REPEATED CHECKOUT NOTIFICATIONS

    // ==============================================================================
    // ACTIVITY LIFECYCLE METHODS
    // ==============================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        // ENABLE MODERN EDGE-TO-EDGE DISPLAY
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_menu);

        // SETUP WINDOW PADDING AND INSETS
        View menuRoot = findViewById(R.id.menuRoot);
        View menuHeaderContent = findViewById(R.id.menuHeaderContent);
        View menuBottomContent = findViewById(R.id.menuBottomContent);

        int baseHeaderTopPadding = menuHeaderContent.getPaddingTop();
        int baseBottomPadding = menuBottomContent.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(menuRoot, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, 0, systemBars.right, 0);
            menuHeaderContent.setPadding(
                    menuHeaderContent.getPaddingLeft(),
                    baseHeaderTopPadding + systemBars.top,
                    menuHeaderContent.getPaddingRight(),
                    menuHeaderContent.getPaddingBottom()
            );
            menuBottomContent.setPadding(
                    menuBottomContent.getPaddingLeft(),
                    menuBottomContent.getPaddingTop(),
                    menuBottomContent.getPaddingRight(),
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

        // EXTRACT INTENT PARAMETERS
        extractIntentData();

        // INITIALIZE ALL UI VIEWS AND CONTROLS
        initViews();

        // SETUP SYSTEM BACK BUTTON INTERCEPTION
        setupBackPressHandling();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        
        // STOP TIMER BACKGROUND THREAD POLLING TO PREVENT MEMORY LEAKS
        if (timerHandler != null && timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
        }
    }

    // ==============================================================================
    // INTENT DATA EXTRACTION
    // ==============================================================================

    // TO EXTRACT INTENT DATA PASSED FROM SET SELECTION OR MAIN ACTIVITY
    private void extractIntentData() {
        tableCode = getIntent().getStringExtra(EXTRA_TABLE_CODE);
        if (tableCode == null || tableCode.trim().isEmpty()) {
            tableCode = "Table 1";
        }

        headCount = getIntent().getIntExtra(EXTRA_HEAD_COUNT, 2);
        if (headCount < 1) headCount = 1;

        String setMealStr = getIntent().getStringExtra(EXTRA_SET_MEAL);
        currentSet = SetMeal.fromString(setMealStr);
        hasOrdered = getIntent().getBooleanExtra(EXTRA_HAS_ORDERED, false);

        // RESET TIMER AND SESSION IF THIS IS A BRAND NEW DINING VISIT
        if (!hasOrdered && !OrderRepository.getInstance().hasInitialOrder(tableCode)) {
            TableTimerManager.getInstance().resetTable(tableCode);
            BackendSyncManager.getInstance().resetTableSession(tableCode, null);
        }
    }

    // ==============================================================================
    // UI INITIALIZATION & MENU ITEM BINDING
    // ==============================================================================

    // TO INITIALIZE ALL UI COMPONENTS, ITEM STEPPERS, AND BUTTON ACTION LISTENERS
    private void initViews() {
        // TABLE HEADER LABELS
        TextView tvTableNumber = findViewById(R.id.tvTableNumber);
        TextView tvSetMealBadge = findViewById(R.id.tvSetMealBadge);
        tvOrderCount = findViewById(R.id.tvOrderCount);
        tvOrderPreview = findViewById(R.id.tvOrderPreview);

        MaterialButton btnChangeSet = findViewById(R.id.btnChangeSet);
        MaterialButton btnCallStaff = findViewById(R.id.btnCallStaff);
        MaterialButton btnExitMenu = findViewById(R.id.btnExitMenu);
        MaterialButton btnSubmitOrder = findViewById(R.id.btnSubmitOrder);

        tvTableNumber.setText(tableCode + " • " + headCount + " Pax");
        tvSetMealBadge.setText(currentSet.getCode() + " (₱" + currentSet.getPricePerPax() + "/pax) • " + currentSet.getTitle());

        // 1-HOUR DINING TIMER HUD
        tvTimerIcon = findViewById(R.id.tvTimerIcon);
        tvTimerTitle = findViewById(R.id.tvTimerTitle);
        tvTimerSubtitle = findViewById(R.id.tvTimerSubtitle);
        tvTimerCountdown = findViewById(R.id.tvTimerCountdown);
        MaterialButton btnExtendTimer = findViewById(R.id.btnExtendTimer);
        if (btnExtendTimer != null) {
            btnExtendTimer.setOnClickListener(v -> showExtendTimeDialog());
        }

        // START LIVE TIMER REFRESH LOOP
        startTimerUpdates();

        // BIND PORK MEAT ITEM CONTROLS (INCLUDED IN ALL SETS)
        setupItemControls(R.id.btnMinusNormalPork, R.id.btnPlusNormalPork, R.id.tvQtyNormalPork,
                "Plain Pork Belly (Samgyupsal)", true, null);

        setupItemControls(R.id.btnMinusSpicyPork, R.id.btnPlusSpicyPork, R.id.tvQtySpicyPork,
                "Spicy Pork (Yangnyeom Bulgogi)", true, null);

        setupItemControls(R.id.btnMinusSweetPork, R.id.btnPlusSweetPork, R.id.tvQtySweetPork,
                "Sweet Soy Marinated Pork", true, null);

        // BIND PREMIUM BEEF ITEMS (SET C ONLY)
        TextView tvStatusPlainBeef = findViewById(R.id.tvStatusPlainBeef);
        TextView tvStatusBulgogiBeef = findViewById(R.id.tvStatusBulgogiBeef);

        if (currentSet.hasBeef()) {
            tvStatusPlainBeef.setText("Included in your " + currentSet.getCode() + " • Premium cut");
            tvStatusPlainBeef.setTextColor(getColor(R.color.status_ready));
            tvStatusBulgogiBeef.setText("Included in your " + currentSet.getCode() + " • Sweet soy marinade");
            tvStatusBulgogiBeef.setTextColor(getColor(R.color.status_ready));

            setupItemControls(R.id.btnMinusPlainBeef, R.id.btnPlusPlainBeef, R.id.tvQtyPlainBeef,
                    "Plain Beef Samgyup (Woosamgyup)", true, null);
            setupItemControls(R.id.btnMinusBulgogiBeef, R.id.btnPlusBulgogiBeef, R.id.tvQtyBulgogiBeef,
                    "Sweet Marinated Beef (Bulgogi)", true, null);
        } else {
            tvStatusPlainBeef.setText("Requires SET MEAL C (Pork & Beef)");
            tvStatusPlainBeef.setTextColor(getColor(R.color.primary));
            tvStatusBulgogiBeef.setText("Requires SET MEAL C (Pork & Beef)");
            tvStatusBulgogiBeef.setTextColor(getColor(R.color.primary));

            setupItemControls(R.id.btnMinusPlainBeef, R.id.btnPlusPlainBeef, R.id.tvQtyPlainBeef,
                    "Plain Beef Samgyup (Woosamgyup)", false, "SET MEAL C");
            setupItemControls(R.id.btnMinusBulgogiBeef, R.id.btnPlusBulgogiBeef, R.id.tvQtyBulgogiBeef,
                    "Sweet Marinated Beef (Bulgogi)", false, "SET MEAL C");
        }

        // BIND AUTHENTIC SAMGYUPSAL SIDE DISHES (FREELY ORDERABLE)
        setupItemControls(R.id.btnMinusLettuce, R.id.btnPlusLettuce, R.id.tvQtyLettuce,
                "Fresh Lettuce Basket (Sangchu)", true, null);

        setupItemControls(R.id.btnMinusKimchi, R.id.btnPlusKimchi, R.id.tvQtyKimchi,
                "Kimchi", true, null);

        setupItemControls(R.id.btnMinusPotatoes, R.id.btnPlusPotatoes, R.id.tvQtyPotatoes,
                "Sweet Marble Potatoes (Gamja Jorim)", true, null);

        setupItemControls(R.id.btnMinusJapchae, R.id.btnPlusJapchae, R.id.tvQtyJapchae,
                "Korean Japchae (Glass Noodles)", true, null);

        setupItemControls(R.id.btnMinusPamuchim, R.id.btnPlusPamuchim, R.id.tvQtyPamuchim,
                "Scallion Green Onion Salad (Pamuchim)", true, null);

        setupItemControls(R.id.btnMinusRice, R.id.btnPlusRice, R.id.tvQtyRice,
                "Steamed White Rice (Bap)", true, null);

        setupItemControls(R.id.btnMinusSsamjang, R.id.btnPlusSsamjang, R.id.tvQtySsamjang,
                "Ssamjang & Sesame Oil Dip", true, null);

        // BIND CHEESE DIP (SETS B & C ONLY)
        TextView tvCheeseStatus = findViewById(R.id.tvCheeseStatus);
        if (currentSet.hasCheese()) {
            tvCheeseStatus.setText("Included in your " + currentSet.getCode() + " • Cheese dip");
            tvCheeseStatus.setTextColor(getColor(R.color.status_ready));
            setupItemControls(R.id.btnMinusCheese, R.id.btnPlusCheese, R.id.tvQtyCheese,
                    "Cheese Dip", true, null);
        } else {
            tvCheeseStatus.setText("Requires SET MEAL B or C");
            tvCheeseStatus.setTextColor(getColor(R.color.primary));
            setupItemControls(R.id.btnMinusCheese, R.id.btnPlusCheese, R.id.tvQtyCheese,
                    "Cheese Dip", false, "SET MEAL B or C");
        }

        // CONFIGURE ORDER SUBMIT BUTTON
        btnSubmitOrder.setOnClickListener(v -> {
            if (cart.isEmpty()) {
                Toast.makeText(this, "Please add items to your order first.", Toast.LENGTH_SHORT).show();
            } else {
                showOrderConfirmation();
            }
        });

        // CONFIGURE CHANGE SET BUTTON
        btnChangeSet.setOnClickListener(v -> {
            Intent intent = new Intent(this, SetSelectionActivity.class);
            intent.putExtra(SetSelectionActivity.EXTRA_TABLE_CODE, tableCode);
            intent.putExtra(SetSelectionActivity.EXTRA_HEAD_COUNT, headCount);
            intent.putExtra(SetSelectionActivity.EXTRA_CURRENT_SET, currentSet.name());
            intent.putExtra(SetSelectionActivity.EXTRA_HAS_ORDERED, hasOrdered);
            startActivity(intent);
            finish();
        });

        // CONFIGURE CALL STAFF BUTTON (ASSISTANCE CALL)
        if (btnCallStaff != null) {
            btnCallStaff.setOnClickListener(v -> showCallStaffDialog());
        }

        // CONFIGURE EXIT / CHECKOUT TABLE BUTTON
        btnExitMenu.setOnClickListener(v -> showExitOrCheckoutDialog());
    }

    // ==============================================================================
    // CART & ITEM QUANTITY MANAGEMENT
    // ==============================================================================

    // TO SETUP STEPPER BUTTONS (+ AND -) AND QUANTITY LABELS FOR A MENU ITEM
    private void setupItemControls(int minusBtnId, int plusBtnId, int qtyViewId,
                                   String itemName, boolean isAllowedInSet, String requiredSet) {
        MaterialButton btnMinus = findViewById(minusBtnId);
        MaterialButton btnPlus = findViewById(plusBtnId);
        TextView tvQty = findViewById(qtyViewId);

        qtyViews.add(tvQty);

        // INCREMENT QUANTITY (OR PROMPT UPGRADE IF ITEM REQUIRES HIGHER TIER)
        btnPlus.setOnClickListener(v -> {
            if (!isAllowedInSet) {
                promptUpgrade(itemName, requiredSet);
            } else {
                updateQuantity(itemName, 1, tvQty);
            }
        });

        // DECREMENT QUANTITY
        btnMinus.setOnClickListener(v -> {
            updateQuantity(itemName, -1, tvQty);
        });
    }

    // TO UPDATE CART MAP AND REFRESH QUANTITY TEXT VIEW
    private void updateQuantity(String itemName, int delta, TextView qtyView) {
        int current = cart.getOrDefault(itemName, 0);
        int newQty = Math.max(0, current + delta);

        if (newQty == 0) {
            cart.remove(itemName);
        } else {
            cart.put(itemName, newQty);
        }

        if (qtyView != null) {
            qtyView.setText(String.valueOf(newQty));
        }

        updateBottomSummary();
    }

    // TO UPDATE BOTTOM SUMMARY BAR WITH TOTAL ITEM COUNT AND PREVIEW LIST
    private void updateBottomSummary() {
        int totalItems = 0;
        StringBuilder preview = new StringBuilder();

        for (Map.Entry<String, Integer> entry : cart.entrySet()) {
            totalItems += entry.getValue();
            if (preview.length() > 0) preview.append(", ");
            preview.append(entry.getValue()).append("x ").append(entry.getKey());
        }

        tvOrderCount.setText("Total Items: " + totalItems);
        if (totalItems > 0) {
            tvOrderPreview.setText(preview.toString());
        } else {
            tvOrderPreview.setText("No items selected yet");
        }
    }

    // ==============================================================================
    // KITCHEN ORDER CONFIRMATION & SUBMISSION
    // ==============================================================================

    // TO DISPLAY ORDER CONFIRMATION MODAL BEFORE SENDING TICKET TO KITCHEN
    private void showOrderConfirmation() {
        // PREVENT NEW ORDERS IF 1-HOUR DINING TIME HAS EXPIRED
        if (TableTimerManager.getInstance().isExpired(tableCode)) {
            new AlertDialog.Builder(this)
                    .setTitle("1-Hour Dining Time Ended")
                    .setMessage("Your table's unlimited dining session has ended. Would you like to extend your dining time or settle your bill?")
                    .setPositiveButton("Extend Time ⏱️", (dialog, which) -> showExtendTimeDialog())
                    .setNegativeButton("Settle Bill", null)
                    .show();
            return;
        }

        // BUILD READABLE ITEMIZED LIST FOR MODAL
        StringBuilder orderList = new StringBuilder();
        for (Map.Entry<String, Integer> entry : cart.entrySet()) {
            orderList.append("• ").append(entry.getValue()).append("x ").append(entry.getKey()).append("\n");
        }

        String dialogTitle = hasOrdered ? "Send Add-on Order to Kitchen?" : "Send Order to Kitchen?";
        String orderTypeNote = hasOrdered ? "\nType: [ADD-ON ORDER] (Separate ticket)" : "";

        new AlertDialog.Builder(this)
                .setTitle(dialogTitle)
                .setMessage("Table: " + tableCode + " (" + headCount + " Pax • " + currentSet.getCode() + ")" + orderTypeNote + "\n\nItems to prepare:\n" + orderList.toString().trim())
                .setPositiveButton("Send Order", (dialog, which) -> {
                    boolean wasAddon = hasOrdered;
                    hasOrdered = true;

                    // CONVERT CART ENTRIES TO STRING LIST
                    List<String> orderItemsList = new ArrayList<>();
                    for (Map.Entry<String, Integer> entry : cart.entrySet()) {
                        orderItemsList.add(entry.getValue() + "x " + entry.getKey());
                    }

                    // CREATE ORDER IN LOCAL REPOSITORY AND SYNC TO BACKEND SERVER
                    BacksiteOrder newOrder = OrderRepository.getInstance().createOrder(
                            tableCode, headCount, currentSet.getCode(), orderItemsList, wasAddon);
                    BackendSyncManager.getInstance().sendOrder(newOrder, null);

                    // DISPLAY SUCCESS TOAST
                    String toastMsg = wasAddon
                            ? "Add-on order sent to kitchen as a separate ticket for " + tableCode + " (" + headCount + " Pax)!"
                            : "Order sent to kitchen for " + tableCode + " (" + headCount + " Pax)!";
                    Toast.makeText(this, toastMsg, Toast.LENGTH_LONG).show();

                    // RESET CART AND ZERO-OUT UI COUNTERS
                    cart.clear();
                    for (TextView tv : qtyViews) {
                        tv.setText("0");
                    }
                    updateBottomSummary();
                })
                .setNegativeButton("Add More", null)
                .show();
    }

    // ==============================================================================
    // 1-HOUR DINING TIMER HUD & EXTENSION MODAL
    // ==============================================================================

    // TO START BACKGROUND REFRESH LOOP FOR DINING COUNTDOWN HUD
    private void startTimerUpdates() {
        timerHandler = new Handler(Looper.getMainLooper());
        timerRunnable = new Runnable() {
            private int tick = 0;
            @Override
            public void run() {
                updateTimerBanner();
                tick++;
                // SYNC TIMER WITH SERVER EVERY 2 SECONDS
                if (tick % 2 == 0) {
                    BackendSyncManager.getInstance().syncTimer(tableCode, (started, remaining, formatted, expired) -> {
                        updateTimerBanner();
                    });
                }
                if (timerHandler != null) {
                    timerHandler.postDelayed(this, 1000);
                }
            }
        };
        timerHandler.post(timerRunnable);
    }

    // TO UPDATE TIMER HUD BANNER TEXT, COLOR, AND STATUS
    private void updateTimerBanner() {
        if (tvTimerCountdown == null) return;

        boolean started = TableTimerManager.getInstance().isTimerStarted(tableCode);
        boolean isCheckedOut = TableTimerManager.getInstance().isTableCheckedOut(tableCode);
        boolean hasActiveDiningParty = hasOrdered || OrderRepository.getInstance().hasInitialOrder(tableCode) || waitingCheckoutDialog != null;

        // TABLE IS CHECKED OUT
        if (isCheckedOut && hasActiveDiningParty) {
            tvTimerIcon.setText("●");
            tvTimerTitle.setText("Session Complete");
            tvTimerSubtitle.setText("Table officially checked out");
            tvTimerCountdown.setText("PAID");
            tvTimerCountdown.setTextColor(getColor(R.color.status_ready));

            if (!checkoutCompleted) {
                checkoutCompleted = true;
                if (waitingCheckoutDialog != null && waitingCheckoutDialog.isShowing()) {
                    waitingCheckoutDialog.dismiss();
                }
                new AlertDialog.Builder(this)
                        .setTitle("Checkout Confirmed")
                        .setMessage("Floor staff has confirmed your checkout and payment.\n\nThank you for dining at Mukbang Samgyupsal!")
                        .setCancelable(false)
                        .setPositiveButton("Finish", (d, w) -> {
                            OrderRepository.getInstance().checkoutTable(tableCode);
                            TableTimerManager.getInstance().checkoutTable(tableCode);
                            finish();
                        })
                        .show();
            }
        } 
        // STALE CHECKOUT STATE FROM PREVIOUS VISIT
        else if (isCheckedOut && !hasActiveDiningParty) {
            TableTimerManager.getInstance().resetTable(tableCode);
            BackendSyncManager.getInstance().resetTableSession(tableCode, null);
            tvTimerIcon.setText("⏳");
            tvTimerTitle.setText("Dining Timer");
            tvTimerSubtitle.setText("Starts when first food order arrives");
            tvTimerCountdown.setText(TableTimerManager.getInstance().getFormattedRemainingTime(tableCode));
            tvTimerCountdown.setTextColor(getColor(R.color.text_muted));
        } 
        // TIMER NOT YET STARTED (WAITING FOR FIRST SERVED DISH)
        else if (!started) {
            tvTimerIcon.setText("⏳");
            tvTimerTitle.setText("Dining Timer");
            tvTimerSubtitle.setText("Starts when first food order arrives");
            tvTimerCountdown.setText(TableTimerManager.getInstance().getFormattedRemainingTime(tableCode));
            tvTimerCountdown.setTextColor(getColor(R.color.text_muted));
        } 
        // 1-HOUR DINING TIME EXPIRED
        else if (TableTimerManager.getInstance().isExpired(tableCode)) {
            tvTimerIcon.setText("●");
            tvTimerTitle.setText("Dining Time Expired");
            tvTimerSubtitle.setText("Tap Extend to add more time");
            tvTimerCountdown.setText("00:00");
            tvTimerCountdown.setTextColor(getColor(R.color.primary));
        } 
        // TIMER RUNNING ACTIVELY
        else {
            long remaining = TableTimerManager.getInstance().getRemainingMillis(tableCode);
            tvTimerCountdown.setText(TableTimerManager.getInstance().getFormattedRemainingTime(tableCode));
            if (remaining <= 10 * 60 * 1000L) { // LESS THAN 10 MINUTES REMAINING WARNING
                tvTimerIcon.setText("●");
                tvTimerTitle.setText("Time Ending Soon");
                tvTimerSubtitle.setText("Less than 10 minutes remaining");
                tvTimerCountdown.setTextColor(getColor(R.color.primary));
            } else {
                tvTimerIcon.setText("●");
                tvTimerTitle.setText("Dining Time");
                tvTimerSubtitle.setText("Unlimited session active");
                tvTimerCountdown.setTextColor(getColor(R.color.status_ready));
            }
        }
    }

    // TO SHOW TIME EXTENSION DIALOG OPTIONS (+15m, +30m, +1h)
    private void showExtendTimeDialog() {
        String[] options = new String[] {
                "+15 Minutes (+₱100)",
                "+30 Minutes (+₱180)",
                "+1 Hour (60 mins) (+₱300)"
        };
        long[] durations = new long[] {
                15 * 60 * 1000L,
                30 * 60 * 1000L,
                60 * 60 * 1000L
        };
        int[] prices = new int[] { 100, 180, 300 };

        new AlertDialog.Builder(this)
                .setTitle("Extend Dining Time ⏱️")
                .setItems(options, (dialog, which) -> {
                    long addedMillis = durations[which];
                    String label = options[which];
                    int fee = prices[which];

                    // CONFIRMATION DIALOG EXPLAINING ADDITIONAL CHARGE
                    new AlertDialog.Builder(this)
                            .setTitle("Confirm Time Extension ⏱️")
                            .setMessage("Extend dining session by " + label.split(" ")[0] + "?\n\n"
                                    + "Additional Charge: ₱" + fee + "\n"
                                    + "This fee will be added to your table's final checkout bill.")
                            .setPositiveButton("Confirm (+₱" + fee + ")", (confirmDialog, btnWhich) -> {
                                TableTimerManager.getInstance().extendTime(tableCode, addedMillis, fee);
                                BackendSyncManager.getInstance().extendTimer(tableCode, addedMillis, null);
                                updateTimerBanner();

                                boolean started = TableTimerManager.getInstance().isTimerStarted(tableCode);
                                String toastMsg = started
                                        ? "Dining session extended by " + label.split(" ")[0] + " (+₱" + fee + " added)! ⏱️"
                                        : "Extension queued! (" + label.split(" ")[0] + " +₱" + fee + " will be applied when food arrives)";
                                Toast.makeText(this, toastMsg, Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // TO DISPLAY UPGRADE PROMPT DIALOG WHEN CUSTOMER TAPS A HIGHER-TIER DISH
    private void promptUpgrade(String itemName, String requiredSet) {
        new AlertDialog.Builder(this)
                .setTitle("Upgrade Required")
                .setMessage("\"" + itemName + "\" is not included in " + currentSet.getCode() + ".\n\nWould you like to change your meal plan to " + requiredSet + "?")
                .setPositiveButton("Change Set", (dialog, which) -> {
                    Intent intent = new Intent(this, SetSelectionActivity.class);
                    intent.putExtra(SetSelectionActivity.EXTRA_TABLE_CODE, tableCode);
                    intent.putExtra(SetSelectionActivity.EXTRA_HEAD_COUNT, headCount);
                    intent.putExtra(SetSelectionActivity.EXTRA_CURRENT_SET, currentSet.name());
                    intent.putExtra(SetSelectionActivity.EXTRA_HAS_ORDERED, hasOrdered);
                    startActivity(intent);
                    finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ==============================================================================
    // STAFF ASSISTANCE & BILL-OUT CHECKOUT REQUESTS
    // ==============================================================================

    // TO SEND A STAFF CALL ASSISTANCE REQUEST (BELL ICON)
    private void showCallStaffDialog() {
        new AlertDialog.Builder(this)
                .setTitle("🛎️ Call Staff")
                .setMessage("Call a staff member to " + tableCode + " for assistance or issues?")
                .setPositiveButton("Call Staff", (dialog, which) -> {
                    ServiceRequestManager.getInstance().requestAssistance(tableCode, "Staff Assistance / Help Needed");
                    BackendSyncManager.getInstance().sendRequest(tableCode, "Staff Assistance / Help Needed", false, 0, null);
                    Toast.makeText(this, "🛎️ Staff called to " + tableCode + "!", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // TO DISPLAY BILL COMPUTATION SUMMARY BEFORE OFFICIAL CHECKOUT REQUEST
    private void showExitOrCheckoutDialog() {
        // BILLING FORMULA: Base Package Charge = (Guest Headcount * Package Price per Pax)
        // Grand Total = Base Package Charge + Accumulated Dining Time Extension Fees
        int pricePerPax = currentSet.getPricePerPax();
        int baseBill = headCount * pricePerPax;
        int extensionFee = TableTimerManager.getInstance().getExtensionFee(tableCode);
        int totalBill = baseBill + extensionFee;

        // FORMAT BILL SUMMARY RECEIPT
        StringBuilder billSummary = new StringBuilder();
        billSummary.append("Table: ").append(tableCode).append("\n")
                .append("Meal Plan: ").append(currentSet.getCode()).append(" • ").append(currentSet.getTitle()).append("\n")
                .append("Headcount: ").append(headCount).append(" Pax (₱").append(pricePerPax).append(" / pax) = ₱").append(String.format(java.util.Locale.US, "%,d", baseBill)).append("\n");
        if (extensionFee > 0) {
            billSummary.append("Time Extension Fee: +₱").append(String.format(java.util.Locale.US, "%,d", extensionFee)).append("\n");
        }
        billSummary.append("Total Bill: ₱").append(String.format(java.util.Locale.US, "%,d", totalBill)).append("\n\n")
                .append("Tap 'Officially Checkout' to send a checkout request to Floor Staff. Staff will arrive at your table to verify your bill and confirm your checkout.");

        new AlertDialog.Builder(this)
                .setTitle("🏁 Checkout & Settle Bill")
                .setMessage(billSummary)
                .setPositiveButton("Officially Checkout", (dialog, which) -> {
                    requestCustomerCheckout(totalBill);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // TO TRANSMIT CHECKOUT REQUEST TO FLOOR SERVICE DISPLAY
    private void requestCustomerCheckout(int totalBill) {
        String reqMsg = "Checkout Request • Total: ₱" + String.format(java.util.Locale.US, "%,d", totalBill);
        ServiceRequestManager.getInstance().requestCheckout(tableCode, totalBill);
        BackendSyncManager.getInstance().sendRequest(tableCode, reqMsg, true, totalBill, null);

        if (waitingCheckoutDialog != null && waitingCheckoutDialog.isShowing()) {
            waitingCheckoutDialog.dismiss();
        }

        // SHOW WAITING DIALOG UNTIL FLOOR STAFF CONFIRMS PAYMENT
        waitingCheckoutDialog = new AlertDialog.Builder(this)
                .setTitle("⏳ Checkout Requested")
                .setMessage("Your checkout request has been sent to Floor Staff.\n\nTotal Bill: ₱" + String.format(java.util.Locale.US, "%,d", totalBill)
                        + "\n\nPlease wait at " + tableCode + ". A staff member will confirm your payment and finalize your checkout.")
                .setCancelable(false)
                .setNegativeButton("Cancel Request", (dialog, which) -> {
                    waitingCheckoutDialog = null;
                    Toast.makeText(this, "Checkout request cancelled.", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    // ==============================================================================
    // BACK NAVIGATION HANDLING
    // ==============================================================================

    // TO SETUP SYSTEM BACK PRESS DISPATCHER INTERCEPTION
    private void setupBackPressHandling() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleBackPress();
            }
        });
    }

    // TO WARN CUSTOMER IF RETURNING TO ENTRANCE DURING ACTIVE DINING SESSION
    private void handleBackPress() {
        boolean isDining = hasOrdered
                || OrderRepository.getInstance().hasInitialOrder(tableCode)
                || TableTimerManager.getInstance().isTimerStarted(tableCode);

        if (isDining && !TableTimerManager.getInstance().isTableCheckedOut(tableCode)) {
            new AlertDialog.Builder(this)
                    .setTitle("Active Dining Session")
                    .setMessage("You are currently dining at " + tableCode + ".\n\nDo you want to return to the table entrance?\nYour active timer and meal order will continue running in the background.")
                    .setPositiveButton("Return to Entrance", (dialog, which) -> {
                        finish();
                    })
                    .setNegativeButton("Stay at Table", null)
                    .show();
        } else {
            finish();
        }
    }
}
