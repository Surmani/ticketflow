package io.github.surmani.ticketflow.auth.login;

import io.github.surmani.ticketflow.auth.jwt.AccessTokenService;
import io.github.surmani.ticketflow.auth.login.LoginFailedException.Reason;
import io.github.surmani.ticketflow.auth.ratelimit.LoginLockout;
import io.github.surmani.ticketflow.auth.ratelimit.RateLimiter;
import io.github.surmani.ticketflow.auth.security.PasswordHashingLimiter;
import io.github.surmani.ticketflow.auth.session.RefreshTokenService;
import io.github.surmani.ticketflow.auth.session.TokenResponse;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;

/** Checks credentials and starts a session: an access token and a refresh token. */
@Service
public class LoginService {

    private static final Logger LOG = LoggerFactory.getLogger(LoginService.class);

    private final AuthenticationManager authenticationManager;
    private final PasswordHashingLimiter hashingLimiter;
    private final UserRepository users;
    private final AccessTokenService accessTokens;
    private final RefreshTokenService refreshTokens;
    private final RateLimiter rateLimiter;
    private final LoginLockout lockout;

    LoginService(
            AuthenticationManager authenticationManager,
            PasswordHashingLimiter hashingLimiter,
            UserRepository users,
            AccessTokenService accessTokens,
            RefreshTokenService refreshTokens,
            RateLimiter rateLimiter,
            LoginLockout lockout) {
        this.authenticationManager = authenticationManager;
        this.hashingLimiter = hashingLimiter;
        this.users = users;
        this.accessTokens = accessTokens;
        this.refreshTokens = refreshTokens;
        this.rateLimiter = rateLimiter;
        this.lockout = lockout;
    }

    /**
     * Logs in with e-mail and password.
     *
     * @throws LoginFailedException if the credentials are wrong or the account cannot log in
     * @throws PasswordHashingLimiter.HashingCapacityExceededException if the service is too busy (HTTP 429)
     * @throws io.github.surmani.ticketflow.auth.ratelimit.RateLimitExceededException if this IP or e-mail made too many
     *     attempts, or the e-mail is temporarily locked after failed logins (HTTP 429)
     */
    public TokenResponse login(String email, String password, String remoteAddress) {
        // Both checks run before the password hash is verified, so a blocked attacker costs almost nothing.
        rateLimiter.checkLogin(remoteAddress, email);
        lockout.ensureNotLocked(email);
        Authentication authentication;
        try {
            // Checking an Argon2id hash is as expensive as creating one: it shares the same concurrency limit.
            authentication = hashingLimiter.run(() -> authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(email, password)));
        } catch (LockedException e) {
            // The account status is checked only after a correct password (see AuthenticationConfig).
            lockout.recordSuccess(email);
            LOG.info("Login refused: account locked");
            throw new LoginFailedException(Reason.LOCKED);
        } catch (DisabledException e) {
            lockout.recordSuccess(email);
            LOG.info("Login refused: account not active");
            throw new LoginFailedException(Reason.NOT_ACTIVE);
        } catch (BadCredentialsException e) {
            lockout.recordFailure(email);
            LOG.info("Login failed: bad credentials");
            throw new LoginFailedException(Reason.BAD_CREDENTIALS);
        } catch (AuthenticationException e) {
            lockout.recordFailure(email);
            LOG.info("Login failed: {}", e.getClass().getSimpleName());
            throw new LoginFailedException(Reason.BAD_CREDENTIALS);
        }
        lockout.recordSuccess(email);
        User user = users.findByEmail(authentication.getName())
                .orElseThrow(() -> new LoginFailedException(Reason.BAD_CREDENTIALS));
        LOG.info("Login succeeded: userId={}", user.getId());
        return TokenResponse.of(accessTokens.issue(user), refreshTokens.startSession(user));
    }
}
