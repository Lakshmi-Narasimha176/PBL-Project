package com.smartstock.repositories;

import com.smartstock.entities.FestivalEvent;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface FestivalEventRepository extends Repository<FestivalEvent, Long> {
    List<FestivalEvent> findAllByShop_IdOrderByStartDateAsc(Long shopId);
    long countByShop_Id(Long shopId);
    Optional<FestivalEvent> findByShop_IdAndId(Long shopId, Long id);
    FestivalEvent save(FestivalEvent event);
    void delete(FestivalEvent event);

    @Query("select e from FestivalEvent e where e.shop.id = :shopId and lower(e.eventName) = lower(:name) "
            + "and coalesce(lower(e.state), '') = coalesce(lower(:state), '') "
            + "and coalesce(lower(e.city), '') = coalesce(lower(:city), '') "
            + "and e.endDate < :before and e.id <> :eventId order by e.startDate desc")
    List<FestivalEvent> previousOccurrences(@Param("shopId") Long shopId, @Param("name") String name,
            @Param("state") String state, @Param("city") String city, @Param("before") LocalDate before,
            @Param("eventId") Long eventId);
}
