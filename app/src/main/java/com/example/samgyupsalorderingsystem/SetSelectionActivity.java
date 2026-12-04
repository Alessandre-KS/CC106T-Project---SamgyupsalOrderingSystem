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
    public static final String EXTRA_DISCOUNT_COUNT = "EXTRA_DISCOUNT_COUNT"; // PWD/SENIOR GUEST COUNT EXTRA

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
    private TextView tvPaxLimitInfo;            // MAX TABLE CAPACITY HELPER LABEL
    private MaterialButton btnMinusPax;         // DECREMENT GUEST HEADCOUNT BUTTON
    private MaterialButton btnPlusPax;          // INCREMENT GUEST HEADCOUNT BUTTON
    private TextView tvLockedPax;               // LOCKED HEADCOUNT BADGE
    private TextView tvDiscountCount;           // PWD/SENIOR COUNT DISPLAY
    private MaterialButton btnMinusDiscount;    // DECREMENT PWD/SENIOR BUTTON
    private MaterialButton btnPlusDiscount;     // INCREMENT PWD/SENIOR BUTTON
    private android.widget.LinearLayout containerCustomSets; // DYNAMIC OWNER PACKAGES CONTAINER
    private final java.util.Map<String, MaterialCardView> customSetCards = new java.util.LinkedHashMap<>();
    private final java.util.Map<String, RadioButton> customSetRadios = new java.util.LinkedHashMap<>();

    // STATE VARIABLES
    private String selectedSetCode = "SET_A";   // CURRENTLY HIGHLIGHTED PACKAGE CODE
    private String currentSetCode = null;       // PREVIOUSLY CHOSEN PACKAGE IF UPGRADING
    private boolean hasOrdered = false;          // TRUE IF KITCHEN ORDER ALREADY EXISTS
    private String tableCode;                    // ASSIGNED TABLE CODE (e.g. "Table 1")
    private int headCount = 2;                   // NUMBER OF DINERS (DEFAULT 2)
    private int pwdSeniorCount = 0;              // PWD / SENIOR CITIZEN GUEST COUNT
    private int maxGuestsForTable = 10;          // PER-TABLE MAX PAX LIMIT

    // ==============================================================================
    // ACTIVITY LIFECYCLE METHODS
    // ==============================================================================

    @Override
    protected void onResume() {
        super.onResume();
        
        // SYNC LIVE PRICING AND CUSTOM MENU PACKAGES FROM SERVER
        BackendSyncManager.getInstance().syncPricing(() -> {
            BackendSyncManager.getInstance().syncMenuConfig(() -> {
                maxGuestsForTable = RestaurantConfigManager.getInstance().getMaxGuestsForTable(tableCode);
                if (headCount > maxGuestsForTable) headCount = maxGuestsForTable;
                if (pwdSeniorCount > headCount) pwdSeniorCount = headCount;
                renderCustomSetPackages();
                updateSetCardPrices();
                updatePaxDisplay();
            });
        });
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        RestaurantConfigManager.getInstance().init(getApplicationContext());
        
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
        maxGuestsForTable = RestaurantConfigManager.getInstance().getMaxGuestsForTable(tableCode);

        headCount = getIntent().getIntExtra(EXTRA_HEAD_COUNT, 2);
        if (headCount < 1) headCount = 1;
        if (headCount > maxGuestsForTable) headCount = maxGuestsForTable;

        pwdSeniorCount = Math.max(0, Math.min(headCount, getIntent().getIntExtra(EXTRA_DISCOUNT_COUNT, 0)));

        String currentSetStr = getIntent().getStringExtra(EXTRA_CURRENT_SET);
        if (currentSetStr != null && !currentSetStr.trim().isEmpty()) {
            currentSetCode = currentSetStr.trim();
            selectedSetCode = currentSetCode;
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
        tvPaxLimitInfo = findViewById(R.id.tvPaxLimitInfo);
        btnMinusPax = findViewById(R.id.btnMinusPax);
        btnPlusPax = findViewById(R.id.btnPlusPax);
        tvLockedPax = findViewById(R.id.tvLockedPax);
        tvDiscountCount = findViewById(R.id.tvDiscountCount);
        btnMinusDiscount = findViewById(R.id.btnMinusDiscount);
        btnPlusDiscount = findViewById(R.id.btnPlusDiscount);
        containerCustomSets = findViewById(R.id.containerCustomSets);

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
        renderCustomSetPackages();
        updateSetCardPrices();
        updatePaxDisplay();
    }

    // ==============================================================================
    // HEADCOUNT (PAX) & PWD/SENIOR DISCOUNT ADJUSTMENT LOGIC
    // ==============================================================================

    // TO CONFIGURE HEADCOUNT AND PWD/SENIOR STEPPER BUTTONS (+ AND -)
    private void setupPaxControls() {
        // DECREMENT GUEST COUNT (MINIMUM 1 GUEST)
        btnMinusPax.setOnClickListener(v -> {
            if (headCount > 1) {
                headCount--;
                if (pwdSeniorCount > headCount) pwdSeniorCount = headCount;
                updatePaxDisplay();
            }
        });

        // INCREMENT GUEST COUNT (ENFORCE PER-TABLE CAPACITY LIMIT)
        btnPlusPax.setOnClickListener(v -> {
            if (headCount < maxGuestsForTable) {
                headCount++;
                updatePaxDisplay();
            } else {
                String displayName = RestaurantConfigManager.getInstance().getTableDisplayName(tableCode);
                Toast.makeText(this, "Table capacity reached: Max " + maxGuestsForTable + " guests for " + displayName, Toast.LENGTH_SHORT).show();
            }
        });

        // PWD / SENIOR CITIZEN (20% DISCOUNT) STEPPERS
        if (btnMinusDiscount != null) {
            btnMinusDiscount.setOnClickListener(v -> {
                if (pwdSeniorCount > 0) {
                    pwdSeniorCount--;
                    updatePaxDisplay();
                }
            });
        }
        if (btnPlusDiscount != null) {
            btnPlusDiscount.setOnClickListener(v -> {
                if (pwdSeniorCount < headCount) {
                    pwdSeniorCount++;
                    updatePaxDisplay();
                } else {
                    Toast.makeText(this, "PWD/Senior count cannot exceed total guests (" + headCount + ")", Toast.LENGTH_SHORT).show();
                }
            });
        }

        // LOCK HEADCOUNT IF DINING SESSION HAS ALREADY STARTED
        if (hasOrdered) {
            btnMinusPax.setEnabled(false);
            btnPlusPax.setEnabled(false);
            if (btnMinusDiscount != null) btnMinusDiscount.setEnabled(false);
            if (btnPlusDiscount != null) btnPlusDiscount.setEnabled(false);
            tvLockedPax.setVisibility(View.VISIBLE);
        }
    }

    // TO UPDATE DISPLAY LABELS FOR GUEST HEADCOUNT AND TABLE LIMIT
    private void updatePaxDisplay() {
        String displayName = RestaurantConfigManager.getInstance().getTableDisplayName(tableCode);
        if (tvPaxCount != null) {
            tvPaxCount.setText(headCount + (headCount == 1 ? " Guest" : " Guests"));
        }
        if (tvPaxLimitInfo != null) {
            tvPaxLimitInfo.setText("Max " + maxGuestsForTable + " guests for " + displayName);
        }
        if (tvDiscountCount != null) {
            tvDiscountCount.setText(pwdSeniorCount + (pwdSeniorCount == 1 ? " Guest" : " Guests"));
        }
        if (tvSetTableCode != null) {
            String base = displayName + " • " + headCount + (headCount == 1 ? " Guest" : " Guests");
            if (pwdSeniorCount > 0) base += " (" + pwdSeniorCount + " PWD/Senior)";
            tvSetTableCode.setText(base);
        }
        if (selectedSetCode != null) {
            selectSetCode(selectedSetCode);
        }
    }

    // ==============================================================================
    // PACKAGE SELECTION AND DOWNGRADE PROTECTION
    // ==============================================================================

    // TO CONFIGURE DOWNGRADE RESTRICTION VISUALS IF CUSTOMER HAS PREVIOUS ORDER
    private void configureDowngradeRestrictions() {
        if (!hasOrdered || currentSetCode == null) {
            return;
        }

        RestaurantConfigManager cfg = RestaurantConfigManager.getInstance();
        if (cfg.isSetDowngrade("SET_A", currentSetCode)) {
            tvLockedA.setVisibility(View.VISIBLE);
            cardSetA.setAlpha(0.6f);
        }

        if (cfg.isSetDowngrade("SET_B", currentSetCode)) {
            tvLockedB.setVisibility(View.VISIBLE);
            cardSetB.setAlpha(0.6f);
        }
    }

    // TO RENDER CUSTOM PACKAGES ADDED BY ADMIN/OWNER
    private void renderCustomSetPackages() {
        if (containerCustomSets == null) return;
        containerCustomSets.removeAllViews();
        customSetCards.clear();
        customSetRadios.clear();

        RestaurantConfigManager cfg = RestaurantConfigManager.getInstance();
        float density = getResources().getDisplayMetrics().density;

        for (RestaurantConfigManager.CustomSetPackage pkg : cfg.getCustomSets()) {
            MaterialCardView card = new MaterialCardView(this);
            android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
            params.setMargins(0, 0, 0, (int) (12 * density));
            card.setLayoutParams(params);
            card.setRadius(12 * density);
            card.setCardElevation(0);
            card.setCardBackgroundColor(getColor(R.color.surface_card));
            card.setStrokeColor(getColor(R.color.divider_color));
            card.setStrokeWidth(1);
            card.setClickable(true);
            card.setFocusable(true);

            android.widget.LinearLayout inner = new android.widget.LinearLayout(this);
            inner.setOrientation(android.widget.LinearLayout.VERTICAL);
            int pad = (int) (16 * density);
            inner.setPadding(pad, pad, pad, pad);

            android.widget.LinearLayout row = new android.widget.LinearLayout(this);
            row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);

            RadioButton rb = new RadioButton(this);
            rb.setClickable(false);
            rb.setText("");
            rb.setButtonTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.primary)));
            row.addView(rb);

            android.widget.LinearLayout textCol = new android.widget.LinearLayout(this);
            textCol.setOrientation(android.widget.LinearLayout.VERTICAL);
            android.widget.LinearLayout.LayoutParams colParams = new android.widget.LinearLayout.LayoutParams(
                    0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            colParams.setMarginStart((int) (4 * density));
            textCol.setLayoutParams(colParams);

            TextView tvTitle = new TextView(this);
            tvTitle.setText(pkg.code + " • ₱" + pkg.pricePerPax + " / guest");
            tvTitle.setTextColor(getColor(R.color.text_main));
            tvTitle.setTextSize(16);
            tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
            textCol.addView(tvTitle);

            TextView tvSub = new TextView(this);
            tvSub.setText(pkg.title);
            tvSub.setTextColor(getColor(R.color.text_muted));
            tvSub.setTextSize(12);
            textCol.addView(tvSub);

            row.addView(textCol);
            inner.addView(row);

            if (!pkg.description.isEmpty()) {
                View div = new View(this);
                android.widget.LinearLayout.LayoutParams divP = new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.MATCH_PARENT, (int) density);
                divP.setMargins(0, (int) (10 * density), 0, (int) (10 * density));
                div.setLayoutParams(divP);
                div.setBackgroundColor(getColor(R.color.divider_color));
                inner.addView(div);

                TextView tvDesc = new TextView(this);
                tvDesc.setText(pkg.description);
                tvDesc.setTextColor(getColor(R.color.text_secondary));
                tvDesc.setTextSize(12);
                inner.addView(tvDesc);
            }

            boolean isDowngrade = hasOrdered && cfg.isSetDowngrade(pkg.code, currentSetCode);
            if (isDowngrade) {
                card.setAlpha(0.6f);
            }

            card.addView(inner);
            card.setOnClickListener(v -> {
                if (hasOrdered && cfg.isSetDowngrade(pkg.code, currentSetCode)) {
                    Toast.makeText(this, "Cannot downgrade to a lower set meal once an order has been placed.", Toast.LENGTH_LONG).show();
                    return;
                }
                selectSetCode(pkg.code);
            });

            customSetCards.put(pkg.code, card);
            customSetRadios.put(pkg.code, rb);
            containerCustomSets.addView(card);
        }
    }

    // TO CONFIGURE CLICK LISTENERS FOR CHOOSING PACKAGE TIERS
    private void setupPackageSelectionListeners() {
        // CARD A CLICK LISTENER
        cardSetA.setOnClickListener(v -> {
            if (hasOrdered && RestaurantConfigManager.getInstance().isSetDowngrade("SET_A", currentSetCode)) {
                Toast.makeText(this, "Cannot downgrade to a lower set meal once an order has been placed.", Toast.LENGTH_LONG).show();
                return;
            }
            selectSetCode("SET_A");
        });

        // CARD B CLICK LISTENER
        cardSetB.setOnClickListener(v -> {
            if (hasOrdered && RestaurantConfigManager.getInstance().isSetDowngrade("SET_B", currentSetCode)) {
                Toast.makeText(this, "Cannot downgrade to a lower set meal once an order has been placed.", Toast.LENGTH_LONG).show();
                return;
            }
            selectSetCode("SET_B");
        });

        // CARD C CLICK LISTENER
        cardSetC.setOnClickListener(v -> {
            if (hasOrdered && RestaurantConfigManager.getInstance().isSetDowngrade("SET_C", currentSetCode)) {
                Toast.makeText(this, "Cannot downgrade to a lower set meal once an order has been placed.", Toast.LENGTH_LONG).show();
                return;
            }
            selectSetCode("SET_C");
        });

        // INITIALIZE DEFAULT SELECTION
        selectSetCode(selectedSetCode);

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
            intent.putExtra(MenuActivity.EXTRA_DISCOUNT_COUNT, pwdSeniorCount);
            intent.putExtra(MenuActivity.EXTRA_SET_MEAL, selectedSetCode);
            intent.putExtra(MenuActivity.EXTRA_HAS_ORDERED, alreadyOrdered);
            startActivity(intent);
            finish();
        });
    }

    /**
     * TO SELECT A PACKAGE MEAL AND UPDATE VISUAL HIGHLIGHTS AND CALCULATED PRICE
     */
    private void selectSetCode(String setCode) {
        if (setCode == null || rbSetA == null || cardSetA == null) return;
        selectedSetCode = setCode;
        RestaurantConfigManager cfg = RestaurantConfigManager.getInstance();

        boolean isA = "SET_A".equalsIgnoreCase(setCode) || "SET MEAL A".equalsIgnoreCase(setCode);
        boolean isB = "SET_B".equalsIgnoreCase(setCode) || "SET MEAL B".equalsIgnoreCase(setCode);
        boolean isC = "SET_C".equalsIgnoreCase(setCode) || "SET MEAL C".equalsIgnoreCase(setCode);

        rbSetA.setChecked(isA);
        rbSetB.setChecked(isB);
        rbSetC.setChecked(isC);

        int activeStrokeColor = getColor(R.color.primary);
        int inactiveStrokeColor = getColor(R.color.divider_color);

        cardSetA.setStrokeColor(isA ? activeStrokeColor : inactiveStrokeColor);
        cardSetA.setStrokeWidth(isA ? 4 : 1);

        cardSetB.setStrokeColor(isB ? activeStrokeColor : inactiveStrokeColor);
        cardSetB.setStrokeWidth(isB ? 4 : 1);

        cardSetC.setStrokeColor(isC ? activeStrokeColor : inactiveStrokeColor);
        cardSetC.setStrokeWidth(isC ? 4 : 1);

        for (java.util.Map.Entry<String, MaterialCardView> entry : customSetCards.entrySet()) {
            boolean match = entry.getKey().equalsIgnoreCase(setCode);
            entry.getValue().setStrokeColor(match ? activeStrokeColor : inactiveStrokeColor);
            entry.getValue().setStrokeWidth(match ? 4 : 1);
            RadioButton customRb = customSetRadios.get(entry.getKey());
            if (customRb != null) customRb.setChecked(match);
        }

        // CALCULATE TOTAL WITH OPTIONAL PWD/SENIOR 20% DISCOUNT
        int pricePerPax = cfg.getSetPricePerPax(setCode);
        int discount = RestaurantConfigManager.calculatePwdSeniorDiscount(headCount, pwdSeniorCount, pricePerPax);
        int total = RestaurantConfigManager.calculateFinalBill(headCount, pwdSeniorCount, pricePerPax, 0);

        if (tvSelectedSetLabel != null) {
            tvSelectedSetLabel.setText("Selected: " + cfg.getSetDisplayCode(setCode) + " (₱" + pricePerPax + " / pax)");
        }
        if (tvSelectedSetDesc != null) {
            StringBuilder desc = new StringBuilder();
            desc.append(cfg.getSetTitle(setCode)).append(" • ₱").append(pricePerPax).append(" × ").append(headCount).append(" Pax");
            if (discount > 0) {
                desc.append(" (-₱").append(String.format(java.util.Locale.US, "%,d", discount)).append(" PWD/Sr)");
            }
            desc.append(" = ₱").append(String.format(java.util.Locale.US, "%,d", total));
            tvSelectedSetDesc.setText(desc.toString());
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
                    intent.putExtra(MenuActivity.EXTRA_DISCOUNT_COUNT, pwdSeniorCount);
                    intent.putExtra(MenuActivity.EXTRA_SET_MEAL, (currentSetCode != null ? currentSetCode : selectedSetCode));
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
            intent.putExtra(MenuActivity.EXTRA_DISCOUNT_COUNT, pwdSeniorCount);
            intent.putExtra(MenuActivity.EXTRA_SET_MEAL, (currentSetCode != null ? currentSetCode : selectedSetCode));
            intent.putExtra(MenuActivity.EXTRA_HAS_ORDERED, true);
            startActivity(intent);
            finish();
        } else {
            super.onBackPressed();
        }
    }
}
