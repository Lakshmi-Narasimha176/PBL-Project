package com.smartstock.repositories;

import com.smartstock.entities.FestivalEvent;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface FestivalEventRepository extends Repository<FestivalEvent, Long> {
    FestivalEvent save(FestivalEvent event);
    void delete(FestivalEvent event);
    long countByShop_Id(Long shopId);
    Optional<FestivalEvent> findByShop_IdAndId(Long shopId, Long id);
    Optional<FestivalEvent> findByShop_IdAndSourceKey(Long shopId, String sourceKey);
    Optional<FestivalEvent> findFirstByShop_IdAndNameIgnoreCaseAndStartDate(Long shopId, String name, LocalDate startDate);
    List<FestivalEvent> findAllByShop_IdOrderByStartDateAsc(Long shopId);
    List<FestivalEvent> findAllByStartDateLessThanEqualAndEndDateGreaterThanEqual(java.time.LocalDate latestStart, java.time.LocalDate earliestEnd);
    @Query("select e from FestivalEvent e where e.shop.id=:shopId and e.endDate >= :from and e.startDate <= :to order by e.startDate")
    List<FestivalEvent> findOverlapping(@Param("shopId") Long shopId, @Param("from") LocalDate from, @Param("to") LocalDate to);
    @Query("select e from FestivalEvent e where e.shop.id = :shopId "
            + "and lower(e.name) = lower(:eventName) "
            + "and ((e.state = :state) or (e.state is null and :state is null)) "
            + "and ((e.city = :city) or (e.city is null and :city is null)) "
            + "and e.startDate < :beforeDate and e.id <> :excludeId order by e.startDate desc")
    List<FestivalEvent> previousOccurrences(@Param("shopId") Long shopId,
            @Param("eventName") String eventName, @Param("state") String state, @Param("city") String city,
            @Param("beforeDate") LocalDate beforeDate, @Param("excludeId") Long excludeId);
}
