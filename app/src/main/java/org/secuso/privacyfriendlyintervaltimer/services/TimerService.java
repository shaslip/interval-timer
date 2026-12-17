package org.secuso.privacyfriendlyintervaltimer.services;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.media.MediaPlayer;
import android.os.Binder;
import android.os.Build;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.preference.PreferenceManager;
import android.view.View;

import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;

import android.widget.RemoteViews;

import org.secuso.privacyfriendlyintervaltimer.IntervalTimerApp;
import org.secuso.privacyfriendlyintervaltimer.R;
import org.secuso.privacyfriendlyintervaltimer.activities.WorkoutActivity;
import org.secuso.privacyfriendlyintervaltimer.database.PFASQLiteHelper;
import org.secuso.privacyfriendlyintervaltimer.helpers.PhasePopupOverlayManager;
import org.secuso.privacyfriendlyintervaltimer.helpers.TimeFormatUtil;
import org.secuso.privacyfriendlyintervaltimer.models.WorkoutSessionData;

import java.text.SimpleDateFormat;
import java.util.Date;


/**
 * Workout timer as a service.
 * Has two different timers for workout and rest functionality.
 * Can play sounds depending ot the current settings.
 * Can pause, resume, skip and go back to the pervious timer.
 *
 * @author Alexander Karakuz
 * @version 20170809
 * @license GNU/GPLv3 http://www.gnu.org/licenses/gpl-3.0.html
 */
public class TimerService extends Service {

    //General
    private SharedPreferences settings;

    //Broadcast action identifier for the broadcasted service messages
    public static final String COUNTDOWN_BROADCAST = "org.secuso.privacyfriendlytraining.COUNTDOWN";
    public static final String NOTIFICATION_BROADCAST = "org.secuso.privacyfriendlytraining.NOTIFICATION";
    public static final String NOTIFICATION_POPUP_PAUSE_BROADCAST = "org.secuso.privacyfriendlytraining.NOTIFICATION_POPUP_PAUSE";
    public static final String NOTIFICATION_CLOSE_BROADCAST = "org.secuso.privacyfriendlytraining.NOTIFICATION_CLOSE";
    public static final String NOTIFICATION_SWIPED_BROADCAST = "org.secuso.privacyfriendlytraining.NOTIFICATION_SWIPED";

    private static final long COUNTDOWN_TICK_INTERVAL_MS = 25L;
    private static final long MAX_WAKELOCK_HOLD_MS = 4 * 60 * 60 * 1000L; // 4h safety cap

    //Binder given to clients
    private final IBinder mBinder = new LocalBinder();

    //Timer for the workout countdown
    private CountDownTimer workoutTimer = null;
    private CountDownTimer restTimer = null;

    //Sound
    MediaPlayer mediaPlayer = null;

    //Values for workout and rest time and sets to perform
    private long blockPeriodizationTime = 0;
    private int blockPeriodizationSets = 0;
    private long startTime = 0;
    private long workoutTime = 0;
    private long restTime = 0;
    private int sets = 0;

    //Values during the workout
    private long savedTime = 0;
    private int currentSet = 1;
    private long workoutSessionId = 0L;
    private String currentWorkoutName = "";

    //Timer Flags
    private static volatile boolean anyWorkoutActive = false;
    private boolean isBlockPeriodization = false;
    private boolean isStarttimer = false;
    private boolean isWorkout = false;
    private boolean isPaused = false;
    private boolean isCancelAlert = false;
    private boolean isWorkoutActive = false;

    //Broadcast string messages
    private String currentTitle = "";

    //Notification variables
    private static final int NOTIFICATION_ID = 1;
    private static final int POPUP_NOTIFICATION_ID = 2;
    private static final long POPUP_AUTO_DISMISS_MS = 10000L;
    private NotificationCompat.Builder notiBuilder = null;
    private NotificationManager notiManager = null;
    private PowerManager.WakeLock wakeLock = null;
    private boolean isAppInBackground = false;
    private boolean isPopupVisible = false;
    private boolean isForegroundActive = false;
    private PhasePopupOverlayManager overlayManager = null;
    private final Handler popupHandler = new Handler(Looper.getMainLooper());
    private final Runnable autoDismissPopupRunnable = new Runnable() {
        @Override
        public void run() {
            dismissPhasePopup();
        }
    };
    private final Runnable backgroundEntryPopupRunnable = new Runnable() {
        @Override
        public void run() {
            if (isAppInBackground && isWorkoutActive && sets > 0 && !currentTitle.isEmpty()) {
                int time = isDonePhase() ? 0 : (int) Math.ceil(savedTime / 1000.0);
                triggerPhasePopup(time);
            }
        }
    };

    //Database for the statistics
    private PFASQLiteHelper database = null;
    private WorkoutSessionData statistics = null;
    private int timeSpentWorkingOut = 0;
    private int caloriesBurned = 0;
    private int caloriesPerExercise = 0;

