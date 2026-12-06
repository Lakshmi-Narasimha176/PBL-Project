package com.smartstock.desktop.supplier.service;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.SupplierInfo;
import com.smartstock.desktop.api.SupplierPurchasePage;
import com.smartstock.desktop.api.SupplierRequest;
import com.smartstock.desktop.supplier.data.MockSupplierRepository;
import com.smartstock.desktop.supplier.model.PurchaseRecord;
import com.smartstock.desktop.supplier.model.Supplier;
import com.smartstock.desktop.supplier.model.SupplierDraft;
import com.smartstock.desktop.supplier.model.SupplierStatistics;
import com.smartstock.desktop.supplier.model.SupplierStatus;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/** Supplier use cases. The mock repository constructor is retained for isolated legacy UI tests only. */
public final class SupplierService {
    private static final String PHONE_PATTERN = "^(?:\\+91[- ]?)?[6-9]\\d{9}$";
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}$", Pattern.CASE_INSENSITIVE);
    private static final String PIN_CODE_PATTERN = "^[1-9]\\d{5}$";
    private final MockSupplierRepository testRepository;
    private final BackendApi api;
    private final ObservableList<Supplier> suppliers = FXCollections.observableArrayList();

    public SupplierService(MockSupplierRepository repository) {
        this.testRepository = Objects.requireNonNull(repository);
        this.api = null;
        suppliers.setAll(repository.suppliers());
    }

    public SupplierService(BackendApi api) {
        this.api = Objects.requireNonNull(api);
        this.testRepository = null;
    }

    public ObservableList<Supplier> suppliers() { return FXCollections.unmodifiableObservableList(suppliers); }
    public boolean isRemote() { return api != null; }

    public CompletableFuture<List<Supplier>> refresh() {
        if (api == null) return CompletableFuture.completedFuture(List.copyOf(suppliers));
        return api.listSuppliers().thenApply(rows -> {
            List<Supplier> mapped = rows.stream().map(this::map).toList();
            onFx(() -> suppliers.setAll(mapped));
            return mapped;
        });
    }

    public CompletableFuture<Supplier> details(String supplierId) {
        requireApi();
        long id = Long.parseLong(supplierId);
        return api.getSupplier(id).thenCombine(api.supplierPurchaseHistory(id, 0, 100), (info, history) -> {
            Supplier supplier = map(info, history);
            onFx(() -> upsert(supplier));
            return supplier;
        });
    }

    public CompletableFuture<Supplier> createRemote(SupplierDraft draft) {
        requireApi();
        validateOrThrow(draft, null);
        return api.createSupplier(toRequest(draft)).thenApply(info -> {
            Supplier supplier = map(info);
            onFx(() -> upsert(supplier));
            return supplier;
        });
    }

    public CompletableFuture<Supplier> editRemote(String id, SupplierDraft draft) {
        requireApi();
        validateOrThrow(draft, id);
        return api.updateSupplier(Long.parseLong(id), toRequest(draft)).thenApply(info -> {
            Supplier supplier = map(info);
            onFx(() -> upsert(supplier));
            return supplier;
        });
    }

    public CompletableFuture<Supplier> setActiveRemote(String id, boolean active) {
        requireApi();
        return api.setSupplierActive(Long.parseLong(id), active).thenApply(info -> {
            Supplier supplier = map(info);
            onFx(() -> upsert(supplier));
            return supplier;
        });
    }

    public List<Supplier> search(String companyName, SupplierStatus status) {
        String query = companyName == null ? "" : companyName.trim().toLowerCase(Locale.ROOT);
        return suppliers.stream().filter(s -> query.isEmpty() || s.companyName().toLowerCase(Locale.ROOT).contains(query))
                .filter(s -> status == null || s.status() == status)
                .sorted(Comparator.comparing(Supplier::companyName, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    public Map<String, String> validate(SupplierDraft draft, String editingSupplierId) {
        Map<String, String> errors = new LinkedHashMap<>();
        requireText(errors, "companyName", draft.companyName(), "Supplier name is required.");
        requireText(errors, "contactPerson", draft.contactPerson(), "Contact person is required.");
        if (!draft.phoneNumber().trim().matches(PHONE_PATTERN)) errors.put("phoneNumber", "Enter a valid 10-digit Indian mobile number.");
        if (!EMAIL_PATTERN.matcher(draft.emailAddress().trim()).matches()) errors.put("emailAddress", "Enter a valid email address.");
        requireText(errors, "city", draft.city(), "City is required.");
        requireText(errors, "state", draft.state(), "State is required.");
        if (!draft.pinCode().trim().matches(PIN_CODE_PATTERN)) errors.put("pinCode", "Enter a valid 6-digit Indian PIN code.");
        boolean duplicate = !draft.companyName().isBlank() && suppliers.stream()
                .filter(s -> !s.id().equals(editingSupplierId))
                .anyMatch(s -> s.companyName().trim().equalsIgnoreCase(draft.companyName().trim()));
        if (duplicate) errors.put("companyName", "A supplier with this company name already exists.");
        return Map.copyOf(errors);
    }

    // Synchronous methods are used only by existing isolated mock-based tests.
    public Supplier create(SupplierDraft draft) { requireTestRepository(); validateOrThrow(draft, null); Supplier s = testRepository.create(draft); suppliers.setAll(testRepository.suppliers()); return s; }
    public Supplier edit(String id, SupplierDraft draft) { requireTestRepository(); validateOrThrow(draft, id); Supplier s = testRepository.update(id, draft); suppliers.setAll(testRepository.suppliers()); return s; }
    public boolean deactivate(String id, boolean confirmed) { requireTestRepository(); Supplier s = findById(id); if (!confirmed || s.status() == SupplierStatus.INACTIVE) return false; testRepository.setStatus(id, SupplierStatus.INACTIVE); suppliers.setAll(testRepository.suppliers()); return true; }
    public Supplier reactivate(String id) { requireTestRepository(); Supplier s = testRepository.setStatus(id, SupplierStatus.ACTIVE); suppliers.setAll(testRepository.suppliers()); return s; }
    public boolean canDelete(String id) { if (testRepository == null) return false; Supplier s = findById(id); return s.status() == SupplierStatus.INACTIVE && s.purchaseHistory().isEmpty(); }
    public boolean delete(String id, boolean confirmed) { requireTestRepository(); Supplier s = findById(id); if (!confirmed) return false; if (!canDelete(id)) throw new IllegalStateException("Only inactive suppliers without purchase history can be deleted"); boolean removed = testRepository.delete(s.id()); suppliers.setAll(testRepository.suppliers()); return removed; }
    public Supplier findById(String id) { return suppliers.stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow(() -> new IllegalArgumentException("Supplier not found: " + id)); }

    public SupplierStatistics statistics() {
        int active = (int) suppliers.stream().filter(s -> s.status() == SupplierStatus.ACTIVE).count();
        int inactive = suppliers.size() - active;
        int withPending = (int) suppliers.stream().filter(s -> s.purchaseHistory().stream().anyMatch(p -> p.outstandingAmount().signum() > 0)).count();
        int count = suppliers.stream().mapToInt(s -> s.purchaseHistory().size()).sum();
        BigDecimal total = suppliers.stream().flatMap(s -> s.purchaseHistory().stream()).map(PurchaseRecord::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pending = suppliers.stream().flatMap(s -> s.purchaseHistory().stream()).map(PurchaseRecord::outstandingAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new SupplierStatistics(suppliers.size(), active, inactive, withPending, count, total, pending);
    }

    public List<Supplier> recentlyAdded(int limit) {
        if (limit < 0) throw new IllegalArgumentException("Limit cannot be negative");
        return suppliers.stream().sorted(Comparator.comparing(Supplier::addedDate).reversed().thenComparing(Supplier::id)).limit(limit).toList();
    }

    private Supplier map(SupplierInfo i) { return map(i, null); }
    private Supplier map(SupplierInfo i, SupplierPurchasePage history) {
        List<PurchaseRecord> records = history == null ? List.of() : history.content().stream().map(p -> {
            String products = p.items() == null ? "" : p.items().stream().map(SupplierPurchasePage.Item::productName).distinct().reduce((a,b) -> a + ", " + b).orElse("");
            BigDecimal quantity = p.items() == null ? BigDecimal.ZERO : p.items().stream()
                    .map(item -> item.quantity() == null ? BigDecimal.ZERO : item.quantity())
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            PurchaseRecord.PaymentStatus status = switch (p.paymentStatus()) { case "PAID" -> PurchaseRecord.PaymentStatus.PAID; case "PARTIAL" -> PurchaseRecord.PaymentStatus.PARTIAL; default -> PurchaseRecord.PaymentStatus.PENDING; };
            BigDecimal outstanding = status == PurchaseRecord.PaymentStatus.PENDING ? p.totalAmount() : BigDecimal.ZERO;
            return new PurchaseRecord(p.invoiceNumber() == null || p.invoiceNumber().isBlank() ? "PO-" + p.id() : p.invoiceNumber(),
                    p.purchasedAt() == null ? LocalDate.now() : p.purchasedAt().atZone(java.time.ZoneOffset.UTC).toLocalDate(),
                    products, quantity, p.totalAmount(), status, outstanding);
        }).toList();
        return new Supplier(Long.toString(i.id()), i.name(), safe(i.contactPerson()), safe(i.phoneNumber()), safe(i.emailAddress()),
                safe(i.fullAddress()), safe(i.city()), safe(i.state()), safe(i.pinCode()), safe(i.productsSupplied()),
                safe(i.paymentTerms()), safe(i.additionalNotes()), i.active() ? SupplierStatus.ACTIVE : SupplierStatus.INACTIVE,
                i.createdAt() == null ? LocalDate.now() : i.createdAt().atZone(java.time.ZoneOffset.UTC).toLocalDate(), records);
    }
    private static String safe(String s) { return s == null ? "" : s; }
    private static SupplierRequest toRequest(SupplierDraft d) { return new SupplierRequest(d.companyName(), d.contactPerson(), d.phoneNumber(), d.emailAddress(), d.fullAddress(), d.city(), d.state(), d.pinCode(), d.productsSupplied(), d.paymentTerms(), d.additionalNotes()); }
    private void upsert(Supplier supplier) { suppliers.removeIf(s -> s.id().equals(supplier.id())); suppliers.add(supplier); }
    private static void onFx(Runnable r) { try { if (Platform.isFxApplicationThread()) r.run(); else Platform.runLater(r); } catch (IllegalStateException noToolkit) { r.run(); } }
    private void validateOrThrow(SupplierDraft d, String id) { Map<String,String> errors=validate(d,id); if(!errors.isEmpty()) throw new SupplierValidationException(errors); }
    private void requireApi() { if (api == null) throw new IllegalStateException("Remote supplier API is not configured."); }
    private void requireTestRepository() { if (testRepository == null) throw new IllegalStateException("Use the asynchronous supplier API operation."); }
    private static void requireText(Map<String,String> errors,String field,String value,String message) { if(value.isBlank()) errors.put(field,message); }
}
