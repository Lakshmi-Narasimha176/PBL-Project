package com.smartstock.festivals;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record FestivalEventResponse(Long id, String name, LocalDate startDate, LocalDate endDate,
        BigDecimal demandUplift, String notes, Instant createdAt, Instant updatedAt) { }
