package org.secuso.privacyfriendlyintervaltimer;

import org.junit.Test;
import org.secuso.privacyfriendlyintervaltimer.helpers.TimeFormatUtil;
import org.secuso.privacyfriendlyintervaltimer.models.SavedWorkout;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Unit tests for SavedWorkout preset durations, formatting, and time parsing.
 */
public class SavedWorkoutTest {

    @Test
    public void formatSpacedAndCompact_formatsSecondsCorrectly() {
        assertEquals("00 : 07", TimeFormatUtil.formatSpaced(7));
        assertEquals("00 : 25", TimeFormatUtil.formatSpaced(25));
        assertEquals("01 : 00", TimeFormatUtil.formatSpaced(60));

        assertEquals("00:07", TimeFormatUtil.formatCompact(7));
        assertEquals("10:35", TimeFormatUtil.formatCompact(635));
        assertEquals("15:35", TimeFormatUtil.formatCompact(935));
        assertEquals("1:01:05", TimeFormatUtil.formatCompact(3665));
    }

    @Test
    public void parseTime_acceptsSpacedCompactAndRawSeconds() {
        assertEquals(7, TimeFormatUtil.parseTime("00 : 07"));
        assertEquals(25, TimeFormatUtil.parseTime("00:25"));
        assertEquals(60, TimeFormatUtil.parseTime("01 : 00"));
        assertEquals(45, TimeFormatUtil.parseTime("45"));
    }

    @Test
    public void parseTime_rejectsInvalidInputs() {
        String[] invalidInputs = {null, "", "   ", "-1:00", "00:-5", "00:65", "1:2:3", "abc"};
        for (String invalid : invalidInputs) {
            try {
                TimeFormatUtil.parseTime(invalid);
                fail("Expected NumberFormatException for input: " + invalid);
            } catch (NumberFormatException expected) {
                // expected
            }
        }
    }

    @Test
    public void savedWorkout_computesScreenshotPresetTotals() {
        // Matches Screenshot 1 "Small": 11 sets, 00:35 work, 00:25 rest -> 11*35 + 10*25 = 635s = 10:35
        SavedWorkout small = new SavedWorkout("Small", 35, 25, 11);
        assertEquals(635L, small.getTotalDurationSeconds());
        assertEquals("10:35", small.getFormattedTotalDuration());
        assertEquals("00:35", small.getFormattedWorkTime());
        assertEquals("00:25", small.getFormattedRestTime());

        // Matches Screenshot 1 "large": 16 sets, 00:35 work, 00:25 rest -> 16*35 + 15*25 = 935s = 15:35
        SavedWorkout large = new SavedWorkout("large", 35, 25, 16);
        assertEquals(935L, large.getTotalDurationSeconds());
        assertEquals("15:35", large.getFormattedTotalDuration());
    }

    @Test
    public void savedWorkout_accountsForBlockPeriodizationBreaks() {
        // 4 sets, 30s work, 10s normal rest, block break of 60s every 2 sets:
        // Breaks after set 1 (10s), set 2 (60s block), set 3 (10s) -> 4*30 + 10 + 60 + 10 = 200s = 03:20
        SavedWorkout blockPreset = new SavedWorkout(1, "Circuit", 30, 10, 4, true, 60, 2, 1);
        assertEquals(200L, blockPreset.getTotalDurationSeconds());
        assertEquals("03:20", blockPreset.getFormattedTotalDuration());
        assertTrue(blockPreset.toShareSummary().contains("Circuit (03:20)"));
        assertTrue(blockPreset.toShareSummary().contains("SETS  4x"));
    }

    @Test
    public void savedWorkout_supportsZeroDefaultAndCustomStartInCountdown() {
        // Default startTime is 0 (jumps straight into WORK without START IN line in share summary)
        SavedWorkout immediate = new SavedWorkout("Quick", 35, 25, 11);
        assertEquals(0L, immediate.getStartTime());
        assertEquals(635L, immediate.getTotalDurationSeconds());
        assertEquals("10:35", immediate.getFormattedTotalDuration());
        assertTrue(!immediate.toShareSummary().contains("START IN"));

        // Custom 5-second START IN countdown adds 5s to total duration and includes START IN in share summary
        SavedWorkout withPrep = new SavedWorkout(2, "WithPrep", 5, 35, 25, 11, false, 90, 1, 2);
        assertEquals(5L, withPrep.getStartTime());
        assertEquals("00:05", withPrep.getFormattedStartTime());
        assertEquals(640L, withPrep.getTotalDurationSeconds());
        assertEquals("10:40", withPrep.getFormattedTotalDuration());
        assertTrue(withPrep.toShareSummary().contains("START IN  00:05"));
    }

    @Test
    public void notificationFormatting_tracksRemainingSetsTimeAndPresetHeaderAcrossWorkouts() {
        // First preset "Small" (11 sets, 35s work)
        assertEquals(11, TimeFormatUtil.computeRemainingSets(1, 11));
        assertEquals("[11] - 00:35", TimeFormatUtil.formatPhaseBannerText("WORK", "DONE", 1, 11, 35));
        assertEquals("Small • WORK", TimeFormatUtil.formatNotificationSubText("Small", "WORK", false, "Pause"));
        assertEquals("Small • REST (Pause)", TimeFormatUtil.formatNotificationSubText("Small", "REST", true, "Pause"));

        // Second preset "Large" (16 sets, 35s work -> 33s remaining on set 1, then set 5, then DONE)
        assertEquals(16, TimeFormatUtil.computeRemainingSets(1, 16));
        assertEquals("[16] - 00:33", TimeFormatUtil.formatPhaseBannerText("WORK", "DONE", 1, 16, 33));
        assertEquals("[12] - 00:25", TimeFormatUtil.formatPhaseBannerText("REST", "DONE", 5, 16, 25));
        assertEquals("Large • WORK", TimeFormatUtil.formatNotificationSubText("Large", "WORK", false, "Pause"));
        assertEquals("DONE", TimeFormatUtil.formatPhaseBannerText("DONE", "DONE", 16, 16, 0));
        assertEquals("Large • DONE", TimeFormatUtil.formatNotificationSubText("Large", "DONE", false, "Pause"));
    }
}
