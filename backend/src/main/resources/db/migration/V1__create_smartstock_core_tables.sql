CREATE TABLE shops (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(150) NOT NULL,
    location VARCHAR(255) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE products (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    name VARCHAR(150) NOT NULL,
    sku VARCHAR(100) NULL,
    unit VARCHAR(32) NOT NULL,
    selling_price DECIMAL(19, 4) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_products_shop_id_id (shop_id, id),
    UNIQUE KEY uq_products_shop_sku (shop_id, sku),
    KEY ix_products_shop_name (shop_id, name),
    CONSTRAINT chk_products_unit_nonblank CHECK (CHAR_LENGTH(TRIM(unit)) > 0),
    CONSTRAINT chk_products_selling_price_nonnegative CHECK (selling_price IS NULL OR selling_price >= 0),
    CONSTRAINT fk_products_shop FOREIGN KEY (shop_id) REFERENCES shops (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE suppliers (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    name VARCHAR(150) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_suppliers_shop_id_id (shop_id, id),
    KEY ix_suppliers_shop_name (shop_id, name),
    CONSTRAINT fk_suppliers_shop FOREIGN KEY (shop_id) REFERENCES shops (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE purchases (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    supplier_id BIGINT NULL,
    purchased_at TIMESTAMP(6) NOT NULL,
    total_amount DECIMAL(19, 4) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_purchases_shop_id_id (shop_id, id),
    KEY ix_purchases_shop_purchased_at (shop_id, purchased_at),
    KEY ix_purchases_shop_supplier (shop_id, supplier_id),
    CONSTRAINT chk_purchases_total_nonnegative CHECK (total_amount >= 0),
    CONSTRAINT fk_purchases_shop FOREIGN KEY (shop_id) REFERENCES shops (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_purchases_supplier FOREIGN KEY (shop_id, supplier_id) REFERENCES suppliers (shop_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE purchase_items (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    purchase_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    line_number INT NOT NULL,
    quantity DECIMAL(19, 4) NOT NULL,
    unit VARCHAR(32) NOT NULL,
    unit_cost DECIMAL(19, 4) NOT NULL,
    line_total DECIMAL(19, 4) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_purchase_items_shop_id_id_product_id (shop_id, id, product_id),
    UNIQUE KEY uq_purchase_items_line_number (shop_id, purchase_id, line_number),
    KEY ix_purchase_items_shop_product (shop_id, product_id),
    CONSTRAINT chk_purchase_items_line_number_positive CHECK (line_number > 0),
    CONSTRAINT chk_purchase_items_quantity_positive CHECK (quantity > 0),
    CONSTRAINT chk_purchase_items_unit_nonblank CHECK (CHAR_LENGTH(TRIM(unit)) > 0),
    CONSTRAINT chk_purchase_items_unit_cost_nonnegative CHECK (unit_cost >= 0),
    CONSTRAINT chk_purchase_items_line_total_nonnegative CHECK (line_total >= 0),
    CONSTRAINT fk_purchase_items_purchase FOREIGN KEY (shop_id, purchase_id) REFERENCES purchases (shop_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_purchase_items_product FOREIGN KEY (shop_id, product_id) REFERENCES products (shop_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sales (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    sold_at TIMESTAMP(6) NOT NULL,
    total_amount DECIMAL(19, 4) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_sales_shop_id_id (shop_id, id),
    KEY ix_sales_shop_sold_at (shop_id, sold_at),
    CONSTRAINT chk_sales_total_nonnegative CHECK (total_amount >= 0),
    CONSTRAINT fk_sales_shop FOREIGN KEY (shop_id) REFERENCES shops (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sale_items (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    sale_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    line_number INT NOT NULL,
    quantity DECIMAL(19, 4) NOT NULL,
    unit VARCHAR(32) NOT NULL,
    unit_price DECIMAL(19, 4) NOT NULL,
    line_total DECIMAL(19, 4) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_sale_items_shop_id_id_product_id (shop_id, id, product_id),
    UNIQUE KEY uq_sale_items_line_number (shop_id, sale_id, line_number),
    KEY ix_sale_items_shop_product (shop_id, product_id),
    CONSTRAINT chk_sale_items_line_number_positive CHECK (line_number > 0),
    CONSTRAINT chk_sale_items_quantity_positive CHECK (quantity > 0),
    CONSTRAINT chk_sale_items_unit_nonblank CHECK (CHAR_LENGTH(TRIM(unit)) > 0),
    CONSTRAINT chk_sale_items_unit_price_nonnegative CHECK (unit_price >= 0),
    CONSTRAINT chk_sale_items_line_total_nonnegative CHECK (line_total >= 0),
    CONSTRAINT fk_sale_items_sale FOREIGN KEY (shop_id, sale_id) REFERENCES sales (shop_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_sale_items_product FOREIGN KEY (shop_id, product_id) REFERENCES products (shop_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE stock_movements (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    movement_type VARCHAR(16) NOT NULL,
    quantity_delta DECIMAL(19, 4) NOT NULL,
    unit VARCHAR(32) NOT NULL,
    purchase_item_id BIGINT NULL,
    sale_item_id BIGINT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_stock_movements_shop_product_created (shop_id, product_id, created_at),
    KEY ix_stock_movements_shop_created (shop_id, created_at),
    CONSTRAINT chk_stock_movements_type CHECK (movement_type IN ('PURCHASE', 'SALE', 'ADJUSTMENT', 'RETURN')),
    CONSTRAINT chk_stock_movements_unit_nonblank CHECK (CHAR_LENGTH(TRIM(unit)) > 0),
    CONSTRAINT chk_stock_movements_nonzero_delta CHECK (quantity_delta <> 0),
    CONSTRAINT chk_stock_movements_source CHECK (
        (movement_type = 'PURCHASE' AND quantity_delta > 0 AND purchase_item_id IS NOT NULL AND sale_item_id IS NULL)
        OR (movement_type = 'SALE' AND quantity_delta < 0 AND purchase_item_id IS NULL AND sale_item_id IS NOT NULL)
        OR (movement_type = 'ADJUSTMENT' AND purchase_item_id IS NULL AND sale_item_id IS NULL)
        OR (
            movement_type = 'RETURN'
            AND (
                (quantity_delta < 0 AND purchase_item_id IS NOT NULL AND sale_item_id IS NULL)
                OR (quantity_delta > 0 AND purchase_item_id IS NULL AND sale_item_id IS NOT NULL)
            )
        )
    ),
    CONSTRAINT fk_stock_movements_product FOREIGN KEY (shop_id, product_id) REFERENCES products (shop_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_stock_movements_purchase_item FOREIGN KEY (shop_id, purchase_item_id, product_id)
        REFERENCES purchase_items (shop_id, id, product_id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_stock_movements_sale_item FOREIGN KEY (shop_id, sale_item_id, product_id)
        REFERENCES sale_items (shop_id, id, product_id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
