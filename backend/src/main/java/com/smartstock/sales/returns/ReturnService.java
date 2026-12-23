package com.smartstock.sales.returns;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.sales.SaleNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.smartstock.sales.returns.ReturnDtos.*;

@Service("jdbcReturnService")
public class ReturnService {
    private static final BigDecimal ZERO = new BigDecimal("0.0000");
    private final JdbcTemplate jdbc;

    public ReturnService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public Response request(ShopOwnerPrincipal owner, long saleId, String idempotencyKey, Request request) {
        String key = requiredKey(idempotencyKey);
        lockSale(owner.shopId(), saleId);
        String requestHash = hash(request.items().stream().sorted(Comparator.comparing(RequestedLine::saleItemId))
                .map(item -> item.saleItemId()+":"+item.quantity().stripTrailingZeros().toPlainString()).toList()+"|"+request.reason().trim());
        List<Long> replay = jdbc.query("SELECT id FROM sale_returns WHERE shop_id=? AND idempotency_key=? AND request_hash=?",
                (rs,n)->rs.getLong(1),owner.shopId(),key,requestHash);
        if(!replay.isEmpty()) return load(owner.shopId(),replay.get(0));
        List<Map<String, Object>> saleLines = saleLines(owner.shopId(), saleId);
        Map<Long, Map<String, Object>> byId = new HashMap<>();
        saleLines.forEach(line -> byId.put(number(line.get("sale_item_id")), line));
        Set<Long> seen = new HashSet<>();
        for (RequestedLine input : request.items()) {
            if (!seen.add(input.saleItemId())) throw new ReturnRuleException("A sale line can appear only once per return request.");
            Map<String, Object> line = byId.get(input.saleItemId());
            if (line == null) throw new ReturnRuleException("A return item does not belong to this sale.");
            BigDecimal sold = decimal(line.get("quantity"));
            BigDecimal alreadyReserved = decimal(jdbc.queryForObject("""
                    SELECT COALESCE(SUM(CASE WHEN r.status='PENDING' THEN ri.requested_quantity
                        ELSE COALESCE(ri.approved_quantity,0) END),0)
                    FROM sale_return_items ri JOIN sale_returns r ON r.shop_id=ri.shop_id AND r.id=ri.sale_return_id
                    WHERE ri.shop_id=? AND ri.sale_item_id=? AND r.status IN ('PENDING','APPROVED')
                    """, BigDecimal.class, owner.shopId(), input.saleItemId()));
            if (alreadyReserved.add(input.quantity()).compareTo(sold) > 0)
                throw new ReturnRuleException("Return quantity exceeds the unreturned quantity originally sold.");
        }
        BigDecimal requestedTotal = request.items().stream().map(RequestedLine::quantity).reduce(ZERO, BigDecimal::add);
        BigDecimal soldTotal = saleLines.stream().map(line -> decimal(line.get("quantity"))).reduce(ZERO, BigDecimal::add);
        String returnType = requestedTotal.compareTo(soldTotal) == 0 ? "FULL" : "PARTIAL";
        try {
            jdbc.update("INSERT INTO sale_returns(shop_id,sale_id,owner_id,return_type,status,reason,notes,subtotal_amount,discount_amount,tax_amount,total_refund_amount,cost_complete,idempotency_key,request_hash) VALUES(?,?,?,?,? ,?,NULL,0,0,0,0,TRUE,?,?)",
                    owner.shopId(), saleId, owner.ownerId(), returnType, "PENDING", request.reason().trim(), key, requestHash);
        } catch (DuplicateKeyException duplicate) {
            List<Long> existing = jdbc.query("SELECT id FROM sale_returns WHERE shop_id=? AND idempotency_key=? AND request_hash=?",
                    (rs,n)->rs.getLong(1), owner.shopId(), key, requestHash);
            if (!existing.isEmpty()) return load(owner.shopId(), existing.get(0));
            throw new ReturnRuleException("This return idempotency key was already used for a different request.");
        }
        long returnId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        for (RequestedLine input : request.items()) {
            Map<String,Object> line = byId.get(input.saleItemId());
            BigDecimal gross = decimal(line.get("unit_price")).multiply(input.quantity()).setScale(4, RoundingMode.HALF_UP);
            jdbc.update("INSERT INTO sale_return_items(shop_id,sale_return_id,sale_item_id,product_id,quantity,unit,unit_price,gross_amount,discount_amount,tax_amount,refund_amount,item_condition,disposition,requested_quantity) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    owner.shopId(), returnId, input.saleItemId(), number(line.get("product_id")), input.quantity(), line.get("unit"), line.get("unit_price"), gross, ZERO, ZERO, gross, "SALEABLE", "PENDING", input.quantity());
        }
        return load(owner.shopId(), returnId);
    }

    @Transactional
    public Response approve(ShopOwnerPrincipal owner, long returnId, Approval approval, String idempotencyKey) {
        String key = requiredKey(idempotencyKey);
        Map<String,Object> initial=readReturn(owner.shopId(),returnId);
        lockSale(owner.shopId(),number(initial.get("sale_id")));
        Map<String, Object> header = lockReturn(owner.shopId(), returnId);
        String approvalHash=hash(approval.items().stream().sorted(Comparator.comparing(ApprovedLine::saleItemId))
                .map(item->item.saleItemId()+":"+item.approvedQuantity().stripTrailingZeros().toPlainString()+":"+item.restockQuantity().stripTrailingZeros().toPlainString()+":"+item.quarantineReason()).toList()+"|"+approval.paymentMethod().trim());
        List<Map<String,Object>> previousRefund=jdbc.queryForList("SELECT id,idempotency_key,approval_hash FROM refund_transactions WHERE shop_id=? AND sale_return_id=?",owner.shopId(),returnId);
        if(!previousRefund.isEmpty()) {
            Map<String,Object> previous=previousRefund.get(0);
            if(Objects.equals(previous.get("idempotency_key"),key)&&Objects.equals(previous.get("approval_hash"),approvalHash)) return load(owner.shopId(),returnId);
            throw new ReturnRuleException("This return has already been approved.");
        }
        if (!"PENDING".equals(header.get("status"))) throw new ReturnRuleException("Only pending returns can be approved.");
        long saleId = number(header.get("sale_id"));
        List<Map<String, Object>> saleLines = saleLines(owner.shopId(), saleId);
        Map<Long, Map<String, Object>> saleById = new LinkedHashMap<>();
        saleLines.forEach(line -> saleById.put(number(line.get("sale_item_id")), line));
        Map<Long,Amounts> originalAmounts=saleLineAmounts(saleLines,header);
        List<Map<String, Object>> requested = jdbc.queryForList("SELECT id,sale_item_id,requested_quantity FROM sale_return_items WHERE shop_id=? AND sale_return_id=? ORDER BY id FOR UPDATE", owner.shopId(), returnId);
        Map<Long, ApprovedLine> decisions = new HashMap<>();
        approval.items().forEach(item -> {
            if (decisions.put(item.saleItemId(), item) != null) throw new ReturnRuleException("A sale line can appear only once in an approval.");
        });
        if (decisions.size() != requested.size()) throw new ReturnRuleException("Approve or quarantine every requested sale line.");
        BigDecimal refundTotal = ZERO;
        BigDecimal approvedTotal = ZERO;
        for (Map<String, Object> requestedLine : requested) {
            long itemId = number(requestedLine.get("sale_item_id"));
            ApprovedLine decision = decisions.get(itemId);
            if (decision == null) throw new ReturnRuleException("Approval contains an item not in this return request.");
            BigDecimal requestedQty = decimal(requestedLine.get("requested_quantity"));
            if (decision.approvedQuantity().compareTo(requestedQty) > 0 || decision.restockQuantity().compareTo(decision.approvedQuantity()) > 0)
                throw new ReturnRuleException("Approved and restock quantities must not exceed their requested quantities.");
            Map<String, Object> saleLine = saleById.get(itemId);
            BigDecimal cumulativeQty = priorApprovedQuantity(owner.shopId(), itemId).add(decision.approvedQuantity());
            approvedTotal=approvedTotal.add(decision.approvedQuantity());
            BigDecimal soldQty = decimal(saleLine.get("quantity"));
            if (cumulativeQty.compareTo(soldQty) > 0) throw new ReturnRuleException("Return quantity exceeds the quantity originally sold.");
            Amounts lineAmounts = originalAmounts.get(itemId);
            Amounts before = priorAmounts(owner.shopId(), itemId);
            BigDecimal subtotalPart = proportionalCumulative(lineAmounts.subtotal(), cumulativeQty, soldQty).subtract(before.subtotal());
            BigDecimal discountPart = proportionalCumulative(lineAmounts.discount(), cumulativeQty, soldQty).subtract(before.discount());
            BigDecimal taxPart = proportionalCumulative(lineAmounts.tax(), cumulativeQty, soldQty).subtract(before.tax());
            long returnItemId = number(requestedLine.get("id"));
            BigDecimal refundAmount = subtotalPart.subtract(discountPart).add(taxPart);
            String disposition = decision.restockQuantity().signum() == 0 ? "QUARANTINED" :
                    decision.restockQuantity().compareTo(decision.approvedQuantity()) == 0 ? "RESTOCKED" : "MIXED";
            jdbc.update("UPDATE sale_return_items SET approved_quantity=?,quantity=?,subtotal_refunded=?,discount_reversed=?,tax_reversed=?,disposition=?,restocked_quantity=?,quarantined_quantity=? WHERE shop_id=? AND id=?",
                    decision.approvedQuantity(), decision.approvedQuantity(), subtotalPart, discountPart, taxPart, disposition,
                    decision.restockQuantity(), decision.approvedQuantity().subtract(decision.restockQuantity()), owner.shopId(), returnItemId);
            refundTotal = refundTotal.add(subtotalPart).subtract(discountPart).add(taxPart);
            allocateAndRestock(owner.shopId(), returnItemId, itemId, decision.approvedQuantity(), decision.restockQuantity(),
                    decision.quarantineReason(), saleLine, LocalDate.now());
        }
        if (approvedTotal.signum() <= 0) throw new ReturnRuleException("At least one positive return quantity must be approved.");
        jdbc.update("UPDATE sale_returns SET status='APPROVED', reviewed_by_owner_id=?, reviewed_at=CURRENT_TIMESTAMP(6), subtotal_amount=(SELECT COALESCE(SUM(subtotal_refunded),0) FROM sale_return_items WHERE shop_id=? AND sale_return_id=?), discount_amount=(SELECT COALESCE(SUM(discount_reversed),0) FROM sale_return_items WHERE shop_id=? AND sale_return_id=?), tax_amount=(SELECT COALESCE(SUM(tax_reversed),0) FROM sale_return_items WHERE shop_id=? AND sale_return_id=?), total_refund_amount=? WHERE shop_id=? AND id=? AND status='PENDING'",
                owner.ownerId(), owner.shopId(), returnId, owner.shopId(), returnId, owner.shopId(), returnId, refundTotal, owner.shopId(), returnId);
        try {
            jdbc.update("INSERT INTO refund_transactions(shop_id,sale_id,sale_return_id,owner_id,refund_amount,payment_method,status,reason,recorded_at,idempotency_key,amount,approval_hash) VALUES(?,?,?,?,?,?, 'PENDING',?,CURRENT_TIMESTAMP(6),?,?,?)",
                    owner.shopId(), saleId, returnId, owner.ownerId(), refundTotal, approval.paymentMethod().trim(),
                    "Refund for return #" + returnId, key, refundTotal, approvalHash);
        } catch (DuplicateKeyException duplicate) {
            throw new ReturnRuleException("This refund idempotency key has already been used.");
        }
        return load(owner.shopId(), returnId);
    }

    private Map<Long, Amounts> saleLineAmounts(List<Map<String, Object>> saleLines, Map<String, Object> header) {
        // Use sale-level totals from the immutable original bill and assign rounding residual to its final line.
        long shopId = number(header.get("shop_id")); long saleId = number(header.get("sale_id"));
        Map<String,Object> sale = jdbc.queryForMap("SELECT subtotal,discount_amount,tax_amount FROM sales WHERE shop_id=? AND id=?",shopId,saleId);
        BigDecimal saleSubtotal=decimal(sale.get("subtotal")), saleDiscount=decimal(sale.get("discount_amount")), saleTax=decimal(sale.get("tax_amount"));
        BigDecimal subtotalSoFar=ZERO, discountSoFar=ZERO, taxSoFar=ZERO;
        Map<Long,Amounts> values=new HashMap<>();
        for(int index=0;index<saleLines.size();index++) {
            Map<String,Object> line=saleLines.get(index); long id=number(line.get("sale_item_id")); BigDecimal amount=decimal(line.get("line_total"));
            BigDecimal sub=index==saleLines.size()-1?saleSubtotal.subtract(subtotalSoFar):amount;
            BigDecimal disc=index==saleLines.size()-1?saleDiscount.subtract(discountSoFar):share(saleDiscount,amount,saleSubtotal);
            BigDecimal taxBase=saleSubtotal.subtract(saleDiscount);
            BigDecimal taxable=sub.subtract(disc);
            BigDecimal tax=index==saleLines.size()-1?saleTax.subtract(taxSoFar):share(saleTax,taxable,taxBase);
            values.put(id,new Amounts(sub,disc,tax)); subtotalSoFar=subtotalSoFar.add(sub); discountSoFar=discountSoFar.add(disc); taxSoFar=taxSoFar.add(tax);
        }
        return values;
    }

    private void allocateAndRestock(long shopId,long returnItemId,long saleItemId,BigDecimal approved,BigDecimal requestedRestock,
            String requestedQuarantineReason,Map<String,Object> saleLine,LocalDate today) {
        if(approved.signum()==0) return;
        List<Map<String,Object>> sources=jdbc.queryForList("SELECT a.id,a.inventory_batch_id,a.quantity,a.unit_cost,b.expiry_date,b.product_id " +
                "FROM sale_batch_allocations a LEFT JOIN inventory_batches b ON b.shop_id=a.shop_id AND b.id=a.inventory_batch_id " +
                "WHERE a.shop_id=? AND a.sale_item_id=? ORDER BY a.id",shopId,saleItemId);
        BigDecimal left=approved, restockLeft=requestedRestock;
        for(Map<String,Object> source:sources) {
            long sourceId=number(source.get("id")); BigDecimal prior=decimal(jdbc.queryForObject(
                    "SELECT COALESCE(SUM(quantity),0) FROM sale_return_allocations WHERE shop_id=? AND source_sale_batch_allocation_id=?",BigDecimal.class,shopId,sourceId));
            BigDecimal available=decimal(source.get("quantity")).subtract(prior).max(ZERO); BigDecimal qty=available.min(left);
            if(qty.signum()==0) continue;
            Object batchObj=source.get("inventory_batch_id"); Long batchId=batchObj==null?null:number(batchObj);
            boolean eligible=batchId!=null && source.get("expiry_date")!=null && !((java.sql.Date)source.get("expiry_date")).toLocalDate().isBefore(today);
            BigDecimal restocked=eligible?qty.min(restockLeft):ZERO;
            BigDecimal quarantined=qty.subtract(restocked);
            if(restocked.signum()>0) {
                jdbc.update("UPDATE inventory_batches SET quantity=quantity+? WHERE shop_id=? AND id=?",restocked,shopId,batchId);
                jdbc.update("INSERT INTO stock_movements(shop_id,product_id,movement_type,quantity_delta,unit,sale_item_id,reason) VALUES(?,?,'RETURN',?,?,?,?)",
                shopId,number(saleLine.get("product_id")),restocked,saleLine.get("unit"),saleItemId,"Approved sale return #"+returnIdForItem(shopId,returnItemId));
                jdbc.update("INSERT INTO sale_return_allocations(shop_id,sale_return_item_id,source_sale_batch_allocation_id,inventory_batch_id,quantity,unit_cost,disposition,quarantine_reason) VALUES(?,?,?,?,?,?, 'RESTOCKED',NULL)",
                        shopId,returnItemId,sourceId,batchId,restocked,source.get("unit_cost"));
                restockLeft=restockLeft.subtract(restocked);
            }
            if(quarantined.signum()>0) {
                String reason=batchId==null?"UNTRACEABLE":source.get("expiry_date")!=null&&((java.sql.Date)source.get("expiry_date")).toLocalDate().isBefore(today)?"EXPIRED":requestedQuarantineReason;
                jdbc.update("INSERT INTO sale_return_allocations(shop_id,sale_return_item_id,source_sale_batch_allocation_id,inventory_batch_id,quantity,unit_cost,disposition,quarantine_reason) VALUES(?,?,?,?,?,?, 'QUARANTINED',?)",
                    shopId,returnItemId,sourceId,batchId,quarantined,source.get("unit_cost"),reason);
            }
            left=left.subtract(qty); if(left.signum()==0) break;
        }
        // Pre-V24 sales may lack source allocations; their return stays auditable and quarantined, never inventing a cost or lot.
        if(left.signum()>0) throw new ReturnRuleException("Original sale allocation history is incomplete; the remaining units cannot be approved safely.");
    }

    private long returnIdForItem(long shopId,long itemId){return jdbc.queryForObject("SELECT sale_return_id FROM sale_return_items WHERE shop_id=? AND id=?",Long.class,shopId,itemId);}
    private BigDecimal priorApprovedQuantity(long shopId,long saleItemId){return decimal(jdbc.queryForObject("SELECT COALESCE(SUM(ri.approved_quantity),0) FROM sale_return_items ri JOIN sale_returns r ON r.shop_id=ri.shop_id AND r.id=ri.sale_return_id WHERE ri.shop_id=? AND ri.sale_item_id=? AND r.status='APPROVED'",BigDecimal.class,shopId,saleItemId));}
    private Amounts priorAmounts(long shopId,long saleItemId){Map<String,Object> row=jdbc.queryForMap("SELECT COALESCE(SUM(subtotal_refunded),0) s,COALESCE(SUM(discount_reversed),0) d,COALESCE(SUM(tax_reversed),0) t FROM sale_return_items ri JOIN sale_returns r ON r.shop_id=ri.shop_id AND r.id=ri.sale_return_id WHERE ri.shop_id=? AND ri.sale_item_id=? AND r.status='APPROVED'",shopId,saleItemId);return new Amounts(decimal(row.get("s")),decimal(row.get("d")),decimal(row.get("t")));}

    @Transactional
    public Response reject(ShopOwnerPrincipal owner,long returnId,Decision decision){Map<String,Object> initial=readReturn(owner.shopId(),returnId);lockSale(owner.shopId(),number(initial.get("sale_id")));Map<String,Object> header=lockReturn(owner.shopId(),returnId);if(!"PENDING".equals(header.get("status")))throw new ReturnRuleException("Only pending returns can be rejected.");jdbc.update("UPDATE sale_returns SET status='REJECTED',reviewed_by_owner_id=?,review_note=?,reviewed_at=CURRENT_TIMESTAMP(6) WHERE shop_id=? AND id=?",owner.ownerId(),decision.reason().trim(),owner.shopId(),returnId);return load(owner.shopId(),returnId);}

    @Transactional
    public Refund settle(ShopOwnerPrincipal owner,long refundId,Settlement settlement,String idempotencyKey){String key=requiredKey(idempotencyKey);String settlementHash=hash(String.valueOf(settlement.externalReference()));Map<String,Object> row=jdbc.queryForMap("SELECT id,status,external_reference,settlement_key,settlement_hash FROM refund_transactions WHERE shop_id=? AND id=? FOR UPDATE",owner.shopId(),refundId);if("SETTLED".equals(row.get("status")) && Objects.equals(row.get("settlement_key"),key)&&Objects.equals(row.get("settlement_hash"),settlementHash))return refund(owner.shopId(),refundId);if(!"PENDING".equals(row.get("status")))throw new ReturnRuleException("Only pending refunds can be settled.");jdbc.update("UPDATE refund_transactions SET status='SETTLED',external_reference=?,settlement_key=?,settlement_hash=?,settled_by_owner_id=?,settled_at=CURRENT_TIMESTAMP(6) WHERE shop_id=? AND id=?",settlement.externalReference(),key,settlementHash,owner.ownerId(),owner.shopId(),refundId);return refund(owner.shopId(),refundId);}

    @Transactional
    public Refund fail(ShopOwnerPrincipal owner,long refundId,Decision decision){Map<String,Object> row=jdbc.queryForMap("SELECT status FROM refund_transactions WHERE shop_id=? AND id=? FOR UPDATE",owner.shopId(),refundId);if(!"PENDING".equals(row.get("status")))throw new ReturnRuleException("Only pending refunds can be marked failed.");jdbc.update("UPDATE refund_transactions SET status='FAILED',failure_reason=?,failed_by_owner_id=? WHERE shop_id=? AND id=?",decision.reason().trim(),owner.ownerId(),owner.shopId(),refundId);return refund(owner.shopId(),refundId);}

    @Transactional(readOnly=true)
    public List<Response> list(ShopOwnerPrincipal owner,long saleId){if(jdbc.query("SELECT id FROM sales WHERE shop_id=? AND id=?",(rs,n)->rs.getLong(1),owner.shopId(),saleId).isEmpty())throw new SaleNotFoundException();return jdbc.query("SELECT id FROM sale_returns WHERE shop_id=? AND sale_id=? ORDER BY created_at DESC,id DESC",(rs,n)->load(owner.shopId(),rs.getLong(1)),owner.shopId(),saleId);}

    private Response load(long shopId,long id){Map<String,Object> h=jdbc.queryForMap("SELECT id,sale_id,status,reason,created_at FROM sale_returns WHERE shop_id=? AND id=?",shopId,id);List<ReturnLine> lines=jdbc.query("SELECT ri.id,ri.sale_item_id,p.name,ri.requested_quantity,ri.approved_quantity,ri.subtotal_refunded,ri.discount_reversed,ri.tax_reversed FROM sale_return_items ri JOIN sale_items si ON si.shop_id=ri.shop_id AND si.id=ri.sale_item_id JOIN products p ON p.shop_id=si.shop_id AND p.id=si.product_id WHERE ri.shop_id=? AND ri.sale_return_id=? ORDER BY si.line_number",(rs,n)->new ReturnLine(rs.getLong(2),rs.getString(3),rs.getBigDecimal(4),rs.getBigDecimal(5),rs.getBigDecimal(6),rs.getBigDecimal(7),rs.getBigDecimal(8),rs.getBigDecimal(6)==null?null:rs.getBigDecimal(6).subtract(rs.getBigDecimal(7)).add(rs.getBigDecimal(8)),allocationRows(shopId,rs.getLong(1))),shopId,id);List<Refund> refunds=jdbc.query("SELECT id,amount,payment_method,status,reason,failure_reason,external_reference,created_at,settled_at FROM refund_transactions WHERE shop_id=? AND sale_return_id=?",(rs,n)->refundRow(rs),shopId,id);return new Response(number(h.get("id")),number(h.get("sale_id")),(String)h.get("status"),(String)h.get("reason"),instant(h.get("created_at")),lines,refunds.isEmpty()?null:refunds.get(0));}
    private List<ReturnAllocation> allocationRows(long shopId,long returnItemId){return jdbc.query("SELECT source_sale_batch_allocation_id,inventory_batch_id,quantity,unit_cost,disposition,quarantine_reason FROM sale_return_allocations WHERE shop_id=? AND sale_return_item_id=? ORDER BY id",(rs,n)->{Number batch=(Number)rs.getObject(2);return new ReturnAllocation(rs.getLong(1),batch==null?null:batch.longValue(),rs.getBigDecimal(3),rs.getBigDecimal(4),rs.getString(5),rs.getString(6));},shopId,returnItemId);}
    private Refund refund(long shopId,long id){return jdbc.queryForObject("SELECT id,amount,payment_method,status,reason,failure_reason,external_reference,created_at,settled_at FROM refund_transactions WHERE shop_id=? AND id=?",(rs,n)->refundRow(rs),shopId,id);}
    private static Refund refundRow(ResultSet rs)throws SQLException{return new Refund(rs.getLong("id"),rs.getBigDecimal("amount"),rs.getString("payment_method"),rs.getString("status"),rs.getString("reason"),rs.getString("failure_reason"),rs.getString("external_reference"),rs.getTimestamp("created_at").toInstant(),rs.getTimestamp("settled_at")==null?null:rs.getTimestamp("settled_at").toInstant());}
    private Map<String,Object> readReturn(long shopId,long id){try{return jdbc.queryForMap("SELECT id,shop_id,sale_id,status FROM sale_returns WHERE shop_id=? AND id=?",shopId,id);}catch(org.springframework.dao.EmptyResultDataAccessException missing){throw new ReturnRuleException("Return was not found.");}}
    private Map<String,Object> lockReturn(long shopId,long id){try{return jdbc.queryForMap("SELECT id,shop_id,sale_id,status FROM sale_returns WHERE shop_id=? AND id=? FOR UPDATE",shopId,id);}catch(org.springframework.dao.EmptyResultDataAccessException missing){throw new ReturnRuleException("Return was not found.");}}
    private void lockSale(long shopId,long saleId){List<Long> rows=jdbc.query("SELECT id FROM sales WHERE shop_id=? AND id=? FOR UPDATE",(rs,n)->rs.getLong(1),shopId,saleId);if(rows.isEmpty())throw new SaleNotFoundException();}
    private List<Map<String,Object>> saleLines(long shopId,long saleId){return jdbc.queryForList("SELECT si.id sale_item_id,si.product_id,si.quantity,si.unit,si.line_total,si.unit_price,si.line_number FROM sale_items si WHERE si.shop_id=? AND si.sale_id=? ORDER BY si.line_number",shopId,saleId);}
    private static BigDecimal proportionalCumulative(BigDecimal whole,BigDecimal returned,BigDecimal sold){if(returned.compareTo(sold)==0)return whole;return whole.multiply(returned).divide(sold,4,RoundingMode.HALF_UP);}
    private static BigDecimal share(BigDecimal amount,BigDecimal part,BigDecimal total){if(total.signum()==0)return ZERO;return amount.multiply(part).divide(total,4,RoundingMode.HALF_UP);}
    private static String requiredKey(String key){if(key==null||key.isBlank()||key.length()>100)throw new ReturnRuleException("A unique Idempotency-Key header of at most 100 characters is required.");return key.trim();}
    private static BigDecimal decimal(Object value){return value==null?ZERO:value instanceof BigDecimal b?b:new BigDecimal(value.toString());}
    private static long number(Object value){return ((Number)value).longValue();}
    private static Instant instant(Object value){return value instanceof java.sql.Timestamp timestamp?timestamp.toInstant():(Instant)value;}
    private static String hash(Object value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(String.valueOf(value).getBytes(StandardCharsets.UTF_8)));}catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}}
    private record Amounts(BigDecimal subtotal,BigDecimal discount,BigDecimal tax){}
}
