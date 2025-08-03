package com.lochan.periodtracker;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.Intent; // For sharing/exporting
import android.content.SharedPreferences;
import android.net.Uri; // For sharing/exporting
import android.os.Bundle;
import android.os.Environment; // For saving to external storage
import android.util.Log;
import android.view.LayoutInflater;
import android.view.MenuItem; // For PopupMenu
import android.view.View;
import android.widget.Button;
import android.widget.PopupMenu; // For PopupMenu
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher; // For file picker
import androidx.activity.result.contract.ActivityResultContracts; // For file picker
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider; // For sharing files
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader; // For reading file
import java.io.File; // For file operations
import java.io.FileOutputStream; // For writing file
import java.io.IOException; // For file exceptions
import java.io.InputStream; // For reading file
import java.io.InputStreamReader; // For reading file
import java.io.OutputStreamWriter; // For writing file
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class MainActivity extends AppCompatActivity implements CycleAdapter.OnItemInteractionListener {

    private FloatingActionButton fabAddCycle;
    private RecyclerView cycleRecyclerView;
    private CycleAdapter cycleAdapter;
    private List<CycleEntry> cycleEntriesList;
    private TextView textViewNextPeriodEstimate;

    private SharedPreferences sharedPreferences;
    public static final String PREFS_NAME = "CyclePrefs";
    public static final String KEY_CYCLE_ENTRIES_LIST = "cycleEntriesList";

    private Calendar startDateCalendar = Calendar.getInstance();
    private Calendar endDateCalendar = Calendar.getInstance();
    private Button buttonStartDatePickerInDialog;
    private Button buttonEndDatePickerInDialog;

    private static final long DEFAULT_CYCLE_LENGTH_DAYS = 28;
    private static final String EXPORT_FILE_NAME = "cycle_data.json";

    // ActivityResultLauncher for picking a file to import
    private ActivityResultLauncher<String> filePickerLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        sharedPreferences = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        fabAddCycle = findViewById(R.id.fabAddCycle);
        cycleRecyclerView = findViewById(R.id.cycleRecyclerView);
        textViewNextPeriodEstimate = findViewById(R.id.textViewNextPeriodEstimate);

        cycleEntriesList = new ArrayList<>();
        loadCycleEntriesFromPrefs();

        cycleRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        cycleAdapter = new CycleAdapter(this, cycleEntriesList, this);
        cycleRecyclerView.setAdapter(cycleAdapter);

        // Regular click for adding a new cycle
        fabAddCycle.setOnClickListener(view -> showCycleDatesDialog());

        // Long click for options menu
        fabAddCycle.setOnLongClickListener(view -> {
            showFabPopupMenu(view);
            return true; // Consume the long click
        });

        // Initialize the file picker launcher
        filePickerLauncher = registerForActivityResult(new ActivityResultContracts.GetContent(),
                uri -> {
                    if (uri != null) {
                        importDataFromFile(uri);
                    } else {
                        Toast.makeText(this, "No file selected for import.", Toast.LENGTH_SHORT).show();
                    }
                });

        updateNextPeriodEstimate();
    }

    private void showFabPopupMenu(View anchorView) {
        PopupMenu popup = new PopupMenu(this, anchorView);
        popup.getMenuInflater().inflate(R.menu.fab_options_menu, popup.getMenu()); // Create this menu XML

        popup.setOnMenuItemClickListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.action_load_data) {
                // Confirm before loading/overwriting existing data from internal storage
                new AlertDialog.Builder(this)
                        .setTitle("Load Data")
                        .setMessage("This will load previously saved data. Current unsaved data might be lost. Are you sure?")
                        .setPositiveButton("Load", (dialog, which) -> {
                            // This already happens on app start, but user might want to explicitly reload
                            loadCycleEntriesFromPrefs();
                            Toast.makeText(MainActivity.this, "Data loaded from internal storage.", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
                return true;
            } else if (itemId == R.id.action_export_data) {
                exportDataToFile();
                return true;
            } else if (itemId == R.id.action_import_data_file) {
                // Launch file picker to select a JSON file
                filePickerLauncher.launch("application/json"); // Or "*/*" for any file type
                return true;
            }
            return false;
        });
        popup.show();
    }


    private void exportDataToFile() {
        if (cycleEntriesList.isEmpty()) {
            Toast.makeText(this, "No data to export.", Toast.LENGTH_SHORT).show();
            return;
        }

        JSONArray jsonArray = new JSONArray();
        for (CycleEntry entry : cycleEntriesList) {
            JSONObject jsonObject = new JSONObject();
            try {
                jsonObject.put("startDate", entry.getStartDate());
                jsonObject.put("endDate", entry.getEndDate());
                jsonArray.put(jsonObject);
            } catch (JSONException e) {
                Log.e("MainActivity", "Error creating JSON for export: " + e.getMessage());
                Toast.makeText(this, "Error preparing data for export.", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        String jsonData = jsonArray.toString();

        try {
            // Using getExternalFilesDir for app-specific files that are not media.
            // These files are deleted when the app is uninstalled.
            // For more public files, consider MediaStore or Storage Access Framework.
            File documentsPath = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (documentsPath == null) {
                Toast.makeText(this, "Cannot access external storage.", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!documentsPath.exists()) {
                documentsPath.mkdirs(); // Create if it doesn't exist
            }

            File file = new File(documentsPath, EXPORT_FILE_NAME);

            FileOutputStream fos = new FileOutputStream(file);
            OutputStreamWriter osw = new OutputStreamWriter(fos);
            osw.write(jsonData);
            osw.flush();
            osw.close();
            fos.close();

            // Offer to share the file
            Uri contentUri = FileProvider.getUriForFile(this,
                    getApplicationContext().getPackageName() + ".provider", file);

            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("application/json");
            shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(shareIntent, "Export Data To..."));

            // Toast.makeText(this, "Data exported to " + file.getAbsolutePath(), Toast.LENGTH_LONG).show();

        } catch (IOException e) {
            Log.e("MainActivity", "Error writing to file: " + e.getMessage());
            Toast.makeText(this, "Error exporting data: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }


    private void importDataFromFile(Uri uri) {
        StringBuilder stringBuilder = new StringBuilder();
        try (InputStream inputStream = getContentResolver().openInputStream(uri);
             BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream))) {
            String line;
            while ((line = reader.readLine()) != null) {
                stringBuilder.append(line);
            }
        } catch (IOException e) {
            Log.e("MainActivity", "Error reading imported file: " + e.getMessage());
            Toast.makeText(this, "Error reading file: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            return;
        }

        String jsonData = stringBuilder.toString();
        if (jsonData.isEmpty()) {
            Toast.makeText(this, "Selected file is empty.", Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Import Data")
                .setMessage("This will replace current data with data from the selected file. Are you sure?")
                .setPositiveButton("Import", (dialog, which) -> {
                    try {
                        JSONArray jsonArray = new JSONArray(jsonData);
                        cycleEntriesList.clear(); // Clear current list before importing
                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject jsonObject = jsonArray.getJSONObject(i);
                            long startDate = jsonObject.getLong("startDate");
                            long endDate = jsonObject.getLong("endDate");
                            cycleEntriesList.add(new CycleEntry(startDate, endDate));
                        }
                        sortCycleEntries(); // Sort after importing
                        saveCycleEntriesToPrefs(); // Save imported data to SharedPreferences
                        cycleAdapter.notifyDataSetChanged();
                        updateNextPeriodEstimate();
                        Toast.makeText(MainActivity.this, "Data imported successfully!", Toast.LENGTH_SHORT).show();
                    } catch (JSONException e) {
                        Log.e("MainActivity", "Error parsing imported JSON: " + e.getMessage());
                        Toast.makeText(MainActivity.this, "Error: Invalid file format.", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }


    // ... (showCycleDatesDialog, showDatePickerDialogForDialog, updateDateButtonTextOnDialog remain the same) ...
    private void showCycleDatesDialog() {
        // ... (dialog code remains the same)
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        LayoutInflater inflater = this.getLayoutInflater();
        View dialogView = inflater.inflate(R.layout.dialog_cycle_dates, null);
        builder.setView(dialogView);
        builder.setTitle("Set New Cycle Dates");

        buttonStartDatePickerInDialog = dialogView.findViewById(R.id.buttonStartDate);
        buttonEndDatePickerInDialog = dialogView.findViewById(R.id.buttonEndDate);

        startDateCalendar = Calendar.getInstance();
        endDateCalendar = Calendar.getInstance();
        updateDateButtonTextOnDialog(buttonStartDatePickerInDialog, null, "Select Start Date");
        updateDateButtonTextOnDialog(buttonEndDatePickerInDialog, null, "Select End Date");

        buttonStartDatePickerInDialog.setOnClickListener(v ->
                showDatePickerDialogForDialog(startDateCalendar, buttonStartDatePickerInDialog, true));

        buttonEndDatePickerInDialog.setOnClickListener(v ->
                showDatePickerDialogForDialog(endDateCalendar, buttonEndDatePickerInDialog, false));

        builder.setPositiveButton("Save", (dialog, which) -> {
            if (buttonStartDatePickerInDialog.getText().toString().equals("Select Start Date") ||
                    buttonEndDatePickerInDialog.getText().toString().equals("Select End Date")) {
                Toast.makeText(this, "Please select both start and end dates.", Toast.LENGTH_SHORT).show();
                return;
            }
            if (endDateCalendar.before(startDateCalendar)) {
                Toast.makeText(this, "End date must be after start date.", Toast.LENGTH_SHORT).show();
                return;
            }

            CycleEntry newEntry = new CycleEntry(
                    startDateCalendar.getTimeInMillis(),
                    endDateCalendar.getTimeInMillis()
            );
            addCycleEntryAndSave(newEntry);
            Toast.makeText(this, "Cycle dates saved!", Toast.LENGTH_SHORT).show();
        });
        builder.setNegativeButton("Cancel", (dialog, which) -> dialog.cancel());
        AlertDialog alertDialog = builder.create();
        alertDialog.show();
    }

    private void showDatePickerDialogForDialog(Calendar calendarInstance, Button dateButtonToUpdate, boolean isStartDate) {
        // ... (dialog code remains the same)
        DatePickerDialog.OnDateSetListener dateSetListener = (view, year, monthOfYear, dayOfMonth) -> {
            calendarInstance.set(Calendar.YEAR, year);
            calendarInstance.set(Calendar.MONTH, monthOfYear);
            calendarInstance.set(Calendar.DAY_OF_MONTH, dayOfMonth);
            updateDateButtonTextOnDialog(dateButtonToUpdate, calendarInstance, null);
        };
        new DatePickerDialog(MainActivity.this, dateSetListener,
                calendarInstance.get(Calendar.YEAR),
                calendarInstance.get(Calendar.MONTH),
                calendarInstance.get(Calendar.DAY_OF_MONTH))
                .show();
    }

    private void updateDateButtonTextOnDialog(Button dateButton, Calendar calendar, String defaultText) {
        // ... (dialog code remains the same)
        if (calendar != null) {
            SimpleDateFormat sdf = new SimpleDateFormat("EEE, MMM dd, yyyy", Locale.getDefault());
            dateButton.setText(sdf.format(calendar.getTime()));
        } else if (defaultText != null) {
            dateButton.setText(defaultText);
        }
    }


    private void sortCycleEntries() {
        if (cycleEntriesList != null && cycleEntriesList.size() > 1) {
            Collections.sort(cycleEntriesList, (entry1, entry2) ->
                    Long.compare(entry2.getStartDate(), entry1.getStartDate())); // Newest first
        }
    }

    private void addCycleEntryAndSave(CycleEntry newEntry) {
        cycleEntriesList.add(newEntry);
        sortCycleEntries();
        saveCycleEntriesToPrefs();
        cycleAdapter.notifyDataSetChanged();
        updateNextPeriodEstimate();
        int newPosition = cycleEntriesList.indexOf(newEntry);
        if (newPosition != -1) {
            cycleRecyclerView.scrollToPosition(newPosition);
        }
    }

    private void saveCycleEntriesToPrefs() {
        SharedPreferences.Editor editor = sharedPreferences.edit();
        JSONArray jsonArray = new JSONArray();
        for (CycleEntry entry : cycleEntriesList) {
            JSONObject jsonObject = new JSONObject();
            try {
                jsonObject.put("startDate", entry.getStartDate());
                jsonObject.put("endDate", entry.getEndDate());
                jsonArray.put(jsonObject);
            } catch (JSONException e) {
                Log.e("MainActivity", "Error saving to JSON: " + e.getMessage());
            }
        }
        editor.putString(KEY_CYCLE_ENTRIES_LIST, jsonArray.toString());
        editor.apply();
    }

    private void loadCycleEntriesFromPrefs() {
        cycleEntriesList.clear();
        String json = sharedPreferences.getString(KEY_CYCLE_ENTRIES_LIST, null);
        if (json != null) {
            try {
                JSONArray jsonArray = new JSONArray(json);
                for (int i = 0; i < jsonArray.length(); i++) {
                    JSONObject jsonObject = jsonArray.getJSONObject(i);
                    long startDate = jsonObject.getLong("startDate");
                    long endDate = jsonObject.getLong("endDate");
                    cycleEntriesList.add(new CycleEntry(startDate, endDate));
                }
            } catch (JSONException e) {
                Log.e("MainActivity", "Error loading from JSON: " + e.getMessage());
            }
        }
        sortCycleEntries(); // Sort after loading
        if (cycleAdapter != null) {
            cycleAdapter.notifyDataSetChanged();
        }
        updateNextPeriodEstimate(); // Update estimate after loading
    }

    @Override
    public void onDeleteClicked(int position) {
        if (position >= 0 && position < cycleEntriesList.size()) {
            cycleEntriesList.remove(position);
            saveCycleEntriesToPrefs();
            cycleAdapter.notifyItemRemoved(position);
            if (position < cycleEntriesList.size()) {
                cycleAdapter.notifyItemRangeChanged(position, cycleEntriesList.size() - position);
            }
            Toast.makeText(this, "Entry deleted", Toast.LENGTH_SHORT).show();
            updateNextPeriodEstimate();
        } else {
            Log.e("MainActivity", "Invalid position for delete: " + position + ", list size: " + cycleEntriesList.size());
            Toast.makeText(this, "Error deleting entry", Toast.LENGTH_SHORT).show();
        }
    }

    private void updateNextPeriodEstimate() {
        // ... (estimation logic remains the same as before) ...
        if (cycleEntriesList == null || cycleEntriesList.isEmpty()) {
            textViewNextPeriodEstimate.setText("Next Period Estimate: Not enough data");
            return;
        }

        long averageCycleLengthMillis;
        CycleEntry lastEntry = cycleEntriesList.get(0); // Newest entry

        if (cycleEntriesList.size() == 1) {
            averageCycleLengthMillis = TimeUnit.DAYS.toMillis(DEFAULT_CYCLE_LENGTH_DAYS);
        } else if (cycleEntriesList.size() == 2) {
            CycleEntry secondLastEntry = cycleEntriesList.get(1);
            long cycleLength1 = lastEntry.getStartDate() - secondLastEntry.getStartDate();
            if (cycleLength1 <= 0) cycleLength1 = TimeUnit.DAYS.toMillis(DEFAULT_CYCLE_LENGTH_DAYS);
            averageCycleLengthMillis = cycleLength1;
        } else {
            CycleEntry secondLastEntry = cycleEntriesList.get(1);
            CycleEntry thirdLastEntry = cycleEntriesList.get(2);
            long cycleLengthLast = lastEntry.getStartDate() - secondLastEntry.getStartDate();
            long cycleLength2ndToLast = secondLastEntry.getStartDate() - thirdLastEntry.getStartDate();

            if (cycleLengthLast <= 0) cycleLengthLast = TimeUnit.DAYS.toMillis(DEFAULT_CYCLE_LENGTH_DAYS);
            if (cycleLength2ndToLast <= 0) cycleLength2ndToLast = TimeUnit.DAYS.toMillis(DEFAULT_CYCLE_LENGTH_DAYS);

            if (cycleEntriesList.size() == 3) {
                averageCycleLengthMillis = (long) ((0.6 * cycleLengthLast) + (0.4 * cycleLength2ndToLast));
            } else {
                CycleEntry fourthLastEntry = cycleEntriesList.get(3);
                long cycleLength3rdToLast = thirdLastEntry.getStartDate() - fourthLastEntry.getStartDate();
                if (cycleLength3rdToLast <= 0) cycleLength3rdToLast = TimeUnit.DAYS.toMillis(DEFAULT_CYCLE_LENGTH_DAYS);
                averageCycleLengthMillis = (long) (
                        (0.5 * cycleLengthLast) +
                                (0.3 * cycleLength2ndToLast) +
                                (0.2 * cycleLength3rdToLast)
                );
            }
        }

        if (averageCycleLengthMillis <= 0) {
            averageCycleLengthMillis = TimeUnit.DAYS.toMillis(DEFAULT_CYCLE_LENGTH_DAYS);
        }

        long lastPeriodStartDate = lastEntry.getStartDate();
        long estimatedNextStartDateMillis = lastPeriodStartDate + averageCycleLengthMillis;
        SimpleDateFormat sdf = new SimpleDateFormat("EEE, MMM dd, yyyy", Locale.getDefault());
        String estimatedDateString = sdf.format(new Date(estimatedNextStartDateMillis));
        textViewNextPeriodEstimate.setText("Next Period Estimate: " + estimatedDateString);
    }

    public static class CycleEntry {
        // ... (CycleEntry class remains the same) ...
        long startDate;
        long endDate;

        public CycleEntry(long startDate, long endDate) {
            this.startDate = startDate;
            this.endDate = endDate;
        }

        public long getStartDate() { return startDate; }
        public long getEndDate() { return endDate; }

        public long getDurationMillis() {
            if (startDate == 0 || endDate == 0 || endDate < startDate) {
                return 0;
            }
            return endDate - startDate;
        }

        public String getStartDateString() {
            if (startDate == 0) return "N/A";
            SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, yyyy", Locale.getDefault());
            return sdf.format(new Date(startDate));
        }

        public String getEndDateString() {
            if (endDate == 0) return "N/A";
            SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, yyyy", Locale.getDefault());
            return sdf.format(new Date(endDate));
        }

        public String getCycleDurationString() {
            if (startDate == 0 || endDate == 0 || endDate < startDate) {
                return "N/A";
            }
            long diffInMillis = endDate - startDate;
            long diffInDays = TimeUnit.MILLISECONDS.toDays(diffInMillis) + 1;
            return diffInDays + (diffInDays == 1 ? " day" : " days");
        }
    }
}
