/*
 * Project: Samgyupsal Ordering System
 * Package: com.example.samgyupsalorderingsystem
 * Course: CC106 Application Development & Emerging Technologies
 * Description: Package tier selection screen (Set Meal A, B, C) and guest headcount counter.
 * Author: Maew
 */

package com.example.samgyupsalorderingsystem;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

/**
 * Activity for selecting dining package tiers (Set A, B, or C) and adjusting headcount.
 * Enforces tier downgrade protection once an order has been placed in the kitchen.
 * 
 * @author Maew
 */
public class SetSelectionActivity extends AppCompatActivity {

    // ==============================================================================
    // INTENT EXTRAS CONSTANTS
    // ==============================================================================
    public static final String EXTRA_TABLE_CODE = "EXTRA_TABLE_CODE";     // TABLE IDENTIFIER EXTRA
    public static final String EXTRA_CURRENT_SET = "EXTRA_CURRENT_SET";   // CURRENT SET MEAL EXTRA
    public static final String EXTRA_HAS_ORDERED = "EXTRA_HAS_ORDERED";   // FLAG INDICATING PREVIOUS ORDER
    public static final String EXTRA_HEAD_COUNT = "EXTRA_HEAD_COUNT";     // NUMBER OF GUESTS EXTRA

    // ==============================================================================
    // UI VIEW REFERENCES AND STATE ATTRIBUTES
    // ==============================================================================

    // PACKAGE CARDS AND SELECTION RADIO BUTTONS
    private MaterialCardView cardSetA;          // CARD FOR SET MEAL A
    private MaterialCardView cardSetB;          // CARD FOR SET MEAL B
    private MaterialCardView cardSetC;          // CARD FOR SET MEAL C

    private RadioButton rbSetA;                 // RADIO INDICATOR FOR SET A
    private RadioButton rbSetB;                 // RADIO INDICATOR FOR SET B
    private RadioButton rbSetC;                 // RADIO INDICATOR FOR SET C

    // DOWNGRADE RESTRICTION BADGES
    private TextView tvLockedA;                 // LOCKED BADGE FOR SET A
    private TextView tvLockedB;                 // LOCKED BADGE FOR SET B

    // CARD TITLE LABELS WITH DYNAMIC PRICING
    private TextView tvTitleSetA;               // TITLE LABEL FOR SET A
    private TextView tvTitleSetB;               // TITLE LABEL FOR SET B
    private TextView tvTitleSetC;               // TITLE LABEL FOR SET C

    // FOOTER SELECTION SUMMARY LABELS
    private TextView tvSelectedSetLabel;        // SUMMARY LABEL FOR CHOSEN PACKAGE
    private TextView tvSelectedSetDesc;         // PRICE SUMMARY WITH HEADCOUNT CALCULATION

    // TABLE AND HEADCOUNT CONTROLS
    private TextView tvSetTableCode;            // TABLE TITLE LABEL
    private TextView tvPaxCount;                // HEADCOUNT DISPLAY TEXT
    private MaterialButton btnMinusPax;         // DECREMENT GUEST HEADCOUNT BUTTON
    private MaterialButton btnPlusPax;          // INCREMENT GUEST HEADCOUNT BUTTON
    private TextView tvLockedPax;               // LOCKED HEADCOUNT BADGE

    // STATE VARIABLES
    private SetMeal selectedSet = SetMeal.SET_A; // CURRENTLY HIGHLIGHTED PACKAGE
    private SetMeal currentSet = null;           // PREVIOUSLY CHOSEN PACKAGE IF UPGRADING
    private boolean hasOrdered = false;          // TRUE IF KITCHEN ORDER ALREADY EXISTS
    private String tableCode;                    // ASSIGNED TABLE CODE (e.g. "Table 1")
    private int headCount = 2;                   // NUMBER OF DINERS (DEFAULT 2)

    // ==============================================================================
    // ACTIVITY LIFECYCLE METHODS
    // ==============================================================================

    @Override
    protected void onResume() {
        super.onResume();
        
        // SYNC LIVE PRICING FROM SERVER TO UPDATE CARD LABELS
        BackendSyncManager.getInstance().syncPricing(() -> {
            updateSetCardPrices();
            updatePaxDisplay();
        });
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        // ENABLE MODERN EDGE-TO-EDGE DISPLAY
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_set_selection);

