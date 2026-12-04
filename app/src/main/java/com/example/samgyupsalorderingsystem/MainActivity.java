/*
 * Project: Samgyupsal Ordering System
 * Package: com.example.samgyupsalorderingsystem
 * Course: CC106 Application Development & Emerging Technologies
 * Description: Main entry point for customer table selection, QR scanning, and staff/admin login.
 * Author: Maew
 */

package com.example.samgyupsalorderingsystem;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

/**
 * Main Activity handling role switching, customer table selection,
 * QR code camera scanning, and staff/admin login authentication.
 * 
 * @author Maew
 */
public class MainActivity extends AppCompatActivity {

    // ==============================================================================
    // UI VIEW REFERENCES AND STATE ATTRIBUTES
    // ==============================================================================

    // CONTAINER CARDS FOR ROLE PANELS
    private MaterialCardView layoutCustomer;      // CUSTOMER ORDERING SECTION CARD
    private MaterialCardView layoutStaffAdmin;     // STAFF & ADMIN LOGIN SECTION CARD

    // CUSTOMER TABLE INPUT FIELDS
    private TextInputLayout tilTableCode;          // TABLE CODE INPUT LAYOUT
    private TextInputEditText etTableCode;        // TABLE CODE EDIT TEXT
    private TextInputLayout tilHeadCount;          // DINER HEADCOUNT INPUT LAYOUT
    private TextInputEditText etHeadCount;        // DINER HEADCOUNT EDIT TEXT

    // STAFF / ADMIN LOGIN INPUT FIELDS
    private TextInputLayout tilId;                 // USERNAME / ID INPUT LAYOUT
    private TextInputEditText etId;               // USERNAME / ID EDIT TEXT
    private TextInputLayout tilPasskey;            // PASSKEY / PASSWORD INPUT LAYOUT
    private TextInputEditText etPasskey;          // PASSKEY / PASSWORD EDIT TEXT

    // QUICK TABLE SHORTCUT CHIPS & PROCEED BUTTON
    private MaterialButton chipTable1;             // QUICK CHIP FOR TABLE 1
    private MaterialButton chipTable2;             // QUICK CHIP FOR TABLE 2
    private MaterialButton chipTable3;             // QUICK CHIP FOR TABLE 3
    private MaterialButton btnProceedMenu;         // BUTTON TO PROCEED TO ORDERING

    // TRACK OCCUPIED TABLES SYNCED FROM BACKEND
    private java.util.Set<String> currentOccupiedSet;

    // ==============================================================================
    // QR CODE SCANNER ACTIVITY RESULT CONTRACT
    // ==============================================================================

    // QR SCANNER LAUNCHER USING ZXING SCAN CONTRACT IN PORTRAIT MODE
    private final ActivityResultLauncher<ScanOptions> qrLauncher = registerForActivityResult(
            new ScanContract(),
            result -> {
                if (result.getContents() != null) {
                    String scannedCode = result.getContents();
                    Toast.makeText(this, "QR Code Scanned: " + scannedCode, Toast.LENGTH_SHORT).show();
                    if (etTableCode != null) {
                        etTableCode.setText(scannedCode);
                    }
                    validateAndProceed(scannedCode);
                }
            }
    );

