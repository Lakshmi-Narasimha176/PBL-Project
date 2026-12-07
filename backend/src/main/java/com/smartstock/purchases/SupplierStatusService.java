package com.smartstock.purchases;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.PurchaseStatus;
import com.smartstock.entities.Supplier;
import com.smartstock.notifications.NotificationService;
import com.smartstock.repositories.PurchaseRepository;
import com.smartstock.repositories.SupplierRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SupplierStatusService {
    private static final List<PurchaseStatus> OPEN_STATUSES =
            List.of(PurchaseStatus.DRAFT, PurchaseStatus.ORDERED, PurchaseStatus.PARTIALLY_RECEIVED);
    private final SupplierRepository suppliers;
    private final PurchaseRepository purchases;
    private final NotificationService notifications;

    public SupplierStatusService(SupplierRepository suppliers, PurchaseRepository purchases,
            NotificationService notifications) {
        this.suppliers = suppliers;
        this.purchases = purchases;
        this.notifications = notifications;
    }

    @Transactional
    public Supplier setActive(ShopOwnerPrincipal owner, Long supplierId, boolean active) {
        Supplier supplier = suppliers.findByShop_IdAndId(owner.shopId(), supplierId)
                .orElseThrow(SupplierNotFoundException::new);
        boolean changed = supplier.isActive() != active;
        supplier.setActive(active);
        supplier = suppliers.save(supplier);
        if (changed && !active) {
            long open = purchases.countByShop_IdAndSupplier_IdAndStatusIn(owner.shopId(), supplierId, OPEN_STATUSES);
            if (open > 0) notifications.supplierDeactivated(
                    supplier.getShop(), supplierId, supplier.getName(), open);
        }
        return supplier;
    }
}