        // SETUP WINDOW PADDING AND INSETS
        View setSelectionRoot = findViewById(R.id.setSelectionRoot);
        View headerContent = findViewById(R.id.setSelectionHeaderContent);
        View bottomContent = findViewById(R.id.setSelectionBottomContent);

        int baseHeaderTopPadding = headerContent.getPaddingTop();
        int baseBottomPadding = bottomContent.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(setSelectionRoot, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, 0, systemBars.right, 0);
            headerContent.setPadding(
                    headerContent.getPaddingLeft(),
                    baseHeaderTopPadding + systemBars.top,
                    headerContent.getPaddingRight(),
                    headerContent.getPaddingBottom()
            );
            bottomContent.setPadding(
                    bottomContent.getPaddingLeft(),
                    bottomContent.getPaddingTop(),
                    bottomContent.getPaddingRight(),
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

        // EXTRACT INTENT DATA PASSED FROM PREVIOUS SCREEN
        extractIntentData();

        // INITIALIZE ALL VIEW REFERENCES
        initViews();

        // CONFIGURE HEADCOUNT CONTROLS AND UPGRADE RESTRICTIONS
        setupPaxControls();
        configureDowngradeRestrictions();
        setupPackageSelectionListeners();

        // CONFIGURE BACK BUTTON HANDLER
        setupBackNavigation();
    }

    // ==============================================================================
    // INTENT DATA EXTRACTION
    // ==============================================================================

    // TO EXTRACT INTENT PARAMETERS FROM CALLING ACTIVITY
    private void extractIntentData() {
        tableCode = getIntent().getStringExtra(EXTRA_TABLE_CODE);
        if (tableCode == null || tableCode.trim().isEmpty()) {
            tableCode = "Table 1";
        }

        headCount = getIntent().getIntExtra(EXTRA_HEAD_COUNT, 2);
        if (headCount < 1) headCount = 1;

        String currentSetStr = getIntent().getStringExtra(EXTRA_CURRENT_SET);
        if (currentSetStr != null && !currentSetStr.trim().isEmpty()) {
            currentSet = SetMeal.fromString(currentSetStr);
            selectedSet = currentSet;
        }

        hasOrdered = getIntent().getBooleanExtra(EXTRA_HAS_ORDERED, false);
    }

    // ==============================================================================
    // VIEW INITIALIZATION
    // ==============================================================================

    // TO BIND COMPONENT REFERENCES FROM XML LAYOUT
    private void initViews() {
        tvSetTableCode = findViewById(R.id.tvSetTableCode);

        // HEADCOUNT VIEW CONTROLS
        tvPaxCount = findViewById(R.id.tvPaxCount);
        btnMinusPax = findViewById(R.id.btnMinusPax);
        btnPlusPax = findViewById(R.id.btnPlusPax);
        tvLockedPax = findViewById(R.id.tvLockedPax);

        // PACKAGE CARDS
        cardSetA = findViewById(R.id.cardSetA);
        cardSetB = findViewById(R.id.cardSetB);
        cardSetC = findViewById(R.id.cardSetC);

        // RADIO BUTTON INDICATORS
        rbSetA = findViewById(R.id.rbSetA);
        rbSetB = findViewById(R.id.rbSetB);
        rbSetC = findViewById(R.id.rbSetC);

        // CARD TITLES
        tvTitleSetA = findViewById(R.id.tvTitleSetA);
        tvTitleSetB = findViewById(R.id.tvTitleSetB);
        tvTitleSetC = findViewById(R.id.tvTitleSetC);

        // DOWNGRADE RESTRICTION BADGES
        tvLockedA = findViewById(R.id.tvLockedA);
        tvLockedB = findViewById(R.id.tvLockedB);

        // SELECTION SUMMARY
        tvSelectedSetLabel = findViewById(R.id.tvSelectedSetLabel);
        tvSelectedSetDesc = findViewById(R.id.tvSelectedSetDesc);

        // REFRESH INITIAL PRICES AND SUMMARY
        updateSetCardPrices();
        updatePaxDisplay();
    }

    // ==============================================================================
    // HEADCOUNT (PAX) ADJUSTMENT LOGIC
    // ==============================================================================

