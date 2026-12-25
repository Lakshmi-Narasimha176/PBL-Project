package com.smartstock.sales;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.*;
import com.smartstock.inventory.InsufficientStockException;
import com.smartstock.products.ProductNotFoundException;
import com.smartstock.repositories.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.springframework.test.util.ReflectionTestUtils;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SalesServiceTest {
    @Mock ProductRepository products; @Mock SaleRepository sales; @Mock SaleItemRepository items;
    @Mock StockMovementRepository movements;
    @Mock InventoryBatchRepository batches;
    @Mock SaleItemCostAllocationRepository allocations;
    SalesService service;
    Shop shop=new Shop("Store","Address");
    Product p1=new Product(shop,"Rice","R",null,"kg",new BigDecimal("12.50"),new BigDecimal("25"),BigDecimal.ZERO);
    Product p2=new Product(shop,"Tea","T","box",new BigDecimal("10"));
    ShopOwnerPrincipal owner=new ShopOwnerPrincipal(1L,2L);
    @BeforeEach void init(){service=new SalesService(products,sales,items,movements);}
    void product(Long id,Product p){when(products.lockByShopIdAndProductId(2L,id)).thenReturn(Optional.of(p));}
    void stock(Long id,String q){when(movements.sumQuantityByShopAndProduct(2L,id)).thenReturn(new BigDecimal(q));}
    SaleRequest.Item line(Long id,String q,String price){return new SaleRequest.Item(id,new BigDecimal(q),new BigDecimal(price));}
    @Test void createsSingleProductAndMovementWithCalculatedTotals(){
        product(1L,p1);stock(1L,"8");when(sales.save(any())).thenAnswer(i->i.getArgument(0));when(items.save(any())).thenAnswer(i->i.getArgument(0));
        SaleResponse result=service.create(owner,new SaleRequest(List.of(line(1L,"2","25")),new BigDecimal("5"),new BigDecimal("5"),"CASH"));
        assertEquals(new BigDecimal("50"),result.subtotal()); assertEquals(new BigDecimal("2.2500"),result.taxAmount()); assertEquals(new BigDecimal("47.2500"),result.totalAmount());
        verify(items).save(argThat(item -> item.getUnitCostAtSale().compareTo(new BigDecimal("12.50")) == 0));
        verify(movements).save(argThat(m->m.getMovementType()==StockMovementType.SALE&&m.getQuantityDelta().compareTo(new BigDecimal("-2"))==0));
    }
    @Test void createsMultiProductSale(){
        product(1L,p1);product(2L,p2);stock(1L,"8");stock(2L,"4");when(sales.save(any())).thenAnswer(i->i.getArgument(0));when(items.save(any())).thenAnswer(i->i.getArgument(0));
        SaleResponse result=service.create(owner,new SaleRequest(List.of(line(1L,"2","25"),line(2L,"1","10")),BigDecimal.ZERO,BigDecimal.ZERO,null));
        assertEquals(new BigDecimal("60"),result.subtotal()); assertEquals(2,result.items().size()); verify(movements,times(2)).save(any());
    }
    @Test void insufficientStockRejectsBeforeWrites(){
        product(1L,p1);stock(1L,"1");assertThrows(InsufficientStockException.class,()->service.create(owner,new SaleRequest(List.of(line(1L,"2","25")),BigDecimal.ZERO,BigDecimal.ZERO,null)));
        verify(sales,never()).save(any()); verify(items,never()).save(any());
    }
    @Test void missingForeignProductIsRejected(){
        when(products.lockByShopIdAndProductId(2L,99L)).thenReturn(Optional.empty());
        assertThrows(ProductNotFoundException.class,()->service.create(owner,new SaleRequest(List.of(line(99L,"1","2")),BigDecimal.ZERO,BigDecimal.ZERO,null)));
    }
    @Test void discountCannotExceedSubtotalAndDoesNotWrite(){
        product(1L,p1);stock(1L,"3");assertThrows(InvalidSaleException.class,()->service.create(owner,new SaleRequest(List.of(line(1L,"1","25")),new BigDecimal("26"),BigDecimal.ZERO,null)));
        verify(sales,never()).save(any());
    }
    @Test void writeFailurePropagatesSoTransactionCanRollback(){
        product(1L,p1);stock(1L,"3");when(sales.save(any())).thenAnswer(i->i.getArgument(0));when(items.save(any())).thenThrow(new RuntimeException("persistence failure"));
        assertThrows(RuntimeException.class,()->service.create(owner,new SaleRequest(List.of(line(1L,"1","25")),BigDecimal.ZERO,BigDecimal.ZERO,null)));
        verify(movements,never()).save(any());
    }
    @Test void historyUsesAuthenticatedShopForListAndForeignSaleIsNotFound(){
        when(sales.findByShop_IdAndId(2L,41L)).thenReturn(Optional.empty());
        assertThrows(SaleNotFoundException.class,()->service.get(owner,41L));
        verify(sales).findByShop_IdAndId(2L,41L);
    }
    @Test void fractionalLineTotalsAreRoundedToFourDecimalPlaces(){
        product(1L,p1);stock(1L,"5");when(sales.save(any())).thenAnswer(i->i.getArgument(0));when(items.save(any())).thenAnswer(i->i.getArgument(0));
        SaleResponse result=service.create(owner,new SaleRequest(List.of(line(1L,"0.3333","10.1234")),BigDecimal.ZERO,BigDecimal.ZERO,null));
        assertEquals(new BigDecimal("3.3741"),result.items().get(0).lineTotal());
        assertEquals(new BigDecimal("3.3741"),result.subtotal());
        assertEquals(new BigDecimal("3.3741"),result.totalAmount());
    }
    @Test void paymentMethodTrimsAndNormalizesWhitespaceOnlyToNull(){
        product(1L,p1);stock(1L,"5");when(sales.save(any())).thenAnswer(i->i.getArgument(0));when(items.save(any())).thenAnswer(i->i.getArgument(0));
        SaleResponse blank=service.create(owner,new SaleRequest(List.of(line(1L,"1","10")),BigDecimal.ZERO,BigDecimal.ZERO,"   \t "));
        SaleResponse padded=service.create(owner,new SaleRequest(List.of(line(1L,"1","10")),BigDecimal.ZERO,BigDecimal.ZERO,"  CARD  "));
        assertNull(blank.paymentMethod());
        assertEquals("CARD",padded.paymentMethod());
    }
    @Test void overflowingLineTotalOrTaxIsRejectedBeforeWrites(){
        product(1L,p1);stock(1L,"999999999999999");
        assertThrows(InvalidSaleException.class,()->service.create(owner,
                new SaleRequest(List.of(line(1L,"999999999999999","2")),BigDecimal.ZERO,BigDecimal.ZERO,null)));
        assertThrows(InvalidSaleException.class,()->service.create(owner,
                new SaleRequest(List.of(line(1L,"900000000000000","1")),BigDecimal.ZERO,new BigDecimal("200"),null)));
        verify(sales,never()).save(any());
    }

    @Test void mixedCostSaleUsesFefoLotsAndPersistsExactAllocations() {
        InventoryBatch first = new InventoryBatch(shop, p1, 10L, "A", java.time.LocalDate.now().plusDays(3),
                new BigDecimal("2"), new BigDecimal("8.00"));
        InventoryBatch second = new InventoryBatch(shop, p1, 11L, "B", java.time.LocalDate.now().plusDays(8),
                new BigDecimal("3"), new BigDecimal("12.00"));
        ReflectionTestUtils.setField(first, "id", 101L);
        ReflectionTestUtils.setField(second, "id", 102L);
        ReflectionTestUtils.setField(p1, "id", 1L);
        service = new SalesService(products, sales, items, movements, null, batches, allocations);
        assertSame(allocations, ReflectionTestUtils.getField(service, "costAllocations"));
        assertSame(batches, ReflectionTestUtils.getField(service, "batches"));
        product(1L, p1);
        when(movements.sumQuantityByShopAndProduct(2L, 1L)).thenReturn(new BigDecimal("5"));
        when(batches.lockAllByShopIdAndProductId(2L, 1L)).thenReturn(List.of(first, second));
        when(sales.save(any())).thenAnswer(i -> i.getArgument(0));
        when(items.save(any())).thenAnswer(i -> i.getArgument(0));
        when(allocations.save(any())).thenAnswer(i -> i.getArgument(0));

        service.create(owner, new SaleRequest(List.of(line(1L, "4", "25")), BigDecimal.ZERO, BigDecimal.ZERO, null));

        verify(allocations).save(argThat(a -> a.getAllocatedQuantity().compareTo(new BigDecimal("2")) == 0
                && a.getUnitCost().compareTo(new BigDecimal("8.00")) == 0));
        verify(allocations).save(argThat(a -> a.getAllocatedQuantity().compareTo(new BigDecimal("2")) == 0
                && a.getUnitCost().compareTo(new BigDecimal("12.00")) == 0));
        assertEquals(new BigDecimal("0"), first.getQuantity());
        assertEquals(new BigDecimal("1"), second.getQuantity());
        verify(items).save(argThat(i -> i.getCostOfGoodsSold().compareTo(new BigDecimal("40.0000")) == 0));
    }
}
