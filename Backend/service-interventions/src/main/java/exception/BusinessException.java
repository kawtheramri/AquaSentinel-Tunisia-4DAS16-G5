package exception;

import org.springframework.http.HttpStatus;

public class BusinessException extends RuntimeException {
    private final HttpStatus status;
    private final Object details;
    public BusinessException(HttpStatus status, String message) { this(status, message, null); }
    public BusinessException(HttpStatus status, String message, Object details) { super(message); this.status=status; this.details=details; }
    public HttpStatus getStatus() { return status; }
    public Object getDetails() { return details; }
}
