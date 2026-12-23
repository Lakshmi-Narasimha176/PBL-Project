package com.smartstock.auth;

import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.ShopOwnerRepository;
import com.smartstock.repositories.ShopRepository;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

@Service
public class ShopOwnerAuthService {
    private static final String INVALID_ACCOUNT_PASSWORD = "invalid-account-" + UUID.randomUUID();

    private final ShopRepository shopRepository;
    private final ShopOwnerRepository shopOwnerRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final String invalidAccountPasswordHash;

    public ShopOwnerAuthService(
            ShopRepository shopRepository,
            ShopOwnerRepository shopOwnerRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService) {
        this.shopRepository = shopRepository;
        this.shopOwnerRepository = shopOwnerRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.invalidAccountPasswordHash = passwordEncoder.encode(INVALID_ACCOUNT_PASSWORD);
    }

    @Transactional
    public AuthResponse register(RegisterOwnerRequest request) {
        if (!request.password().equals(request.passwordConfirmation())) {
            throw new RegistrationException("Password and confirmation do not match.");
        }
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new RegistrationException("Password must not exceed 72 UTF-8 bytes.");
        }

        String email = normalizeEmail(request.email());
        if (shopOwnerRepository.existsByEmail(email)) {
            throw new DuplicateOwnerEmailException();
        }

        Shop shop = shopRepository.save(new Shop(request.shopName().trim(), request.shopLocation().trim()));
        ShopOwner owner = new ShopOwner(
                shop,
                request.ownerName().trim(),
                email,
                passwordEncoder.encode(request.password()));
        owner = shopOwnerRepository.saveAndFlush(owner);
        return createResponse(owner);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        Optional<ShopOwner> owner = shopOwnerRepository.findByEmail(email);
        String password = request.password();
        boolean withinEncoderLimit = password.getBytes(StandardCharsets.UTF_8).length <= 72;
        boolean validPassword = owner
                .map(account -> withinEncoderLimit
                        && passwordEncoder.matches(password, account.getPasswordHash()))
                .orElseGet(() -> passwordEncoder.matches(
                        withinEncoderLimit ? password : INVALID_ACCOUNT_PASSWORD,
                        invalidAccountPasswordHash));
        if (owner.isEmpty() || !validPassword) {
            throw new InvalidCredentialsException();
        }
        return createResponse(owner.orElseThrow());
    }

    @Transactional
    public AuthResponse loginWithGoogle(GoogleIdentity identity) {
        String email = normalizeEmail(identity.email());
        ShopOwner owner = shopOwnerRepository.findByGoogleSubject(identity.subject()).orElse(null);
        if (owner != null && !owner.getEmail().equalsIgnoreCase(email)) {
            throw new InvalidCredentialsException();
        }
        if (owner == null) {
            owner = shopOwnerRepository.findByEmail(email).orElseThrow(InvalidCredentialsException::new);
            if (owner.getGoogleSubject() != null && !owner.getGoogleSubject().equals(identity.subject())) {
                throw new InvalidCredentialsException();
            }
            if (owner.getGoogleSubject() == null) {
                owner.linkGoogleSubject(identity.subject());
                owner = shopOwnerRepository.saveAndFlush(owner);
            }
        }
        return createResponse(owner);
    }

    @Transactional
    public AuthResponse linkGoogle(ShopOwnerPrincipal principal, GoogleIdentity identity) {
        ShopOwner owner = shopOwnerRepository.findByIdAndShop_Id(principal.ownerId(), principal.shopId())
                .orElseThrow(InvalidCredentialsException::new);
        if (!owner.getEmail().equalsIgnoreCase(normalizeEmail(identity.email()))) {
            throw new InvalidCredentialsException();
        }
        Optional<ShopOwner> linkedOwner = shopOwnerRepository.findByGoogleSubject(identity.subject());
        if (linkedOwner.isPresent() && !linkedOwner.get().getId().equals(owner.getId())) {
            throw new InvalidCredentialsException();
        }
        owner.linkGoogleSubject(identity.subject());
        return createResponse(shopOwnerRepository.saveAndFlush(owner));
    }

    @Transactional(readOnly = true)
    public CurrentUserResponse currentUser(ShopOwnerPrincipal principal) {
        ShopOwner owner = shopOwnerRepository.findByIdAndShop_Id(principal.ownerId(), principal.shopId())
                .orElseThrow(InvalidCredentialsException::new);
        Shop shop = owner.getShop();
        return new CurrentUserResponse(
                owner.getId(),
                owner.getOwnerName(),
                owner.getEmail(),
                shop.getId(),
                shop.getName(),
                shop.getLocation());
    }

    @Transactional(readOnly = true)
    public ShopProfileResponse getProfile(ShopOwnerPrincipal principal) {
        ShopOwner owner = shopOwnerRepository.findByIdAndShop_Id(principal.ownerId(), principal.shopId())
                .orElseThrow(InvalidCredentialsException::new);
        Shop shop = owner.getShop();
        return toShopProfileResponse(owner, shop);
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public ShopProfileResponse updateProfile(ShopOwnerPrincipal principal, UpdateProfileRequest request) {
        ShopOwner owner = shopOwnerRepository.findByIdAndShop_Id(principal.ownerId(), principal.shopId())
                .orElseThrow(InvalidCredentialsException::new);
        Shop shop = shopRepository.findByIdAndOwner_Id(owner.getShop().getId(), owner.getId())
                .orElseThrow(InvalidCredentialsException::new);

        // Update shop fields
        shop.setName(request.shopName().trim());
        if (request.shopLocation() != null && !request.shopLocation().isBlank()) {
            shop.setLocation(request.shopLocation().trim());
        }
        shop.setPhoneNumber(trimOrNull(request.phoneNumber()));
        shop.setEmailAddress(trimOrNull(request.emailAddress()));
        shop.setShopCategory(trimOrNull(request.shopCategory()));
        shop.setFullAddress(trimOrNull(request.fullAddress()));
        shop.setCity(trimOrNull(request.city()));
        shop.setState(trimOrNull(request.state()));
        shop.setPinCode(trimOrNull(request.pinCode()));
        shopRepository.save(shop);

        // Update owner name
        owner.setOwnerName(request.ownerName().trim());
        shopOwnerRepository.save(owner);

        return toShopProfileResponse(owner, shop);
    }

    private static ShopProfileResponse toShopProfileResponse(ShopOwner owner, Shop shop) {
        return new ShopProfileResponse(
                owner.getId(),
                owner.getOwnerName(),
                owner.getEmail(),
                shop.getId(),
                shop.getName(),
                shop.getLocation(),
                shop.getPhoneNumber(),
                shop.getEmailAddress(),
                shop.getShopCategory(),
                shop.getFullAddress(),
                shop.getCity(),
                shop.getState(),
                shop.getPinCode());
    }

    private static String trimOrNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private AuthResponse createResponse(ShopOwner owner) {
        IssuedAccessToken token = jwtTokenService.issue(owner);
        Shop shop = owner.getShop();
        return new AuthResponse(
                token.value(),
                "Bearer",
                token.expiresAt(),
                owner.getId(),
                owner.getOwnerName(),
                owner.getEmail(),
                shop.getId(),
                shop.getName(),
                shop.getLocation());
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
