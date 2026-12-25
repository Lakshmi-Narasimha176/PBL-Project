package com.smartstock.settings;

import com.smartstock.auth.DuplicateOwnerEmailException;
import com.smartstock.auth.InvalidCredentialsException;
import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.ShopOwnerRepository;
import com.smartstock.repositories.ShopRepository;
import java.util.Locale;
import java.time.ZoneId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShopProfileService {
    private final ShopOwnerRepository owners;
    private final ShopRepository shops;
    private final org.springframework.web.client.RestClient geocoder;
    private static final java.util.concurrent.atomic.AtomicLong LAST_GEOCODE = new java.util.concurrent.atomic.AtomicLong();

    @org.springframework.beans.factory.annotation.Autowired
    public ShopProfileService(ShopOwnerRepository owners, ShopRepository shops,
            @org.springframework.beans.factory.annotation.Value("${smartstock.geocoding.base-url:https://nominatim.openstreetmap.org}") String geocodingBaseUrl,
            @org.springframework.beans.factory.annotation.Value("${smartstock.geocoding.user-agent:SmartStock/1.0 locality lookup}") String geocodingUserAgent) {
        this.owners = owners;
        this.shops = shops;
        this.geocoder = org.springframework.web.client.RestClient.builder()
                .baseUrl(geocodingBaseUrl)
                .defaultHeader("User-Agent", geocodingUserAgent)
                .requestFactory(com.smartstock.config.ExternalServiceHttp.boundedRequestFactory())
                .build();
    }

    public ShopProfileService(ShopOwnerRepository owners, ShopRepository shops) {
        this(owners,shops,"https://nominatim.openstreetmap.org","SmartStock/1.0 locality lookup");
    }

    @Transactional
    public ShopProfileResponse detectLocation(ShopOwnerPrincipal principal) {
        ShopOwner owner = findOwner(principal);
        Shop shop = owner.getShop();
        if (shop.getLatitude() != null && shop.getLongitude() != null) return response(owner);
        synchronized (LAST_GEOCODE) {
            long now=System.currentTimeMillis(); long next=LAST_GEOCODE.get()+1100;
            if(now<next) try { Thread.sleep(next-now); } catch(InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new IllegalStateException("Location lookup was interrupted."); }
            LAST_GEOCODE.set(System.currentTimeMillis());
        }
        String query=shop.geocodingQuery();
        try {
            java.util.List<java.util.Map<String,Object>> results=geocoder.get()
                    .uri(uri -> uri.path("/search").queryParam("format","jsonv2").queryParam("addressdetails",1).queryParam("limit",1).queryParam("q",query).build())
                    .retrieve().body(new org.springframework.core.ParameterizedTypeReference<>() {});
            if(results==null||results.isEmpty()) throw new IllegalArgumentException("No location match was found. Set the market area manually.");
            java.util.Map<String,Object> result=results.getFirst();
            java.math.BigDecimal latitude=new java.math.BigDecimal(result.get("lat").toString());
            java.math.BigDecimal longitude=new java.math.BigDecimal(result.get("lon").toString());
            @SuppressWarnings("unchecked") java.util.Map<String,Object> address=(java.util.Map<String,Object>)result.getOrDefault("address",java.util.Map.of());
            String area=java.util.stream.Stream.of("neighbourhood","suburb","quarter","village","town","city_district","city")
                    .map(address::get).filter(java.util.Objects::nonNull).map(Object::toString).findFirst().orElse(null);
            shop.setDetectedLocation(latitude,longitude,area); shops.save(shop); return response(owner);
        } catch(org.springframework.web.client.RestClientException failure) {
            throw new IllegalStateException("Location lookup is temporarily unavailable. Enter the market area manually.");
        }
    }

    @Transactional(readOnly = true)
    public ShopProfileResponse current(ShopOwnerPrincipal principal) {
        return response(findOwner(principal));
    }

    @Transactional
    public ShopProfileResponse update(ShopOwnerPrincipal principal, UpdateShopProfileRequest request) {
        ShopOwner owner = findOwner(principal);
        String email = request.emailAddress().trim().toLowerCase(Locale.ROOT);
        if (!owner.getEmail().equals(email) && owners.existsByEmail(email)) {
            throw new DuplicateOwnerEmailException();
        }

        Shop shop = owner.getShop();
        shop.updateProfile(
                request.shopName().trim(),
                request.fullAddress().trim(),
                request.shopCategory() == null ? "" : request.shopCategory().trim(),
                request.phoneNumber().trim(),
                request.city().trim(),
                request.state().trim(),
                request.pinCode().trim());
        String timezone = request.timezone() == null || request.timezone().isBlank() ? "Asia/Kolkata" : request.timezone().trim();
        try { ZoneId.of(timezone); } catch (java.time.DateTimeException invalid) {
            throw new IllegalArgumentException("Choose a valid IANA timezone.");
        }
        shop.updateMarketProfile(request.marketArea() == null || request.marketArea().isBlank() ? null : request.marketArea().trim(), timezone);
        owner.updateProfile(request.ownerName().trim(), email);
        shops.save(shop);
        owners.save(owner);
        return response(owner);
    }

    private ShopOwner findOwner(ShopOwnerPrincipal principal) {
        return owners.findByIdAndShop_Id(principal.ownerId(), principal.shopId())
                .orElseThrow(InvalidCredentialsException::new);
    }

    private static ShopProfileResponse response(ShopOwner owner) {
        Shop shop = owner.getShop();
        return new ShopProfileResponse(
                owner.getId(),
                owner.getOwnerName(),
                owner.getEmail(),
                shop.getId(),
                shop.getName(),
                shop.getPhoneNumber(),
                shop.getShopCategory(),
                shop.getLocation(),
                shop.getCity(),
                shop.getState(),
                shop.getPinCode(), shop.getMarketArea(), shop.getTimezone(), shop.getLatitude(), shop.getLongitude());
    }
}
