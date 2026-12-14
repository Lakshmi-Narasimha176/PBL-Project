package com.smartstock.market;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.Product;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import java.util.LinkedHashSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Daily official AGMARKNET refresh for shops with mapped commodities and a Data.gov.in key. */
@Component
@ConditionalOnProperty(name = "smartstock.market.agmarknet-dedicated-refresh.enabled", havingValue = "true")
public class AgmarknetRefreshScheduler {
    private static final Logger log = LoggerFactory.getLogger(AgmarknetRefreshScheduler.class);
    private final ShopOwnerRepository owners;
    private final ProductRepository products;
    private final MarketPriceService marketPrices;

    public AgmarknetRefreshScheduler(ShopOwnerRepository owners, ProductRepository products,
            MarketPriceService marketPrices) {
        this.owners = owners;
        this.products = products;
        this.marketPrices = marketPrices;
    }

    @Scheduled(cron = "${smartstock.market.agmarknet-refresh-cron:0 35 4 * * *}", zone = "Asia/Kolkata")
    public void refreshMappedShopCommodities() {
        if (!marketPrices.agmarknetConfigured()) return;
        int index = 0;
        Page<ShopOwner> page;
        do {
            page = owners.findAllWithShop(PageRequest.of(index++, 50));
            for (ShopOwner owner : page.getContent()) refreshShop(owner);
        } while (page.hasNext());
    }

    private void refreshShop(ShopOwner owner) {
        if (owner.getShop() == null || owner.getShop().getId() == null || owner.getId() == null) return;
        String state = clean(owner.getShop().getState());
        String district = clean(owner.getShop().getCity());
        if (state == null || district == null) return;
        var commodities = products.findAllByShop_IdOrderByNameAsc(owner.getShop().getId()).stream()
                .filter(Product::isActive).map(Product::getMarketCommodity).map(AgmarknetRefreshScheduler::clean)
                .filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        for (String commodity : commodities) {
            try {
                marketPrices.syncAgmarknet(new ShopOwnerPrincipal(owner.getId(), owner.getShop().getId()),
                        state, district, commodity);
            } catch (RuntimeException failure) {
                log.warn("AGMARKNET refresh failed for shop {} and commodity {}", owner.getShop().getId(), commodity,
                        failure);
            }
        }
    }

    private static String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
