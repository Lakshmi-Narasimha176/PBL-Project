package com.smartstock.desktop.supplier.service;

import com.smartstock.desktop.supplier.data.MockSupplierRepository;
import com.smartstock.desktop.supplier.model.PurchaseRecord;
import com.smartstock.desktop.supplier.model.Supplier;
import com.smartstock.desktop.supplier.model.SupplierDraft;
import com.smartstock.desktop.supplier.model.SupplierStatistics;
import com.smartstock.desktop.supplier.model.SupplierStatus;
import javafx.collections.ObservableList;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

public final class SupplierService {
    private static final String PHONE_PATTERN = "^(?:\\+91[- ]?)?[6-9]\\d{9}$";
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}$",
                    Pattern.CASE_INSENSITIVE);
    private static final String PIN_CODE_PATTERN = "^[1-9]\\d{5}$";
    private final MockSupplierRepository repository;

    public SupplierService() {
        this(new MockSupplierRepository());
    }

    public SupplierService(MockSupplierRepository repository) {
        this.repository = Objects.requireNonNull(repository);
    }

    public ObservableList<Supplier> suppliers() {
        return repository.suppliers();
    }

    public List<Supplier> search(String companyName, SupplierStatus status) {
        String query = companyName == null ? "" : companyName.trim().toLowerCase(Locale.ROOT);
        return repository.suppliers().stream()
                .filter(supplier -> query.isEmpty()
                        || supplier.companyName().toLowerCase(Locale.ROOT).contains(query))
                .filter(supplier -> status == null || supplier.status() == status)
                .sorted(Comparator.comparing(Supplier::companyName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public Map<String, String> validate(SupplierDraft draft, String editingSupplierId) {
        Map<String, String> errors = new LinkedHashMap<>();
        requireText(errors, "companyName", draft.companyName(), "Supplier name is required.");
        requireText(errors, "contactPerson", draft.contactPerson(), "Contact person is required.");
        if (!draft.phoneNumber().trim().matches(PHONE_PATTERN)) {
            errors.put("phoneNumber", "Enter a valid 10-digit Indian mobile number.");
        }
        if (!EMAIL_PATTERN.matcher(draft.emailAddress().trim()).matches()) {
            errors.put("emailAddress", "Enter a valid email address.");
        }
        requireText(errors, "city", draft.city(), "City is required.");
        requireText(errors, "state", draft.state(), "State is required.");
        if (!draft.pinCode().trim().matches(PIN_CODE_PATTERN)) {
            errors.put("pinCode", "Enter a valid 6-digit Indian PIN code.");
        }
        if (!draft.companyName().isBlank()) {
            boolean duplicate = repository.suppliers().stream()
                    .filter(supplier -> !supplier.id().equals(editingSupplierId))
                    .anyMatch(supplier -> supplier.companyName().trim()
                            .equalsIgnoreCase(draft.companyName().trim()));
            if (duplicate) {
                errors.put("companyName", "A supplier with this company name already exists.");
            }
        }
        return Map.copyOf(errors);
    }

    public Supplier create(SupplierDraft draft) {
        validateOrThrow(draft, null);
        return repository.create(draft);
    }

    public Supplier edit(String id, SupplierDraft draft) {
        validateOrThrow(draft, id);
        return repository.update(id, draft);
    }

    public boolean deactivate(String id, boolean confirmed) {
        Supplier supplier = findById(id);
        if (!confirmed || supplier.status() == SupplierStatus.INACTIVE) {
            return false;
        }
        repository.setStatus(id, SupplierStatus.INACTIVE);
        return true;
    }

    public Supplier reactivate(String id) {
        return repository.setStatus(id, SupplierStatus.ACTIVE);
    }

    public boolean canDelete(String id) {
        Supplier supplier = findById(id);
        return supplier.status() == SupplierStatus.INACTIVE && supplier.purchaseHistory().isEmpty();
    }

    public boolean delete(String id, boolean confirmed) {
        Supplier supplier = findById(id);
        if (!confirmed) {
            return false;
        }
        if (!canDelete(id)) {
            throw new IllegalStateException("Only inactive suppliers without purchase history can be deleted");
        }
        return repository.delete(supplier.id());
    }

    public Supplier findById(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Supplier not found: " + id));
    }

    public SupplierStatistics statistics() {
        List<Supplier> suppliers = repository.suppliers();
        int active = (int) suppliers.stream().filter(supplier -> supplier.status() == SupplierStatus.ACTIVE).count();
        int inactive = suppliers.size() - active;
        int withPending = (int) suppliers.stream().filter(supplier -> supplier.purchaseHistory().stream()
                .anyMatch(purchase -> purchase.outstandingAmount().signum() > 0)).count();
        int purchaseCount = suppliers.stream().mapToInt(supplier -> supplier.purchaseHistory().size()).sum();
        BigDecimal totalValue = suppliers.stream().flatMap(supplier -> supplier.purchaseHistory().stream())
                .map(PurchaseRecord::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pendingAmount = suppliers.stream().flatMap(supplier -> supplier.purchaseHistory().stream())
                .map(PurchaseRecord::outstandingAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new SupplierStatistics(suppliers.size(), active, inactive, withPending,
                purchaseCount, totalValue, pendingAmount);
    }

    public List<Supplier> recentlyAdded(int limit) {
        if (limit < 0) {
            throw new IllegalArgumentException("Limit cannot be negative");
        }
        return repository.suppliers().stream()
                .sorted(Comparator.comparing(Supplier::addedDate).reversed().thenComparing(Supplier::id))
                .limit(limit)
                .toList();
    }

    private void validateOrThrow(SupplierDraft draft, String editingSupplierId) {
        Map<String, String> errors = validate(draft, editingSupplierId);
        if (!errors.isEmpty()) {
            throw new SupplierValidationException(errors);
        }
    }

    private static void requireText(Map<String, String> errors, String field, String value, String message) {
        if (value.isBlank()) {
            errors.put(field, message);
        }
    }
}
