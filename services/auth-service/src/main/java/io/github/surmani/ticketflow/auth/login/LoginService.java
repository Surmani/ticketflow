package io.github.surmani.ticketflow.auth.login;

import io.github.surmani.ticketflow.auth.jwt.AccessTokenService;
import io.github.surmani.ticketflow.auth.login.LoginFailedException.Reason;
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

    LoginService(
            AuthenticationManager authenticationManager,
            PasswordHashingLimiter hashingLimiter,
            UserRepository users,
            AccessTokenService accessTokens,
            RefreshTokenService refreshTokens) {
        this.authenticationManager = authenticationManager;
        this.hashingLimiter = hashingLimiter;
        this.users = users;
        this.accessTokens = accessTokens;
        this.refreshTokens = refreshTokens;
    }

    /**
     * Logs in with e-mail and password.
     *
     * @throws LoginFailedException if the credentials are wrong or the account cannot log in
     * @throws PasswordHashingLimiter.HashingCapacityExceededException if the service is too busy (HTTP 429)
     */
    public TokenResponse login(String email, String password) {
        Authentication authentication;
        try {
            // Checking an Argon2id hash is as expensive as creating one: it shares the same concurrency limit.
            authentication = hashingLimiter.run(() -> authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(email, password)));
        } catch (LockedException e) {
            LOG.info("Login refused: account locked");
            throw new LoginFailedException(Reason.LOCKED);
        } catch (DisabledException e) {
            LOG.info("Login refused: account not active");
            throw new LoginFailedException(Reason.NOT_ACTIVE);
        } catch (BadCredentialsException e) {
            LOG.info("Login failed: bad credentials");
            throw new LoginFailedException(Reason.BAD_CREDENTIALS);
        } catch (AuthenticationException e) {
            LOG.info("Login failed: {}", e.getClass().getSimpleName());
            throw new LoginFailedException(Reason.BAD_CREDENTIALS);
        }
        User user = users.findByEmail(authentication.getName())
                .orElseThrow(() -> new LoginFailedException(Reason.BAD_CREDENTIALS));
        LOG.info("Login succeeded: userId={}", user.getId());
        return TokenResponse.of(accessTokens.issue(user), refreshTokens.startSession(user));
    }
}
