/**
 * This file is part of Privacy Friendly Interval Timer.
 * Privacy Friendly Interval Timer is free software:
 * you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation,
 * either version 3 of the License, or any later version.
 * Privacy Friendly Interval Timer is distributed in the hope
 * that it will be useful, but WITHOUT ANY WARRANTY; without even
 * the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 * You should have received a copy of the GNU General Public License
 * along with Privacy Friendly Interval Timer. If not, see <http://www.gnu.org/licenses/>.
 */

package org.secuso.privacyfriendlyintervaltimer.activities;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.PorterDuff;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.preference.PreferenceActivity;
import android.preference.PreferenceManager;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.widget.Toolbar;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.snackbar.Snackbar;

import org.secuso.privacyfriendlyintervaltimer.R;
import org.secuso.privacyfriendlyintervaltimer.adapters.SavedWorkoutsAdapter;
import org.secuso.privacyfriendlyintervaltimer.database.PFASQLiteHelper;
import org.secuso.privacyfriendlyintervaltimer.helpers.NotificationHelper;
import org.secuso.privacyfriendlyintervaltimer.helpers.PhasePopupOverlayManager;
import org.secuso.privacyfriendlyintervaltimer.helpers.TimeFormatUtil;
import org.secuso.privacyfriendlyintervaltimer.models.SavedWorkout;
import org.secuso.privacyfriendlyintervaltimer.services.TimerService;
import org.secuso.privacyfriendlyintervaltimer.tutorial.PrefManager;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Main view that lets the user choose the timer intervals and has a button to start the workout
 *
 * @author Alexander Karakuz
 * @version 20170809
 */
public class MainActivity extends BaseActivity implements SavedWorkoutsAdapter.OnPresetActionListener {

    private static final int REQUEST_POST_NOTIFICATIONS = 101;

    // Constants for input
    private final String timeVerificationPattern = "[0-9]{1,2} ?: ?[0-9]{1,2}";
    private final String setsVerificationPattern = "[0-9]+";


    // Default values for the timers
    private final int startTimeDefault = 0;
    private final int workoutTimeDefault = 60;
    private final int restTimeDefault = 30;
    private final int setsDefault = 6;
    private final int blockPeriodizationTimeDefault = 90;
    private final int blockPeriodizationSetsDefault = 1;

    // General
    private SharedPreferences settings = null;
    private PrefManager prefManager = null;
    private Intent intent = null;
    private PFASQLiteHelper database = null;

    // Block periodization values and Button
    private final long blockPeriodizationTimeMax = 300; // 5:00 min
    private boolean isBlockPeriodization = false;
    private long blockPeriodizationTime = 0;
    private int blockPeriodizationSets = 0;

    // Timer values
    private long startTime = 0; // Starttimer default 0 sec (jump right into workout)
    private long workoutTime = 0;
    private long restTime = 0;
    private int sets = 0;

    // GUI text & Quickstart collapsible views
    private EditText startInIntervalText = null;
    private EditText workoutIntervalText = null;
    private EditText restIntervalText = null;
    private EditText setsText = null;
    private View quickstartBodyContainer = null;
    private ImageView quickstartCollapseIcon = null;
    private boolean isQuickstartExpanded = true;

    // Saved Presets RecyclerView
    private RecyclerView savedWorkoutsRecyclerView = null;
    private SavedWorkoutsAdapter savedWorkoutsAdapter = null;
    private TextView presetsEmptyView = null;
    private ImageButton editPresetsButton = null;
    private List<SavedWorkout> savedWorkouts = new ArrayList<>();

    //Timer service variables
    private TimerService timerService = null;
    private boolean serviceBound = false;
    private SavedWorkout pendingWorkoutToLaunch = null;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        //Init preferences
        PreferenceManager.setDefaultValues(this, R.xml.pref_notification, true);
        PreferenceManager.setDefaultValues(this, R.xml.pref_personalization, true);
        PreferenceManager.setDefaultValues(this, R.xml.pref_statistics, true);
        PreferenceManager.setDefaultValues(this, R.xml.pref_workout, true);

        this.settings = PreferenceManager.getDefaultSharedPreferences(this);
        this.database = new PFASQLiteHelper(this);

        //Set default values for the timer configurations
        setDefaultTimerValues();

