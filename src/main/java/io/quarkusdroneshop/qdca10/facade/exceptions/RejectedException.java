package io.quarkusdroneshop.qdca10.facade.exceptions;

/** 指示を設備の形式にできない理由。 */
public class RejectedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String reason;

    public RejectedException(String reason, String message) {
        super(message);
        this.reason = reason;
    }

    public String reason() {
        return reason;
    }
}
