package com.smartstock.desktop.supplier.data;

import com.smartstock.desktop.supplier.model.PurchaseRecord;
import com.smartstock.desktop.supplier.model.Supplier;
import com.smartstock.desktop.supplier.model.SupplierDraft;
import com.smartstock.desktop.supplier.model.SupplierStatus;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public final class MockSupplierRepository {
    private final ObservableList<Supplier> suppliers;
    private final ObservableList<Supplier> observableSuppliers;
    private long nextId;

    public MockSupplierRepository() {
        this(createMockSuppliers());
    }

    public MockSupplierRepository(List<Supplier> initialSuppliers) {
        suppliers = FXCollections.observableArrayList(initialSuppliers);
        observableSuppliers = FXCollections.unmodifiableObservableList(suppliers);
        nextId = suppliers.stream()
                .map(Supplier::id)
                .map(id -> id.replace("SUP-", ""))
                .filter(value -> value.matches("\\d+"))
                .mapToLong(Long::parseLong)
                .max()
                .orElse(1000) + 1;
    }

    public ObservableList<Supplier> suppliers() {
        return observableSuppliers;
    }

    public Optional<Supplier> findById(String id) {
        return suppliers.stream().filter(supplier -> supplier.id().equals(id)).findFirst();
    }

    public Supplier create(SupplierDraft draft) {
        Supplier supplier = new Supplier(
                "SUP-" + String.format("%04d", nextId++),
                draft.companyName().trim(),
                draft.contactPerson().trim(),
                draft.phoneNumber().trim(),
                draft.emailAddress().trim(),
                draft.fullAddress().trim(),
                draft.city().trim(),
                draft.state().trim(),
                draft.pinCode().trim(),
                draft.productsSupplied().trim(),
                draft.paymentTerms().trim(),
                draft.additionalNotes().trim(),
                SupplierStatus.ACTIVE,
                LocalDate.now(),
                List.of());
        suppliers.add(supplier);
        return supplier;
    }

    public Supplier update(String id, SupplierDraft draft) {
        Supplier existing = requireSupplier(id);
        Supplier updated = new Supplier(
                existing.id(),
                draft.companyName().trim(),
                draft.contactPerson().trim(),
                draft.phoneNumber().trim(),
                draft.emailAddress().trim(),
                draft.fullAddress().trim(),
                draft.city().trim(),
                draft.state().trim(),
                draft.pinCode().trim(),
                draft.productsSupplied().trim(),
                draft.paymentTerms().trim(),
                draft.additionalNotes().trim(),
                existing.status(),
                existing.addedDate(),
                existing.purchaseHistory());
        suppliers.set(suppliers.indexOf(existing), updated);
        return updated;
    }

    public Supplier setStatus(String id, SupplierStatus status) {
        Supplier existing = requireSupplier(id);
        Supplier updated = new Supplier(
                existing.id(),
                existing.companyName(),
                existing.contactPerson(),
                existing.phoneNumber(),
                existing.emailAddress(),
                existing.fullAddress(),
                existing.city(),
                existing.state(),
                existing.pinCode(),
                existing.productsSupplied(),
                existing.paymentTerms(),
                existing.additionalNotes(),
                status,
                existing.addedDate(),
                existing.purchaseHistory());
        suppliers.set(suppliers.indexOf(existing), updated);
        return updated;
    }

    public boolean delete(String id) {
        return suppliers.remove(requireSupplier(id));
    }

    private Supplier requireSupplier(String id) {
        return findById(id).orElseThrow(() -> new IllegalArgumentException("Supplier not found: " + id));
    }

    private static List<Supplier> createMockSuppliers() {
        LocalDate today = LocalDate.now();
        return List.of(
                supplier("SUP-1001", "Aarav Foods & Grains", "Aarav Mehta", "9876543210",
                        "aarav@foods.example", "18 Market Road", "Pune", "Maharashtra", "411001",
                        "Rice, pulses, flour", "30 Days", SupplierStatus.ACTIVE, today.minusDays(42),
                        purchase("PO-24018", today.minusDays(5), "Basmati rice, Toor dal", 180,
                                "84200.00", PurchaseRecord.PaymentStatus.PENDING),
                        purchase("PO-23902", today.minusDays(19), "Wheat flour, Chana dal", 125,
                                "51600.00", PurchaseRecord.PaymentStatus.PAID)),
                supplier("SUP-1002", "Northstar Packaging Co.", "Simran Kaur", "9876543211",
                        "simran@northstar.example", "42 Industrial Estate", "Delhi", "Delhi", "110020",
                        "Paper bags, cartons", "15 Days", SupplierStatus.ACTIVE, today.minusDays(28),
                        purchase("PO-24011", today.minusDays(8), "Paper bags, cartons", 420,
                                "39400.00", PurchaseRecord.PaymentStatus.PAID)),
                supplier("SUP-1003", "Greenfield Produce", "Dev Patel", "9876543212",
                        "dev@greenfield.example", "7 Farm Link Road", "Ahmedabad", "Gujarat", "380001",
                        "Fresh produce, herbs", "7 Days", SupplierStatus.ACTIVE, today.minusDays(16),
                        purchase("PO-24023", today.minusDays(2), "Tomatoes, onions, coriander", 260,
                                "28750.00", PurchaseRecord.PaymentStatus.PARTIAL, "9500.00")),
                supplier("SUP-1004", "BluePeak Beverages", "Neha Shah", "9876543213",
                        "neha@bluepeak.example", "210 Lake View", "Mumbai", "Maharashtra", "400001",
                        "Juices, bottled water", "Immediate Payment", SupplierStatus.INACTIVE, today.minusDays(91),
                        purchase("PO-23789", today.minusDays(51), "Juices, bottled water", 96,
                                "19800.00", PurchaseRecord.PaymentStatus.PAID)),
                supplier("SUP-1005", "Sunrise Dairy Cooperative", "Karan Iyer", "9876543214",
                        "karan@sunrise.example", "5 Dairy Circle", "Bengaluru", "Karnataka", "560001",
                        "Milk, paneer, yogurt", "45 Days", SupplierStatus.ACTIVE, today.minusDays(10),
                        purchase("PO-24025", today.minusDays(1), "Milk, paneer, yogurt", 310,
                                "46200.00", PurchaseRecord.PaymentStatus.PENDING)),
                supplier("SUP-1006", "Cedar Home Essentials", "Isha Nair", "9876543215",
                        "isha@cedar.example", "33 Coastline Avenue", "Kochi", "Kerala", "682001",
                        "Cleaning and home care", "30 Days", SupplierStatus.INACTIVE, today.minusDays(4)));
    }

    private static Supplier supplier(
            String id,
            String name,
            String contact,
            String phone,
            String email,
            String address,
            String city,
            String state,
            String pin,
            String products,
            String terms,
            SupplierStatus status,
            LocalDate added,
            PurchaseRecord... purchases) {
        return new Supplier(id, name, contact, phone, email, address, city, state, pin, products, terms,
                "Illustrative supplier and purchase data for this prototype.",
                status, added, List.of(purchases));
    }

    private static PurchaseRecord purchase(
            String reference,
            LocalDate date,
            String products,
            int quantity,
            String amount,
            PurchaseRecord.PaymentStatus status) {
        return new PurchaseRecord(reference, date, products, quantity, new BigDecimal(amount), status);
    }

    private static PurchaseRecord purchase(
            String reference,
            LocalDate date,
            String products,
            int quantity,
            String amount,
            PurchaseRecord.PaymentStatus status,
            String outstandingAmount) {
        return new PurchaseRecord(reference, date, products, quantity, new BigDecimal(amount), status,
                new BigDecimal(outstandingAmount));
    }
}
