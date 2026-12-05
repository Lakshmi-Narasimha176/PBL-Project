package com.smartstock.desktop.supplier;

import com.smartstock.desktop.supplier.data.MockSupplierRepository;
import com.smartstock.desktop.supplier.model.Supplier;
import com.smartstock.desktop.supplier.model.SupplierDraft;
import com.smartstock.desktop.supplier.model.SupplierStatus;
import com.smartstock.desktop.supplier.model.SupplierStatistics;
import com.smartstock.desktop.supplier.service.SupplierService;
import com.smartstock.desktop.supplier.service.SupplierValidationException;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SupplierServiceTest {
    private final SupplierService service = new SupplierService(new MockSupplierRepository(
            java.util.List.of()));

    @Test
    void createsSupplierAndUpdatesStatistics() {
        Supplier supplier = service.create(validDraft("Zenith Wholesale"));

        assertEquals("Zenith Wholesale", supplier.companyName());
        assertEquals(SupplierStatus.ACTIVE, supplier.status());
        SupplierStatistics statistics = service.statistics();
        assertEquals(1, statistics.totalSuppliers());
        assertEquals(1, statistics.activeSuppliers());
        assertEquals(0, statistics.inactiveSuppliers());
    }

    @Test
    void requiredFieldsAreReportedAtFieldLevel() {
        SupplierDraft draft = new SupplierDraft("", "", "", "", "", "", "", "", "", "30 Days", "");

        Map<String, String> errors = service.validate(draft, null);

        assertTrue(errors.containsKey("companyName"));
        assertTrue(errors.containsKey("contactPerson"));
        assertTrue(errors.containsKey("phoneNumber"));
        assertTrue(errors.containsKey("emailAddress"));
        assertTrue(errors.containsKey("city"));
        assertTrue(errors.containsKey("state"));
        assertTrue(errors.containsKey("pinCode"));
    }

    @Test
    void rejectsInvalidPhoneEmailAndPinCode() {
        SupplierDraft draft = new SupplierDraft(
                "Valid Name", "Valid Contact", "12345", "not-an-email",
                "Address", "Pune", "Maharashtra", "12A345", "Goods", "30 Days", "");

        Map<String, String> errors = service.validate(draft, null);

        assertTrue(errors.containsKey("phoneNumber"));
        assertTrue(errors.containsKey("emailAddress"));
        assertTrue(errors.containsKey("pinCode"));
    }

    @Test
    void preventsDuplicateSupplierNamesCaseInsensitively() {
        service.create(validDraft("Harbour Traders"));

        assertThrows(SupplierValidationException.class,
                () -> service.create(validDraft("  harbour traders  ")));
    }

    @Test
    void searchIsByCompanyNameAndAlphabetical() {
        service.create(validDraft("Zeta Supplies"));
        service.create(validDraft("Alpha Traders"));
        service.create(validDraft("Beta Wholesale"));

        var results = service.search("a", null);

        assertEquals("Alpha Traders", results.get(0).companyName());
        assertEquals("Zeta Supplies", results.get(results.size() - 1).companyName());
        assertTrue(results.stream().allMatch(supplier ->
                supplier.companyName().toLowerCase().contains("a")));
    }

    @Test
    void filtersActiveAndInactiveSuppliers() {
        Supplier active = service.create(validDraft("Active Supply"));
        Supplier inactive = service.create(validDraft("Inactive Supply"));
        service.deactivate(inactive.id(), true);

        assertEquals(1, service.search("", SupplierStatus.ACTIVE).size());
        assertEquals(1, service.search("", SupplierStatus.INACTIVE).size());
        assertEquals(SupplierStatus.ACTIVE, active.status());
    }

    @Test
    void editsSupplierAndUpdatesValues() {
        Supplier original = service.create(validDraft("Old Name"));
        SupplierDraft edited = validDraft("New Name");

        Supplier updated = service.edit(original.id(), edited);

        assertEquals(original.id(), updated.id());
        assertEquals("New Name", updated.companyName());
        assertEquals(original.status(), updated.status());
        assertEquals(original.addedDate(), updated.addedDate());
    }

    @Test
    void deactivationRequiresConfirmationAndPreservesRecord() {
        Supplier supplier = service.create(validDraft("Retained Supplier"));

        assertFalse(service.deactivate(supplier.id(), false));
        assertEquals(SupplierStatus.ACTIVE,
                service.findById(supplier.id()).status());
        assertTrue(service.deactivate(supplier.id(), true));
        assertEquals(SupplierStatus.INACTIVE,
                service.findById(supplier.id()).status());
    }

    @Test
    void reactivatesInactiveSupplier() {
        Supplier supplier = service.create(validDraft("Seasonal Supplier"));
        service.deactivate(supplier.id(), true);

        Supplier reactivated = service.reactivate(supplier.id());

        assertEquals(SupplierStatus.ACTIVE, reactivated.status());
    }

    @Test
    void deletesOnlyInactiveSupplierWithoutPurchaseHistory() {
        Supplier inactive = service.create(validDraft("Safe to Remove"));
        service.deactivate(inactive.id(), true);
        assertTrue(service.canDelete(inactive.id()));
        assertTrue(service.delete(inactive.id(), true));
        assertEquals(0, service.statistics().totalSuppliers());

        Supplier active = service.create(validDraft("Keep Active"));
        assertFalse(service.canDelete(active.id()));
        assertThrows(IllegalStateException.class,
                () -> service.delete(active.id(), true));
    }

    @Test
    void emptySupplierListHasZeroDashboardStatistics() {
        SupplierStatistics statistics = service.statistics();

        assertEquals(0, statistics.totalSuppliers());
        assertEquals(0, statistics.activeSuppliers());
        assertEquals(0, statistics.inactiveSuppliers());
        assertEquals(0, statistics.suppliersWithPendingPayments());
        assertTrue(service.recentlyAdded(5).isEmpty());
    }

    private static SupplierDraft validDraft(String companyName) {
        return new SupplierDraft(
                companyName,
                "Ravi Kumar",
                "9876543210",
                "ravi@example.com",
                "12 Main Road",
                "Pune",
                "Maharashtra",
                "411001",
                "Groceries",
                "30 Days",
                "Demo supplier");
    }
}
