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

package org.secuso.privacyfriendlyintervaltimer.database;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Log;

import org.secuso.privacyfriendlyintervaltimer.models.SavedWorkout;
import org.secuso.privacyfriendlyintervaltimer.models.WorkoutSessionData;

import java.util.ArrayList;
import java.util.List;

/**
 *
 * @author Karola Marky, Alexander Karakuz
 * @version 20161223
 * Structure based on http://www.androidhive.info/2011/11/android-sqlite-database-tutorial/
 * accessed at 16th June 2016
 *
 * This class defines the structure of our database.
 */

public class PFASQLiteHelper extends SQLiteOpenHelper {

    private static final int DATABASE_VERSION = 3;

    /**
     * Use the following pattern for the name of the database
     * PF_[Name of the app]_DB
     */
    public static final String DATABASE_NAME = "PF_TRAINING_DB";

    //Name of the table in the database
    private static final String TABLE_DATA = "WORKOUT_SESSION";
    private static final String TABLE_SAVED_WORKOUT = "SAVED_WORKOUT";

    //Names of columns in the databases in this example we only use one table
    private static final String KEY_ID = "id";
    private static final String KEY_WORKOUT_TIME = "workoutTime";
    private static final String KEY_CALORIES = "calories";
    private static final String KEY_TIMESTAMP = "time";

    // Columns for SAVED_WORKOUT
    private static final String KEY_PRESET_NAME = "name";
    private static final String KEY_START_TIME = "startTime";
    private static final String KEY_REST_TIME = "restTime";
    private static final String KEY_SETS = "sets";
    private static final String KEY_IS_BLOCK_PERIODIZATION = "isBlockPeriodization";
    private static final String KEY_BLOCK_PERIODIZATION_TIME = "blockPeriodizationTime";
    private static final String KEY_BLOCK_PERIODIZATION_SETS = "blockPeriodizationSets";
    private static final String KEY_SORT_ORDER = "sortOrder";

    public PFASQLiteHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    private void createSavedWorkoutTable(SQLiteDatabase sqLiteDatabase) {
        String SAVED_WORKOUT_TABLE = "CREATE TABLE IF NOT EXISTS " + TABLE_SAVED_WORKOUT +
                "(" +
                KEY_ID + " INTEGER PRIMARY KEY AUTOINCREMENT," +
                KEY_PRESET_NAME + " TEXT NOT NULL," +
                KEY_START_TIME + " INTEGER DEFAULT 0," +
                KEY_WORKOUT_TIME + " INTEGER NOT NULL," +
                KEY_REST_TIME + " INTEGER NOT NULL," +
                KEY_SETS + " INTEGER NOT NULL," +
                KEY_IS_BLOCK_PERIODIZATION + " INTEGER DEFAULT 0," +
                KEY_BLOCK_PERIODIZATION_TIME + " INTEGER DEFAULT 90," +
                KEY_BLOCK_PERIODIZATION_SETS + " INTEGER DEFAULT 1," +
                KEY_SORT_ORDER + " INTEGER DEFAULT 0);";
        sqLiteDatabase.execSQL(SAVED_WORKOUT_TABLE);
    }

    @Override
    public void onCreate(SQLiteDatabase sqLiteDatabase) {

        /**
         * Create the table data on the first start
         * */
        String WORKOUT_SESSION_TABLE = "CREATE TABLE " + TABLE_DATA +
                "(" +
                KEY_ID + " INTEGER PRIMARY KEY AUTOINCREMENT," +
                KEY_WORKOUT_TIME + " LONG," +
                KEY_CALORIES + " INTEGER," +
                KEY_TIMESTAMP + " INTEGER);";

        sqLiteDatabase.execSQL(WORKOUT_SESSION_TABLE);
        createSavedWorkoutTable(sqLiteDatabase);
    }

