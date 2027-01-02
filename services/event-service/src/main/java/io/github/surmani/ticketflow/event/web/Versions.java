package io.github.surmani.ticketflow.event.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * Optimistic locking over HTTP (RFC 9110). Responses carry the resource version as a strong {@code ETag}, for example
 * {@code "3"}; an update must send it back in {@code If-Match}.
 *
 * <ul>
 *   <li>no {@code If-Match}, or {@code *}: {@code 428 Precondition Required}. RFC 9110 lets {@code *} mean "if it
 *       exists", but that would skip the version check, so a specific ETag is required;
 *   <li>a weak ETag ({@code W/"3"}): {@code 412}, because changes use the strong comparison (RFC 9110, 13.1.1);
 *   <li>not an ETag this service issued: {@code 400};
 *   <li>an outdated version (someone else changed it since): {@code 412 Precondition Failed}.
 * </ul>
 *
 * Every change to an existing resource (update, status change, delete) needs it, not only updates: an admin acting on
 * an outdated view must not cancel or delete something they have not seen.
 */
public final class Versions {

    private Versions() {}

    public static String etag(long version) {
        return "\"" + version + "\"";
    }

    /** The version in an {@code If-Match} header. */
    public static long fromIfMatch(String ifMatch) {
        String value = ifMatch == null ? "" : ifMatch.strip();
        if (value.isEmpty() || value.equals("*")) {
            throw problem(
                    HttpStatus.PRECONDITION_REQUIRED,
                    "Precondition required",
                    "Send the ETag you read in an If-Match header, so your change cannot overwrite someone else's.");
        }
        if (value.startsWith("W/")) {
            // A weak ETag never matches in the strong comparison that changes require.
            throw stale();
        }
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
