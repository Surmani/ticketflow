package io.github.surmani.ticketflow.auth.login;

import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Login endpoint. */
@RestController
@RequestMapping("/api/v1/auth")
class LoginController {

    private final LoginService loginService;

    LoginController(LoginService loginService) {
        this.loginService = loginService;
    }

    /** Returns an access token; the response is never cached, since it contains a credential. */
    @PostMapping("/login")
    ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        LoginResponse response = LoginResponse.of(loginService.login(request.email(), request.password()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }
}
