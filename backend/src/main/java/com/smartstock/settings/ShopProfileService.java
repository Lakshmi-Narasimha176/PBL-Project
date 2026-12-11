package com.smartstock.settings;

import com.smartstock.auth.DuplicateOwnerEmailException;
import com.smartstock.auth.InvalidCredentialsException;
import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.ShopOwnerRepository;
import com.smartstock.repositories.ShopRepository;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShopProfileService {
    private final ShopOwnerRepository owners;
    private final ShopRepository shops;

    public ShopProfileService(ShopOwnerRepository owners, ShopRepository shops) {
        this.owners = owners;
        this.shops = shops;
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
                shop.getPinCode());
    }
}
