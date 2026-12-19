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
    private final String dataGovResourceId;
    private final org.springframework.web.client.RestClient dataGov;
    @org.springframework.beans.factory.annotation.Autowired
    public MarketPriceService(MarketPriceRepository prices, ShopOwnerRepository owners,
            @org.springframework.beans.factory.annotation.Value("${smartstock.market.data-gov-api-key:}") String dataGovApiKey,
            @org.springframework.beans.factory.annotation.Value("${smartstock.market.data-gov-base-url:https://api.data.gov.in}") String dataGovBaseUrl,
            @org.springframework.beans.factory.annotation.Value("${smartstock.market.data-gov-resource-id:9ef84268-d588-465a-a308-a864a43d0070}") String dataGovResourceId) {
        this.prices = prices;
        this.owners = owners;
        this.dataGovApiKey = dataGovApiKey;
        this.dataGovResourceId = dataGovResourceId;
        this.dataGov = org.springframework.web.client.RestClient.builder()
                .baseUrl(dataGovBaseUrl)
                .requestFactory(com.smartstock.config.ExternalServiceHttp.boundedRequestFactory())
                .build();
    }
    public MarketPriceService(MarketPriceRepository prices, ShopOwnerRepository owners, String dataGovApiKey, String dataGovBaseUrl) {
        this(prices, owners, dataGovApiKey, dataGovBaseUrl, "9ef84268-d588-465a-a308-a864a43d0070");
    }
    public boolean agmarknetConfigured() { return dataGovApiKey != null && !dataGovApiKey.isBlank(); }
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public int syncAgmarknet(ShopOwnerPrincipal owner, String state, String district, String commodity) {
        if (dataGovApiKey == null || dataGovApiKey.isBlank()) throw new IllegalStateException("Set DATA_GOV_IN_API_KEY to enable official AGMARKNET synchronization.");
        if (state==null||state.isBlank()||district==null||district.isBlank()||commodity==null||commodity.isBlank())
            throw new IllegalArgumentException("State, district, and commodity are required for AGMARKNET synchronization.");
        try {
            java.util.Map<String,Object> body=dataGov.get().uri(uri -> uri.path("/resource/" + dataGovResourceId)
                    .queryParam("api-key",dataGovApiKey).queryParam("format","json").queryParam("limit","100")
                    .queryParam("filters[state]",state.trim()).queryParam("filters[district]",district.trim())
                    .queryParam("filters[commodity]",commodity.trim()).build()).retrieve().body(new org.springframework.core.ParameterizedTypeReference<>() {});
            if(body==null||!(body.get("records") instanceof List<?> records)) throw new IllegalStateException("AGMARKNET returned an invalid response.");
            ShopOwner account=owners.findByIdAndShop_Id(owner.ownerId(),owner.shopId()).orElseThrow(); int stored=0;
            for(Object item:records) {
                if(!(item instanceof java.util.Map<?,?> row)) continue;
                try {
                    LocalDate priceDate=parseFlexibleDate(field(row,"arrival_date"));
                    String commName = field(row,"commodity").trim();
                    String marketName = field(row,"market").trim();
                    String sourceName = "data.gov.in AGMARKNET";
                    if (prices.existsByShop_IdAndCommodityIgnoreCaseAndMarketNameIgnoreCaseAndPriceDateAndSourceIgnoreCase(
                            account.getShop().getId(), commName, marketName, priceDate, sourceName)
                            || prices.existsByShop_IdAndCommodityIgnoreCaseAndMarketAreaIgnoreCaseAndMarketNameIgnoreCaseAndPriceDateAndUnitIgnoreCase(
                                    account.getShop().getId(), commName, district.trim(), marketName, priceDate, "quintal")) {
                        continue;
                    }
                    MarketPrice record = new MarketPrice(account.getShop(), commName, district.trim(), marketName,
                            new BigDecimal(field(row,"modal_price")), "quintal", priceDate, sourceName, Instant.now());
                    record.enrichDetails(
                            optionalDecimal(row, "min_price"),
                            optionalDecimal(row, "max_price"),
                            optionalDecimal(row, "arrivals_in_qtl", "arrival_quantity", "arrivals"),
                            optionalDecimal(row, "arrivals_in_qtl", "arrival_quantity", "arrivals") != null ? "quintal" : null,
                            "COMMODITY",
                            null,
                            null);
                    prices.save(record); stored++;
                } catch(RuntimeException invalidRecord) { /* Skip malformed provider rows. */ }
            }
            return stored;
        } catch(org.springframework.web.client.RestClientResponseException error) {
            int status = error.getStatusCode().value();
            String reason = status == 401 || status == 403
                    ? "Check the Data.gov.in API key and whether this resource API has been activated."
                    : "Check the provider status and configured resource ID.";
            throw new IllegalStateException("AGMARKNET request failed (HTTP " + status + "). " + reason);
        } catch(org.springframework.web.client.RestClientException error) {
            throw new IllegalStateException("AGMARKNET is temporarily unavailable. Manual entry and CSV import remain available.");
        }
    }
    private static String field(java.util.Map<?,?> row,String key) { Object value=row.get(key); if(value==null||value.toString().isBlank()) throw new IllegalArgumentException(); return value.toString(); }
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
        MarketPrice saved=prices.save(new MarketPrice(account.getShop(), request.commodity().trim(), request.marketArea().trim(),
                request.marketName().trim(), request.price(), request.unit().trim(), request.priceDate(), request.source().trim(), Instant.now()));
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
                staged.add(new MarketPrice(account.getShop(),required(values,"commodity"),required(values,"market_area"),required(values,"market_name"),
                        new BigDecimal(required(values,"price")),required(values,"unit"),priceDate,required(values,"source"),Instant.now()));
                if(staged.size()>5000) throw new IllegalArgumentException("CSV may contain at most 5000 data rows.");
            }
            if(staged.isEmpty()) throw new IllegalArgumentException("CSV contains no price records.");
            staged.forEach(prices::save); return staged.size();
        } catch (java.io.IOException ex) { throw new IllegalArgumentException("CSV could not be read."); }
    }

    private static MarketPriceResponse response(MarketPrice row, List<MarketPrice> series) {
        MarketPrice previous=series.stream().filter(other -> other.getMarketName().equalsIgnoreCase(row.getMarketName())
                && other.getUnit().equalsIgnoreCase(row.getUnit()) && other.getPriceDate().isBefore(row.getPriceDate()))
                .findFirst().orElse(null);
        BigDecimal change=previous==null?null:row.getPrice().subtract(previous.getPrice());
        BigDecimal percent=previous==null||previous.getPrice().signum()==0?null:change.multiply(BigDecimal.valueOf(100)).divide(previous.getPrice(),2,RoundingMode.HALF_UP);
        return new MarketPriceResponse(row.getId(),row.getCommodity(),row.getMarketArea(),row.getMarketName(),row.getPrice(),row.getUnit(),row.getPriceDate(),row.getSource(),row.getSourceTimestamp(),
                row.getPriceDate().isBefore(LocalDate.now().minusDays(7))||row.getSourceTimestamp().isBefore(Instant.now().minusSeconds(7*86400)),change,percent);
    }
    private static String required(java.util.Map<String,String> values,String key) { String value=values.get(key); if(value==null||value.isBlank()) throw new IllegalArgumentException("CSV field '"+key+"' is required."); return value; }
    private static List<String> parseCsv(String line) {
        List<String> values=new ArrayList<>(); StringBuilder field=new StringBuilder(); boolean quoted=false;
        for(int i=0;i<line.length();i++){ char c=line.charAt(i); if(c=='"'){ if(quoted&&i+1<line.length()&&line.charAt(i+1)=='"'){field.append('"');i++;}else quoted=!quoted; }
            else if(c==','&&!quoted){values.add(field.toString());field.setLength(0);}else field.append(c); }
        if(quoted) throw new IllegalArgumentException("CSV has an unterminated quoted field."); values.add(field.toString()); return values;
    }
}
