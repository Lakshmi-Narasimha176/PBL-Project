package com.smartstock.desktop.billing.data;

import com.smartstock.desktop.billing.model.Product;

import java.math.BigDecimal;
import java.util.List;

public final class MockProductRepository {
    private final List<Product> products = List.of(
            product(1, "Basmati Rice", "Pantry", "PAN-RIC-001", "kg", "124.00", "42", "5", "0"),
            product(2, "Toor Dal", "Pantry", "PAN-DAL-002", "kg", "168.00", "26", "5", "0"),
            product(3, "Whole Wheat Atta", "Pantry", "PAN-ATT-003", "kg", "58.00", "35", "5", "0"),
            product(4, "Cooking Oil", "Pantry", "PAN-OIL-004", "litre", "142.00", "18", "5", "5"),
            product(5, "Iodized Salt", "Pantry", "PAN-SAL-005", "pack", "24.00", "54", "5", "0"),
            product(6, "Green Tea", "Beverages", "BEV-TEA-006", "box", "185.00", "12", "5", "0"),
            product(7, "Ground Coffee", "Beverages", "BEV-COF-007", "pack", "249.00", "9", "5", "0"),
            product(8, "Orange Juice", "Beverages", "BEV-JUI-008", "bottle", "92.00", "16", "12", "0"),
            product(9, "Whole Milk", "Dairy", "DAR-MLK-009", "litre", "34.00", "22", "0", "0"),
            product(10, "Paneer", "Dairy", "DAR-PAN-010", "pack", "96.00", "8", "5", "0"),
            product(11, "Butter", "Dairy", "DAR-BUT-011", "pack", "62.00", "14", "12", "0"),
            product(12, "Farm Eggs", "Dairy", "DAR-EGG-012", "dozen", "88.00", "11", "0", "0"),
            product(13, "Bananas", "Fresh produce", "PRO-BAN-013", "kg", "48.00", "30", "0", "0"),
            product(14, "Apples", "Fresh produce", "PRO-APP-014", "kg", "176.00", "10", "0", "0"),
            product(15, "Tomatoes", "Fresh produce", "PRO-TOM-015", "kg", "38.00", "25", "0", "0"),
            product(16, "Potatoes", "Fresh produce", "PRO-POT-016", "kg", "32.00", "40", "0", "0"),
            product(17, "Dishwashing Liquid", "Household", "HOU-DIS-017", "bottle", "115.00", "13", "18", "0"),
            product(18, "Laundry Detergent", "Household", "HOU-LAU-018", "pack", "210.00", "7", "18", "10"),
            product(19, "Bathing Soap", "Personal care", "PER-SOA-019", "bar", "38.00", "32", "18", "0"),
            product(20, "Toothpaste", "Personal care", "PER-TOO-020", "tube", "74.00", "19", "18", "0"),
            product(21, "Chocolate Biscuits", "Snacks", "SNA-BIS-021", "pack", "35.00", "28", "12", "0"),
            product(22, "Potato Chips", "Snacks", "SNA-CHI-022", "pack", "30.00", "21", "12", "0"),
            product(23, "Instant Noodles", "Snacks", "SNA-NOO-023", "pack", "18.00", "48", "12", "0"),
            product(24, "Jaggery", "Pantry", "PAN-JAG-024", "kg", "84.00", "6", "5", "0"));

    public List<Product> findAll() {
        return products;
    }

    private static Product product(
            long id,
            String name,
            String category,
            String sku,
            String unit,
            String price,
            String stock,
            String taxRate,
            String discountRate) {
        return new Product(id, name, category, sku, unit, decimal(price), decimal(stock),
                decimal(taxRate), decimal(discountRate));
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }
}
