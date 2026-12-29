package io.github.surmani.ticketflow.auth.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.surmani.ticketflow.auth.support.AuthServiceIntegrationTest;
import io.github.surmani.ticketflow.auth.user.Role;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Role-based access to the admin API, end to end with real tokens. */
@AuthServiceIntegrationTest
class AdminUsersIT {

    private static final String PASSWORD = "violet-tram-orbit-77";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AdminUserService adminUserService;

    private final JsonMapper json = JsonMapper.builder().build();

    private User admin;
    private User customer;
    private String adminToken;
    private String customerToken;

    @BeforeEach
    void createUsers() {
        users.deleteAll();
        String hash = passwordEncoder.encode(PASSWORD);
        admin = save("admin@example.com", hash, Role.ADMIN);
        customer = save("customer@example.com", hash);
        adminToken = login("admin@example.com").get("accessToken").asString();
        customerToken = login("customer@example.com").get("accessToken").asString();
    }

    @Test
    void adminTokenCarriesTheAdminRole() {
        String payload = new String(Base64.getUrlDecoder().decode(adminToken.split("\\.")[1]));
        assertThat(payload).contains("\"roles\":[\"ADMIN\",\"CUSTOMER\"]");
    }

    @Test
    void adminEndpointsRequireTheAdminRole() {
        String[] uris = {"/api/v1/admin/users", "/api/v1/admin/users/" + customer.getId()};
        for (String uri : uris) {
            assertThat(mvc.get().uri(uri)).as("no token").hasStatus(401);
            assertThat(mvc.get().uri(uri).header("Authorization", "Bearer " + customerToken))
                    .as("customer")
                    .hasStatus(403);
            assertThat(mvc.get().uri(uri).header("Authorization", "Bearer " + adminToken))
                    .as("admin")
                    .hasStatus(200);
        }
        assertThat(asCustomer(mvc.put().uri("/api/v1/admin/users/" + customer.getId() + "/roles/ADMIN")))
                .as("a customer cannot make themselves admin")
                .hasStatus(403);
        assertThat(users.findById(customer.getId()).orElseThrow().getRoles()).containsExactly(Role.CUSTOMER);
    }

    @Test
    void serviceIsProtectedEvenWithoutTheController() {
        assertThatThrownBy(() -> adminUserService.list(null, Pageable.ofSize(10)))
                .isInstanceOf(AuthenticationCredentialsNotFoundException.class);
    }

    @Test
    void listsUsersWithoutPasswordHashes() {
        MvcTestResult result = asAdmin(mvc.get().uri("/api/v1/admin/users?size=1"));

        assertThat(result)
                .hasStatus(200)
                .bodyJson()
                .isLenientlyEqualTo("{\"page\":0,\"size\":1,\"totalItems\":2,\"totalPages\":2}");
        assertThat(result).bodyText().doesNotContain("argon2").doesNotContain("password");
        assertThat(asAdmin(mvc.get().uri("/api/v1/admin/users?status=ACTIVE&size=100")))
                .bodyJson()
                .isLenientlyEqualTo("{\"totalItems\":2}");
        assertThat(asAdmin(mvc.get().uri("/api/v1/admin/users?size=101"))).hasStatus(400);
    }

    @Test
    void lockingAUserEndsTheirSessionsAndBlocksLogin() {
        String refreshToken = login("customer@example.com").get("refreshToken").asString();

        assertThat(changeStatus(customer.getId(), "LOCKED"))
                .hasStatus(200)
                .bodyJson()
                .isLenientlyEqualTo("{\"status\":\"LOCKED\"}");

        assertThat(post("/api/v1/auth/refresh", "{\"refreshToken\":\"" + refreshToken + "\"}"))
                .hasStatus(401);
        assertThat(loginResult("customer@example.com")).hasStatus(403);

        assertThat(changeStatus(customer.getId(), "ACTIVE")).hasStatus(200);
        assertThat(loginResult("customer@example.com")).hasStatus(200);
    }

