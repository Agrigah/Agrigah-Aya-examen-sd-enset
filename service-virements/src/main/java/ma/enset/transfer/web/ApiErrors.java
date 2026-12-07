package ma.enset.transfer.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Locale;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;

@RestControllerAdvice
public class ApiErrors {
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail invalidRequest(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage()).sorted().collect(Collectors.joining("; "));
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ProblemDetail invalidFormat(Exception ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid JSON, value, or enum. Check the API schema.");
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail domainError(Exception ex) {
        Throwable cause = ex;
        while ((cause instanceof CompletionException || cause instanceof ExecutionException || cause.getClass().getSimpleName().equals("CommandExecutionException")) && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = cause.getMessage() == null ? "Request failed" : cause.getMessage();
        String lower = message.toLowerCase(Locale.ROOT);
        HttpStatus status;
        if (lower.contains("not found") || lower.contains("aggregate was not found")) status = HttpStatus.NOT_FOUND;
        else if (cause instanceof IllegalStateException || lower.contains("already exists") || lower.contains("aggregate identifier")
                || lower.contains("sequence number") || lower.contains("terminal") || lower.contains("pending required")) status = HttpStatus.CONFLICT;
        else if (cause instanceof IllegalArgumentException || lower.contains("invalid") || lower.contains("required")
                || lower.contains("insufficient") || lower.contains("greater than") || lower.contains("does not exist")
                || lower.contains("at most") || lower.contains("two decimal")) status = HttpStatus.BAD_REQUEST;
        else status = HttpStatus.SERVICE_UNAVAILABLE;
        return ProblemDetail.forStatusAndDetail(status, status == HttpStatus.SERVICE_UNAVAILABLE ? "Backend unavailable. Retry shortly." : message);
    }
}
