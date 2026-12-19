package com.smartstock.common;

import com.smartstock.auth.DuplicateOwnerEmailException;
import com.smartstock.ai.AiIntegrationException;
import com.smartstock.auth.InvalidCredentialsException;
import com.smartstock.auth.GoogleAccountSetupRequiredException;
import com.smartstock.auth.RegistrationException;
import com.smartstock.inventory.InsufficientStockException;
import com.smartstock.inventory.InvalidStockAdjustmentException;
import com.smartstock.products.DuplicateProductSkuException;
import com.smartstock.products.ProductNotFoundException;
import com.smartstock.dashboard.InvalidDashboardRequestException;
import com.smartstock.purchases.InvalidPurchaseException;
import com.smartstock.purchases.PurchaseNotFoundException;
import com.smartstock.purchases.SupplierNotFoundException;
import com.smartstock.purchases.DuplicateSupplierException;
import com.smartstock.purchases.DuplicateInvoiceException;
import com.smartstock.sales.IdempotencyConflictException;
import com.smartstock.sales.InvalidReturnException;
import com.smartstock.sales.InvalidSaleException;
import com.smartstock.sales.ReturnNotFoundException;
import com.smartstock.sales.SaleNotFoundException;
import com.smartstock.reports.InvalidReportRequestException;
import com.smartstock.notifications.InvalidNotificationRequestException;
import com.smartstock.notifications.NotificationNotFoundException;
import com.smartstock.festivals.FestivalEventNotFoundException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
    @ExceptionHandler(DuplicateInvoiceException.class)
    ResponseEntity<ProblemDetail> handleDuplicateInvoice() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem(HttpStatus.CONFLICT,
                "Duplicate invoice", "An invoice with this supplier and invoice number already exists in this shop.", "DUPLICATE_INVOICE"));
    }
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> handleInvalidArgument(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(problem(HttpStatus.BAD_REQUEST, "Invalid request",
                exception.getMessage(), "INVALID_REQUEST"));
    }

    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<ProblemDetail> handleUnavailable(IllegalStateException exception) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(problem(HttpStatus.SERVICE_UNAVAILABLE,
                "Service unavailable", exception.getMessage(), "SERVICE_UNAVAILABLE"));
    }
    @ExceptionHandler({FestivalEventNotFoundException.class,
            com.smartstock.festival.FestivalEventNotFoundException.class})
    ResponseEntity<ProblemDetail> handleFestivalNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem(HttpStatus.NOT_FOUND,
                "Festival event not found", "The requested event was not found in this shop.", "FESTIVAL_NOT_FOUND"));
    }

    @ExceptionHandler(InvalidNotificationRequestException.class)
    ResponseEntity<ProblemDetail> handleInvalidNotification(InvalidNotificationRequestException exception) {
        return ResponseEntity.badRequest().body(problem(HttpStatus.BAD_REQUEST, "Invalid notification request",
                exception.getMessage(), "INVALID_NOTIFICATION_REQUEST"));
    }

    @ExceptionHandler(NotificationNotFoundException.class)
    ResponseEntity<ProblemDetail> handleNotificationNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem(HttpStatus.NOT_FOUND, "Notification not found",
                "The requested notification was not found in this shop.", "NOTIFICATION_NOT_FOUND"));
    }
    @ExceptionHandler(InvalidReportRequestException.class)
    ResponseEntity<ProblemDetail> handleInvalidReport(InvalidReportRequestException exception) {
        return ResponseEntity.badRequest().body(problem(
                HttpStatus.BAD_REQUEST, "Invalid report request", exception.getMessage(), "INVALID_REPORT_REQUEST"));
    }
    @ExceptionHandler(InvalidDashboardRequestException.class)
    ResponseEntity<ProblemDetail> handleInvalidDashboardRequest(InvalidDashboardRequestException exception) {
        return ResponseEntity.badRequest().body(problem(
                HttpStatus.BAD_REQUEST, "Invalid dashboard request", exception.getMessage(), "INVALID_DASHBOARD_REQUEST"));
    }

    @ExceptionHandler(InvalidPurchaseException.class)
    ResponseEntity<ProblemDetail> handleInvalidPurchase(InvalidPurchaseException exception) {
        return ResponseEntity.badRequest().body(problem(
                HttpStatus.BAD_REQUEST, "Invalid purchase", exception.getMessage(), "INVALID_PURCHASE"));
    }

    @ExceptionHandler(PurchaseNotFoundException.class)
    ResponseEntity<ProblemDetail> handlePurchaseNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem(
                HttpStatus.NOT_FOUND, "Purchase not found", "The requested purchase was not found.", "PURCHASE_NOT_FOUND"));
    }

    @ExceptionHandler(SupplierNotFoundException.class)
    ResponseEntity<ProblemDetail> handleSupplierNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem(
                HttpStatus.NOT_FOUND, "Supplier not found", "The requested supplier was not found in this shop.",
                "SUPPLIER_NOT_FOUND"));
    }

    @ExceptionHandler(DuplicateSupplierException.class)
    ResponseEntity<ProblemDetail> handleDuplicateSupplier() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem(
                HttpStatus.CONFLICT, "Supplier already exists", "A supplier with this name already exists in this shop.",
                "DUPLICATE_SUPPLIER"));
    }

    @ExceptionHandler(InvalidSaleException.class)
    ResponseEntity<ProblemDetail> handleInvalidSale(InvalidSaleException exception) {
        return ResponseEntity.badRequest().body(problem(HttpStatus.BAD_REQUEST,"Invalid sale",exception.getMessage(),"INVALID_SALE"));
    }
    @ExceptionHandler(SaleNotFoundException.class)
    ResponseEntity<ProblemDetail> handleSaleNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem(HttpStatus.NOT_FOUND,"Sale not found","The requested sale was not found.","SALE_NOT_FOUND"));
    }
    @ExceptionHandler(InvalidReturnException.class)
    ResponseEntity<ProblemDetail> handleInvalidReturn(InvalidReturnException exception) {
        return ResponseEntity.badRequest().body(problem(
                HttpStatus.BAD_REQUEST, "Invalid return or refund", exception.getMessage(), "INVALID_RETURN"));
    }
    @ExceptionHandler(ReturnNotFoundException.class)
    ResponseEntity<ProblemDetail> handleReturnNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem(
                HttpStatus.NOT_FOUND, "Return not found", "The requested sale return was not found.", "RETURN_NOT_FOUND"));
    }
    @ExceptionHandler(IdempotencyConflictException.class)
    ResponseEntity<ProblemDetail> handleIdempotencyConflict(IdempotencyConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem(
                HttpStatus.CONFLICT, "Idempotency key conflict", exception.getMessage(), "IDEMPOTENCY_CONFLICT"));
    }
    @ExceptionHandler(AiIntegrationException.class)
    ResponseEntity<ProblemDetail> handleAiUnavailable(AiIntegrationException exception) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(problem(
                HttpStatus.SERVICE_UNAVAILABLE,
                "AI service unavailable",
                "AI analysis is temporarily unavailable. Check that the AI service is running and that AI_SERVICE_URL and AI_SERVICE_TOKEN match the AI service configuration.",
                "AI_SERVICE_UNAVAILABLE"));
    }
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException exception) {
        Map<String, String> fields = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().stream()
                .sorted((first, second) -> first.getField().compareTo(second.getField()))
                .forEach(error -> fields.putIfAbsent(error.getField(), safeMessage(error)));
        ProblemDetail problem = problem(
                HttpStatus.BAD_REQUEST, "Invalid request", "One or more fields are invalid.", "VALIDATION_ERROR");
        problem.setProperty("fieldErrors", fields);
        return ResponseEntity.badRequest().body(problem);
    }

    @ExceptionHandler(RegistrationException.class)
    ResponseEntity<ProblemDetail> handleRegistration(RegistrationException exception) {
        return ResponseEntity.badRequest().body(problem(
                HttpStatus.BAD_REQUEST, "Invalid registration", exception.getMessage(), "INVALID_REGISTRATION"));
    }

    @ExceptionHandler(DuplicateOwnerEmailException.class)
    ResponseEntity<ProblemDetail> handleDuplicateEmail() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem(
                HttpStatus.CONFLICT,
                "Email already registered",
                "An owner account already exists for this email.",
                "DUPLICATE_EMAIL"));
    }

    @ExceptionHandler(DuplicateProductSkuException.class)
    ResponseEntity<ProblemDetail> handleDuplicateProductSku() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem(
                HttpStatus.CONFLICT,
                "SKU already in use",
                "A product with this SKU already exists in this shop.",
                "DUPLICATE_SKU"));
    }

    @ExceptionHandler(ProductNotFoundException.class)
    ResponseEntity<ProblemDetail> handleProductNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem(
                HttpStatus.NOT_FOUND, "Product not found", "The requested product was not found.", "PRODUCT_NOT_FOUND"));
    }

    @ExceptionHandler(InsufficientStockException.class)
    ResponseEntity<ProblemDetail> handleInsufficientStock(InsufficientStockException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem(
                HttpStatus.CONFLICT, "Insufficient stock", exception.getMessage(), "INSUFFICIENT_STOCK"));
    }

    @ExceptionHandler(InvalidStockAdjustmentException.class)
    ResponseEntity<ProblemDetail> handleInvalidStockAdjustment(InvalidStockAdjustmentException exception) {
        return ResponseEntity.badRequest().body(problem(
                HttpStatus.BAD_REQUEST, "Invalid stock adjustment", exception.getMessage(), "INVALID_STOCK_ADJUSTMENT"));
    }

    @ExceptionHandler(GoogleAccountSetupRequiredException.class)
    ResponseEntity<ProblemDetail> handleGoogleAccountSetupRequired() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem(
                HttpStatus.CONFLICT,
                "Complete your shop profile",
                "Enter your shop name and location to create your SmartStock owner account.",
                "GOOGLE_ACCOUNT_SETUP_REQUIRED"));
    }

    @ExceptionHandler({InvalidCredentialsException.class, JwtException.class})
    ResponseEntity<ProblemDetail> handleInvalidCredentials() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(problem(
                HttpStatus.UNAUTHORIZED,
                "Authentication failed",
                "Email or password is incorrect.",
                "INVALID_CREDENTIALS"));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> handleConflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem(
                HttpStatus.CONFLICT,
                "Data conflict",
                "The request conflicts with existing data.",
                "DATA_CONFLICT"));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ProblemDetail> handleUnreadableRequest() {
        return ResponseEntity.badRequest().body(problem(
                HttpStatus.BAD_REQUEST, "Invalid request", "The request body is malformed.", "INVALID_REQUEST"));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<ProblemDetail> handleMissingParameter(MissingServletRequestParameterException exception) {
        return ResponseEntity.badRequest().body(problem(
                HttpStatus.BAD_REQUEST,
                "Invalid request",
                "Missing required parameter: " + exception.getParameterName() + ".",
                "INVALID_REQUEST"));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ProblemDetail> handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
        return ResponseEntity.badRequest().body(problem(
                HttpStatus.BAD_REQUEST,
                "Invalid request",
                "Invalid value for parameter: " + exception.getName() + ".",
                "INVALID_REQUEST"));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(Exception exception) {
        log.error("Unhandled API request failure", exception);
        return ResponseEntity.internalServerError().body(problem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Internal server error",
                "The request could not be completed.",
                "INTERNAL_ERROR"));
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail, String code) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setProperty("code", code);
        return problem;
    }

    private static String safeMessage(FieldError error) {
        String message = error.getDefaultMessage();
        return message == null || message.isBlank() ? "Invalid value." : message;
    }
}
