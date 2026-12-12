package com.smartstock.festivals;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record FestivalEventRequest(@NotBlank @Size(max = 150) String name,
        @NotNull LocalDate startDate, @NotNull LocalDate endDate,
        @NotNull @DecimalMin("0") @DecimalMax("10") BigDecimal demandUplift,
        @Size(max = 1000) String notes) { }
