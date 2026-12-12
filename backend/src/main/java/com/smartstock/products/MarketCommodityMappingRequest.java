package com.smartstock.products;

import jakarta.validation.constraints.Size;

public record MarketCommodityMappingRequest(@Size(max = 150) String commodity) { }
