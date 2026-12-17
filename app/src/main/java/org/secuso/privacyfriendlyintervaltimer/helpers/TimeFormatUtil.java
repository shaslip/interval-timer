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

package org.secuso.privacyfriendlyintervaltimer.helpers;

import java.util.Locale;

/**
 * Utility methods for formatting and parsing workout/rest intervals and total workout durations.
 */
public final class TimeFormatUtil {

    private TimeFormatUtil() {
    }

    /**
     * Formats seconds with spaces around the colon for Quickstart display (e.g. "00 : 07").
     */
    public static String formatSpaced(long totalSeconds) {
        long clamped = Math.max(0, totalSeconds);
        long min = clamped / 60;
        long sec = clamped % 60;
        return String.format(Locale.US, "%02d : %02d", min, sec);
    }

    /**
     * Formats seconds compactly (e.g. "00:35", "10:35", or "1:05:35" if >= 1 hour).
     */
    public static String formatCompact(long totalSeconds) {
        long clamped = Math.max(0, totalSeconds);
        long hours = clamped / 3600;
        long min = (clamped % 3600) / 60;
        long sec = clamped % 60;
        if (hours > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, min, sec);
        }
        return String.format(Locale.US, "%02d:%02d", min, sec);
    }

    /**
     * Parses a user-entered time string in "mm:ss", "mm : ss", or plain seconds "ss" format.
     *
     * @param stringTime user input
     * @return total duration in seconds
     * @throws NumberFormatException if null, empty, out of range, or malformed
     */
    public static int parseTime(String stringTime) throws NumberFormatException {
        if (stringTime == null) {
            throw new NumberFormatException("Enter a time in the format mm:ss");
        }
        String trimmed = stringTime.trim();
        if (trimmed.isEmpty()) {
            throw new NumberFormatException("Enter a time in the format mm:ss");
        }

        if (!trimmed.contains(":")) {
            int rawSeconds = Integer.parseInt(trimmed);
            if (rawSeconds < 0 || rawSeconds > 3600) {
                throw new NumberFormatException("Seconds must be within [0, 3600]");
            }
            return rawSeconds;
        }

        String[] units = trimmed.split(":");
        if (units.length != 2) {
            throw new NumberFormatException("Enter a time in the format mm:ss");
        }

        int minutes = Integer.parseInt(units[0].trim());
        int seconds = Integer.parseInt(units[1].trim());

        if (minutes < 0 || minutes > 99 || seconds < 0 || seconds > 60) {
            throw new NumberFormatException("Minutes must be [0, 99] and seconds [0, 59]");
        }

        return (minutes * 60) + seconds;
    }

    /**
     * Computes total workout duration in seconds across all work intervals and breaks between sets.
     * Matches TimerService behavior where rest occurs only between sets (sets - 1 breaks).
     */
    public static long computeTotalWorkoutSeconds(
            int sets,
            long workSeconds,
            long restSeconds,
            boolean isBlockPeriodization,
            long blockPeriodizationTime,
            int blockPeriodizationSets
    ) {
        return computeTotalWorkoutSeconds(
                0, sets, workSeconds, restSeconds,
                isBlockPeriodization, blockPeriodizationTime, blockPeriodizationSets
        );
    }

    public static long computeTotalWorkoutSeconds(
            long startSeconds,
            int sets,
            long workSeconds,
            long restSeconds,
            boolean isBlockPeriodization,
            long blockPeriodizationTime,
            int blockPeriodizationSets
    ) {
        if (sets <= 0) {
            return 0;
        }
        long safeStart = Math.max(0, startSeconds);
        long safeWork = Math.max(0, workSeconds);
        long safeRest = Math.max(0, restSeconds);
        long safeBlockRest = Math.max(0, blockPeriodizationTime);

        long total = safeStart + (sets * safeWork);
        for (int setIndex = 1; setIndex < sets; setIndex++) {
            if (isBlockPeriodization && blockPeriodizationSets > 0 && (setIndex % blockPeriodizationSets == 0)) {
                total += safeBlockRest;
            } else {
                total += safeRest;
            }
        }
        return total;
    }

    /**
     * Computes remaining sets (1-based inclusive of the currently active set).
     */
    public static int computeRemainingSets(int currentSet, int totalSets) {
        if (totalSets <= 0) {
            return 1;
        }
        int clampedCurrent = Math.max(1, currentSet);
        return Math.max(1, totalSets - clampedCurrent + 1);
    }

    /**
     * Formats the phase banner / notification timer text (e.g. "[16] - 00:35" or "DONE").
     */
    public static String formatPhaseBannerText(
            String currentTitle,
            String doneTitle,
            int currentSet,
            int totalSets,
            int timeSeconds
    ) {
        if (doneTitle != null && doneTitle.equals(currentTitle)) {
            return doneTitle;
        }
        int remainingSets = computeRemainingSets(currentSet, totalSets);
        return "[" + remainingSets + "] - " + formatCompact(timeSeconds);
    }

    /**
     * Formats the notification header subtext showing preset name, current phase, and pause state
     * (e.g. "Large • WORK" or "Small • REST (Paused)").
     */
    public static String formatNotificationSubText(
            String workoutName,
            String phaseTitle,
            boolean isPaused,
            String pausedLabel
    ) {
        String safeName = workoutName != null ? workoutName.trim() : "";
        String safePhase = phaseTitle != null ? phaseTitle.trim() : "";
        StringBuilder sb = new StringBuilder();
        if (!safeName.isEmpty()) {
            sb.append(safeName);
        }
        if (!safePhase.isEmpty()) {
            if (sb.length() > 0) {
                sb.append(" • ");
            }
            sb.append(safePhase);
        }
        if (isPaused && pausedLabel != null && !pausedLabel.trim().isEmpty()) {
            if (sb.length() > 0) {
                sb.append(" (").append(pausedLabel.trim()).append(")");
            } else {
                sb.append(pausedLabel.trim());
            }
        }
        return sb.toString();
    }
}
