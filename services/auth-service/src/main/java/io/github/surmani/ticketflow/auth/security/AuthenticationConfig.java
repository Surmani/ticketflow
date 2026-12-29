package io.github.surmani.ticketflow.auth.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AccountStatusUserDetailsChecker;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Username (e-mail) and password authentication.
 *
 * <p>By default Spring Security checks whether an account is locked or disabled <em>before</em> checking the password,
 * which would tell anyone, without the password, that an account exists and is locked or unverified. Here the account
 * status is checked only <em>after</em> the password is proven correct. For an unknown e-mail, Spring Security still
 * runs a password check against a dummy hash, so the response time does not reveal whether the account exists.
 */
@Configuration(proxyBeanMethods = false)
public class AuthenticationConfig {

    @Bean
    AuthenticationManager authenticationManager(
            AccountUserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        provider.setPreAuthenticationChecks(user -> {});
        provider.setPostAuthenticationChecks(new AccountStatusUserDetailsChecker());
        ProviderManager manager = new ProviderManager(provider);
        // Do not keep the plain password in the Authentication object after login.
        manager.setEraseCredentialsAfterAuthentication(true);
        return manager;
    }
}