    @Override
    public void onUpgrade(SQLiteDatabase sqLiteDatabase, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            createSavedWorkoutTable(sqLiteDatabase);
        } else if (oldVersion < 3) {
            sqLiteDatabase.execSQL("ALTER TABLE " + TABLE_SAVED_WORKOUT + " ADD COLUMN " + KEY_START_TIME + " INTEGER DEFAULT 0;");
        }
    }


    /**
     * Adds a single sampleData to our Table
     * As no ID is provided and KEY_ID is autoincremented (see line 50)
     * the last available key of the table is taken and incremented by 1
     * @param sampleData data that will be added
     */
    public void addWorkoutData(WorkoutSessionData sampleData) {
        SQLiteDatabase database = this.getWritableDatabase();

        //To adjust this class for your own data, please add your values here.
        ContentValues values = new ContentValues();
        values.put(KEY_WORKOUT_TIME, sampleData.getWORKOUTTIME());
        values.put(KEY_CALORIES, sampleData.getCALORIES());

        database.insert(TABLE_DATA, null, values);
        database.close();
    }

    /**
     * Adds a single sampleData to our Table
     * This method can be used for re-insertion for example an undo-action
     * Therefore, the key of the sampleData will also be written into the database
     * @param sampleData data that will be added
     * Only use this for undo options and re-insertions
     */
    public void addWorkoutDataWithID(WorkoutSessionData sampleData) {
        SQLiteDatabase database = this.getWritableDatabase();

        //To adjust this class for your own data, please add your values here.
        ContentValues values = new ContentValues();
        values.put(KEY_ID, sampleData.getID());
        values.put(KEY_WORKOUT_TIME, sampleData.getWORKOUTTIME());
        values.put(KEY_CALORIES, sampleData.getCALORIES());

        database.insert(TABLE_DATA, null, values);

        //always close the database after insertion
        database.close();
    }


    /**
     * This method gets a single sampleData entry based on its ID
     * @param id of the sampleData that is requested, could be get by the get-method
     * @return the sampleData that is requested.
     */
    public WorkoutSessionData getWorkoutData(int id) {
        SQLiteDatabase database = this.getWritableDatabase();

        Log.d("DATABASE", Integer.toString(id));

        Cursor cursor = database.query(TABLE_DATA, new String[]{KEY_ID,
                        KEY_WORKOUT_TIME, KEY_CALORIES, KEY_TIMESTAMP}, KEY_ID + "=?",
                new String[]{String.valueOf(id)}, null, null, null, null);

        WorkoutSessionData data = new WorkoutSessionData();

        if( cursor != null && cursor.moveToFirst() ){
            data.setID(Integer.parseInt(cursor.getString(0)));
            data.setWORKOUTTIME(Integer.parseInt(cursor.getString(1)));
            data.setCALORIES(Integer.parseInt(cursor.getString(2)));

            Log.d("DATABASE", "Read " + cursor.getString(1) + " from DB");

            cursor.close();
        }

        return data;

    }

    /**
     * This method returns all data from the DB as a list
     * This could be used for instance to fill a recyclerView
     * @return A list of all available sampleData in the Database
     */
    public List<WorkoutSessionData> getAllWorkoutData() {
        List<WorkoutSessionData> sampleDataList = new ArrayList<WorkoutSessionData>();

        String selectQuery = "SELECT  * FROM " + TABLE_DATA;

        SQLiteDatabase database = this.getWritableDatabase();
        Cursor cursor = database.rawQuery(selectQuery, null);

        WorkoutSessionData sampleData = null;

        if (cursor.moveToFirst()) {
            do {
                //To adjust this class for your own data, please add your values here.
                //be careful to use the right get-method to get the data from the cursor
                sampleData = new WorkoutSessionData();
                sampleData.setID(Integer.parseInt(cursor.getString(0)));
                sampleData.setWORKOUTTIME(Integer.parseInt(cursor.getString(1)));
                sampleData.setCALORIES(Integer.parseInt(cursor.getString(2)));

                sampleDataList.add(sampleData);
            } while (cursor.moveToNext());
        }

        return sampleDataList;
    }

    /**
     * Updates a database entry.
     * @param workoutData
     * @return actually makes the update
     */
    public int updateWorkoutData(WorkoutSessionData workoutData) {
        SQLiteDatabase database = this.getWritableDatabase();

        //To adjust this class for your own data, please add your values here.
        ContentValues values = new ContentValues();
        values.put(KEY_WORKOUT_TIME, workoutData.getWORKOUTTIME());
        values.put(KEY_CALORIES, workoutData.getCALORIES());

        return database.update(TABLE_DATA, values, KEY_ID + " = ?",
                new String[] { String.valueOf(workoutData.getID()) });
    }

    /**
     * Deletes sampleData from the DB
     * This method takes the sampleData and extracts its key to build the delete-query
     * @param sampleData that will be deleted
     */
    public void deleteWorkoutData(WorkoutSessionData sampleData) {
        SQLiteDatabase database = this.getWritableDatabase();
        database.delete(TABLE_DATA, KEY_ID + " = ?",
                new String[] { Integer.toString(sampleData.getID()) });
        //always close the DB after deletion of single entries
        database.close();
    }

    /**
     * deletes all sampleData from the table.
     * This could be used in case of a reset of the app.
     */
    public void deleteAllWorkokutData() {
        SQLiteDatabase database = this.getWritableDatabase();
        database.execSQL("delete from "+ TABLE_DATA);
    }

    /**
     * Inserts a new SavedWorkout preset and returns the assigned row ID.
     */
    public long addSavedWorkout(SavedWorkout workout) {
        SQLiteDatabase database = this.getWritableDatabase();
        int nextSortOrder = workout.getSortOrder();
        if (nextSortOrder <= 0) {
            Cursor countCursor = database.rawQuery("SELECT COALESCE(MAX(" + KEY_SORT_ORDER + "), 0) + 1 FROM " + TABLE_SAVED_WORKOUT, null);
            if (countCursor.moveToFirst()) {
                nextSortOrder = countCursor.getInt(0);
            }
            countCursor.close();
        }

        ContentValues values = new ContentValues();
        values.put(KEY_PRESET_NAME, workout.getName());
        values.put(KEY_START_TIME, workout.getStartTime());
        values.put(KEY_WORKOUT_TIME, workout.getWorkoutTime());
        values.put(KEY_REST_TIME, workout.getRestTime());
        values.put(KEY_SETS, workout.getSets());
        values.put(KEY_IS_BLOCK_PERIODIZATION, workout.isBlockPeriodization() ? 1 : 0);
        values.put(KEY_BLOCK_PERIODIZATION_TIME, workout.getBlockPeriodizationTime());
        values.put(KEY_BLOCK_PERIODIZATION_SETS, workout.getBlockPeriodizationSets());
        values.put(KEY_SORT_ORDER, nextSortOrder);

        long id = database.insert(TABLE_SAVED_WORKOUT, null, values);
        workout.setId((int) id);
        workout.setSortOrder(nextSortOrder);
        database.close();
        return id;
    }

    /**
     * Returns all saved workout presets ordered by sortOrder ASC, id ASC.
     */
    public List<SavedWorkout> getAllSavedWorkouts() {
        List<SavedWorkout> workouts = new ArrayList<SavedWorkout>();
        SQLiteDatabase database = this.getReadableDatabase();
        Cursor cursor = database.query(
                TABLE_SAVED_WORKOUT,
                new String[]{
                        KEY_ID,
                        KEY_PRESET_NAME,
                        KEY_START_TIME,
                        KEY_WORKOUT_TIME,
                        KEY_REST_TIME,
                        KEY_SETS,
                        KEY_IS_BLOCK_PERIODIZATION,
                        KEY_BLOCK_PERIODIZATION_TIME,
                        KEY_BLOCK_PERIODIZATION_SETS,
                        KEY_SORT_ORDER
                },
                null, null, null, null,
                KEY_SORT_ORDER + " ASC, " + KEY_ID + " ASC"
        );

        if (cursor != null) {
            if (cursor.moveToFirst()) {
                do {
                    SavedWorkout workout = new SavedWorkout(
                            cursor.getInt(0),
                            cursor.getString(1),
                            cursor.getLong(2),
                            cursor.getLong(3),
                            cursor.getLong(4),
                            cursor.getInt(5),
                            cursor.getInt(6) != 0,
                            cursor.getLong(7),
                            cursor.getInt(8),
                            cursor.getInt(9)
                    );
                    workouts.add(workout);
                } while (cursor.moveToNext());
            }
            cursor.close();
        }
        database.close();
        return workouts;
    }

    /**
     * Updates an existing SavedWorkout preset.
     */
    public int updateSavedWorkout(SavedWorkout workout) {
        SQLiteDatabase database = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(KEY_PRESET_NAME, workout.getName());
        values.put(KEY_START_TIME, workout.getStartTime());
        values.put(KEY_WORKOUT_TIME, workout.getWorkoutTime());
        values.put(KEY_REST_TIME, workout.getRestTime());
        values.put(KEY_SETS, workout.getSets());
        values.put(KEY_IS_BLOCK_PERIODIZATION, workout.isBlockPeriodization() ? 1 : 0);
        values.put(KEY_BLOCK_PERIODIZATION_TIME, workout.getBlockPeriodizationTime());
        values.put(KEY_BLOCK_PERIODIZATION_SETS, workout.getBlockPeriodizationSets());
        values.put(KEY_SORT_ORDER, workout.getSortOrder());

        int rows = database.update(
                TABLE_SAVED_WORKOUT,
                values,
                KEY_ID + " = ?",
                new String[]{String.valueOf(workout.getId())}
        );
        database.close();
        return rows;
    }

    /**
     * Deletes a SavedWorkout preset by ID.
     */
    public void deleteSavedWorkout(int id) {
        SQLiteDatabase database = this.getWritableDatabase();
        database.delete(TABLE_SAVED_WORKOUT, KEY_ID + " = ?", new String[]{String.valueOf(id)});
        database.close();
    }

    /**
     * Updates sortOrder values for a reordered list of SavedWorkout presets.
     */
    public void updateSavedWorkoutsOrder(List<SavedWorkout> workouts) {
        SQLiteDatabase database = this.getWritableDatabase();
        database.beginTransaction();
        try {
            for (int i = 0; i < workouts.size(); i++) {
                SavedWorkout w = workouts.get(i);
                w.setSortOrder(i + 1);
                ContentValues values = new ContentValues();
                values.put(KEY_SORT_ORDER, i + 1);
                database.update(TABLE_SAVED_WORKOUT, values, KEY_ID + " = ?",
                        new String[]{String.valueOf(w.getId())});
            }
            database.setTransactionSuccessful();
        } finally {
            database.endTransaction();
            database.close();
        }
    }

}
