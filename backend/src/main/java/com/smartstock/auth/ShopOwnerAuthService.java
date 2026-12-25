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

    @Transactional(readOnly = true)
    public AuthResponse loginWithGoogle(String verifiedEmail) {
        return shopOwnerRepository.findByEmail(normalizeEmail(verifiedEmail))
                .map(this::createResponse)
                .orElseThrow(GoogleAccountNotLinkedException::new);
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
