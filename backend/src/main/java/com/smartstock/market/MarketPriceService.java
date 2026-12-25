package com.smartstock.market;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.MarketPrice;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.MarketPriceRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import java.io.BufferedReader;
import java.io.StringReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MarketPriceService {
    private final MarketPriceRepository prices;
    private final ShopOwnerRepository owners;
    private final String dataGovApiKey;
    private final org.springframework.web.client.RestClient dataGov;
    public MarketPriceService(MarketPriceRepository prices, ShopOwnerRepository owners,
            @org.springframework.beans.factory.annotation.Value("${smartstock.market.data-gov-api-key:}") String dataGovApiKey,
            @org.springframework.beans.factory.annotation.Value("${smartstock.market.data-gov-base-url:https://api.data.gov.in}") String dataGovBaseUrl) {
        this.prices = prices;
        this.owners = owners;
        this.dataGovApiKey = dataGovApiKey;
        this.dataGov = org.springframework.web.client.RestClient.builder()
                .baseUrl(dataGovBaseUrl)
                .defaultHeader("User-Agent", "SmartStock/1.0")
                .requestFactory(com.smartstock.config.ExternalServiceHttp.agmarknetRequestFactory())
                .build();
    }
    public boolean isDataGovConfigured() { return dataGovApiKey != null && !dataGovApiKey.isBlank(); }
    @Transactional
    public int syncAgmarknet(ShopOwnerPrincipal owner, String state, String district, String commodity) {
        if (dataGovApiKey == null || dataGovApiKey.isBlank()) throw new IllegalStateException("Set DATA_GOV_IN_API_KEY to enable official AGMARKNET synchronization.");
        if (state==null||state.isBlank()||district==null||district.isBlank()||commodity==null||commodity.isBlank())
            throw new IllegalArgumentException("State, district, and commodity are required for AGMARKNET synchronization.");
        try {
            List<Object> records = new ArrayList<>();
            int offset = 0;
            final int pageSize = 100;
            final int maxRecords = 1000;
            while (offset < maxRecords) {
                java.util.Map<String,Object> body = fetchAgmarknetPage(state.trim(), district.trim(), commodity.trim(), pageSize, offset);
                if (body != null && "error".equalsIgnoreCase(String.valueOf(body.get("status")))) {
                    String msg = body.get("message") == null ? "AGMARKNET returned an error response." : body.get("message").toString();
                    throw new IllegalStateException("AGMARKNET error: " + msg);
                }
                if(body==null||!(body.get("records") instanceof List<?> page)) throw new IllegalStateException("AGMARKNET returned an invalid response; expected a records array.");
                records.addAll(page);
                if (page.size() < pageSize) break;
                offset += page.size();
            }
            if (records.isEmpty()) {
                java.util.Map<String,Object> stateBody = fetchAgmarknetPage(state.trim(), null, commodity.trim(), 50, 0);
                if (stateBody != null && stateBody.get("records") instanceof List<?> statePage && !statePage.isEmpty()) {
                    records.addAll(statePage);
                } else {
                    java.util.Map<String,Object> nationalBody = fetchAgmarknetPage(null, null, commodity.trim(), 20, 0);
                    if (nationalBody != null && nationalBody.get("records") instanceof List<?> nationalPage) {
                        records.addAll(nationalPage);
                    }
                }
            }
            ShopOwner account=owners.lockByIdAndShopId(owner.ownerId(), owner.shopId())
                    .or(() -> owners.findByIdAndShop_Id(owner.ownerId(), owner.shopId())).orElseThrow(); int stored=0;
            for(Object item:records) {
                if(!(item instanceof java.util.Map<?,?> row)) continue;
                try {
                    LocalDate priceDate=parseFlexibleDate(field(row,"arrival_date"));
                    String commName = field(row,"commodity").trim();
                    String marketName = field(row,"market").trim();
                    String rowState = optionalText(row, "state", state.trim());
                    String rowDistrict = optionalText(row, "district", district.trim());
                    String sourceName = "data.gov.in AGMARKNET";
                    if (prices.existsEquivalentObservation(account.getShop().getId(), commName, rowDistrict, marketName,
                            priceDate, sourceName, "quintal", "INR", "AGMARKNET_MODAL_MANDI_PRICE")) {
                        continue;
                    }
                    BigDecimal modalPrice = new BigDecimal(field(row,"modal_price"));
                    BigDecimal arrivals = optionalDecimal(row, "arrivals_in_qtl", "arrival_quantity", "arrivals");
                    MarketPrice record = new MarketObservation(sourceName,
                            agmarknetRecordId(row, rowState, rowDistrict, priceDate), "AGMARKNET_MODAL_MANDI_PRICE", "INR",
                            commName, rowState, rowDistrict, marketName, modalPrice, "quintal", priceDate, Instant.now(),
                            optionalDecimal(row, "min_price"), optionalDecimal(row, "max_price"), arrivals,
                            arrivals == null ? null : "quintal", "COMMODITY", null, null).toEntity(account.getShop());
                    prices.save(record); stored++;
                } catch(RuntimeException invalidRecord) { /* Skip malformed provider rows. */ }
            }
            return stored;
        } catch (org.springframework.web.client.RestClientResponseException error) {
            if (error.getStatusCode().value() == 401) {
                throw new IllegalStateException("AGMARKNET rejected access (HTTP 401). Verify DATA_GOV_IN_API_KEY.");
            }
            if (error.getStatusCode().value() == 403) {
                throw new IllegalStateException("AGMARKNET rejected access (HTTP 403). Verify DATA_GOV_IN_API_KEY and confirm that this resource's API is activated.");
            }
            if (error.getStatusCode().value() == 404) {
                throw new IllegalStateException("AGMARKNET resource endpoint was not found; verify DATA_GOV_IN_BASE_URL and resource API activation.");
            }
            if (error.getStatusCode().value() == 429) {
                throw new IllegalStateException("AGMARKNET rate limit reached. Retry during the next scheduled synchronization.");
            }
            throw new IllegalStateException("AGMARKNET is temporarily unavailable. Manual entry and CSV import remain available.");
        } catch (org.springframework.web.client.ResourceAccessException error) {
            throw new IllegalStateException("AGMARKNET request timed out or could not reach data.gov.in. Manual entry and CSV import remain available.");
        } catch(org.springframework.web.client.RestClientException error) {
            throw new IllegalStateException("AGMARKNET is temporarily unavailable. Manual entry and CSV import remain available.");
        }
    }
    private java.util.Map<String, Object> fetchAgmarknetPage(String state, String district, String commodity, int limit, int offset) {
        for (int attempt = 0; ; attempt++) {
            try {
                return dataGov.get().uri(uri -> {
                    var builder = uri.path("/resource/9ef84268-d588-465a-a308-a864a43d0070")
                            .queryParam("api-key", dataGovApiKey).queryParam("format", "json")
                            .queryParam("limit", limit).queryParam("offset", offset)
                            .queryParam("filters[commodity]", commodity);
                    if (state != null && !state.isBlank()) builder.queryParam("filters[state]", state);
                    if (district != null && !district.isBlank()) builder.queryParam("filters[district]", district);
                    return builder.build();
                }).retrieve().body(new org.springframework.core.ParameterizedTypeReference<>() { });
            } catch (org.springframework.web.client.RestClientResponseException error) {
                int code = error.getStatusCode().value();
                if ((code == 429 || code >= 500) && attempt < 2) {
                    String retryAfter = error.getResponseHeaders() == null ? null : error.getResponseHeaders().getFirst("Retry-After");
                    long delay = retryAfter == null ? 200L << attempt : retryAfterDelay(retryAfter, 200L << attempt);
                    pause(delay);
                    continue;
                }
                throw error;
            } catch (org.springframework.web.client.ResourceAccessException error) {
                if (attempt >= 2) throw error;
                pause(200L << attempt);
            }
        }
    }
    private static long retryAfterDelay(String value, long fallback) {
        try { return Math.min(2_000, Math.max(0, Long.parseLong(value.trim()) * 1000)); }
        catch (NumberFormatException ignored) { return fallback; }
    }
    private static void pause(long millis) {
        try { Thread.sleep(Math.min(2_000, millis)); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new IllegalStateException("Market sync was interrupted."); }
    }
    private static String field(java.util.Map<?,?> row,String key) { Object value=row.get(key); if(value==null||value.toString().isBlank()) throw new IllegalArgumentException(); return value.toString(); }
    private static String optionalText(java.util.Map<?,?> row, String key, String fallback) {
        Object value = row.get(key);
        return (value == null || value.toString().isBlank()) ? fallback : value.toString().trim();
    }
    private static BigDecimal optionalDecimal(java.util.Map<?,?> row, String... keys) {
        for (String key : keys) {
            Object v = row.get(key);
            if (v != null && !v.toString().isBlank()) {
                try {
                    BigDecimal bd = new BigDecimal(v.toString().trim());
                    if (bd.signum() >= 0) return bd;
                } catch (NumberFormatException ignored) { }
            }
        }
        return null;
    }
    public static LocalDate parseFlexibleDate(String raw) {
        String text = raw.trim();
        if (text.length() >= 10) {
            String first10 = text.substring(0, 10);
            for (java.time.format.DateTimeFormatter fmt : List.of(
                    java.time.format.DateTimeFormatter.ISO_LOCAL_DATE,
                    java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"),
                    java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy"))) {
                try {
                    return LocalDate.parse(first10, fmt);
                } catch (java.time.format.DateTimeParseException ignored) { }
            }
        }
        return LocalDate.parse(text);
    }

    private static String agmarknetRecordId(java.util.Map<?, ?> row, String state, String district, LocalDate date) {
        String identity = String.join("|", state, district, field(row, "market"),
                field(row, "commodity"), String.valueOf(row.get("variety")), date.toString());
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(identity.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    @Transactional(readOnly=true)
    public List<MarketPriceResponse> history(ShopOwnerPrincipal owner, String commodity, String marketArea, LocalDate from, LocalDate to) {
        if (commodity == null || commodity.isBlank() || marketArea == null || marketArea.isBlank()) throw new IllegalArgumentException("Commodity and comparison market area are required.");
        if (from != null && to != null && to.isBefore(from)) throw new IllegalArgumentException("End date must not be before start date.");
        List<MarketPrice> records = from != null && to != null
                ? prices.findAllByShop_IdAndCommodityIgnoreCaseAndMarketAreaIgnoreCaseAndPriceDateBetweenOrderByPriceDateDesc(owner.shopId(), commodity.trim(), marketArea.trim(), from, to)
                : prices.findAllByShop_IdAndCommodityIgnoreCaseAndMarketAreaIgnoreCaseOrderByPriceDateDesc(owner.shopId(), commodity.trim(), marketArea.trim());
        return records.stream().map(record -> response(record, prices.findAllByShop_IdAndCommodityIgnoreCaseAndMarketAreaIgnoreCaseOrderByPriceDateDesc(
                owner.shopId(), commodity.trim(), marketArea.trim()))).toList();
    }

    @Transactional(readOnly=true)
    public List<MarketLocationResponse> locations(ShopOwnerPrincipal owner, String commodity) {
        if (commodity == null || commodity.isBlank()) throw new IllegalArgumentException("Commodity is required.");
        List<MarketPrice> records = prices.findAllByShop_IdAndCommodityIgnoreCaseOrderByPriceDateDesc(owner.shopId(), commodity.trim());
        java.util.Map<String, MarketPrice> latestByMarket = new java.util.LinkedHashMap<>();
        for (MarketPrice record : records) {
            String key = record.getMarketArea().trim().toLowerCase(Locale.ROOT) + "|" + record.getMarketName().trim().toLowerCase(Locale.ROOT);
            latestByMarket.putIfAbsent(key, record);
        }
        ShopOwner account = owners.findByIdAndShop_Id(owner.ownerId(), owner.shopId()).orElse(null);
        com.smartstock.entities.Shop shop = account == null ? null : account.getShop();
        return latestByMarket.values().stream()
                .map(record -> new MarketLocationResponse(record.getMarketArea(), record.getMarketName(), record.getPriceDate(),
                        record.getSource(), record.getPriceDate().isBefore(LocalDate.now().minusDays(7))
                                || record.getSourceTimestamp().isBefore(Instant.now().minusSeconds(7 * 86400)),
                        localityMatch(shop, record.getMarketArea())))
                .sorted(java.util.Comparator.comparingInt((MarketLocationResponse location) -> localityRank(location.localityMatch()))
                        .thenComparing(MarketLocationResponse::latestPriceDate, java.util.Comparator.reverseOrder()))
                .toList();
    }

    private static String localityMatch(com.smartstock.entities.Shop shop, String area) {
        if (shop == null) return "UNKNOWN";
        if (same(area, shop.getMarketArea())) return "SAME_LOCALITY";
        if (same(area, shop.getCity())) return "SAME_CITY";
        if (same(area, shop.getState())) return "SAME_STATE";
        return "OTHER_AREA";
    }
    private static int localityRank(String locality) {
        return switch (locality) { case "SAME_LOCALITY" -> 0; case "SAME_CITY" -> 1; case "SAME_STATE" -> 2; default -> 3; };
    }
    private static boolean same(String left, String right) {
        return left != null && right != null && left.trim().equalsIgnoreCase(right.trim());
    }

    @Transactional
    public MarketPriceResponse create(ShopOwnerPrincipal owner, MarketPriceRequest request) {
        if (request.priceDate().isAfter(LocalDate.now().plusDays(1))) throw new IllegalArgumentException("Price date cannot be in the future.");
        ShopOwner account=owners.findByIdAndShop_Id(owner.ownerId(), owner.shopId()).orElseThrow();
        MarketPrice saved = new MarketObservation(request.source().trim(), null, "MANUAL_OBSERVATION", "INR",
                request.commodity().trim(), account.getShop().getState(), request.marketArea().trim(), request.marketName().trim(),
                request.price(), request.unit().trim(), request.priceDate(), Instant.now(), null, null, null, null,
                "COMMODITY", null, null).toEntity(account.getShop());
        saved=prices.save(saved);
        return response(saved, prices.findAllByShop_IdAndCommodityIgnoreCaseAndMarketAreaIgnoreCaseOrderByPriceDateDesc(owner.shopId(), request.commodity().trim(), request.marketArea().trim()));
    }

    @Transactional
    public int importCsv(ShopOwnerPrincipal owner, String csv) {
        if (csv == null || csv.length() > 2_000_000) throw new IllegalArgumentException("CSV is empty or exceeds 2 MB.");
        try (BufferedReader reader = new BufferedReader(new StringReader(csv))) {
            String header=reader.readLine();
            if (header == null) throw new IllegalArgumentException("CSV header is missing.");
            List<String> columns=parseCsv(header).stream().map(value -> value.trim().toLowerCase(Locale.ROOT)).toList();
            List<String> required=List.of("commodity","market_area","market_name","price","unit","price_date","source");
            if (!columns.containsAll(required)) throw new IllegalArgumentException("CSV must include: " + String.join(",", required));
            ShopOwner account=owners.findByIdAndShop_Id(owner.ownerId(), owner.shopId()).orElseThrow();
            List<MarketPrice> staged=new ArrayList<>(); String line; int row=1;
            while ((line=reader.readLine()) != null) {
                row++; if (line.isBlank()) continue;
                List<String> fields=parseCsv(line); if (fields.size()!=columns.size()) throw new IllegalArgumentException("Invalid CSV column count on row " + row + ".");
                java.util.Map<String,String> values=new java.util.HashMap<>(); for(int i=0;i<columns.size();i++) values.put(columns.get(i),fields.get(i).trim());
                LocalDate priceDate=LocalDate.parse(values.get("price_date"));
                if(priceDate.isAfter(LocalDate.now().plusDays(1))) throw new IllegalArgumentException("Future price date on row " + row + ".");
                BigDecimal sourcePrice = new BigDecimal(required(values,"price"));
                String sourceUnit = required(values,"unit");
                staged.add(new MarketObservation(required(values,"source"), values.get("source_record_id"),
                        values.getOrDefault("price_definition", "MANUAL_CSV_OBSERVATION"), values.getOrDefault("currency", "INR"),
                        required(values,"commodity"), values.getOrDefault("state", account.getShop().getState()),
                        required(values,"market_area"), required(values,"market_name"), sourcePrice, sourceUnit,
                        priceDate, Instant.now(), null, null, null, null, "COMMODITY", null, null).toEntity(account.getShop()));
                if(staged.size()>5000) throw new IllegalArgumentException("CSV may contain at most 5000 data rows.");
            }
            if(staged.isEmpty()) throw new IllegalArgumentException("CSV contains no price records.");
            staged.forEach(prices::save); return staged.size();
        } catch (java.io.IOException ex) { throw new IllegalArgumentException("CSV could not be read."); }
    }

    private static MarketPriceResponse response(MarketPrice row, List<MarketPrice> series) {
        MarketPrice previous=series.stream().filter(other -> other.getMarketName().equalsIgnoreCase(row.getMarketName())
                && other.getUnit().equalsIgnoreCase(row.getUnit())
                && java.util.Objects.equals(definition(other), definition(row))
                && java.util.Objects.equals(other.getCurrency(), row.getCurrency())
                && java.util.Objects.equals(other.getProductType(), row.getProductType())
                && other.getPriceDate().isBefore(row.getPriceDate()))
                .findFirst().orElse(null);
        BigDecimal change=previous==null?null:row.getPrice().subtract(previous.getPrice());
        BigDecimal percent=previous==null||previous.getPrice().signum()==0?null:change.multiply(BigDecimal.valueOf(100)).divide(previous.getPrice(),2,RoundingMode.HALF_UP);
        return new MarketPriceResponse(row.getId(),row.getCommodity(),row.getMarketArea(),row.getMarketName(),row.getPrice(),row.getUnit(),row.getPriceDate(),row.getSource(),row.getSourceTimestamp(),
                row.getPriceDate().isBefore(LocalDate.now().minusDays(7))||row.getSourceTimestamp().isBefore(Instant.now().minusSeconds(7*86400)),change,percent,
                row.getNormalizedPrice(), row.getNormalizedUnit(), row.getNormalizationFactor(), row.getNormalizationRuleVersion(),
                row.getSourceRecordId(), row.getPriceDefinition(), row.getStateName(), row.getCurrency(),
                row.getMinPrice(), row.getMaxPrice());
    }
    private static String definition(MarketPrice row) {
        return row.getPriceDefinition() == null ? row.getSource() : row.getPriceDefinition();
    }
    private static String required(java.util.Map<String,String> values,String key) { String value=values.get(key); if(value==null||value.isBlank()) throw new IllegalArgumentException("CSV field '"+key+"' is required."); return value; }
    private static List<String> parseCsv(String line) {
        List<String> values=new ArrayList<>(); StringBuilder field=new StringBuilder(); boolean quoted=false;
        for(int i=0;i<line.length();i++){ char c=line.charAt(i); if(c=='"'){ if(quoted&&i+1<line.length()&&line.charAt(i+1)=='"'){field.append('"');i++;}else quoted=!quoted; }
            else if(c==','&&!quoted){values.add(field.toString());field.setLength(0);}else field.append(c); }
        if(quoted) throw new IllegalArgumentException("CSV has an unterminated quoted field."); values.add(field.toString()); return values;
    }
}
