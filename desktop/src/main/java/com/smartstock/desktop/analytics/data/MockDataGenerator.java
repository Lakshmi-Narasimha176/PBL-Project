package com.smartstock.desktop.analytics.data;

import com.smartstock.desktop.analytics.model.InventorySnapshot;
import com.smartstock.desktop.analytics.model.Product;
import com.smartstock.desktop.analytics.model.PurchaseTransaction;
import com.smartstock.desktop.analytics.model.SalesTransaction;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public final class MockDataGenerator {
    private static final String[][] PRODUCT_NAMES = {
            {"Basmati Rice", "Toor Dal", "Whole Wheat Atta", "Cooking Oil", "Iodized Salt",
                    "Sugar", "Chickpeas", "Red Lentils", "Poha", "Jaggery"},
            {"Whole Milk", "Paneer", "Butter", "Farm Eggs", "Yogurt",
                    "Cheddar Cheese", "Fresh Cream", "Ghee", "Buttermilk", "Mozzarella"},
            {"Bananas", "Apples", "Tomatoes", "Potatoes", "Onions",
                    "Oranges", "Spinach", "Carrots", "Lemons", "Cucumbers"},
            {"Green Tea", "Ground Coffee", "Orange Juice", "Bottled Water", "Cola",
                    "Mango Drink", "Cocoa Powder", "Herbal Tea", "Lemon Soda", "Coconut Water"},
            {"Chocolate Biscuits", "Potato Chips", "Instant Noodles", "Bread Loaf", "Peanut Butter",
                    "Tomato Ketchup", "Dishwashing Liquid", "Laundry Detergent", "Bathing Soap", "Toothpaste"}
    };
    private static final String[] CATEGORIES = {
            "Pantry", "Dairy", "Fresh produce", "Beverages", "Snacks & household"
    };

    public MockDataset generate(LocalDate asOfDate) {
        Random random = new Random(20260417L);
        List<Product> products = createProducts(asOfDate, random);
        List<SalesTransaction> sales = createSales(asOfDate, products, random);
        List<PurchaseTransaction> purchases = createPurchases(asOfDate, products, sales, random);
        List<InventorySnapshot> inventory = inventorySnapshots(products, sales, purchases);
        return new MockDataset(products, sales, purchases, inventory, asOfDate);
    }

    private List<Product> createProducts(LocalDate asOfDate, Random random) {
        List<Product> products = new ArrayList<>();
        long id = 1;
        for (int categoryIndex = 0; categoryIndex < PRODUCT_NAMES.length; categoryIndex++) {
            for (int index = 0; index < PRODUCT_NAMES[categoryIndex].length; index++) {
                BigDecimal purchasePrice = BigDecimal.valueOf(25 + random.nextInt(175))
                        .setScale(2, RoundingMode.HALF_UP);
                BigDecimal sellingPrice = purchasePrice.multiply(
                        BigDecimal.valueOf(index % 13 == 0 ? 0.94 : 1.12 + (index % 5) * 0.07))
                        .setScale(2, RoundingMode.HALF_UP);
                BigDecimal minimumStock = BigDecimal.valueOf(8 + random.nextInt(13));
                BigDecimal stock = switch ((int) id % 9) {
                    case 0 -> BigDecimal.ZERO;
                    case 1 -> minimumStock.subtract(BigDecimal.valueOf(2)).max(BigDecimal.ZERO);
                    case 2 -> minimumStock.add(BigDecimal.valueOf(2));
                    default -> BigDecimal.valueOf(20 + random.nextInt(130));
                };
                LocalDate expiryDate = id % 8 == 0
                        ? asOfDate.plusDays(5 + random.nextInt(50))
                        : null;
                products.add(new Product(
                        id,
                        PRODUCT_NAMES[categoryIndex][index],
                        String.format("SKU-%03d", id),
                        CATEGORIES[categoryIndex],
                        purchasePrice,
                        sellingPrice,
                        stock,
                        minimumStock,
                        2 + random.nextInt(9),
                        BigDecimal.valueOf(5 + random.nextInt(11)),
                        expiryDate));
                id++;
            }
        }
        return List.copyOf(products);
    }

    private List<SalesTransaction> createSales(LocalDate asOfDate, List<Product> products, Random random) {
        List<SalesTransaction> sales = new ArrayList<>();
        LocalDate firstDate = asOfDate.minusDays(89);
        int sequence = 1;
        for (int day = 0; day < 90; day++) {
            LocalDate date = firstDate.plusDays(day);
            int transactionsToday = 5 + random.nextInt(8);
            for (int transaction = 0; transaction < transactionsToday; transaction++) {
                Product product = products.get(random.nextInt(products.size()));
                if (product.id() % 10 == 0 && random.nextInt(5) != 0) {
                    continue;
                }
                int units = 1 + random.nextInt(product.id() % 7 == 0 ? 5 : 3);
                int returns = random.nextInt(65) == 0 ? 1 : 0;
                BigDecimal discount = product.sellingPrice()
                        .multiply(BigDecimal.valueOf(units))
                        .multiply(BigDecimal.valueOf(random.nextInt(4)))
                        .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                sales.add(new SalesTransaction(
                        String.format("SALE-%05d", sequence++),
                        date,
                        product.id(),
                        units,
                        returns,
                        discount));
            }
        }
        return List.copyOf(sales);
    }

    private List<PurchaseTransaction> createPurchases(
            LocalDate asOfDate,
            List<Product> products,
            List<SalesTransaction> sales,
            Random random) {
        List<PurchaseTransaction> purchases = new ArrayList<>();
        LocalDate firstDate = asOfDate.minusDays(89);
        int sequence = 1;
        Map<Long, int[]> weeklyNetSales = new HashMap<>();
        for (SalesTransaction sale : sales) {
            int week = (int) ChronoUnit.DAYS.between(firstDate, sale.transactionDate()) / 7;
            int[] unitsByWeek = weeklyNetSales.computeIfAbsent(sale.productId(), ignored -> new int[13]);
            unitsByWeek[week] += sale.unitsSold() - sale.returnedUnits();
        }
        for (Product product : products) {
            int[] unitsByWeek = weeklyNetSales.getOrDefault(product.id(), new int[13]);
            for (int week = 0; week < unitsByWeek.length; week++) {
                int quantity = unitsByWeek[week] / 2;
                if (quantity <= 0) {
                    continue;
                }
                int startDay = week * 7;
                int dayWithinWeek = random.nextInt(Math.min(7, 90 - startDay));
                purchases.add(new PurchaseTransaction(
                        String.format("PO-%04d", sequence++),
                        firstDate.plusDays(startDay + dayWithinWeek),
                        product.id(), BigDecimal.valueOf(quantity), product.purchasePrice()));
            }
        }
        return List.copyOf(purchases);
    }

    private List<InventorySnapshot> inventorySnapshots(
            List<Product> products,
            List<SalesTransaction> sales,
            List<PurchaseTransaction> purchases) {
        Map<Long, Integer> soldUnits = new HashMap<>();
        sales.forEach(sale -> soldUnits.merge(
                sale.productId(), sale.unitsSold() - sale.returnedUnits(), Integer::sum));
        Map<Long, BigDecimal> purchasedUnits = new HashMap<>();
        purchases.forEach(purchase -> purchasedUnits.merge(
                purchase.productId(), purchase.quantity(), BigDecimal::add));
        return products.stream().map(product -> {
            BigDecimal opening = product.availableQuantity()
                    .add(BigDecimal.valueOf(soldUnits.getOrDefault(product.id(), 0)))
                    .subtract(purchasedUnits.getOrDefault(product.id(), BigDecimal.ZERO));
            return new InventorySnapshot(product.id(), opening, product.availableQuantity());
        }).toList();
    }
}
