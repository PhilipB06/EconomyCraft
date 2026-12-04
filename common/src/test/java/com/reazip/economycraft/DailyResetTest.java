package com.reazip.economycraft;

import com.reazip.economycraft.EconomyConfig.DailyResetMode;
import com.reazip.economycraft.api.v1.TranslationTestAccess;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DailyResetTest {
    private static final ZoneId UTC = ZoneOffset.UTC;
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final long HOUR = 3_600_000L;

    private static Translator en;

    @BeforeAll
    static void load() {
        TranslationTestAccess.reset();
        en = Translations.ofLanguage("en_us");
    }

    private static long at(String dateTime, ZoneId zone) {
        return LocalDateTime.parse(dateTime).atZone(zone).toInstant().toEpochMilli();
    }

    private static DailyReset time(String time, ZoneId zone) {
        return new DailyReset(DailyResetMode.TIME, LocalTime.parse(time), zone, 24);
    }

    private static DailyReset cooldown(int hours) {
        return new DailyReset(DailyResetMode.COOLDOWN, LocalTime.MIDNIGHT, UTC, hours);
    }

    @Test
    void midnightResetMatchesCalendarDays() {
        DailyReset reset = time("00:00", UTC);
        long claimed = at("2026-12-03T15:00", UTC);
        assertFalse(reset.claimAvailable(claimed, at("2026-12-03T23:59", UTC)));
        assertTrue(reset.claimAvailable(claimed, at("2026-12-04T00:00", UTC)));
        assertEquals(at("2026-12-04T00:00", UTC), reset.nextClaimAt(claimed, at("2026-12-03T23:00", UTC)));
        assertTrue(reset.claimAvailable(-1, at("2026-12-03T23:00", UTC)));
    }

    @Test
    void sixOClockResetShiftsTheDay() {
        DailyReset reset = time("06:00", UTC);
        long claimedAfterMidnight = at("2026-12-03T01:00", UTC);
        assertFalse(reset.claimAvailable(claimedAfterMidnight, at("2026-12-03T05:59", UTC)));
        assertTrue(reset.claimAvailable(claimedAfterMidnight, at("2026-12-03T06:00", UTC)));

        long claimedAtFive = at("2026-12-03T05:00", UTC);
        assertEquals(at("2026-12-03T06:00", UTC), reset.nextClaimAt(claimedAtFive, at("2026-12-03T05:30", UTC)));
        assertEquals(at("2026-12-03T06:00", UTC), reset.lastBoundary(at("2026-12-03T06:00", UTC)));
        assertEquals(at("2026-12-02T06:00", UTC), reset.lastBoundary(at("2026-12-03T05:59", UTC)));
        assertEquals(at("2026-12-04T06:00", UTC), reset.nextBoundary(at("2026-12-03T06:00", UTC)));
    }

    @Test
    void timeZoneDecidesTheBoundary() {
        DailyReset reset = time("00:00", BERLIN);
        long claimed = at("2026-12-03T22:00", UTC);
        assertTrue(reset.claimAvailable(claimed, at("2026-12-03T23:00", UTC)));
        assertEquals(at("2026-12-04T00:00", BERLIN), reset.nextBoundary(at("2026-12-03T22:30", UTC)));
    }

    @Test
    void daylightSavingGapMovesTheResetForward() {
        DailyReset reset = time("02:30", BERLIN);
        assertEquals(at("2026-03-29T03:30", BERLIN), reset.nextBoundary(at("2026-03-29T01:00", BERLIN)));
        assertEquals(at("2026-03-30T02:30", BERLIN), reset.nextBoundary(at("2026-03-29T03:30", BERLIN)));
        assertEquals(at("2026-03-28T02:30", BERLIN), reset.lastBoundary(at("2026-03-29T01:59", BERLIN)));
    }

    @Test
    void cooldownCountsFromTheLastClaim() {
        DailyReset reset = cooldown(12);
        long claimed = at("2026-12-03T10:15", UTC);
        assertFalse(reset.claimAvailable(claimed, claimed + 12 * HOUR - 1));
        assertTrue(reset.claimAvailable(claimed, claimed + 12 * HOUR));
        assertEquals(claimed + 12 * HOUR, reset.nextClaimAt(claimed, claimed + HOUR));
        assertEquals(claimed + 13 * HOUR, reset.nextClaimAt(claimed, claimed + 13 * HOUR));
    }

    @Test
    void sellWindowFollowsTheMode() {
        DailyReset daily = time("06:00", UTC);
        long start = at("2026-12-03T07:00", UTC);
        assertTrue(daily.windowActive(start, at("2026-12-04T05:59", UTC)));
        assertFalse(daily.windowActive(start, at("2026-12-04T06:00", UTC)));
        assertEquals(at("2026-12-04T06:00", UTC), daily.windowResetsAt(start, at("2026-12-03T20:00", UTC)));
        assertFalse(daily.windowActive(-1, start));

        DailyReset rolling = cooldown(24);
        assertTrue(rolling.windowActive(start, start + 24 * HOUR - 1));
        assertFalse(rolling.windowActive(start, start + 24 * HOUR));
        assertEquals(start + 24 * HOUR, rolling.windowResetsAt(start, start + HOUR));
    }

    @Test
    void legacyEpochDaysBecomeStartOfDay() {
        long day = LocalDate.of(2026, 12, 3).toEpochDay();
        assertEquals(LocalDate.of(2026, 12, 3).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                DailyReset.fromLegacyDay(day));
        long millis = at("2026-12-03T10:00", UTC);
        assertEquals(millis, DailyReset.fromLegacyDay(millis));
        assertEquals(-1, DailyReset.fromLegacyDay(-1));

        DailyReset midnight = time("00:00", ZoneId.systemDefault());
        long claimedToday = DailyReset.fromLegacyDay(LocalDate.now().toEpochDay());
        assertFalse(midnight.claimAvailable(claimedToday, System.currentTimeMillis()));
        long claimedYesterday = DailyReset.fromLegacyDay(LocalDate.now().minusDays(1).toEpochDay());
        assertTrue(midnight.claimAvailable(claimedYesterday, System.currentTimeMillis()));
    }

    @Test
    void timeLeftRoundsUpToMinutes() {
        assertEquals("1m", DailyReset.timeLeft(en, 0));
        assertEquals("1m", DailyReset.timeLeft(en, 1));
        assertEquals("14m", DailyReset.timeLeft(en, 14 * 60_000L));
        assertEquals("15m", DailyReset.timeLeft(en, 14 * 60_000L + 1));
        assertEquals("5h", DailyReset.timeLeft(en, 5 * HOUR));
        assertEquals("2h 14m", DailyReset.timeLeft(en, 2 * HOUR + 14 * 60_000L));
        assertEquals("24h", DailyReset.timeLeft(en, 24 * HOUR - 1));
    }

    @Test
    void configParsing() {
        assertEquals(LocalTime.of(6, 0), EconomyConfig.parseResetTime("6"));
        assertEquals(LocalTime.of(6, 30), EconomyConfig.parseResetTime("6:30"));
        assertEquals(LocalTime.of(18, 5), EconomyConfig.parseResetTime(" 18:05 "));
        assertNull(EconomyConfig.parseResetTime("24:00"));
        assertNull(EconomyConfig.parseResetTime("6:60"));
        assertNull(EconomyConfig.parseResetTime("6:5"));
        assertNull(EconomyConfig.parseResetTime("6pm"));
        assertEquals("06:30", EconomyConfig.formatResetTime(LocalTime.of(6, 30)));

        assertEquals(BERLIN, EconomyConfig.resolveTimeZone("europe/berlin"));
        assertEquals("UTC", EconomyConfig.resolveTimeZone("utc").getId());
        assertNotNull(EconomyConfig.resolveTimeZone("GMT+2"));
        assertNotNull(EconomyConfig.resolveTimeZone("+02:00"));
        assertNull(EconomyConfig.resolveTimeZone("Mars/Olympus"));
        assertNull(EconomyConfig.timeZoneIssue(""));
        assertNotNull(EconomyConfig.timeZoneIssue("nowhere"));
        assertNotNull(EconomyConfig.resetTimeIssue("25:00"));
        assertNull(EconomyConfig.resetTimeIssue("07:15"));
    }
}