    @Test
    void grantedRoleAppearsInTheNextToken() {
        assertThat(asAdmin(mvc.put().uri("/api/v1/admin/users/" + customer.getId() + "/roles/ORGANIZER")))
                .hasStatus(200)
                .bodyJson()
                .isLenientlyEqualTo("{\"roles\":[\"CUSTOMER\",\"ORGANIZER\"]}");

        String token = login("customer@example.com").get("accessToken").asString();
        assertThat(new String(Base64.getUrlDecoder().decode(token.split("\\.")[1])))
                .contains("\"roles\":[\"CUSTOMER\",\"ORGANIZER\"]");
    }

    @Test
    void revokingARoleEndsTheUsersSessions() {
        asAdmin(mvc.put().uri("/api/v1/admin/users/" + customer.getId() + "/roles/ORGANIZER"));
        String refreshToken = login("customer@example.com").get("refreshToken").asString();

        assertThat(asAdmin(mvc.delete().uri("/api/v1/admin/users/" + customer.getId() + "/roles/ORGANIZER")))
                .hasStatus(200);

        assertThat(post("/api/v1/auth/refresh", "{\"refreshToken\":\"" + refreshToken + "\"}"))
                .hasStatus(401);
    }

    @Test
    void adminsCannotLockThemselvesOutOrLoseTheLastRole() {
        assertThat(changeStatus(admin.getId(), "DISABLED")).hasStatus(409);
        assertThat(asAdmin(mvc.delete().uri("/api/v1/admin/users/" + admin.getId() + "/roles/ADMIN")))
                .hasStatus(409)
                .bodyJson()
                .isLenientlyEqualTo("{\"title\":\"Action not allowed\"}");
        assertThat(asAdmin(mvc.delete().uri("/api/v1/admin/users/" + customer.getId() + "/roles/CUSTOMER")))
                .as("last role")
                .hasStatus(409);
        assertThat(changeStatus(customer.getId(), "PENDING_VERIFICATION")).hasStatus(409);
    }

    @Test
    void invalidInputGetsClearErrors() {
        assertThat(asAdmin(mvc.get().uri("/api/v1/admin/users/" + UUID.randomUUID())))
                .hasStatus(404);
        assertThat(asAdmin(mvc.get().uri("/api/v1/admin/users/not-a-uuid"))).hasStatus(400);
        assertThat(asAdmin(mvc.put().uri("/api/v1/admin/users/" + customer.getId() + "/roles/SUPERUSER")))
                .hasStatus(400);
        assertThat(asAdmin(mvc.put()
                        .uri("/api/v1/admin/users/" + customer.getId() + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"BANNED\"}")))
                .hasStatus(400);
    }

    private User save(String email, String hash, Role... extraRoles) {
        User user = User.register(email, hash);
        user.changeStatus(UserStatus.ACTIVE);
        for (Role role : extraRoles) {
            user.grantRole(role);
        }
        return users.saveAndFlush(user);
    }

    private MvcTestResult changeStatus(UUID userId, String status) {
        return asAdmin(mvc.put()
                .uri("/api/v1/admin/users/" + userId + "/status")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + status + "\"}"));
    }

    private MvcTestResult asAdmin(MockMvcTester.MockMvcRequestBuilder request) {
        return request.header("Authorization", "Bearer " + adminToken).exchange();
    }

    private MvcTestResult asCustomer(MockMvcTester.MockMvcRequestBuilder request) {
        return request.header("Authorization", "Bearer " + customerToken).exchange();
    }

    private MvcTestResult loginResult(String email) {
        return post("/api/v1/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}");
    }

    private JsonNode login(String email) {
        MvcTestResult result = loginResult(email);
        assertThat(result).hasStatus(200);
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private MvcTestResult post(String uri, String body) {
        return mvc.post()
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }
}
