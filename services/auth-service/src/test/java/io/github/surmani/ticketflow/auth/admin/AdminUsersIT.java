package io.github.surmani.ticketflow.auth.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.surmani.ticketflow.auth.support.AuthServiceIntegrationTest;
import io.github.surmani.ticketflow.auth.user.Role;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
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
    void lockedAdminCannotUseTheirStillValidTokenToRemoveTheOtherAdmin() {
        User second = save("second@example.com", passwordEncoder.encode(PASSWORD), Role.ADMIN);
        String secondToken = login("second@example.com").get("accessToken").asString();

        // The first admin locks the second one; the second one's access token has not expired yet.
        assertThat(changeStatus(second.getId(), "LOCKED")).hasStatus(200);

        assertThat(mvc.put()
                        .uri("/api/v1/admin/users/" + admin.getId() + "/status")
                        .header("Authorization", "Bearer " + secondToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"LOCKED\"}"))
                .hasStatus(403);
        assertThat(users.findById(admin.getId()).orElseThrow().getStatus()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void anotherAdminCanBeDemotedWhileOneRemains() {
        User second = save("second@example.com", passwordEncoder.encode(PASSWORD), Role.ADMIN);

        assertThat(asAdmin(mvc.delete().uri("/api/v1/admin/users/" + second.getId() + "/roles/ADMIN")))
                .hasStatus(200);
    }

    @Test
    void twoAdminsDemotingEachOtherAtOnceLeaveOneAdmin() throws Exception {
        for (int round = 0; round < 5; round++) {
            users.deleteAll();
            String hash = passwordEncoder.encode(PASSWORD);
            User first = save("first@example.com", hash, Role.ADMIN);
            User second = save("second@example.com", hash, Role.ADMIN);
            CountDownLatch start = new CountDownLatch(1);
            int currentRound = round;

            List<Boolean> results = new ArrayList<>();
            try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
                Future<Boolean> a = executor.submit(() -> demote(start, first.getId(), second.getId(), currentRound));
                Future<Boolean> b = executor.submit(() -> demote(start, second.getId(), first.getId(), currentRound));
                start.countDown();
                results.add(a.get(30, TimeUnit.SECONDS));
                results.add(b.get(30, TimeUnit.SECONDS));
            }

            assertThat(results).as("round " + round).containsOnlyOnce(true);
            assertThat(users.findAll())
                    .as("round " + round)
                    .filteredOn(user -> user.getStatus() == UserStatus.ACTIVE
                            && user.getRoles().contains(Role.ADMIN))
                    .hasSize(1);
        }
    }

    private boolean demote(CountDownLatch start, UUID adminId, UUID targetId, int round) throws Exception {
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(adminId.toString(), null, "ROLE_ADMIN"));
        try {
            start.await();
            // Alternate between the two ways of removing an admin.
            if (round % 2 == 0) {
                adminUserService.revokeRole(adminId, targetId, Role.ADMIN);
            } else {
                adminUserService.changeStatus(adminId, targetId, UserStatus.DISABLED);
            }
            return true;
        } catch (AdminActionNotAllowedException | AccessDeniedException refused) {
            return false;
        } finally {
            SecurityContextHolder.clearContext();
        }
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