    // ==============================================================================
    // ACTIVITY LIFECYCLE METHODS
    // ==============================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        // ENABLE MODERN EDGE-TO-EDGE DISPLAY
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        // CONFIGURE SYSTEM WINDOW BAR INSETS (STATUS & NAVIGATION PADDING)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // CONFIGURE LIGHT THEME STATUS AND NAVIGATION BAR ICONS
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) {
            controller.setAppearanceLightStatusBars(true);
            controller.setAppearanceLightNavigationBars(true);
        }

        // INITIALIZE DYNAMIC CONFIG STORAGE
        RestaurantConfigManager.getInstance().init(getApplicationContext());

        // INITIALIZE ALL UI VIEWS AND EVENT LISTENERS
        initViews();
        setupRoleToggle();
        setupCustomerFlow();
        setupStaffAdminFlow();
    }

    @Override
    protected void onResume() {
        super.onResume();
        
        // SYNC LATEST PRICING, MENU CONFIG, AND AUTH CREDENTIALS FROM SERVER
        BackendSyncManager.getInstance().syncPricing(null);
        BackendSyncManager.getInstance().syncAuth(null);
        BackendSyncManager.getInstance().syncMenuConfig(this::updateAllChips);
        
        // SYNC ACTIVE ORDERS AND REFRESH OCCUPIED TABLE BADGES
        BackendSyncManager.getInstance().syncOrders(this::refreshOccupiedTables);
    }

    // ==============================================================================
    // UI INITIALIZATION AND BINDING
    // ==============================================================================

    // TO INITIALIZE ALL COMPONENT REFERENCES FROM XML LAYOUT
    private void initViews() {
        // BIND ROLE SECTION CARDS
        layoutCustomer = findViewById(R.id.layoutCustomer);
        layoutStaffAdmin = findViewById(R.id.layoutStaffAdmin);

        // BIND TABLE CODE INPUT WITH DYNAMIC TEXT LISTENER
        tilTableCode = findViewById(R.id.tilTableCode);
        etTableCode = findViewById(R.id.etTableCode);
        if (etTableCode != null) {
            etTableCode.addTextChangedListener(new android.text.TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {}

                @Override
                public void afterTextChanged(android.text.Editable s) {
                    updateAllChips();
                }
            });
        }

        // BIND HEADCOUNT AND CREDENTIAL INPUTS
        tilHeadCount = findViewById(R.id.tilHeadCount);
        etHeadCount = findViewById(R.id.etHeadCount);
        tilId = findViewById(R.id.tilId);
        etId = findViewById(R.id.etId);
        tilPasskey = findViewById(R.id.tilPasskey);
        etPasskey = findViewById(R.id.etPasskey);

        // DISPLAY APP VERSION FROM PACKAGE MANAGER
        TextView tvAppVersion = findViewById(R.id.tvAppVersion);
        if (tvAppVersion != null) {
            try {
                String v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
                tvAppVersion.setText("Samgyupsal Ordering System • v" + v);
            } catch (Exception ignored) {
                tvAppVersion.setText("Samgyupsal Ordering System • v1.0.8");
            }
        }
    }

    // ==============================================================================
    // ROLE SELECTION TOGGLE (CUSTOMER VS STAFF / ADMIN)
    // ==============================================================================

    // TO CONFIGURE TOGGLE BUTTON BETWEEN CUSTOMER AND STAFF/ADMIN MODES
    private void setupRoleToggle() {
        MaterialButtonToggleGroup toggleGroup = findViewById(R.id.toggleRoleGroup);
        toggleGroup.check(R.id.btnTabCustomer);

        toggleGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;

            // SHOW CUSTOMER ORDERING INTERFACE
            if (checkedId == R.id.btnTabCustomer) {
                layoutCustomer.setVisibility(View.VISIBLE);
                layoutStaffAdmin.setVisibility(View.GONE);
                refreshOccupiedTables();
            } 
            // SHOW STAFF & ADMIN CREDENTIAL LOGIN INTERFACE
            else if (checkedId == R.id.btnTabStaffAdmin) {
                layoutCustomer.setVisibility(View.GONE);
                layoutStaffAdmin.setVisibility(View.VISIBLE);
            }
        });
    }

    // ==============================================================================
    // CUSTOMER TABLE SELECTION & QR SCANNING WORKFLOW
    // ==============================================================================

    // TO SETUP CLICK LISTENERS FOR SCANNER LAUNCH, DEMO CHIPS, AND MANUAL ENTRY
    private void setupCustomerFlow() {
        // CONFIGURE QR SCANNER LAUNCH TRIGGERS
        View.OnClickListener scanListener = v -> launchScanner();
        findViewById(R.id.cardScannerLaunch).setOnClickListener(scanListener);
        findViewById(R.id.btnLaunchScanner).setOnClickListener(scanListener);

        // CONFIGURE QUICK DEMO TABLE SHORTCUT BUTTONS
        chipTable1 = findViewById(R.id.chipTable1);
        chipTable2 = findViewById(R.id.chipTable2);
        chipTable3 = findViewById(R.id.chipTable3);

        chipTable1.setOnClickListener(v -> selectQuickTable("Table 1"));
        chipTable2.setOnClickListener(v -> selectQuickTable("Table 2"));
        chipTable3.setOnClickListener(v -> selectQuickTable("Table 3"));

        // CONFIGURE PROCEED BUTTON FOR MANUAL TABLE ENTRY
        btnProceedMenu = findViewById(R.id.btnProceedMenu);
        btnProceedMenu.setOnClickListener(v -> {
            String code = etTableCode.getText() != null ? etTableCode.getText().toString().trim() : "";
            if (code.isEmpty()) {
                tilTableCode.setError(getString(R.string.err_empty_table));
            } else {
                tilTableCode.setError(null);
                validateAndProceed(code);
            }
        });
    }

    // TO LAUNCH ZXING BARCODE SCANNER IN PORTRAIT ORIENTATION
    private void launchScanner() {
        ScanOptions options = new ScanOptions();
        options.setPrompt("Scan Table QR Code");
        options.setBeepEnabled(true);
        options.setOrientationLocked(true);
        options.setCaptureActivity(PortraitCaptureActivity.class);
        qrLauncher.launch(options);
    }

    // TO SELECT A DEMO TABLE CHIP SHORTCUT
    private void selectQuickTable(String tableCode) {
        etTableCode.setText(tableCode);
        if (etTableCode.getText() != null) {
            etTableCode.setSelection(etTableCode.getText().length());
        }
        tilTableCode.setError(null);
        updateAllChips();
    }

    // ==============================================================================
    // TABLE OCCUPANCY STATUS AND CHIP HIGHLIGHTING
    // ==============================================================================

    // TO QUERY BACKEND FOR CURRENT OCCUPIED TABLES LIST
    private void refreshOccupiedTables() {
        BackendSyncManager.getInstance().getOccupiedTables(occupiedSet -> {
            this.currentOccupiedSet = occupiedSet;
            updateAllChips();
        });
    }

    // TO UPDATE ALL THREE DEMO TABLE CHIPS STYLING
    private void updateAllChips() {
        String currentCode = etTableCode != null && etTableCode.getText() != null
                ? etTableCode.getText().toString().trim() : "";
        String formatted = AuthManager.formatTableCode(currentCode);

        updateChip(chipTable1, "Table 1", formatted, currentOccupiedSet);
        updateChip(chipTable2, "Table 2", formatted, currentOccupiedSet);
        updateChip(chipTable3, "Table 3", formatted, currentOccupiedSet);

        if (tilHeadCount != null) {
            if (formatted != null && !formatted.isEmpty()) {
                int max = RestaurantConfigManager.getInstance().getMaxGuestsForTable(formatted);
                String zone = RestaurantConfigManager.getInstance().getTableZone(formatted);
                tilHeadCount.setHelperText("Max " + max + " pax (" + zone + ")");
            } else {
                tilHeadCount.setHelperText("Max depends on zone");
            }
            tilHeadCount.setError(null);
        }
    }

    // TO UPDATE INDIVIDUAL CHIP VISUAL APPEARANCE BASED ON OCCUPANCY AND SELECTION
    private void updateChip(MaterialButton chip, String tableCode, String selectedFormatted, java.util.Set<String> occupiedSet) {
        if (chip == null) return;
        boolean isOccupied = occupiedSet != null && occupiedSet.contains(tableCode.toUpperCase(java.util.Locale.US));
        boolean isSelected = tableCode.equalsIgnoreCase(selectedFormatted);

        RestaurantConfigManager cfg = RestaurantConfigManager.getInstance();
        String zone = cfg.getTableZone(tableCode);
        int maxPax = cfg.getMaxGuestsForTable(tableCode);

        // SET COMPACT 2-LINE CHIP LABEL WITH ZONE & MAX CAPACITY
        String statusSuffix = isOccupied ? " • Occ" : "";
        String text = tableCode + statusSuffix + "\n" + zone + " (Max " + maxPax + ")";
        chip.setText(text);

        // APPLY SELECTED HIGHLIGHT OR OUTLINE STYLING
        if (isSelected) {
            chip.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.primary)));
            chip.setTextColor(getColor(R.color.on_primary));
            chip.setStrokeColor(android.content.res.ColorStateList.valueOf(getColor(R.color.primary)));
        } else {
            chip.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
            chip.setTextColor(getColor(isOccupied ? R.color.primary : R.color.text_main));
            chip.setStrokeColor(android.content.res.ColorStateList.valueOf(getColor(isOccupied ? R.color.primary : R.color.divider_color)));
        }
    }

    // ==============================================================================
    // TABLE VALIDATION & NAVIGATION DISPATCH
    // ==============================================================================

    /**
     * TO VALIDATE TABLE CODE FORMAT AND CHECK OCCUPANCY STATUS BEFORE PROCEEDING
     * 
     * @param rawTableCode Raw user input or scanned QR string
     */
    private void validateAndProceed(String rawTableCode) {
        String formatted = AuthManager.formatTableCode(rawTableCode);
        if (formatted == null || formatted.trim().isEmpty()) {
            tilTableCode.setError(getString(R.string.err_empty_table));
            return;
        }

        tilTableCode.setError(null);
        if (btnProceedMenu != null) btnProceedMenu.setEnabled(false);

        // CHECK OCCUPANCY STATUS ON SERVER
        BackendSyncManager.getInstance().checkTableOccupied(formatted, isOccupied -> {
            if (btnProceedMenu != null) btnProceedMenu.setEnabled(true);
            if (isOccupied) {
                // TABLE HAS ACTIVE SESSION: PROMPT USER TO RESUME OR SWITCH
                tilTableCode.setError(formatted + " is currently occupied!");
                new androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("Table Occupied • " + formatted)
                        .setMessage(formatted + " has an active dining session in progress.\n\nAre you returning to this table?")
                        .setPositiveButton("Resume Dining", (dialog, which) -> {
                            resumeTableSession(formatted);
                        })
                        .setNegativeButton("Choose Different Table", (dialog, which) -> {
                            refreshOccupiedTables();
                        })
                        .show();
            } else {
                // FRESH TABLE: PROCEED TO PACKAGE SET SELECTION
                navigateToMenu(formatted);
            }
        });
    }

    // TO RESUME AN EXISTING DINING SESSION FOR AN OCCUPIED TABLE
    private void resumeTableSession(String formatted) {
        if (btnProceedMenu != null) btnProceedMenu.setEnabled(false);
        BackendSyncManager.getInstance().syncOrders(() -> {
            if (btnProceedMenu != null) btnProceedMenu.setEnabled(true);
            BacksiteOrder order = OrderRepository.getInstance().getActiveInitialOrder(formatted);
            String setMealCode = "SET_A";
            int headCount = 2;
            int discountCount = 0;
            if (order != null) {
                setMealCode = order.getSetMeal();
                headCount = order.getHeadCount();
                discountCount = order.getDiscountCount();
            } else if (etHeadCount != null && etHeadCount.getText() != null) {
                try {
                    headCount = Math.max(1, Integer.parseInt(etHeadCount.getText().toString().trim()));
                } catch (NumberFormatException ignored) {}
            }

            // NAVIGATE DIRECTLY TO MENU ACTIVITY WITH ACTIVE SESSION FLAGS
            Intent intent = new Intent(this, MenuActivity.class);
            intent.putExtra(MenuActivity.EXTRA_TABLE_CODE, formatted);
            intent.putExtra(MenuActivity.EXTRA_HEAD_COUNT, headCount);
            intent.putExtra(MenuActivity.EXTRA_DISCOUNT_COUNT, discountCount);
            intent.putExtra(MenuActivity.EXTRA_SET_MEAL, setMealCode);
            intent.putExtra(MenuActivity.EXTRA_HAS_ORDERED, true);
            startActivity(intent);
        });
    }

    // TO START A BRAND NEW DINING SESSION (OPENS SET SELECTION)
    private void navigateToMenu(String formatted) {
        int maxGuests = RestaurantConfigManager.getInstance().getMaxGuestsForTable(formatted);
        String displayName = RestaurantConfigManager.getInstance().getTableDisplayName(formatted);
        int pax = 2;
        if (etHeadCount != null && etHeadCount.getText() != null) {
            String rawPax = etHeadCount.getText().toString().trim();
            if (rawPax.isEmpty()) {
                tilHeadCount.setError("Please enter number of guests (1–" + maxGuests + ")");
                return;
            }
            try {
                pax = Integer.parseInt(rawPax);
            } catch (NumberFormatException e) {
                tilHeadCount.setError("Enter a valid guest number");
                return;
            }
        }

        if (pax < 1) {
            tilHeadCount.setError("Minimum 1 guest required");
            return;
        }
        if (pax > maxGuests) {
            tilHeadCount.setError("Limit exceeded! Max " + maxGuests + " guests for " + displayName);
            Toast.makeText(this, "Table limit reached: Max " + maxGuests + " guests for " + displayName, Toast.LENGTH_LONG).show();
            return;
        }
        if (tilHeadCount != null) tilHeadCount.setError(null);

        // RESET TIMER AND SESSION FOR BRAND NEW DINING PARTY
        TableTimerManager.getInstance().resetTable(formatted);
        BackendSyncManager.getInstance().resetTableSession(formatted, null);

        // LAUNCH SET SELECTION ACTIVITY
        Intent intent = new Intent(this, SetSelectionActivity.class);
        intent.putExtra(SetSelectionActivity.EXTRA_TABLE_CODE, formatted);
        intent.putExtra(SetSelectionActivity.EXTRA_HEAD_COUNT, pax);
        startActivity(intent);
    }

    // ==============================================================================
    // STAFF & ADMIN LOGIN AUTHENTICATION WORKFLOW
    // ==============================================================================

    // TO CONFIGURE STAFF AND ADMIN AUTHENTICATION SUBMISSION
    private void setupStaffAdminFlow() {
        MaterialButton btnLogin = findViewById(R.id.btnLogin);
        btnLogin.setOnClickListener(v -> {
            String id = etId.getText() != null ? etId.getText().toString().trim() : "";
            String passkey = etPasskey.getText() != null ? etPasskey.getText().toString().trim() : "";

            tilId.setError(null);
            tilPasskey.setError(null);

            // VALIDATE NON-EMPTY CREDENTIAL INPUTS
            if (id.isEmpty()) {
                tilId.setError("Please enter ID");
                return;
            }
            if (passkey.isEmpty()) {
                tilPasskey.setError("Please enter Passkey");
                return;
            }

            // VERIFY CREDENTIALS VIA AUTH MANAGER
            String role = AuthManager.authenticate(id, passkey);
            if (AuthManager.ROLE_STAFF.equals(role)) {
                Toast.makeText(this, "Staff sign-in successful!", Toast.LENGTH_SHORT).show();
                Intent intent = new Intent(this, StaffActivity.class);
                startActivity(intent);
            } else if (AuthManager.ROLE_ADMIN.equals(role)) {
                Toast.makeText(this, "Admin sign-in successful!", Toast.LENGTH_SHORT).show();
                Intent intent = new Intent(this, AdminActivity.class);
                startActivity(intent);
            } else {
                tilPasskey.setError(getString(R.string.err_invalid_creds));
                Toast.makeText(this, "Invalid ID or Passkey.", Toast.LENGTH_SHORT).show();
            }
        });
    }
}
