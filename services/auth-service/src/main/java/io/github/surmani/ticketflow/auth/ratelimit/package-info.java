/**
 * Brute-force protection: rate limits per client IP and per account, and a temporary lockout after repeated failed
 * logins. State lives in Redis, so the limits hold across every instance of the service.
 */
package io.github.surmani.ticketflow.auth.ratelimit;
