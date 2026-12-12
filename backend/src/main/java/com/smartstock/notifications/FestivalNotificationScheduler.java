package com.smartstock.notifications;

import com.smartstock.entities.FestivalEvent;
import com.smartstock.entities.ShopNotification;
import com.smartstock.repositories.FestivalEventRepository;
import com.smartstock.repositories.NotificationRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class FestivalNotificationScheduler {
    private final FestivalEventRepository events;
    private final NotificationRepository notifications;
    public FestivalNotificationScheduler(FestivalEventRepository events, NotificationRepository notifications) {
        this.events = events; this.notifications = notifications;
    }
    @Scheduled(fixedDelayString = "${smartstock.notifications.festival-check-delay-ms:3600000}")
    @Transactional
    public void notifyUpcomingEvents() {
        LocalDate utcToday = LocalDate.now(ZoneId.of("UTC"));
        for (FestivalEvent event : events.findAllByStartDateLessThanEqualAndEndDateGreaterThanEqual(utcToday.plusDays(8), utcToday.minusDays(1))) {
            LocalDate localToday = LocalDate.now(ZoneId.of(event.getShop().getTimezone()));
            long days = ChronoUnit.DAYS.between(localToday, event.getStartDate());
            if (days < 0 || days > 7) continue;
            String key = "FESTIVAL_EVENT:" + event.getId() + ":" + localToday;
            if (notifications.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(event.getShop().getId(), key).isPresent()) continue;
            notifications.save(new ShopNotification(event.getShop(), "FESTIVAL_EVENT", "Festival demand event approaching",
                    event.getName() + " starts on " + event.getStartDate() + ". Consider reviewing stock and procurement; configured demand uplift is "
                            + event.getDemandUplift().stripTrailingZeros().toPlainString() + "x.",
                    days <= 1 ? "WARNING" : "INFORMATION", "FESTIVAL_EVENT", event.getId(), key));
        }
    }
}
