package com.smartstock.festivals;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.FestivalEvent;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.FestivalEventRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FestivalEventServiceTest {
    private static final ShopOwnerPrincipal OWNER=new ShopOwnerPrincipal(12L,44L);

    @Test void createsAndPersistsInclusiveDateRangeForAuthenticatedShop(){
        FestivalEventRepository events=mock(FestivalEventRepository.class);ShopOwnerRepository owners=mock(ShopOwnerRepository.class);
        Shop shop=new Shop("Shop","Address");when(owners.findByIdAndShop_Id(12L,44L)).thenReturn(Optional.of(new ShopOwner(shop,"Owner","a@b.test","hash")));
        when(events.save(any())).thenAnswer(call->call.getArgument(0));
        FestivalEventResponse result=new FestivalEventService(events,owners).create(OWNER,new FestivalEventRequest(
                "Diwali",LocalDate.parse("2027-10-10"),LocalDate.parse("2027-10-12"),new BigDecimal("1.25"),"Local event"));
        assertEquals(LocalDate.parse("2027-10-10"),result.startDate());assertEquals(LocalDate.parse("2027-10-12"),result.endDate());
        verify(events).save(argThat(event->event.getShop()==shop&&event.getName().equals("Diwali")));
    }

    @Test void rejectsReversedDateBoundsBeforeSaving(){
        FestivalEventRepository events=mock(FestivalEventRepository.class);ShopOwnerRepository owners=mock(ShopOwnerRepository.class);
        FestivalEventService service=new FestivalEventService(events,owners);
        assertThrows(IllegalArgumentException.class,()->service.create(OWNER,new FestivalEventRequest(
                "Bad",LocalDate.parse("2027-10-12"),LocalDate.parse("2027-10-10"),BigDecimal.ONE,null)));
        verifyNoInteractions(events,owners);
    }

    @Test void onlyLooksUpAndDeletesEventsWithinAuthenticatedShop(){
        FestivalEventRepository events=mock(FestivalEventRepository.class);ShopOwnerRepository owners=mock(ShopOwnerRepository.class);
        FestivalEvent event=new FestivalEvent(new Shop("Shop","Address"),"New Year",LocalDate.parse("2027-01-01"),LocalDate.parse("2027-01-01"),BigDecimal.ONE,null);
        when(events.findByShop_IdAndId(44L,7L)).thenReturn(Optional.of(event));
        new FestivalEventService(events,owners).delete(OWNER,7L);
        verify(events).delete(event);verify(events).findByShop_IdAndId(44L,7L);
    }
}
