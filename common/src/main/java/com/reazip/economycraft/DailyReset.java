package com.reazip.economycraft;

import com.reazip.economycraft.api.v1.Translator;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public record DailyReset(EconomyConfig.DailyResetMode mode, LocalTime time, ZoneId zone, int cooldownHours) {
    public static final long LEGACY_DAY_LIMIT = 100_000_000L;
    private static final long MINUTE = 60_000L;
    private static final long HOUR = 60 * MINUTE;

    public static DailyReset current() {
        EconomyConfig.DailyReset config = EconomyConfig.get().dailyReset;
        LocalTime time = EconomyConfig.parseResetTime(config.time);
        ZoneId zone = EconomyConfig.resolveTimeZone(config.timeZone);
        return new DailyReset(
                config.mode == null ? EconomyConfig.DailyResetMode.TIME : config.mode,
                time == null ? LocalTime.MIDNIGHT : time,
                zone == null ? ZoneId.systemDefault() : zone,
                Math.max(EconomyConfig.MIN_DAILY_COOLDOWN_HOURS, config.cooldownHours));
    }

    public static long fromLegacyDay(long value) {
        if (value < 0 || value >= LEGACY_DAY_LIMIT) return value;
        return LocalDate.ofEpochDay(value).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    public static String timeLeft(Translator t, long millis) {
        long minutes = Math.max(1, (Math.max(0, millis) + MINUTE - 1) / MINUTE);
        long hours = minutes / 60;
        long rest = minutes % 60;
        if (hours == 0) return t.string("economycraft.common.duration.minutes", rest);
        if (rest == 0) return t.string("economycraft.common.duration.hours", hours);
        return t.string("economycraft.common.duration.hours_minutes", hours, rest);
    }

    private long cooldownMillis() {
        return cooldownHours * HOUR;
    }

    private ZonedDateTime boundaryOn(LocalDate date) {
        return ZonedDateTime.of(date, time, zone);
    }

    public long lastBoundary(long now) {
        ZonedDateTime at = Instant.ofEpochMilli(now).atZone(zone);
        ZonedDateTime boundary = boundaryOn(at.toLocalDate());
        if (boundary.isAfter(at)) boundary = boundaryOn(at.toLocalDate().minusDays(1));
        return boundary.toInstant().toEpochMilli();
    }

    public long nextBoundary(long now) {
        ZonedDateTime at = Instant.ofEpochMilli(now).atZone(zone);
        ZonedDateTime boundary = boundaryOn(at.toLocalDate());
        if (!boundary.isAfter(at)) boundary = boundaryOn(at.toLocalDate().plusDays(1));
        return boundary.toInstant().toEpochMilli();
    }

    public boolean claimAvailable(long lastClaim, long now) {
        if (lastClaim < 0) return true;
        return mode == EconomyConfig.DailyResetMode.COOLDOWN
                ? now >= lastClaim + cooldownMillis()
                : lastClaim < lastBoundary(now);
    }

    public long nextClaimAt(long lastClaim, long now) {
        if (claimAvailable(lastClaim, now)) return now;
        return mode == EconomyConfig.DailyResetMode.COOLDOWN ? lastClaim + cooldownMillis() : nextBoundary(now);
    }

    public boolean windowActive(long start, long now) {
        if (start < 0) return false;
        return mode == EconomyConfig.DailyResetMode.COOLDOWN
                ? now < start + cooldownMillis()
                : start >= lastBoundary(now);
    }

    public long windowResetsAt(long start, long now) {
        if (mode != EconomyConfig.DailyResetMode.COOLDOWN) return nextBoundary(now);
        return (windowActive(start, now) ? start : now) + cooldownMillis();
    }
}