    @Override
    public void onCreate() {
        super.onCreate();

        this.restTimer = createRestTimer(this.startTime);
        this.workoutTimer = createWorkoutTimer(this.workoutTime);
        this.settings = PreferenceManager.getDefaultSharedPreferences(this);

        IntervalTimerApp.createNotificationChannels(this);

        IntentFilter notificationFilter = new IntentFilter();
        notificationFilter.addAction(NOTIFICATION_BROADCAST);
        notificationFilter.addAction(NOTIFICATION_POPUP_PAUSE_BROADCAST);
        notificationFilter.addAction(NOTIFICATION_CLOSE_BROADCAST);
        notificationFilter.addAction(NOTIFICATION_SWIPED_BROADCAST);
        ContextCompat.registerReceiver(this, notificationReceiver, notificationFilter, ContextCompat.RECEIVER_EXPORTED);

        notiBuilder = new NotificationCompat.Builder(this, IntervalTimerApp.CHANNEL_ID);
        notiManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "IntervalTimer::WorkoutWakeLock");
            wakeLock.setReferenceCounted(false);
        }
        overlayManager = new PhasePopupOverlayManager(this, new PhasePopupOverlayManager.Callback() {
            @Override
            public void onTogglePauseClicked() {
                if (!isDonePhase() && !isCancelAlert && isWorkoutActive) {
                    if (isPaused) {
                        resumeTimer();
                    } else {
                        pauseTimer();
                    }
                    schedulePopupAutoDismiss();
                    int secondsUntilFinished = (int) Math.ceil(savedTime / 1000.0);
                    updatePhasePopup(secondsUntilFinished, false);
                }
            }

            @Override
            public void onDismissClicked() {
                dismissPhasePopup();
            }

            @Override
            public void onBannerClicked() {
                dismissPhasePopup();
                Intent openIntent = new Intent(TimerService.this, WorkoutActivity.class);
                openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(openIntent);
            }
        });
    }

    private final BroadcastReceiver notificationReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent != null ? intent.getAction() : null;
            if (NOTIFICATION_CLOSE_BROADCAST.equals(action) || NOTIFICATION_SWIPED_BROADCAST.equals(action)) {
                dismissPhasePopup();
                return;
            }
            if (!isDonePhase() && !isCancelAlert && isWorkoutActive) {
                if (isPaused) {
                    resumeTimer();
                } else {
                    pauseTimer();
                }
                if (NOTIFICATION_POPUP_PAUSE_BROADCAST.equals(action) || isPopupVisible) {
                    schedulePopupAutoDismiss();
                    int secondsUntilFinished = (int) Math.ceil(savedTime / 1000.0);
                    updatePhasePopup(secondsUntilFinished, false);
                }
            }
        }
    };

    public class LocalBinder extends Binder {
        public TimerService getService() {
            return TimerService.this;
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return mBinder;
    }


    @Override
    public void onDestroy() {
        cancelTimersInternal();
        popupHandler.removeCallbacksAndMessages(null);
        setWorkoutActiveState(false);
        releaseWakeLock();
        dismissPhasePopup();
        stopOngoingNotificationAndForeground();
        saveStatistics();
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
                mediaPlayer.release();
            } catch (Exception ignored) {
            }
            mediaPlayer = null;
        }
        unregisterReceiver(notificationReceiver);
        super.onDestroy();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_NOT_STICKY;
    }

    private void cancelTimersInternal() {
        if (workoutTimer != null) {
            workoutTimer.cancel();
            workoutTimer = null;
        }
        if (restTimer != null) {
            restTimer.cancel();
            restTimer = null;
        }
    }

    private void acquireWakeLock() {
        if (wakeLock != null && !wakeLock.isHeld()) {
            try {
                wakeLock.acquire(MAX_WAKELOCK_HOLD_MS);
            } catch (Exception ignored) {
            }
        }
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            try {
                wakeLock.release();
            } catch (Exception ignored) {
            }
        }
    }

    private void setWorkoutActiveState(boolean active) {
        this.isWorkoutActive = active;
        anyWorkoutActive = active;
    }

    public static boolean isAnyWorkoutActive() {
        return anyWorkoutActive;
    }

    private boolean isDonePhase() {
        return currentTitle != null && currentTitle.equals(getString(R.string.workout_headline_done));
    }

    private Intent newCountdownBroadcast() {
        Intent broadcast = new Intent(COUNTDOWN_BROADCAST);
        broadcast.setPackage(getPackageName());
        return broadcast;
    }


    /**
     * Creates the workout timer.
     * Broadcasts the current millis on every tick.
     * Broadcasts the seconds left on every second.
     * Starts the rest timer if there are sets left to perform.
     *
     * Maybe Strategy Pattern for the onFinish() if another Timer would be introduce.
     * Tick has to be 10ms for the progress bar to animate fluently.
     *
     * @param duration Duration of the workout timer
     * @return CountDownTimer
     */
    private CountDownTimer createWorkoutTimer(final long duration) {

        return new CountDownTimer(duration, COUNTDOWN_TICK_INTERVAL_MS) {
            int lastBroadcastedSecond = (int) Math.ceil(duration / 1000.0);


            /**
             * Broadcasts the current milis on every tick and the current seconds every second
             *
             * @param millisUntilFinished
             */
            @Override
            public void onTick(long millisUntilFinished) {
                int secondsUntilFinished = (int) Math.ceil(millisUntilFinished / 1000.0);
                savedTime = millisUntilFinished;

                boolean secondChanged = lastBroadcastedSecond > secondsUntilFinished;
                if (secondChanged) // send and play sound only every minute
                {
                    lastBroadcastedSecond = secondsUntilFinished;

                    playSound(secondsUntilFinished, true);
                    updateNotification(secondsUntilFinished);
                    timeSpentWorkingOut += 1;
                }

                if (!isAppInBackground || secondChanged) {
                    Intent broadcast = newCountdownBroadcast()
                            .putExtra("onTickMillis", millisUntilFinished);
                    if (secondChanged) {
                        broadcast.putExtra("timer_title", currentTitle)
                                 .putExtra("countdown_seconds", secondsUntilFinished);
                    }
                    sendBroadcast(broadcast);
                }
            }


            /**
             * Calculates the calories burned during the workout and adds them to global variable.
             * Starts the rest timer if there are sets left to perform. Othterwise boradcasts
             * that the workout tis over and how much calories were burned overall.
             */
            @Override
            public void onFinish() {
                Intent broadcast = newCountdownBroadcast();

                caloriesBurned += caloriesPerExercise;

                if(currentSet < sets) {
                    long nextPhaseMillis;
                    if (isBlockPeriodization && blockPeriodizationSets > 0 && currentSet % blockPeriodizationSets == 0) {
                        currentTitle = getResources().getString(R.string.workout_block_periodization_headline);
                        nextPhaseMillis = blockPeriodizationTime;
                        broadcast.putExtra("timer_title", currentTitle)
                                 .putExtra("countdown_seconds", (int) blockPeriodizationTime/1000)
                                 .putExtra("new_timer", blockPeriodizationTime);

                        restTimer = createRestTimer(blockPeriodizationTime);
                    } else {
                        currentTitle = getResources().getString(R.string.workout_headline_rest);
                        nextPhaseMillis = restTime;
                        broadcast.putExtra("timer_title", currentTitle)
                                  .putExtra("countdown_seconds", (int) restTime/1000)
                                  .putExtra("new_timer", restTime);


                        restTimer = createRestTimer(restTime);
                    }
                    savedTime = nextPhaseMillis;
                    sendBroadcast(broadcast);
                    isWorkout = false;
                    timeSpentWorkingOut += 1;
                    if (nextPhaseMillis > 0) {
                        int nextSeconds = (int) Math.ceil(nextPhaseMillis / 1000.0);
                        updateOngoingNotification(nextSeconds);
                        triggerPhasePopup(nextSeconds);
                    }
                    restTimer.start();
                }
                else {
                    currentTitle = getResources().getString(R.string.workout_headline_done);
                    savedTime = 0;
                    isWorkout = false;
                    setWorkoutActiveState(false);
                    releaseWakeLock();
                    handleWorkoutCompletedNotifications();
                    broadcast = newCountdownBroadcast()
                        .putExtra("timer_title", currentTitle)
                        .putExtra("workout_finished", true);
                    sendBroadcast(broadcast);
                    timeSpentWorkingOut += 1;
                }
            }
        };
    }


    /**
     * Creates the rest timer.
     * Broadcasts the current millis on every tick.
     * Broadcasts the seconds left on every second.
     * Starts the workout timer when finished.
     *
     * @param duration Duration of the rest timer.
     * @return CountDown Timer
     */
    private CountDownTimer createRestTimer(final long duration) {

        return new CountDownTimer(duration, COUNTDOWN_TICK_INTERVAL_MS) {
            int lastBroadcastedSecond = (int) Math.ceil(duration / 1000.0);

            /**
             * Broadcasts the current milis on every tick and the current seconds every second
             *
             * @param millisUntilFinished
             */
            @Override
            public void onTick(long millisUntilFinished) {
                int secondsUntilFinished = (int) Math.ceil(millisUntilFinished / 1000.0);

                savedTime = millisUntilFinished;

                boolean secondChanged = lastBroadcastedSecond > secondsUntilFinished;
                if (secondChanged) // send and play sound only every minute
                {
                    lastBroadcastedSecond = secondsUntilFinished;

                    playSound(secondsUntilFinished, false);
                    updateNotification(secondsUntilFinished);
                    timeSpentWorkingOut += 1;
                }

                if (!isAppInBackground || secondChanged) {
                    Intent broadcast = newCountdownBroadcast()
                            .putExtra("onTickMillis", millisUntilFinished);
                    if (secondChanged) {
                        broadcast.putExtra("timer_title", currentTitle)
                                 .putExtra("countdown_seconds", secondsUntilFinished);
                    }
                    sendBroadcast(broadcast);
                }
            }

            /**
             * Starts the next workout timer and broadcasts it.
             */
            @Override
            public void onFinish() {
                Intent broadcast = newCountdownBroadcast();

                if(isStarttimer){
                    isStarttimer = false;
                }
                else {
                    currentSet += 1;
                }
                currentTitle = getResources().getString(R.string.workout_headline_workout);
                savedTime = workoutTime;

                broadcast.putExtra("timer_title", currentTitle)
                         .putExtra("current_set", currentSet)
                         .putExtra("sets", sets)
                         .putExtra("countdown_seconds", (int) workoutTime/1000)
                         .putExtra("new_timer", workoutTime);

                sendBroadcast(broadcast);
                isWorkout = true;
                int nextSeconds = (int) Math.ceil(workoutTime / 1000.0);
                updateOngoingNotification(nextSeconds);
                triggerPhasePopup(nextSeconds);

                workoutTimer = createWorkoutTimer(workoutTime);
                workoutTimer.start();
                timeSpentWorkingOut += 1;
            }
        };
    }


    /**
     * Initialize all timer and set values and start the workout routine.
     *
     * @param workoutTime Duration of each workout timer
     * @param restTime Duration of each rest timer
     * @param startTime Duration of the start timer
     * @param sets Amount of sets to be performed
     * @param isBlockPeriodization Flag if block periodization feature was enabled
     * @param blockPeriodizationTime Duration of the block periodization rest phase
     * @param blockPeriodizationSets Interval determining after how many sets a block rest occurs
     */
    public void startWorkout(long workoutTime, long restTime, long startTime, int sets,
                             boolean isBlockPeriodization, long blockPeriodizationTime, int blockPeriodizationSets) {
        startWorkout("", workoutTime, restTime, startTime, sets,
                isBlockPeriodization, blockPeriodizationTime, blockPeriodizationSets);
    }

    public void startWorkout(String workoutName, long workoutTime, long restTime, long startTime, int sets,
                             boolean isBlockPeriodization, long blockPeriodizationTime, int blockPeriodizationSets) {
        // Cleanly cancel any previously running or paused workout session before starting a new one
        cancelTimersInternal();
        popupHandler.removeCallbacks(autoDismissPopupRunnable);
        popupHandler.removeCallbacks(backgroundEntryPopupRunnable);
        dismissPhasePopup();
        if (this.timeSpentWorkingOut > 0 || this.caloriesBurned > 0) {
            saveStatistics();
        }

        this.workoutSessionId += 1L;
        this.currentWorkoutName = workoutName != null ? workoutName.trim() : "";
        this.blockPeriodizationTime = blockPeriodizationTime*1000;
        this.blockPeriodizationSets = blockPeriodizationSets;
        this.isBlockPeriodization = isBlockPeriodization;
        this.workoutTime = workoutTime * 1000;
        this.startTime = startTime * 1000;
        this.restTime = restTime * 1000;
        this.currentSet = 1;
        this.sets = sets;
        this.timeSpentWorkingOut = 0;
        this.caloriesBurned = 0;
        this.caloriesPerExercise = calculateUserCalories((float) workoutTime);
        this.isPaused = false;
        this.isCancelAlert = false;
        setWorkoutActiveState(true);
        this.isAppInBackground = false;

        acquireWakeLock();

        //Use rest timer as a start timer before the workout begins
        if(startTime != 0){
            this.savedTime = this.startTime;
            this.currentTitle = getResources().getString(R.string.workout_headline_start_timer);
            isWorkout = false;
            isStarttimer = true;

            updateOngoingNotification((int) Math.ceil(this.savedTime / 1000.0));
            this.restTimer = createRestTimer(this.startTime);
            this.restTimer.start();
        } else {
            this.savedTime = this.workoutTime;
            this.currentTitle = getResources().getString(R.string.workout_headline_workout);
            isWorkout = true;
            isStarttimer = false;

            updateOngoingNotification((int) Math.ceil(this.savedTime / 1000.0));
            this.workoutTimer = createWorkoutTimer(this.workoutTime);
            this.workoutTimer.start();
        }
    }


    /**
     * Pause the currently working timer
     */
    public void pauseTimer() {
        cancelTimersInternal();
        releaseWakeLock();
        if (isDonePhase()) {
            setWorkoutActiveState(false);
            isPaused = true;
            dismissPhasePopup();
            stopOngoingNotificationAndForeground();
            return;
        }
        isPaused = true;
        int secondsRemaining = (int) Math.ceil(savedTime / 1000.0);
        updateNotification(secondsRemaining);
        sendBroadcast(newCountdownBroadcast().putExtra("is_paused", true));
    }


    /**
     * Resume the currently working timer
     */
    public void resumeTimer() {
        if (isDonePhase() || !isWorkoutActive) {
            return;
        }
        cancelTimersInternal();
        isPaused = false;
        acquireWakeLock();
        long resumeDuration = Math.max(0L, savedTime);
        if(isWorkout){
            this.workoutTimer = createWorkoutTimer(resumeDuration);
            this.workoutTimer.start();
        }
        else {
            this.restTimer = createRestTimer(resumeDuration);
            this.restTimer.start();
        }

        int secondsUntilFinished = (int) Math.ceil(resumeDuration / 1000.0);
        updateNotification(secondsUntilFinished);
        Intent broadcast = newCountdownBroadcast()
                .putExtra("countdown_seconds", secondsUntilFinished)
                .putExtra("is_paused", false);
        sendBroadcast(broadcast);
    }


    /**
     * Switch to the next timer
     */
    public void nextTimer() {
        //If user is not in the final workout switch to rest phase
        if(isWorkout && currentSet < sets && restTime != 0) {
            cancelTimersInternal();
            isWorkout = false;

            //Check if the next rest phase is normal or a block rest
            boolean useBlockRest = isBlockPeriodization && blockPeriodizationSets > 0 && currentSet % blockPeriodizationSets == 0;
            long time = useBlockRest ? this.blockPeriodizationTime : this.restTime;
            this.currentTitle = useBlockRest ?
                    getResources().getString(R.string.workout_block_periodization_headline) : getResources().getString(R.string.workout_headline_rest);
            this.savedTime = time;

            Intent broadcast = newCountdownBroadcast()
                    .putExtra("timer_title", currentTitle)
                    .putExtra("new_timer", time);

            if(!isPaused){
                restTimer = createRestTimer(time);
                restTimer.start();
            }
            updateNotification((int) Math.ceil(time / 1000.0));
            sendBroadcast(broadcast);
        }

        //If user is in the rest phase or the rest phase is 0 switch to the workout phase
        else if (currentSet < sets){
            cancelTimersInternal();
            isWorkout = true;

            this.currentTitle = getResources().getString(R.string.workout_headline_workout);

            //If rest timer was used as a start timer, ignore the first set increase
            if(isStarttimer){ this.isStarttimer = false; }
            else { this.currentSet += 1; }
            this.savedTime = workoutTime;

            Intent broadcast = newCountdownBroadcast()
                    .putExtra("timer_title", currentTitle)
                    .putExtra("current_set", currentSet)
                    .putExtra("new_timer", workoutTime)
                    .putExtra("sets", sets);

            if(!isPaused){
                workoutTimer = createWorkoutTimer(workoutTime);
                workoutTimer.start();
            }
            updateNotification((int) Math.ceil(workoutTime / 1000.0));
            sendBroadcast(broadcast);
        }
    }


    /**
     * Switch to the previous timer
     */
    public void prevTimer() {

        //If user is not in the first workout phase go back to the rest phase
        if (isWorkout && currentSet >= 2 && restTime != 0) {
            cancelTimersInternal();
            isWorkout = false;
            this.currentSet -= 1;

            boolean useBlockRest = isBlockPeriodization && blockPeriodizationSets > 0 && currentSet % blockPeriodizationSets == 0;
            long time = useBlockRest ? this.blockPeriodizationTime : this.restTime;
            this.currentTitle = useBlockRest ?
                    getResources().getString(R.string.workout_block_periodization_headline) : getResources().getString(R.string.workout_headline_rest);
            this.savedTime = time;

            Intent broadcast = newCountdownBroadcast()
                    .putExtra("timer_title", currentTitle)
                    .putExtra("sets", sets)
                    .putExtra("new_timer", time)
                    .putExtra("current_set", currentSet);

            if(!isPaused){
                restTimer = createRestTimer(time);
                restTimer.start();
            }
            updateNotification((int) Math.ceil(time / 1000.0));
            sendBroadcast(broadcast);
        }

        //If user is in the first workout phase, just reset the timer
        else if(isWorkout && currentSet == 1) {
            this.savedTime = workoutTime;
            Intent broadcast = newCountdownBroadcast()
                .putExtra("new_timer", workoutTime);

            if(!isPaused){
                cancelTimersInternal();
                workoutTimer = createWorkoutTimer(workoutTime);
                workoutTimer.start();
            }
            updateNotification((int) Math.ceil(workoutTime / 1000.0));
            sendBroadcast(broadcast);
        }

        //If user is in the rest phase or rest phase is 0 go back to the previous workout phase
        else if (!isStarttimer) {
            cancelTimersInternal();
            isWorkout = true;
            this.currentTitle = getResources().getString(R.string.workout_headline_workout);
            this.currentSet = (restTime == 0) ? currentSet - 1 : currentSet;
            this.savedTime = workoutTime;

            Intent broadcast = newCountdownBroadcast()
                    .putExtra("timer_title", currentTitle)
                    .putExtra("current_set", currentSet)
                    .putExtra("new_timer", workoutTime)
                    .putExtra("sets", sets);

            if(!isPaused){
                workoutTimer = createWorkoutTimer(workoutTime);
                workoutTimer.start();
            }
            updateNotification((int) Math.ceil(workoutTime / 1000.0));
            sendBroadcast(broadcast);
        }
    }


    /**
     * Plays a sound for the countdown timer.
     * MediaPlayer is checked for a necessary release beforehand.
     *
     * @param seconds Current seconds to check which sound should be played.
     * @param isWorkout Flag determining if current phase is workout or rest
     */
    private void playSound(int seconds, boolean isWorkout){

        int soundId = 0;
        boolean isHalfTime = seconds == (int)workoutTime/2000;

        //Determine which sound should be played
        if(!isSoundsMuted(this)){
            if(seconds <= 10 && isWorkout && isVoiceCountdownWorkoutEnabled(this)){
                soundId = getResources().getIdentifier("num_"+seconds, "raw", getPackageName());
            }
            else if(seconds <= 5 && !isWorkout && isVoiceCountdownRestEnabled(this)){
                soundId = getResources().getIdentifier("num_"+seconds, "raw", getPackageName());
            }
            else if(isVoiceHalfTimeEnabled(this) && isWorkout && isHalfTime){
                soundId = getResources().getIdentifier("half_time", "raw", getPackageName());
            }
            else if(isWorkoutRythmEnabled(this) && isWorkout && seconds != 0){
                soundId = seconds != 1 ? getResources().getIdentifier("beep", "raw", getPackageName()) : getResources().getIdentifier("beep_long", "raw", getPackageName());
            }
        }

        if(soundId != 0){
            if (mediaPlayer != null){
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
                mediaPlayer.release();
                mediaPlayer = null;
            }

            this.mediaPlayer = MediaPlayer.create(this, soundId);
            mediaPlayer.start();
        }
    }


    /**
     * Calculates the calories burned based on the settings and the duration provided.
     * Calculation is based on MET
     * https://www.fitness-gesundheit.uni-wuppertal.de/fileadmin/fitness-gesundheit/pdf-Dokumente/Publikationen/2015/Prof.Stemper_F_G_4-15.pdf
     *
     * @param workoutDurationSeconds Duration of workout to calculate calories burned.
     * @return Amount of calories burned.
     */
    private int calculateUserCalories(float workoutDurationSeconds){
        int age = 0;
        int height = 0;
        int weight = 0;
        int circleTrainingMET = 8;

        if(this.settings != null) {
            age = Integer.parseInt(settings.getString(this.getString(R.string.pref_age), "25"));
            height = Integer.parseInt(settings.getString(this.getString(R.string.pref_height), "170"));
            weight = (int)Double.parseDouble(settings.getString(this.getString(R.string.pref_weight), "70"));
        }

        float caloriesPerExercise = circleTrainingMET * (weight * workoutDurationSeconds/3600);

        return (int) caloriesPerExercise;
    }


    private void schedulePopupAutoDismiss() {
        isPopupVisible = true;
        popupHandler.removeCallbacks(autoDismissPopupRunnable);
        popupHandler.postDelayed(autoDismissPopupRunnable, POPUP_AUTO_DISMISS_MS);
    }

    /**
     * Dismisses ONLY the 10-second floating / heads-up phase-change popup while keeping the
     * ongoing foreground service notification (NOTIFICATION_ID) alive in the swipe-down shade.
     */
    private void dismissPhasePopup() {
        isPopupVisible = false;
        popupHandler.removeCallbacks(autoDismissPopupRunnable);
        if (overlayManager != null) {
            overlayManager.dismiss();
        }
        if (notiManager != null) {
            notiManager.cancel(POPUP_NOTIFICATION_ID);
        }
    }

    private void stopOngoingNotificationAndForeground() {
        stopForegroundCompat();
        if (notiManager != null) {
            notiManager.cancel(NOTIFICATION_ID);
        }
    }

    private void startForegroundCompat(Notification notification) {
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
            isForegroundActive = true;
        } catch (Exception e) {
            if (notiManager != null) {
                notiManager.notify(NOTIFICATION_ID, notification);
            }
        }
    }

    private void stopForegroundCompat() {
        if (isForegroundActive) {
            try {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
            } catch (Exception ignored) {
            }
            isForegroundActive = false;
        }
    }

    private int resolveBannerDrawableRes() {
        if (currentTitle.equals(getString(R.string.workout_headline_workout))) {
            return R.drawable.bg_popup_banner_work;
        } else if (currentTitle.equals(getString(R.string.workout_headline_start_timer))) {
            return R.drawable.bg_popup_banner_prep;
        }
        return R.drawable.bg_popup_banner_rest;
    }

    private int resolveBannerColorRes() {
        if (currentTitle.equals(getString(R.string.workout_headline_workout))) {
            return R.color.workout_active_green;
        } else if (currentTitle.equals(getString(R.string.workout_headline_start_timer))) {
            return R.color.workout_prep_blue;
        }
        return R.color.workout_rest_amber;
    }

    private String formatBannerText(int timeSeconds) {
        return TimeFormatUtil.formatPhaseBannerText(
                currentTitle,
                getString(R.string.workout_headline_done),
                currentSet,
                sets,
                timeSeconds
        );
    }

    private String formatNotificationSubText() {
        boolean paused = isPaused && !isDonePhase();
        return TimeFormatUtil.formatNotificationSubText(
                currentWorkoutName,
                currentTitle,
                paused,
                getString(R.string.workout_notification_pause)
        );
    }

    private void triggerPhasePopup(int timeSeconds) {
        if (isAppInBackground && sets > 0) {
            schedulePopupAutoDismiss();
            updatePhasePopup(timeSeconds, true);
        }
    }

    private void handleWorkoutCompletedNotifications() {
        stopOngoingNotificationAndForeground();
        if (isAppInBackground && sets > 0) {
            if (notiManager != null) {
                Notification doneShadeNotif = buildNotification(0, false, true);
                notiManager.notify(NOTIFICATION_ID, doneShadeNotif);
            }
            triggerPhasePopup(0);
        } else {
            dismissPhasePopup();
        }
    }

    /**
     * Build a notification showing the current progress of the workout.
     * This notification is shown whenever the app goes into the background.
     *
     * @param time The current timer value
     * @return Notification
     */
    public Notification buildNotification(int time) {
        return buildNotification(time, false, true);
    }

    public Notification buildNotification(int time, boolean alertFresh) {
        return buildNotification(time, alertFresh, false);
    }

    public Notification buildNotification(int time, boolean alertFresh, boolean silentChannel) {
        boolean isOngoingShade = silentChannel && isWorkoutActive && !isDonePhase();
        return buildWorkoutNotification(time, alertFresh, silentChannel, isOngoingShade);
    }

    private Notification buildWorkoutNotification(int time, boolean alertFresh, boolean silentChannel, boolean ongoingShade) {
        Intent intent = new Intent(this, WorkoutActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String pauseAction = ongoingShade ? NOTIFICATION_BROADCAST : NOTIFICATION_POPUP_PAUSE_BROADCAST;
        int pauseRequestCode = ongoingShade ? 4 : 7;
        Intent buttonIntent = new Intent(pauseAction).setPackage(getPackageName());
        PendingIntent buttonPendingIntent = PendingIntent.getBroadcast(
                this, pauseRequestCode, buttonIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent closeIntent = new Intent(NOTIFICATION_CLOSE_BROADCAST).setPackage(getPackageName());
        PendingIntent closePendingIntent = PendingIntent.getBroadcast(
                this, 5, closeIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent swipedIntent = new Intent(NOTIFICATION_SWIPED_BROADCAST).setPackage(getPackageName());
        PendingIntent swipedPendingIntent = PendingIntent.getBroadcast(
                this, 6, swipedIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        notiBuilder.setContentIntent(pendingIntent);

        boolean isDone = isDonePhase();
        String bannerText = formatBannerText(time);
        String subText = formatNotificationSubText();

        String message = "";
        message = currentTitle;
        message += " | "+ this.getResources().getString(R.string.workout_notification_time)+ ": " + time;
        message += " | "+ this.getResources().getString(R.string.workout_info)+ ": " + currentSet + "/" + sets;

//        RemoteViews notificationView = new RemoteViews(getPackageName(), R.layout.workout_notification);

        boolean paused = (isPaused && !isDone);
        int buttonID = paused ? R.drawable.ic_notification_play_24dp : R.drawable.ic_notification_pause_24dp;

//        notificationView.setImageViewResource(R.id.notification_button, buttonID);
//        notificationView.setImageViewResource(R.id.notification_icon,R.drawable.ic_notification);
//
//        notificationView.setTextViewText(R.id.notification_title,this.getResources().getString(R.string.app_name));
//        notificationView.setTextViewText(R.id.notification_icon_title,this.getResources().getString(R.string.app_name));
//        notificationView.setTextViewText(R.id.notification_info, message);
//
//        notificationView.setOnClickPendingIntent(R.id.notification_button, buttonPendingIntent);

        int bannerColorRes = resolveBannerColorRes();

        RemoteViews notificationView = new RemoteViews(getPackageName(), R.layout.workout_notification);
        notificationView.setTextViewText(R.id.notification_info, bannerText);
        notificationView.setImageViewResource(R.id.notification_button,
                paused ? R.drawable.ic_play_dark_24dp : R.drawable.ic_pause_dark_24dp);
        notificationView.setViewVisibility(R.id.notification_button, isDone ? View.GONE : View.VISIBLE);
        notificationView.setOnClickPendingIntent(R.id.notification_button, buttonPendingIntent);
        notificationView.setViewVisibility(R.id.notification_close_btn, ongoingShade ? View.GONE : View.VISIBLE);
        notificationView.setOnClickPendingIntent(R.id.notification_close_btn, closePendingIntent);

        String channelId = silentChannel ? IntervalTimerApp.CHANNEL_ID : IntervalTimerApp.POPUP_CHANNEL_ID;
        int priority = silentChannel ? NotificationCompat.PRIORITY_LOW : NotificationCompat.PRIORITY_HIGH;

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, channelId)
                .setColor(ContextCompat.getColor(this, bannerColorRes))
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.app_name))
                .setSubText(subText)
                .setColorized(true)
                .setPriority(priority)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setShowWhen(false)
                .setOnlyAlertOnce(ongoingShade || !alertFresh)
                .setOngoing(ongoingShade)
                .setAutoCancel(!ongoingShade)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setContentText(bannerText)
                //.setCustomContentView(notificationView)
                //.setCustomBigContentView(notificationView)
                .setStyle(new NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(notificationView)
                .setCustomBigContentView(notificationView)
                .setCustomHeadsUpContentView(notificationView)
                .setContentIntent(pendingIntent);

        if (!ongoingShade && !silentChannel) {
            builder.setTimeoutAfter(POPUP_AUTO_DISMISS_MS)
                   .setDeleteIntent(swipedPendingIntent);
        }

        return builder.build();
    }

    /**
     * Update the notification with current title and timer values.
     *
     * @param time The current timer value
     */
    private void updateNotification(int time) {
        updateOngoingNotification(time);
        if (isAppInBackground && isPopupVisible) {
            updatePhasePopup(time, false);
        } else if (!isAppInBackground && isPopupVisible) {
            dismissPhasePopup();
        }
    }

    private void updateOngoingNotification(int time) {
        if (!isWorkoutActive || sets <= 0 || isDonePhase()) {
            return;
        }
        Notification ongoingNotif = buildWorkoutNotification(time, false, true, true);
        if (!isForegroundActive) {
            startForegroundCompat(ongoingNotif);
        } else if (notiManager != null) {
            notiManager.notify(NOTIFICATION_ID, ongoingNotif);
        }
    }

    private void updatePhasePopup(int time, boolean alertFresh) {
        if (!isAppInBackground || !isPopupVisible) {
            return;
        }
        boolean isDone = isDonePhase();
        boolean paused = (isPaused && !isDone);
        if (overlayManager != null && PhasePopupOverlayManager.canDrawOverlays(this)) {
            if (notiManager != null) {
                notiManager.cancel(POPUP_NOTIFICATION_ID);
            }
            overlayManager.showOrUpdate(formatBannerText(time), resolveBannerDrawableRes(), paused);
        } else if (notiManager != null) {
            if (alertFresh) {
                notiManager.cancel(POPUP_NOTIFICATION_ID);
            }
            Notification popupNotif = buildWorkoutNotification(time, alertFresh, false, false);
            notiManager.notify(POPUP_NOTIFICATION_ID, popupNotif);
        }
    }

    /**
     * Check if the app is in the background.
     * If so, start a notification showing the current timer.
     *
     * @param isInBackground Sets global flag to determine whether the app is in the background
     */
    public void setIsAppInBackground(boolean isInBackground){
        setIsAppInBackground(isInBackground, this.workoutSessionId);
    }

    public void setIsAppInBackground(boolean isInBackground, long sessionId) {
        if (sessionId > 0 && sessionId != this.workoutSessionId) {
            return;
        }
        this.isAppInBackground = isInBackground;
        popupHandler.removeCallbacks(backgroundEntryPopupRunnable);
        if (!isInBackground) {
            dismissPhasePopup();
            if (isDonePhase() && notiManager != null) {
                notiManager.cancel(NOTIFICATION_ID);
            }
            return;
        }

        // Keep ongoing foreground shade notification fresh immediately on background entry
        if (isWorkoutActive && sets > 0 && !isDonePhase()) {
            updateOngoingNotification((int) Math.ceil(savedTime / 1000.0));
        }

        //Execute after short delay to prevent short notification popup if workoutActivity is closed
        popupHandler.postDelayed(backgroundEntryPopupRunnable, 700);
    }

    /**
     * Cancel the notification when workout activity is destroyed
     */
    public void workoutClosed(){
        workoutClosed(this.workoutSessionId);
    }

    public void workoutClosed(long sessionId) {
        if (sessionId > 0 && sessionId != this.workoutSessionId) {
            return;
        }
        popupHandler.removeCallbacks(backgroundEntryPopupRunnable);
        this.isAppInBackground = false;
        dismissPhasePopup();
        if (!isWorkoutActive || isDonePhase()) {
            stopOngoingNotificationAndForeground();
        }
    }

    /**
     * Clean timer stop.
     * Stops all timers, cancels the notification, resets the variables and saves
     * statistics
     */
    public void cleanTimerFinish() {
        popupHandler.removeCallbacks(backgroundEntryPopupRunnable);
        this.isAppInBackground = false;
        setWorkoutActiveState(false);
        releaseWakeLock();
        dismissPhasePopup();
        stopOngoingNotificationAndForeground();
        cancelTimersInternal();

        saveStatistics();
        savedTime = 0;
        sets = 0;
        currentSet = 1;
        currentWorkoutName = "";
        isPaused = false;
        isCancelAlert = false;
        isBlockPeriodization = false;
        isStarttimer = false;
        isWorkout = false;
        currentTitle = getString(R.string.workout_headline_done);
    }

    /**
     * Returns todays date as int in the form of yyyyMMdd
     * @return Today as in id
     */
    private int getTodayAsID() {
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyyMMdd");
        String concatDate = dateFormat.format(new Date());

        return Integer.parseInt(concatDate);
    }

    /**
     * Updates the database with calculated global values.
     * Saved values are the workout duration and calories burned.
     */
    private void saveStatistics(){
        database = new PFASQLiteHelper(getBaseContext());
        int id = getTodayAsID();

        statistics = database.getWorkoutData(id);

        if(statistics.getID() == 0){
            database.addWorkoutDataWithID(new WorkoutSessionData(id, 0, 0));
            statistics = database.getWorkoutData(id);
        }

        int totalTimeSpentTraining = statistics.getWORKOUTTIME() + this.timeSpentWorkingOut;
        int totalCaloriesBurnt = isCaloriesEnabled(this) ? statistics.getCALORIES() + this.caloriesBurned : statistics.getCALORIES();

        database.updateWorkoutData(new WorkoutSessionData(id, totalTimeSpentTraining, totalCaloriesBurnt));
        this.timeSpentWorkingOut = 0;
        this.caloriesBurned = 0;
    }


    /**
     * Multiple checks for what was enabled inside the settings
     */
    public boolean isVoiceCountdownWorkoutEnabled(Context context){
        if(this.settings != null){
            return settings.getBoolean(context.getString(R.string.pref_voice_countdown_workout), false);
        }
        return false;
    }

    public boolean isVoiceCountdownRestEnabled(Context context){
        if(this.settings != null){
            return settings.getBoolean(context.getString(R.string.pref_voice_countdown_rest), false);
        }
        return false;
    }

    public boolean isWorkoutRythmEnabled(Context context){
        if(this.settings != null){
            return settings.getBoolean(context.getString(R.string.pref_sound_rythm), false);
        }
        return false;
    }

    public boolean isVoiceHalfTimeEnabled(Context context){
        if(this.settings != null){
            return settings.getBoolean(context.getString(R.string.pref_voice_halftime), false);
        }
        return false;
    }

    public boolean isCaloriesEnabled(Context context) {
        if (this.settings != null) {
            return settings.getBoolean(context.getString(R.string.pref_calories_counter), false);
        }
        return false;
    }

    public boolean isSoundsMuted(Context context) {
        if (this.settings != null) {
            return settings.getBoolean(context.getString(R.string.pref_sounds_muted), true);
        }
        return true;
    }


    /**
    * Getter and Setter
    */
    public long getWorkoutTime(){
        return  this.workoutTime;
    }

    public boolean getIsWorkout(){
        return  this.isWorkout;
    }

    public long getStartTime(){
        return  this.startTime;
    }

    public long getRestTime(){
        return  this.restTime;
    }

    public long getBlockRestTime(){
        return  this.blockPeriodizationTime;
    }

    public int getSets(){
        return this.sets;
    }

    public int getCaloriesBurned(){
        return this.caloriesBurned;
    }

    public int getCurrentSet(){
        return  this.currentSet;
    }

    public String getCurrentTitle() {
        return this.currentTitle;
    }

    public long getSavedTime(){
        return this.savedTime;
    }

    public boolean getIsPaused(){
        return this.isPaused;
    }

    public void setCancelAlert(boolean isCancelAlert){
        this.isCancelAlert = isCancelAlert;
    }

    public void setCurrentTitle(String title){
        this.currentTitle = title;
        if (isDonePhase()) {
            setWorkoutActiveState(false);
            releaseWakeLock();
            dismissPhasePopup();
            stopOngoingNotificationAndForeground();
        }
    }

    public long getWorkoutSessionId() {
        return this.workoutSessionId;
    }

    public boolean isWorkoutActive() {
        return this.isWorkoutActive;
    }

    public String getCurrentWorkoutName() {
        return this.currentWorkoutName;
    }
}