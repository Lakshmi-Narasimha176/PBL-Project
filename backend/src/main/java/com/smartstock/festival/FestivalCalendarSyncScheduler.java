package com.smartstock.festival;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class FestivalCalendarSyncScheduler {
    private final FestivalCalendarSyncService calendar;

    public FestivalCalendarSyncScheduler(FestivalCalendarSyncService calendar) { this.calendar = calendar; }

    @Scheduled(initialDelayString = "${smartstock.festivals.initial-delay-ms:30000}",
            fixedDelayString = "${smartstock.festivals.sync-interval-ms:86400000}")
    public void refreshCalendars() { calendar.syncAllShops(); }
}