    // TO CONFIGURE HEADCOUNT STEPPER BUTTONS (+ AND -)
    private void setupPaxControls() {
        // DECREMENT GUEST COUNT (MINIMUM 1 GUEST)
        btnMinusPax.setOnClickListener(v -> {
            if (headCount > 1) {
                headCount--;
                updatePaxDisplay();
            }
        });

        // INCREMENT GUEST COUNT (MAXIMUM 30 GUESTS)
        btnPlusPax.setOnClickListener(v -> {
            if (headCount < 30) {
                headCount++;
                updatePaxDisplay();
            }
        });

        // LOCK HEADCOUNT IF DINING SESSION HAS ALREADY STARTED
        if (hasOrdered) {
            btnMinusPax.setEnabled(false);
            btnPlusPax.setEnabled(false);
            tvLockedPax.setVisibility(View.VISIBLE);
        }
    }

    // TO UPDATE DISPLAY LABELS FOR GUEST HEADCOUNT
    private void updatePaxDisplay() {
        if (tvPaxCount != null) {
            tvPaxCount.setText(headCount + (headCount == 1 ? " Guest" : " Guests"));
        }
        if (tvSetTableCode != null) {
            tvSetTableCode.setText(tableCode + " • " + headCount + (headCount == 1 ? " Guest" : " Guests"));
        }
        if (selectedSet != null) {
            selectSet(selectedSet);
        }
    }

    // ==============================================================================
    // PACKAGE SELECTION AND DOWNGRADE PROTECTION
    // ==============================================================================

    // TO CONFIGURE DOWNGRADE RESTRICTION VISUALS IF CUSTOMER HAS PREVIOUS ORDER
    private void configureDowngradeRestrictions() {
        if (!hasOrdered || currentSet == null) {
            return;
        }

        if (SetMeal.SET_A.isDowngradeFrom(currentSet)) {
            tvLockedA.setVisibility(View.VISIBLE);
            cardSetA.setAlpha(0.6f);
        }

        if (SetMeal.SET_B.isDowngradeFrom(currentSet)) {
            tvLockedB.setVisibility(View.VISIBLE);
            cardSetB.setAlpha(0.6f);
        }
    }

    // TO CONFIGURE CLICK LISTENERS FOR CHOOSING PACKAGE TIERS
    private void setupPackageSelectionListeners() {
        // CARD A CLICK LISTENER
        cardSetA.setOnClickListener(v -> {
            if (hasOrdered && currentSet != null && SetMeal.SET_A.isDowngradeFrom(currentSet)) {
                Toast.makeText(this, "Cannot downgrade to a lower set meal once an order has been placed.", Toast.LENGTH_LONG).show();
                return;
            }
            selectSet(SetMeal.SET_A);
        });

        // CARD B CLICK LISTENER
        cardSetB.setOnClickListener(v -> {
            if (hasOrdered && currentSet != null && SetMeal.SET_B.isDowngradeFrom(currentSet)) {
                Toast.makeText(this, "Cannot downgrade to a lower set meal once an order has been placed.", Toast.LENGTH_LONG).show();
                return;
            }
            selectSet(SetMeal.SET_B);
        });

        // CARD C CLICK LISTENER (HIGHEST TIER - NEVER A DOWNGRADE)
        cardSetC.setOnClickListener(v -> selectSet(SetMeal.SET_C));

        // INITIALIZE DEFAULT SELECTION
        selectSet(selectedSet);

        // CONFIRM BUTTON LISTENER
        MaterialButton btnConfirmSet = findViewById(R.id.btnConfirmSet);
        btnConfirmSet.setOnClickListener(v -> {
            boolean alreadyOrdered = hasOrdered || OrderRepository.getInstance().hasInitialOrder(tableCode);
            if (!alreadyOrdered) {
                TableTimerManager.getInstance().resetTable(tableCode);
                BackendSyncManager.getInstance().resetTableSession(tableCode, null);
            }
            Intent intent = new Intent(this, MenuActivity.class);
            intent.putExtra(MenuActivity.EXTRA_TABLE_CODE, tableCode);
            intent.putExtra(MenuActivity.EXTRA_HEAD_COUNT, headCount);
            intent.putExtra(MenuActivity.EXTRA_SET_MEAL, selectedSet.name());
            intent.putExtra(MenuActivity.EXTRA_HAS_ORDERED, alreadyOrdered);
            startActivity(intent);
            finish();
        });
    }

