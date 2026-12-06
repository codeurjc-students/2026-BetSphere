package es.codeurjc.betsphere.client.footballdata;

/** Sanitized failure: provider response bodies and credentials must not escape this adapter. */
public class FootballDataClientException extends RuntimeException {

    private final Integer httpStatus;

    public FootballDataClientException(String message, Integer httpStatus) {
        super(message);
        this.httpStatus = httpStatus;
    }

    public Integer getHttpStatus() { return httpStatus; }
}
