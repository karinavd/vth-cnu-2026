package ua.cdu.edu.fotius.fspm.valorant.analytics.application;

/** Use-case failure; the HTTP adapter decides which status to return. */
public class MatchSubmissionException extends RuntimeException {
    public enum Reason { INVALID_ROSTER, ALREADY_SUBMITTED, ARCHIVE_FAILED, PERSISTENCE_FAILED }

    private final Reason reason;

    public MatchSubmissionException(Reason reason, String message) {
        this(reason, message, null);
    }

    public MatchSubmissionException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
