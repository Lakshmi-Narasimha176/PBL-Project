package com.smartstock.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.ShopOwnerRepository;
import com.smartstock.repositories.ShopRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class ShopOwnerAuthServiceTest {
    @Mock
    private ShopRepository shopRepository;

    @Mock
    private ShopOwnerRepository shopOwnerRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtTokenService jwtTokenService;

    @Captor
    private ArgumentCaptor<ShopOwner> ownerCaptor;

    private ShopOwnerAuthService authService;

    @BeforeEach
    void createService() {
        when(passwordEncoder.encode(anyString())).thenAnswer(
                invocation -> "encoded-" + invocation.getArgument(0, String.class));
        authService = new ShopOwnerAuthService(
                shopRepository, shopOwnerRepository, passwordEncoder, jwtTokenService);
    }

    @Test
    void registrationCreatesOwnedShopAndStoresOnlyPasswordHash() {
        when(shopRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(shopOwnerRepository.existsByEmail("owner@example.com")).thenReturn(false);
        when(shopOwnerRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(jwtTokenService.issue(any())).thenReturn(
                new IssuedAccessToken("test-token", Instant.parse("2026-01-01T00:15:00Z")));

        AuthResponse response = authService.register(validRegistration());

        verify(shopOwnerRepository).saveAndFlush(ownerCaptor.capture());
        ShopOwner savedOwner = ownerCaptor.getValue();
        assertEquals("Owner Name", savedOwner.getOwnerName());
        assertEquals("owner@example.com", savedOwner.getEmail());
        assertEquals("encoded-StrongPassword1!", savedOwner.getPasswordHash());
        assertEquals("Corner Shop", savedOwner.getShop().getName());
        assertEquals("test-token", response.accessToken());
        assertTrue(savedOwner.getPasswordHash().startsWith("encoded-"));
    }

    @Test
    void registrationStoresAPasswordHashThatMatchesTheSubmittedPassword() {
        PasswordEncoder bcrypt = new BCryptPasswordEncoder(4);
        ShopOwnerAuthService service = new ShopOwnerAuthService(
                shopRepository, shopOwnerRepository, bcrypt, jwtTokenService);
        when(shopOwnerRepository.existsByEmail("owner@example.com")).thenReturn(false);
        when(shopRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(shopOwnerRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(jwtTokenService.issue(any())).thenReturn(
                new IssuedAccessToken("test-token", Instant.parse("2026-01-01T00:15:00Z")));

        service.register(validRegistration());

        verify(shopOwnerRepository).saveAndFlush(ownerCaptor.capture());
        String passwordHash = ownerCaptor.getValue().getPasswordHash();
        assertTrue(passwordHash.startsWith("$2"));
        assertTrue(bcrypt.matches("StrongPassword1!", passwordHash));
    }

    @Test
    void googleLoginCreatesShopOwnerForNewVerifiedGoogleEmail() {
        when(shopOwnerRepository.findByEmail("google@example.com")).thenReturn(Optional.empty());
        when(shopRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(shopOwnerRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(jwtTokenService.issue(any())).thenReturn(
                new IssuedAccessToken("google-token", Instant.parse("2026-01-01T00:15:00Z")));

        AuthResponse response = authService.loginWithGoogle(
                " Google@Example.com ", "Google Owner", "Google Shop", "Market Road");

        verify(shopOwnerRepository).saveAndFlush(ownerCaptor.capture());
        ShopOwner savedOwner = ownerCaptor.getValue();
        assertEquals("Google Owner", savedOwner.getOwnerName());
        assertEquals("google@example.com", savedOwner.getEmail());
        assertEquals("Google Shop", savedOwner.getShop().getName());
        assertEquals("Market Road", savedOwner.getShop().getLocation());
        assertTrue(savedOwner.getPasswordHash().startsWith("encoded-"));
        assertEquals("google-token", response.accessToken());
    }

    @Test
    void googleLoginReusesExistingOwnerWithoutCreatingAnotherShop() {
        Shop shop = new Shop("Existing Shop", "Existing Location");
        ShopOwner owner = new ShopOwner(shop, "Existing Owner", "google@example.com", "stored-hash");
        when(shopOwnerRepository.findByEmail("google@example.com")).thenReturn(Optional.of(owner));
        when(jwtTokenService.issue(owner)).thenReturn(
                new IssuedAccessToken("existing-google-token", Instant.parse("2026-01-01T00:15:00Z")));

        AuthResponse response = authService.loginWithGoogle(
                "google@example.com", "Google Name", null, null);

        assertEquals("existing-google-token", response.accessToken());
        assertEquals("Existing Shop", response.shopName());
        verify(shopRepository, org.mockito.Mockito.never()).save(any());
        verify(shopOwnerRepository, org.mockito.Mockito.never()).saveAndFlush(any());
    }

    @Test
    void googleLoginRequiresShopDetailsForNewOwner() {
        when(shopOwnerRepository.findByEmail("new@example.com")).thenReturn(Optional.empty());

        assertThrows(GoogleAccountSetupRequiredException.class,
                () -> authService.loginWithGoogle("new@example.com", "New Owner", null, null));
    }

    @Test
    void registrationRejectsDuplicateEmailCaseInsensitively() {
        when(shopOwnerRepository.existsByEmail("owner@example.com")).thenReturn(true);

        assertThrows(DuplicateOwnerEmailException.class, () -> authService.register(validRegistration()));
    }

    @Test
    void registrationRejectsPasswordConfirmationMismatch() {
        RegisterOwnerRequest request = new RegisterOwnerRequest(
                "Corner Shop",
                "Main Street",
                "Owner Name",
                "owner@example.com",
                "StrongPassword1!",
                "OtherPassword1!");

        assertThrows(RegistrationException.class, () -> authService.register(request));
    }

    @Test
    void loginIssuesTokenForCorrectPassword() {
        Shop shop = new Shop("Corner Shop", "Main Street");
        ShopOwner owner = new ShopOwner(shop, "Owner Name", "owner@example.com", "stored-hash");
        when(shopOwnerRepository.findByEmail("owner@example.com")).thenReturn(Optional.of(owner));
        when(passwordEncoder.matches("StrongPassword1!", "stored-hash")).thenReturn(true);
        when(jwtTokenService.issue(owner)).thenReturn(
                new IssuedAccessToken("test-token", Instant.parse("2026-01-01T00:15:00Z")));

        AuthResponse response = authService.login(new LoginRequest(" OWNER@example.com ", "StrongPassword1!"));

        assertEquals("test-token", response.accessToken());
        verify(passwordEncoder).matches("StrongPassword1!", "stored-hash");
    }

    @Test
    void loginRejectsUnknownEmailWithGenericCredentialsError() {
        when(shopOwnerRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        assertThrows(
                InvalidCredentialsException.class,
                () -> authService.login(new LoginRequest("missing@example.com", "StrongPassword1!")));
    }

    private static RegisterOwnerRequest validRegistration() {
        return new RegisterOwnerRequest(
                " Corner Shop ",
                " Main Street ",
                " Owner Name ",
                " Owner@Example.com ",
                "StrongPassword1!",
                "StrongPassword1!");
    }
}