    /**
     * TO SELECT A PACKAGE MEAL AND UPDATE VISUAL HIGHLIGHTS AND CALCULATED PRICE
     * 
     * @param set The chosen SetMeal tier
     */
    private void selectSet(SetMeal set) {
        selectedSet = set;
        if (set == null || rbSetA == null || cardSetA == null) return;

        // UPDATE RADIO BUTTON STATES
        rbSetA.setChecked(set == SetMeal.SET_A);
        rbSetB.setChecked(set == SetMeal.SET_B);
        rbSetC.setChecked(set == SetMeal.SET_C);

        // APPLY CARD BORDER STROKES TO HIGHLIGHT SELECTION
        int activeStrokeColor = getColor(R.color.primary);
        int inactiveStrokeColor = getColor(R.color.divider_color);

        cardSetA.setStrokeColor(set == SetMeal.SET_A ? activeStrokeColor : inactiveStrokeColor);
        cardSetA.setStrokeWidth(set == SetMeal.SET_A ? 4 : 1);

        cardSetB.setStrokeColor(set == SetMeal.SET_B ? activeStrokeColor : inactiveStrokeColor);
        cardSetB.setStrokeWidth(set == SetMeal.SET_B ? 4 : 1);

        cardSetC.setStrokeColor(set == SetMeal.SET_C ? activeStrokeColor : inactiveStrokeColor);
        cardSetC.setStrokeWidth(set == SetMeal.SET_C ? 4 : 1);

        // CALCULATE TOTAL ESTIMATED PRICE FOR PARTY
        // Formula: Total Bill = Price Per Guest * Number of Guests (Headcount)
        int pricePerPax = set.getPricePerPax();
        int total = pricePerPax * headCount;

        // DISPLAY SUMMARY LABELS (e.g. Set Meal A • ₱499 × 2 Pax = ₱998)
        if (tvSelectedSetLabel != null) {
            tvSelectedSetLabel.setText("Selected: " + set.getCode() + " (₱" + pricePerPax + " / pax)");
        }
        if (tvSelectedSetDesc != null) {
            tvSelectedSetDesc.setText(set.getTitle() + " • ₱" + pricePerPax + " × " + headCount + " Pax = ₱" + String.format(java.util.Locale.US, "%,d", total));
        }
    }

    // TO UPDATE DYNAMIC PACKAGE PRICES ON CARD HEADERS
    private void updateSetCardPrices() {
        if (tvTitleSetA != null) tvTitleSetA.setText("Set Meal A • ₱" + SetMeal.SET_A.getPricePerPax() + " / guest");
        if (tvTitleSetB != null) tvTitleSetB.setText("Set Meal B • ₱" + SetMeal.SET_B.getPricePerPax() + " / guest");
        if (tvTitleSetC != null) tvTitleSetC.setText("Set Meal C • ₱" + SetMeal.SET_C.getPricePerPax() + " / guest");
        if (rbSetA != null) rbSetA.setText("");
        if (rbSetB != null) rbSetB.setText("");
        if (rbSetC != null) rbSetC.setText("");
    }

    // ==============================================================================
    // NAVIGATION & BACK BUTTON DISPATCH
    // ==============================================================================

    // TO CONFIGURE SAFE BACK NAVIGATION DISPATCH
    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (hasOrdered) {
                    Intent intent = new Intent(SetSelectionActivity.this, MenuActivity.class);
                    intent.putExtra(MenuActivity.EXTRA_TABLE_CODE, tableCode);
                    intent.putExtra(MenuActivity.EXTRA_HEAD_COUNT, headCount);
                    intent.putExtra(MenuActivity.EXTRA_SET_MEAL, (currentSet != null ? currentSet : selectedSet).name());
                    intent.putExtra(MenuActivity.EXTRA_HAS_ORDERED, true);
                    startActivity(intent);
                    finish();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    @Override
    public void onBackPressed() {
        if (hasOrdered) {
            Intent intent = new Intent(this, MenuActivity.class);
            intent.putExtra(MenuActivity.EXTRA_TABLE_CODE, tableCode);
            intent.putExtra(MenuActivity.EXTRA_HEAD_COUNT, headCount);
            intent.putExtra(MenuActivity.EXTRA_SET_MEAL, (currentSet != null ? currentSet : selectedSet).name());
            intent.putExtra(MenuActivity.EXTRA_HAS_ORDERED, true);
            startActivity(intent);
            finish();
        } else {
            super.onBackPressed();
        }
    }
}
