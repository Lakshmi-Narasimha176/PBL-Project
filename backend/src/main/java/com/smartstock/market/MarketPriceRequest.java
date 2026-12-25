package com.smartstock.market;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record MarketPriceRequest(@NotBlank @Size(max=150) String commodity,
        @NotBlank @Size(max=120) String marketArea, @NotBlank @Size(max=150) String marketName,
        @NotNull @DecimalMin("0") BigDecimal price, @NotBlank @Size(max=32) String unit,
        @NotNull LocalDate priceDate, @NotBlank @Size(max=150) String source) { }
