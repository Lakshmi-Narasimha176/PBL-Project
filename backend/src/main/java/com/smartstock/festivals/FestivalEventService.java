package com.smartstock.festivals;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.FestivalEvent;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.FestivalEventRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FestivalEventService {
    private final FestivalEventRepository events;
    private final ShopOwnerRepository owners;
    public FestivalEventService(FestivalEventRepository events, ShopOwnerRepository owners) { this.events = events; this.owners = owners; }
    @Transactional(readOnly = true)
    public List<FestivalEventResponse> list(ShopOwnerPrincipal owner) {
        return events.findAllByShop_IdOrderByStartDateAsc(owner.shopId()).stream().map(FestivalEventService::response).toList();
    }
    @Transactional
    public FestivalEventResponse create(ShopOwnerPrincipal owner, FestivalEventRequest request) {
        if (request.endDate().isBefore(request.startDate())) throw new IllegalArgumentException("Event end date must be on or after its start date.");
        ShopOwner account = owners.findByIdAndShop_Id(owner.ownerId(), owner.shopId()).orElseThrow();
        return response(events.save(new FestivalEvent(account.getShop(), request.name().trim(), request.startDate(), request.endDate(), request.demandUplift(), request.notes())));
    }
    @Transactional
    public FestivalEventResponse update(ShopOwnerPrincipal owner, Long id, FestivalEventRequest request) {
        if (request.endDate().isBefore(request.startDate())) throw new IllegalArgumentException("Event end date must be on or after its start date.");
        FestivalEvent event = events.findByShop_IdAndId(owner.shopId(), id).orElseThrow(FestivalEventNotFoundException::new);
        event.update(request.name().trim(), request.startDate(), request.endDate(), request.demandUplift(), request.notes());
        event.markOwnerDateOverride();
        return response(events.save(event));
    }
    @Transactional
    public void delete(ShopOwnerPrincipal owner, Long id) {
        events.delete(events.findByShop_IdAndId(owner.shopId(), id).orElseThrow(FestivalEventNotFoundException::new));
    }
    public List<FestivalEventResponse> overlapping(ShopOwnerPrincipal owner, java.time.LocalDate from, java.time.LocalDate to) {
        if (to.isBefore(from)) throw new IllegalArgumentException("End date must be on or after start date.");
        return events.findOverlapping(owner.shopId(), from, to).stream().map(FestivalEventService::response).toList();
    }
    private static FestivalEventResponse response(FestivalEvent e) { return new FestivalEventResponse(e.getId(), e.getName(), e.getStartDate(), e.getEndDate(), e.getDemandUplift(), e.getNotes(), e.getCreatedAt(), e.getUpdatedAt()); }
}
