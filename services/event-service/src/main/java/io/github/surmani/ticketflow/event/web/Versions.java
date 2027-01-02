package io.github.surmani.ticketflow.event.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * Optimistic locking over HTTP (RFC 9110). Responses carry the resource version as a strong {@code ETag}, for example
 * {@code "3"}; an update must send it back in {@code If-Match}.
 *
 * <ul>
 *   <li>no {@code If-Match}: {@code 428 Precondition Required}, so an update can never blindly overwrite;
 *   <li>not a version this service issued: {@code 400};
 *   <li>an outdated version (someone else changed it since): {@code 412 Precondition Failed}.
 * </ul>
 */
public final class Versions {

    private Versions() {}

    public static String etag(long version) {
        return "\"" + version + "\"";
    }

    /** The version in an {@code If-Match} header. */
    public static long fromIfMatch(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            throw problem(
                    HttpStatus.PRECONDITION_REQUIRED,
                    "Precondition required",
                    "Send the ETag you read in an If-Match header, so your change cannot overwrite someone else's.");
        }
        String value = ifMatch.strip();
        if (value.length() < 3
                || value.length() > 21
                || value.charAt(0) != '"'
                || value.charAt(value.length() - 1) != '"') {
            throw invalid();
        }
        try {
            long version = Long.parseLong(value.substring(1, value.length() - 1));
            if (version < 0) {
                throw invalid();
            }
            return version;
        } catch (NumberFormatException e) {
            throw invalid();
        }
    }

    public static void requireCurrent(long current, long expected) {
        if (current != expected) {
            throw stale();
        }
    }

    public static ErrorResponseException stale() {
        return problem(
                HttpStatus.PRECONDITION_FAILED,
                "Changed by someone else",
                "This resource was changed since you read it. Read it again and reapply your change.");
    }

    private static ErrorResponseException invalid() {
        return problem(HttpStatus.BAD_REQUEST, "Invalid If-Match", "If-Match must be an ETag returned by this API.");
    }

    private static ErrorResponseException problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return new ErrorResponseException(status, problem, null);
    }
}
