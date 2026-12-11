package exception;

// erreur metier renvoyee au client GraphQL avec un code (extensions.code)
public class BusinessException extends RuntimeException {

    public static final String NOT_FOUND = "NOT_FOUND";
    public static final String CONFLICT = "CONFLICT";
    public static final String BAD_REQUEST = "BAD_REQUEST";
    public static final String SERVICE_UNAVAILABLE = "SERVICE_UNAVAILABLE";

    private final String code;

    public BusinessException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
