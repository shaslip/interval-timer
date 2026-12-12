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

package org.secuso.privacyfriendlyintervaltimer.models;

import org.secuso.privacyfriendlyintervaltimer.helpers.TimeFormatUtil;

import java.util.Locale;

/**
 * Model representing a user-saved interval workout preset for one-touch launch from the home screen.
 */
public class SavedWorkout {

    private int id;
    private String name;
    private long startTime;
    private long workoutTime;
    private long restTime;
    private int sets;
    private boolean isBlockPeriodization;
    private long blockPeriodizationTime;
    private int blockPeriodizationSets;
    private int sortOrder;

    public SavedWorkout() {
        this.name = "";
        this.startTime = 0;
        this.workoutTime = 60;
        this.restTime = 30;
        this.sets = 6;
        this.isBlockPeriodization = false;
        this.blockPeriodizationTime = 90;
        this.blockPeriodizationSets = 1;
        this.sortOrder = 0;
    }

    public SavedWorkout(int id, String name, long workoutTime, long restTime, int sets,
                        boolean isBlockPeriodization, long blockPeriodizationTime,
                        int blockPeriodizationSets, int sortOrder) {
        this(id, name, 0, workoutTime, restTime, sets,
                isBlockPeriodization, blockPeriodizationTime, blockPeriodizationSets, sortOrder);
    }

    public SavedWorkout(int id, String name, long startTime, long workoutTime, long restTime, int sets,
                        boolean isBlockPeriodization, long blockPeriodizationTime,
                        int blockPeriodizationSets, int sortOrder) {
        this.id = id;
        this.name = name != null ? name : "";
        this.startTime = Math.max(0, startTime);
        this.workoutTime = workoutTime;
        this.restTime = restTime;
        this.sets = sets;
        this.isBlockPeriodization = isBlockPeriodization;
        this.blockPeriodizationTime = blockPeriodizationTime;
        this.blockPeriodizationSets = blockPeriodizationSets;
        this.sortOrder = sortOrder;
    }

    public SavedWorkout(String name, long workoutTime, long restTime, int sets) {
        this(0, name, workoutTime, restTime, sets, false, 90, 1, 0);
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name != null ? name : "";
    }

    public long getStartTime() {
        return startTime;
    }

    public void setStartTime(long startTime) {
        this.startTime = Math.max(0, startTime);
    }

    public long getWorkoutTime() {
        return workoutTime;
    }

    public void setWorkoutTime(long workoutTime) {
        this.workoutTime = workoutTime;
    }

    public long getRestTime() {
        return restTime;
    }

    public void setRestTime(long restTime) {
        this.restTime = restTime;
    }

    public int getSets() {
        return sets;
    }

    public void setSets(int sets) {
        this.sets = sets;
    }

    public boolean isBlockPeriodization() {
        return isBlockPeriodization;
    }

    public void setBlockPeriodization(boolean blockPeriodization) {
        isBlockPeriodization = blockPeriodization;
    }

    public long getBlockPeriodizationTime() {
        return blockPeriodizationTime;
    }

    public void setBlockPeriodizationTime(long blockPeriodizationTime) {
        this.blockPeriodizationTime = blockPeriodizationTime;
    }

    public int getBlockPeriodizationSets() {
        return blockPeriodizationSets;
    }

    public void setBlockPeriodizationSets(int blockPeriodizationSets) {
        this.blockPeriodizationSets = blockPeriodizationSets;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public long getTotalDurationSeconds() {
        return TimeFormatUtil.computeTotalWorkoutSeconds(
                startTime, sets, workoutTime, restTime,
                isBlockPeriodization, blockPeriodizationTime, blockPeriodizationSets
        );
    }

    public String getFormattedTotalDuration() {
        return TimeFormatUtil.formatCompact(getTotalDurationSeconds());
    }

    public String getFormattedStartTime() {
        return TimeFormatUtil.formatCompact(startTime);
    }

    public String getFormattedWorkTime() {
        return TimeFormatUtil.formatCompact(workoutTime);
    }

    public String getFormattedRestTime() {
        return TimeFormatUtil.formatCompact(restTime);
    }

    public String toShareSummary() {
        String base = String.format(
                Locale.US,
                "%s (%s)\nSETS  %dx\nWORK  %s\nREST  %s",
                name,
                getFormattedTotalDuration(),
                sets,
                getFormattedWorkTime(),
                getFormattedRestTime()
        );
        if (startTime > 0) {
            return base + String.format(Locale.US, "\nSTART IN  %s", getFormattedStartTime());
        }
        return base;
    }
}
