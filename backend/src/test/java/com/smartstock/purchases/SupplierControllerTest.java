package com.smartstock.purchases;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.config.JwtConfiguration;
import com.smartstock.config.SecurityConfig;
import com.smartstock.entities.Shop;
import com.smartstock.entities.Supplier;
import com.smartstock.repositories.ShopRepository;
import com.smartstock.repositories.SupplierRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SupplierController.class)
@Import({SecurityConfig.class, JwtConfiguration.class})
class SupplierControllerTest {
    private static final ShopOwnerPrincipal OWNER = new ShopOwnerPrincipal(10L, 100L);
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean SupplierRepository suppliers;
    @MockitoBean ShopRepository shops;
    @MockitoBean PurchaseService purchases;
    @MockitoBean SupplierStatusService supplierStatus;

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("smartstock.jwt.secret", com.smartstock.auth.AuthTestSecret::value);
    }

    @Test
    void supplierApiRequiresAuthenticationAndListsOnlyClaimShop() throws Exception {
        mvc.perform(get("/api/v1/suppliers")).andExpect(status().isUnauthorized());
        when(suppliers.findAllByShop_IdOrderByNameAsc(100L)).thenReturn(List.of());
        mvc.perform(get("/api/v1/suppliers").queryParam("shopId", "200")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        verify(suppliers).findAllByShop_IdOrderByNameAsc(100L);
    }

    @Test
    void createValidatesSupplierDataAndDoesNotAcceptClientShopId() throws Exception {
        Shop shop = new Shop("Corner shop", "Pune");
        when(shops.findByIdAndOwner_Id(100L, 10L)).thenReturn(Optional.of(shop));
        when(suppliers.findAllByShop_IdOrderByNameAsc(100L)).thenReturn(List.of());
        when(suppliers.save(any(Supplier.class))).thenAnswer(call -> call.getArgument(0));
        mvc.perform(post("/api/v1/suppliers").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"shopId":200,"name":"Aarav Foods","contactPerson":"Aarav Mehta",
                                "phoneNumber":"9876543210","emailAddress":"aarav@example.com",
                                "fullAddress":"12 Main Road","city":"Pune","state":"Maharashtra",
                                "pinCode":"411001","productsSupplied":"Rice","paymentTerms":"30 Days",
                                "additionalNotes":""}"""))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Aarav Foods"))
                .andExpect(jsonPath("$.shopId").doesNotExist()).andExpect(jsonPath("$.active").value(true));
        mvc.perform(post("/api/v1/suppliers").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\",\"phoneNumber\":\"bad\"}"))
                .andExpect(status().isBadRequest());
        when(suppliers.existsByShop_IdAndNameIgnoreCase(100L, "Aarav Foods")).thenReturn(true);
        mvc.perform(post("/api/v1/suppliers").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Aarav Foods","contactPerson":"Aarav Mehta",
                                "phoneNumber":"9876543210","emailAddress":"aarav@example.com",
                                "city":"Pune","state":"Maharashtra","pinCode":"411001"}
                                """))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_SUPPLIER"));
    }

    @Test
    void statusAndHistoryAreShopScopedAndPaginated() throws Exception {
        Supplier supplier = new Supplier(new Shop("Corner shop", "Pune"), "Local Supplier");
        org.springframework.test.util.ReflectionTestUtils.setField(supplier, "id", 44L);
        when(suppliers.findByShop_IdAndId(100L, 44L)).thenReturn(Optional.of(supplier));
        when(suppliers.findAllByShop_IdOrderByNameAsc(100L)).thenReturn(List.of(supplier));
        when(suppliers.save(any(Supplier.class))).thenAnswer(call -> call.getArgument(0));
        when(supplierStatus.setActive(eq(OWNER), eq(44L), eq(false))).thenAnswer(call -> {
            supplier.setActive(false);
            return supplier;
        });
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/suppliers/44")
                        .header("Authorization", bearer()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Local Supplier Updated","contactPerson":"Ravi Kumar",
                                "phoneNumber":"9876543210","emailAddress":"ravi@example.com",
                                "fullAddress":"12 Main Road","city":"Pune","state":"Maharashtra",
                                "pinCode":"411001","productsSupplied":"Rice","paymentTerms":"30 Days",
                                "additionalNotes":"Updated"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Local Supplier Updated"));
        mvc.perform(patch("/api/v1/suppliers/44/status").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        when(purchases.listSupplierHistory(eq(OWNER), eq(44L), any())).thenReturn(org.springframework.data.domain.Page.empty());
        mvc.perform(get("/api/v1/suppliers/44/purchases").queryParam("page", "1").queryParam("size", "10")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(get("/api/v1/suppliers/44/purchases").queryParam("size", "101")
                        .header("Authorization", bearer()))
                .andExpect(status().isBadRequest());
        when(suppliers.findByShop_IdAndId(100L, 999L)).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/suppliers/999").header("Authorization", bearer()))
                .andExpect(status().isNotFound());
    }

    private String bearer() {
        Instant now = Instant.now();
        return "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("smartstock-api").subject("10").issuedAt(now.minusSeconds(1))
                        .expiresAt(now.plusSeconds(600)).claim("shop_id", 100).build())).getTokenValue();
    }
}