        //Set the GUI text
        this.startInIntervalText = (EditText) this.findViewById(R.id.main_start_in_time);
        this.workoutIntervalText = (EditText) this.findViewById(R.id.main_workout_interval_time);
        this.restIntervalText = (EditText) this.findViewById(R.id.main_rest_interval_time);
        this.setsText = (EditText) this.findViewById(R.id.main_sets_amount);
        if (this.startInIntervalText != null) {
            this.startInIntervalText.setText(formatTime(startTime));
        }
        this.workoutIntervalText.setText(formatTime(workoutTime));
        this.restIntervalText.setText(formatTime(restTime));
        this.setsText.setText(Integer.toString(sets));

        setupQuickstartControls();
        setupSavedWorkoutsSection();

        //Start timer service
        overridePendingTransition(0, 0);
        startService(new Intent(this, TimerService.class));

        //Schedule the next motivation notification (necessary if permission was not granted)
        if(NotificationHelper.isMotivationAlertEnabled(this)){
            NotificationHelper.setMotivationAlert(this);
        }

        //Set the change listener for the switch button to turn block periodization on and off
        requestNotificationPermissionIfNeeded();

        //Suggest the user to enter his body data
        prefManager = new PrefManager(this);
        if(prefManager.isFirstTimeLaunch()){
            prefManager.setFirstTimeLaunch(false);
            showPersonalizationAlert();
        }
    }


    @Override
    protected void onPostCreate(Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);
        Toolbar toolbar = (Toolbar) findViewById(R.id.toolbar);
        if (toolbar != null) {
            toolbar.setBackgroundColor(ContextCompat.getColor(this, R.color.slate_header));
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(ContextCompat.getColor(this, R.color.slate_header_dark));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshSavedWorkouts();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_block_periodization) {
            buildBlockAlert().show();
            return true;
        } else if (id == R.id.action_floating_popup) {
            openOverlayPermissionSettingsOrConfirm();
            return true;
        } else if (id == R.id.action_open_statistics) {
            startActivity(new Intent(this, StatisticsActivity.class));
            return true;
        } else if (id == R.id.action_open_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                        this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS},
                        REQUEST_POST_NOTIFICATIONS
                );
            }
        }
    }

    /**
     * This method connects the Activity to the menu item
     * @return ID of the menu item it belongs to
     */
    @Override
    protected int getNavigationDrawerID() {
        return R.id.nav_main;
    }


    /**
     * Click functions for timer values, block periodization AlertDialog and workout start button
     */
    public void onClick(View view) {
        switch(view.getId()) {
            case R.id.save_quickstart_preset:
                if (readAndValidateQuickstartInputs()) {
                    saveQuickstartPreferences();
                    showPresetDialog(null, true);
                }
                break;
            case R.id.btn_add_preset:
                showPresetDialog(null, false);
                break;
            case R.id.btn_edit_presets:
                if (savedWorkoutsAdapter != null) {
                    boolean nextMode = !savedWorkoutsAdapter.isEditMode();
                    savedWorkoutsAdapter.setEditMode(nextMode);
                    if (editPresetsButton != null) {
                        int tint = ContextCompat.getColor(
                                this,
                                nextMode ? R.color.colorAccent : R.color.preset_action_slate
                        );
                        editPresetsButton.setColorFilter(tint, PorterDuff.Mode.SRC_IN);
                    }
                }
                break;
            case R.id.start_workout:
                // Start the workout if there were no problems
                if (readAndValidateQuickstartInputs()) {
                    saveQuickstartPreferences();
                    SavedWorkout quickWorkout = new SavedWorkout(
                            0,
                            getString(R.string.quickstart_title),
                            startTime,
                            workoutTime,
                            restTime,
                            sets,
                            isBlockPeriodization,
                            blockPeriodizationTime,
                            blockPeriodizationSets,
                            0
                    );
                    maybePromptOverlayThenLaunch(quickWorkout);
                }
                break;
            default:
        }
    }

    /**
     * Defines callbacks for service binding, passed to bindService()
     **/
    private ServiceConnection serviceConnection = new ServiceConnection() {

        @Override
        public void onServiceConnected(ComponentName className, IBinder service) {
            TimerService.LocalBinder binder = (TimerService.LocalBinder) service;
            timerService = binder.getService();
            serviceBound = true;
            if (pendingWorkoutToLaunch != null) {
                SavedWorkout toStart = pendingWorkoutToLaunch;
                pendingWorkoutToLaunch = null;
                launchWorkout(toStart);
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName arg0) {
            serviceBound = false;
            timerService = null;
        }
    };



   /**
    * Build an AlertDialog for the block periodization configurations
    */
    private AlertDialog buildBlockAlert(){
        LayoutInflater inflater = getLayoutInflater();
        View dialogLayout = inflater.inflate(R.layout.block_periodization, null);

        Button timeButtonPlus = (Button)dialogLayout.findViewById(R.id.main_block_periodization_time_plus);
        Button timeButtonMinus = (Button)dialogLayout.findViewById(R.id.main_block_periodization_time_minus);
        Button setButtonPlus = (Button)dialogLayout.findViewById(R.id.main_block_periodization_sets_plus);
        Button setButtonMinus = (Button)dialogLayout.findViewById(R.id.main_block_periodization_sets_minus);

        final TextView setsText = (TextView)dialogLayout.findViewById(R.id.main_block_periodization_sets_amount);
        final TextView timeText = (TextView)dialogLayout.findViewById(R.id.main_block_periodization_time);
        blockPeriodizationSets = (blockPeriodizationSets >= sets) ? sets-1 : blockPeriodizationSets;
        blockPeriodizationSets = (blockPeriodizationSets <= 0) ? 1 : blockPeriodizationSets;

        setsText.setText(Integer.toString(blockPeriodizationSets));
        timeText.setText(formatTime(blockPeriodizationTime));

        setButtonPlus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                SharedPreferences.Editor editor = settings.edit();

                if(blockPeriodizationSets < sets-1){ blockPeriodizationSets += 1; }
                setsText.setText(Integer.toString(blockPeriodizationSets));
                editor.putInt(getString(R.string.pref_timer_periodization_set), blockPeriodizationSets);
                editor.commit();
            }
        });

        setButtonMinus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                SharedPreferences.Editor editor = settings.edit();

                if(blockPeriodizationSets > 1){ blockPeriodizationSets -= 1; }
                setsText.setText(Integer.toString(blockPeriodizationSets));
                editor.putInt(getString(R.string.pref_timer_periodization_set), blockPeriodizationSets);
                editor.commit();
            }
        });


        timeButtonPlus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                SharedPreferences.Editor editor = settings.edit();

                if(blockPeriodizationTime < blockPeriodizationTimeMax){ blockPeriodizationTime += 10; }
                timeText.setText(formatTime(blockPeriodizationTime));
                editor.putInt(getString(R.string.pref_timer_periodization_time), (int) blockPeriodizationTime);
                editor.commit();

            }
        });

        timeButtonMinus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                SharedPreferences.Editor editor = settings.edit();

                if(blockPeriodizationTime > 10){ blockPeriodizationTime -= 10; }
                timeText.setText(formatTime(blockPeriodizationTime));
                editor.putInt(getString(R.string.pref_timer_periodization_time), (int) blockPeriodizationTime);
                editor.commit();
            }
        });


        AlertDialog.Builder alertBuilder = new AlertDialog.Builder(this);
        alertBuilder.setView(dialogLayout);

        String toggleLabel = isBlockPeriodization ? "Disable Block Break" : "Enable Block Break";
        alertBuilder.setTitle(getResources().getString(R.string.main_block_periodization_headline))
                .setNeutralButton(toggleLabel, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        isBlockPeriodization = !isBlockPeriodization;
                        settings.edit().putBoolean(getString(R.string.pref_timer_periodization_enabled), isBlockPeriodization).apply();
                    }
                })
                .setPositiveButton(
                    "Ok",
                    new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface dialog, int id) {
                            dialog.cancel();
                        }
                });

        return alertBuilder.create();
    }

    private void showPersonalizationAlert(){
        AlertDialog.Builder alertBuilder = new AlertDialog.Builder(this);

        alertBuilder.setTitle(R.string.alert_personalization_title);
        alertBuilder.setMessage(R.string.alert_personalization_message);

        alertBuilder.setNegativeButton(getString(R.string.alert_confirm_dialog_negative), new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dialog, int id) {
                dialog.dismiss();
            }
        });


        alertBuilder.setPositiveButton(getString(R.string.alert_confirm_dialog_positive), new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dialog, int id) {
                Intent i = new Intent( MainActivity.this, SettingsActivity.class );
                i.putExtra( PreferenceActivity.EXTRA_SHOW_FRAGMENT, SettingsActivity.PersonalizationPreferenceFragment.class.getName() );
                i.putExtra( PreferenceActivity.EXTRA_NO_HEADERS, true );
                startActivity(i);
            }
        });

        alertBuilder.create().show();
    }


    /**
     * Initializes the timer values for the GUI. Previously chosen setup is retrieved if one exists.
     */
    private void setDefaultTimerValues(){
        if(settings != null ) {
            this.startTime = settings.getInt(this.getString(R.string.pref_timer_start), startTimeDefault);
            this.workoutTime = settings.getInt(this.getString(R.string.pref_timer_workout), workoutTimeDefault);
            this.restTime = settings.getInt(this.getString(R.string.pref_timer_rest), restTimeDefault);
            this.sets = settings.getInt(this.getString(R.string.pref_timer_set), setsDefault);
            this.isBlockPeriodization = settings.getBoolean(this.getString(R.string.pref_timer_periodization_enabled), false);
            this.blockPeriodizationTime = settings.getInt(this.getString(R.string.pref_timer_periodization_time), blockPeriodizationTimeDefault);
            this.blockPeriodizationSets = settings.getInt(this.getString(R.string.pref_timer_periodization_set), blockPeriodizationSetsDefault);
            this.isQuickstartExpanded = settings.getBoolean(this.getString(R.string.pref_quickstart_expanded), true);
        }
        else {
            this.startTime = startTimeDefault;
            this.workoutTime = workoutTimeDefault;
            this.restTime = restTimeDefault;
            this.sets = setsDefault;
            this.isBlockPeriodization = false;
            this.blockPeriodizationTime = blockPeriodizationTimeDefault;
            this.blockPeriodizationSets = blockPeriodizationSetsDefault;
            this.isQuickstartExpanded = true;
        }
    }


    @Override
    protected void onStart() {
        super.onStart();
        // Bind to LocalService
        Intent intent = new Intent(this, TimerService.class);
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE);
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Unbind from the service
        if (serviceBound) {
            unbindService(serviceConnection);
            serviceBound = false;
            timerService = null;
        }
    }

    @Override
    public void onDestroy() {
        if (!TimerService.isAnyWorkoutActive() && isFinishing()) {
            if (timerService != null) {
                timerService.setIsAppInBackground(false);
            }
            stopService(new Intent(this, TimerService.class));
        }
        super.onDestroy();
    }


    /**
     * Helper methods and preference checks
     */
    public boolean isStartTimerEnabled(Context context) {
        if (this.settings != null) {
            return settings.getBoolean(context.getString(R.string.pref_start_timer_switch_enabled), true);
        }
        return false;
    }

    private String formatTime(long seconds){
        return TimeFormatUtil.formatSpaced(seconds);
    }

    /**
     * A method to parse time entered by the user
     *
     * @param stringTime the time string entered by the user
     * @return an int representing the time in seconds
     * @throws NumberFormatException for: null string, empty string, too many sections, minute or
     * second ranges out of bounds
     */
    private int parseTime(String stringTime) throws NumberFormatException {
        return TimeFormatUtil.parseTime(stringTime);
    }

    private void setupQuickstartControls() {
        quickstartBodyContainer = findViewById(R.id.quickstart_body_container);
        quickstartCollapseIcon = (ImageView) findViewById(R.id.quickstart_collapse_icon);
        View headerRow = findViewById(R.id.quickstart_header_row);
        applyQuickstartExpandedState();

        if (headerRow != null) {
            headerRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    isQuickstartExpanded = !isQuickstartExpanded;
                    settings.edit().putBoolean(getString(R.string.pref_quickstart_expanded), isQuickstartExpanded).apply();
                    applyQuickstartExpandedState();
                }
            });
        }

        bindStepperButton(findViewById(R.id.quickstart_sets_minus), setsText, -1, true);
        bindStepperButton(findViewById(R.id.quickstart_sets_plus), setsText, 1, true);
        bindTimeStepperButton(findViewById(R.id.quickstart_work_minus), workoutIntervalText, -1, 1, true);
        bindTimeStepperButton(findViewById(R.id.quickstart_work_plus), workoutIntervalText, 1, 1, true);
        bindTimeStepperButton(findViewById(R.id.quickstart_rest_minus), restIntervalText, -1, 0, true);
        bindTimeStepperButton(findViewById(R.id.quickstart_rest_plus), restIntervalText, 1, 0, true);
        bindTimeStepperButton(findViewById(R.id.quickstart_start_in_minus), startInIntervalText, -1, 0, true);
        bindTimeStepperButton(findViewById(R.id.quickstart_start_in_plus), startInIntervalText, 1, 0, true);
    }

    private void applyQuickstartExpandedState() {
        if (quickstartBodyContainer != null) {
            quickstartBodyContainer.setVisibility(isQuickstartExpanded ? View.VISIBLE : View.GONE);
        }
        if (quickstartCollapseIcon != null) {
            quickstartCollapseIcon.setImageResource(
                    isQuickstartExpanded ? R.drawable.ic_chevron_up_24dp : R.drawable.ic_chevron_down_24dp
            );
        }
    }

    private void bindStepperButton(View btn, final EditText targetField, final int delta, final boolean persistToPrefs) {
        if (btn == null || targetField == null) {
            return;
        }
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int current = sets;
                try {
                    current = Integer.parseInt(targetField.getText().toString().trim());
                } catch (Exception ignored) {
                }
                int updated = Math.max(1, Math.min(999, current + delta));
                targetField.setError(null);
                targetField.setText(Integer.toString(updated));
                if (persistToPrefs) {
                    sets = updated;
                    settings.edit().putInt(getString(R.string.pref_timer_set), sets).apply();
                }
            }
        });
    }

    private void bindTimeStepperButton(View btn, final EditText targetField, final int deltaSeconds,
                                       final int minSeconds, final boolean persistToPrefs) {
        if (btn == null || targetField == null) {
            return;
        }
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                adjustTimeField(targetField, deltaSeconds, minSeconds, persistToPrefs);
            }
        });
        btn.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                adjustTimeField(targetField, deltaSeconds * 5, minSeconds, persistToPrefs);
                return true;
            }
        });
    }

    private void adjustTimeField(EditText targetField, int deltaSeconds, int minSeconds, boolean persistToPrefs) {
        long current = 30;
        try {
            current = parseTime(targetField.getText().toString());
        } catch (Exception ignored) {
        }
        long updated = Math.max(minSeconds, Math.min(3600, current + deltaSeconds));
        targetField.setError(null);
        targetField.setText(formatTime(updated));
        if (persistToPrefs) {
            if (targetField == workoutIntervalText) {
                workoutTime = updated;
                settings.edit().putInt(getString(R.string.pref_timer_workout), (int) workoutTime).apply();
            } else if (targetField == restIntervalText) {
                restTime = updated;
                settings.edit().putInt(getString(R.string.pref_timer_rest), (int) restTime).apply();
            } else if (targetField == startInIntervalText) {
                startTime = updated;
                settings.edit().putInt(getString(R.string.pref_timer_start), (int) startTime).apply();
            }
        }
    }

    private void setupSavedWorkoutsSection() {
        presetsEmptyView = (TextView) findViewById(R.id.presets_empty_view);
        editPresetsButton = (ImageButton) findViewById(R.id.btn_edit_presets);
        savedWorkoutsRecyclerView = (RecyclerView) findViewById(R.id.saved_workouts_recycler_view);
        if (savedWorkoutsRecyclerView != null) {
            savedWorkoutsRecyclerView.setLayoutManager(new LinearLayoutManager(this));
            savedWorkoutsAdapter = new SavedWorkoutsAdapter(savedWorkouts, this);
            savedWorkoutsRecyclerView.setAdapter(savedWorkoutsAdapter);
        }
        refreshSavedWorkouts();
    }

    private void refreshSavedWorkouts() {
        if (database == null) {
            return;
        }
        savedWorkouts = database.getAllSavedWorkouts();
        if (savedWorkoutsAdapter != null) {
            savedWorkoutsAdapter.setItems(savedWorkouts);
        }
        if (presetsEmptyView != null) {
            presetsEmptyView.setVisibility(savedWorkouts.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private boolean readAndValidateQuickstartInputs() {
        boolean parseFail = false;

        EditText workoutText = (EditText) findViewById(R.id.main_workout_interval_time);
        try {
            int parsedWork = parseTime(workoutText.getText().toString());
            if (parsedWork <= 0) {
                workoutText.setError("Workout time must be at least 00:01");
                parseFail = true;
            } else {
                this.workoutTime = parsedWork;
                workoutText.setText(formatTime(this.workoutTime));
            }
        } catch (Exception e) {
            workoutText.setError("Enter a time in the format mm:ss");
            parseFail = true;
        }

        EditText restText = (EditText) findViewById(R.id.main_rest_interval_time);
        try {
            this.restTime = parseTime(restText.getText().toString());
            restText.setText(formatTime(this.restTime));
        } catch (Exception e) {
            restText.setError("Enter a time in the format mm:ss");
            parseFail = true;
        }

        EditText startInText = (EditText) findViewById(R.id.main_start_in_time);
        if (startInText != null) {
            try {
                this.startTime = parseTime(startInText.getText().toString());
                startInText.setText(formatTime(this.startTime));
            } catch (Exception e) {
                startInText.setError("Enter a time in the format mm:ss");
                parseFail = true;
            }
        }

        EditText setsField = (EditText) findViewById(R.id.main_sets_amount);
        String setsValue = setsField.getText().toString().trim();
        if (!setsValue.matches(setsVerificationPattern)) {
            setsField.setError("Enter a positive integer");
            parseFail = true;
        } else {
            try {
                int parsedSets = Integer.parseInt(setsValue);
                if (parsedSets <= 0) {
                    setsField.setError("Sets must be at least 1");
                    parseFail = true;
                } else {
                    this.sets = parsedSets;
                }
            } catch (Exception e) {
                setsField.setError("Enter a positive integer");
                parseFail = true;
            }
        }
        return !parseFail;
    }

    private void saveQuickstartPreferences() {
        if (this.settings != null) {
            SharedPreferences.Editor editor = this.settings.edit();
            editor.putInt(getString(R.string.pref_timer_start), (int) this.startTime);
            editor.putInt(getString(R.string.pref_timer_workout), (int) this.workoutTime);
            editor.putInt(getString(R.string.pref_timer_rest), (int) this.restTime);
            editor.putInt(getString(R.string.pref_timer_set), this.sets);
            editor.putBoolean(getString(R.string.pref_timer_periodization_enabled), this.isBlockPeriodization);
            editor.putInt(getString(R.string.pref_timer_periodization_time), (int) this.blockPeriodizationTime);
            editor.putInt(getString(R.string.pref_timer_periodization_set), this.blockPeriodizationSets);
            editor.apply();
        }
    }

    private void openOverlayPermissionSettingsOrConfirm() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !PhasePopupOverlayManager.canDrawOverlays(this)) {
            Intent overlayIntent = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())
            );
            startActivity(overlayIntent);
        } else {
            Toast.makeText(this, R.string.overlay_permission_already_enabled, Toast.LENGTH_SHORT).show();
        }
    }

    private void maybePromptOverlayThenLaunch(final SavedWorkout workout) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && !PhasePopupOverlayManager.canDrawOverlays(this)
                && !settings.getBoolean(getString(R.string.pref_overlay_permission_prompted), false)) {
            settings.edit().putBoolean(getString(R.string.pref_overlay_permission_prompted), true).apply();
            new AlertDialog.Builder(this)
                    .setTitle(R.string.overlay_permission_title)
                    .setMessage(R.string.overlay_permission_message)
                    .setPositiveButton(R.string.overlay_permission_enable, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            openOverlayPermissionSettingsOrConfirm();
                        }
                    })
                    .setNegativeButton(R.string.overlay_permission_skip, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            launchWorkout(workout);
                        }
                    })
                    .show();
            return;
        }
        launchWorkout(workout);
    }

    private void launchWorkout(SavedWorkout workout) {
        Intent serviceIntent = new Intent(this, TimerService.class);
        if (timerService == null) {
            pendingWorkoutToLaunch = workout;
            startService(serviceIntent);
            bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE);
            return;
        }

        // Always ensure TimerService is in the started foreground-ready state before starting a workout
        ContextCompat.startForegroundService(this, serviceIntent);

        long initialCountdown = Math.max(0, workout.getStartTime());
        timerService.startWorkout(
                workout.getName(),
                workout.getWorkoutTime(),
                workout.getRestTime(),
                initialCountdown,
                workout.getSets(),
                workout.isBlockPeriodization(),
                workout.getBlockPeriodizationTime(),
                workout.getBlockPeriodizationSets()
        );
        intent = new Intent(this, WorkoutActivity.class);
        intent.putExtra("has_start_timer", initialCountdown > 0);
        intent.putExtra("workout_session_id", timerService.getWorkoutSessionId());
        this.startActivity(intent);
    }

    private void showPresetDialog(final SavedWorkout existingPreset, final boolean fromQuickstart) {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_edit_preset, null);
        final EditText nameInput = (EditText) dialogView.findViewById(R.id.dialog_preset_name);
        final EditText setsInput = (EditText) dialogView.findViewById(R.id.dialog_preset_sets);
        final EditText workInput = (EditText) dialogView.findViewById(R.id.dialog_preset_work);
        final EditText restInput = (EditText) dialogView.findViewById(R.id.dialog_preset_rest);
        final EditText startInInput = (EditText) dialogView.findViewById(R.id.dialog_preset_start_in);

        long initialStartIn = existingPreset != null ? existingPreset.getStartTime()
                : (fromQuickstart ? startTime : 0);
        long initialWork = existingPreset != null ? existingPreset.getWorkoutTime()
                : (fromQuickstart ? workoutTime : 35);
        long initialRest = existingPreset != null ? existingPreset.getRestTime()
                : (fromQuickstart ? restTime : 25);
        int initialSets = existingPreset != null ? existingPreset.getSets()
                : (fromQuickstart ? sets : 11);

        if (existingPreset != null) {
            nameInput.setText(existingPreset.getName());
            nameInput.setSelection(existingPreset.getName().length());
        }
        setsInput.setText(Integer.toString(initialSets));
        workInput.setText(formatTime(initialWork));
        restInput.setText(formatTime(initialRest));
        startInInput.setText(formatTime(initialStartIn));

        bindStepperButton(dialogView.findViewById(R.id.dialog_sets_minus), setsInput, -1, false);
        bindStepperButton(dialogView.findViewById(R.id.dialog_sets_plus), setsInput, 1, false);
        bindTimeStepperButton(dialogView.findViewById(R.id.dialog_work_minus), workInput, -1, 1, false);
        bindTimeStepperButton(dialogView.findViewById(R.id.dialog_work_plus), workInput, 1, 1, false);
        bindTimeStepperButton(dialogView.findViewById(R.id.dialog_rest_minus), restInput, -1, 0, false);
        bindTimeStepperButton(dialogView.findViewById(R.id.dialog_rest_plus), restInput, 1, 0, false);
        bindTimeStepperButton(dialogView.findViewById(R.id.dialog_start_in_minus), startInInput, -1, 0, false);
        bindTimeStepperButton(dialogView.findViewById(R.id.dialog_start_in_plus), startInInput, 1, 0, false);

        int titleRes = existingPreset != null
                ? R.string.dialog_edit_preset_title
                : (fromQuickstart ? R.string.dialog_save_preset_title : R.string.dialog_add_preset_title);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(titleRes)
                .setView(dialogView)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.show();

        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                savePresetFromDialog(dialog, existingPreset, fromQuickstart, nameInput, setsInput, workInput, restInput, startInInput);
            }
        });
    }

    private void savePresetFromDialog(AlertDialog dialog, SavedWorkout existingPreset, boolean fromQuickstart,
                                      EditText nameInput, EditText setsInput, EditText workInput, EditText restInput,
                                      EditText startInInput) {
        String name = nameInput.getText().toString().trim();
        if (name.isEmpty()) {
            nameInput.setError(getString(R.string.preset_name_required));
            return;
        }

        int parsedSets;
        try {
            parsedSets = Integer.parseInt(setsInput.getText().toString().trim());
            if (parsedSets <= 0) {
                setsInput.setError("Sets must be at least 1");
                return;
            }
        } catch (Exception e) {
            setsInput.setError("Enter a positive integer");
            return;
        }

        int parsedWork;
        try {
            parsedWork = parseTime(workInput.getText().toString());
            if (parsedWork <= 0) {
                workInput.setError("Workout time must be at least 00:01");
                return;
            }
        } catch (Exception e) {
            workInput.setError("Enter a time in the format mm:ss");
            return;
        }

        int parsedRest;
        try {
            parsedRest = parseTime(restInput.getText().toString());
        } catch (Exception e) {
            restInput.setError("Enter a time in the format mm:ss");
            return;
        }

        int parsedStartIn;
        try {
            parsedStartIn = parseTime(startInInput.getText().toString());
        } catch (Exception e) {
            startInInput.setError("Enter a time in the format mm:ss");
            return;
        }

        if (existingPreset == null) {
            SavedWorkout created = new SavedWorkout(
                    0,
                    name,
                    parsedStartIn,
                    parsedWork,
                    parsedRest,
                    parsedSets,
                    fromQuickstart && isBlockPeriodization,
                    blockPeriodizationTime,
                    blockPeriodizationSets,
                    0
            );
            database.addSavedWorkout(created);
        } else {
            existingPreset.setName(name);
            existingPreset.setStartTime(parsedStartIn);
            existingPreset.setSets(parsedSets);
            existingPreset.setWorkoutTime(parsedWork);
            existingPreset.setRestTime(parsedRest);
            database.updateSavedWorkout(existingPreset);
        }

        refreshSavedWorkouts();
        Toast.makeText(this, R.string.preset_saved_toast, Toast.LENGTH_SHORT).show();
        dialog.dismiss();
    }

    private void applyPresetToQuickstartFields(SavedWorkout preset) {
        this.startTime = preset.getStartTime();
        this.workoutTime = preset.getWorkoutTime();
        this.restTime = preset.getRestTime();
        this.sets = preset.getSets();
        this.isBlockPeriodization = preset.isBlockPeriodization();
        this.blockPeriodizationTime = preset.getBlockPeriodizationTime();
        this.blockPeriodizationSets = preset.getBlockPeriodizationSets();

        if (startInIntervalText != null) {
            startInIntervalText.setError(null);
            startInIntervalText.setText(formatTime(this.startTime));
        }
        if (workoutIntervalText != null) {
            workoutIntervalText.setError(null);
            workoutIntervalText.setText(formatTime(this.workoutTime));
        }
        if (restIntervalText != null) {
            restIntervalText.setError(null);
            restIntervalText.setText(formatTime(this.restTime));
        }
        if (setsText != null) {
            setsText.setError(null);
            setsText.setText(Integer.toString(this.sets));
        }
        saveQuickstartPreferences();
    }

    @Override
    public void onStartPreset(SavedWorkout workout) {
        applyPresetToQuickstartFields(workout);
        maybePromptOverlayThenLaunch(workout);
    }

    @Override
    public void onEditPreset(SavedWorkout workout, int position) {
        showPresetDialog(workout, false);
    }

    @Override
    public void onLoadIntoQuickstart(SavedWorkout workout) {
        applyPresetToQuickstartFields(workout);
        if (!isQuickstartExpanded) {
            isQuickstartExpanded = true;
            settings.edit().putBoolean(getString(R.string.pref_quickstart_expanded), true).apply();
            applyQuickstartExpandedState();
        }
        Toast.makeText(this, R.string.preset_loaded_toast, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onDuplicatePreset(SavedWorkout workout) {
        SavedWorkout copy = new SavedWorkout(
                0,
                workout.getName() + " (Copy)",
                workout.getStartTime(),
                workout.getWorkoutTime(),
                workout.getRestTime(),
                workout.getSets(),
                workout.isBlockPeriodization(),
                workout.getBlockPeriodizationTime(),
                workout.getBlockPeriodizationSets(),
                0
        );
        database.addSavedWorkout(copy);
        refreshSavedWorkouts();
    }

    @Override
    public void onDeletePreset(final SavedWorkout workout, int position) {
        database.deleteSavedWorkout(workout.getId());
        refreshSavedWorkouts();
        View anchor = findViewById(R.id.main_content);
        if (anchor != null) {
            Snackbar.make(anchor, R.string.preset_deleted_toast, Snackbar.LENGTH_LONG)
                    .setAction("UNDO", new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            database.addSavedWorkout(workout);
                            refreshSavedWorkouts();
                        }
                    })
                    .show();
        } else {
            Toast.makeText(this, R.string.preset_deleted_toast, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onSharePreset(SavedWorkout workout) {
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, workout.getName());
        shareIntent.putExtra(Intent.EXTRA_TEXT, workout.toShareSummary());
        startActivity(Intent.createChooser(shareIntent, getString(R.string.menu_share)));
    }

    @Override
    public void onMovePreset(int fromPosition, int toPosition) {
        if (fromPosition < 0 || toPosition < 0
                || fromPosition >= savedWorkouts.size() || toPosition >= savedWorkouts.size()) {
            return;
        }
        Collections.swap(savedWorkouts, fromPosition, toPosition);
        database.updateSavedWorkoutsOrder(savedWorkouts);
        if (savedWorkoutsAdapter != null) {
            savedWorkoutsAdapter.notifyDataSetChanged();
        }
    }
}
