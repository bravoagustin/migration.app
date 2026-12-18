package com.reconciliation.engine.api;

import com.reconciliation.engine.domain.InvoiceValidationException;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(DuplicateBatchException.class)
    public ProblemDetail handleDuplicateBatch(DuplicateBatchException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Duplicate Batch File");
        problem.setType(URI.create("urn:reconciliation:error:duplicate-batch"));
        problem.setProperty("batchId", ex.getExistingBatchId());
        return problem;
    }

    @ExceptionHandler(OverlappingPeriodException.class)
    public ProblemDetail handleOverlappingPeriod(OverlappingPeriodException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Overlapping Batch Period");
        problem.setType(URI.create("urn:reconciliation:error:overlapping-period"));
        problem.setProperty("conflictingBatchId", ex.getConflictingBatchId());
        problem.setProperty("existingPeriodFrom", ex.getExistingPeriodFrom());
        problem.setProperty("existingPeriodTo", ex.getExistingPeriodTo());
        return problem;
    }

    @ExceptionHandler(QuarantineStateConflictException.class)
    public ProblemDetail handleQuarantineConflict(QuarantineStateConflictException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Quarantine State Conflict");
        problem.setType(URI.create("urn:reconciliation:error:quarantine-conflict"));
        return problem;
    }

    @ExceptionHandler(InvoiceValidationException.class)
    public ProblemDetail handleInvoiceValidation(InvoiceValidationException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Invoice Validation Failed");
        problem.setType(URI.create("urn:reconciliation:error:invoice-validation"));
        problem.setProperty("errorCode", ex.getErrorCode());
        return problem;
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Resource Not Found");
        problem.setType(URI.create("urn:reconciliation:error:not-found"));
        return problem;
    }

    @ExceptionHandler(InvalidBatchRequestException.class)
    public ProblemDetail handleInvalidRequest(InvalidBatchRequestException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Invalid Batch Request");
        problem.setType(URI.create("urn:reconciliation:error:invalid-request"));
        return problem;
    }

    @ExceptionHandler({
            MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class,
            MethodArgumentTypeMismatchException.class
    })
    public ProblemDetail handleMissingOrMalformedParameters(Exception ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Invalid Request Parameters");
        problem.setType(URI.create("urn:reconciliation:error:invalid-parameters"));
        return problem;
    }
}
