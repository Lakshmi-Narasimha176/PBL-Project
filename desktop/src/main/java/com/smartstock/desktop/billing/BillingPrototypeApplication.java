package com.smartstock.desktop.billing;

import com.smartstock.desktop.SmartStockApplication;

/** Legacy launch target retained for IDE configurations; billing now requires an authenticated session. */
public final class BillingPrototypeApplication {
    private BillingPrototypeApplication() { }

    public static void main(String[] args) {
        SmartStockApplication.main(args);
    }
}
