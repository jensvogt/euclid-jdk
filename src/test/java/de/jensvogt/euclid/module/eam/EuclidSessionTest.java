package de.jensvogt.euclid.module.eam;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import de.jensvogt.euclid.dto.eam.CopyUserGroupRequest;
import de.jensvogt.euclid.dto.eam.CopyUserGroupResponse;
import de.jensvogt.euclid.dto.eam.CopyUserRequest;
import de.jensvogt.euclid.dto.eam.CopyUserResponse;
import de.jensvogt.euclid.dto.eam.GrantRoleRequest;
import de.jensvogt.euclid.dto.eam.ListGrantsResponse;
import de.jensvogt.euclid.dto.eam.ListAccountsRequest;
import de.jensvogt.euclid.dto.eam.ListNamespacesRequest;
import de.jensvogt.euclid.dto.eam.ListPermissionsResponse;
import de.jensvogt.euclid.dto.eam.ListRolesRequest;
import de.jensvogt.euclid.dto.eam.ListUserGroupsRequest;
import de.jensvogt.euclid.dto.eam.ListUserRequest;
import de.jensvogt.euclid.dto.eam.RegisterResponse;
import de.jensvogt.euclid.dto.eam.ListRolesResponse;
import de.jensvogt.euclid.dto.eam.RoleRequest;
import de.jensvogt.euclid.dto.eam.PermissionCheckResponse;
import de.jensvogt.euclid.dto.eam.CreateAccessKeyResponse;
import de.jensvogt.euclid.dto.eam.ListAccountsResponse;
import de.jensvogt.euclid.dto.eam.ListMyAccountsResponse;
import de.jensvogt.euclid.dto.eam.ListNamespacesResponse;
import de.jensvogt.euclid.dto.eam.ListUserGroupsResponse;
import de.jensvogt.euclid.dto.eam.ListUserResponse;
import de.jensvogt.euclid.dto.eam.model.AccessKey;
import de.jensvogt.euclid.dto.eam.model.Account;
import de.jensvogt.euclid.dto.eam.model.Grant;
import de.jensvogt.euclid.dto.eam.model.Role;
import de.jensvogt.euclid.dto.eam.model.Namespace;
import de.jensvogt.euclid.dto.eam.model.User;
import de.jensvogt.euclid.dto.eam.model.UserGroup;
import de.jensvogt.euclid.exception.EuclidServiceException;
import de.jensvogt.euclid.module.ens.EuclidEns;
import de.jensvogt.euclid.module.eqs.EuclidEqs;
import de.jensvogt.euclid.module.esm.EuclidEsm;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers every {@link EuclidSession} action: routes to the right eam action with a
 * correctly-shaped request body, parses the response, surfaces non-2xx responses as
 * {@link EuclidServiceException}, and sends {@code x-euclid-namespace} once a namespace
 * is active - mirroring euclid-cli's EamCli.cpp.
 */
class EuclidSessionTest {

    private static final List<String> HEADERS_TO_CAPTURE = List.of("x-euclid-action", "x-euclid-target",
            "x-euclid-region", "x-euclid-account-id", "x-euclid-user-id", "x-euclid-namespace", "Authorization");

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void listUsersUsesDefaultsAndParsesResponse() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"users\":[" + userJson("bob") + "],\"total\":1}");
        });

        ListUserResponse response = newSession().listUsers();
        List<User> users = response.users();
        assertEquals(1, response.total(), "the server's total must survive rather than be dropped");

        assertEquals("list-users", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"prefix\":\"\"", "\"pageSize\":10", "\"pageIndex\":0",
                "\"sortColumn\":\"userId\"");
        assertEquals(1, users.size());
        User user = users.getFirst();
        assertEquals("bob", user.userId());
        assertEquals("user-ern", user.ern());
        assertEquals("863459426936", user.accountId());
    }

    @Test
    void listUsersWithExplicitParameters() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"users\":[],\"total\":0}");
        });

        newSession().listUsers("bo", 25, 2, "email");

        assertBodyContains(received.get().body(), "\"prefix\":\"bo\"", "\"pageSize\":25", "\"pageIndex\":2",
                "\"sortColumn\":\"email\"");
    }

    @Test
    void getUserSendsTheIdAndParsesTheUser() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"user\":" + userJson("bob") + "}");
        });

        User user = newSession().getUser("bob").user();

        assertEquals("get-user", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"userId\":\"bob\"");
        assertEquals("bob", user.userId());
        assertEquals("user-ern", user.ern());
        assertEquals("bob@example.com", user.email());
        assertEquals("863459426936", user.accountId());
    }

    @Test
    void getUserReadsTheSameShapeAListingDoes() throws Exception {
        // One parser behind both, so a field added to the user is picked up by both calls or by
        // neither - which is the whole reason get-user returns the listing's User rather than a
        // shape of its own.
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"user\":" + userJson("bob") + "}");
        });

        User fetched = newSession().getUser("bob").user();

        server.stop(0);
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"users\":[" + userJson("bob") + "],\"total\":1}");
        });

        assertEquals(newSession().listUsers().users().getFirst(), fetched);
    }

    @Test
    void getUserSurfacesAUserThatDoesNotExist() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 404, "{\"error\":\"User not found: nope\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newSession().getUser("nope"));

        assertEquals("eam", exception.service());
        assertEquals("get-user", exception.action());
        assertEquals(404, exception.statusCode());
    }

    @Test
    void registerSendsUserDetails() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newSession().register("eu-central-1", "863459426936", "bob", "s3cret", "bob@example.com", true);

        assertEquals("register", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"region\":\"eu-central-1\"", "\"accountId\":\"863459426936\"",
                "\"userId\":\"bob\"", "\"password\":\"s3cret\"", "\"email\":\"bob@example.com\"", "\"isAdmin\":true");
    }

    @Test
    void deleteUserSendsUserId() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newSession().deleteUser("bob");

        assertEquals("delete-user", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"userId\":\"bob\"");
    }

    @Test
    void changePasswordSendsBothPasswordsAndNamesNobody() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newSession().changePassword("old-one", "new-one");

        assertEquals("change-password", received.get().header("x-euclid-action"));
        // An empty userId is what tells the server this is the change rather than the reset.
        assertBodyContains(received.get().body(), "\"userId\":\"\"", "\"oldPassword\":\"old-one\"", "\"newPassword\":\"new-one\"");
    }

    @Test
    void resetPasswordNamesTheUserAndSendsNoOldPassword() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newSession().resetPassword("bob", "new-one");

        assertEquals("change-password", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"userId\":\"bob\"", "\"oldPassword\":\"\"", "\"newPassword\":\"new-one\"");
    }

    // The server reads a request naming yourself as the change, and would refuse this one for the
    // old password it did not get - so it is refused here instead, before anything is sent.
    @Test
    void resettingYourOwnPasswordIsRefusedBeforeItIsSent() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{}");
        });

        EuclidSession session = newSession();

        assertThrows(IllegalArgumentException.class, () -> session.resetPassword(session.userId(), "new-one"));
        assertNull(received.get(), "nothing may have reached the server");
    }

    @Test
    void changeUserIdSendsBothIdsAndParsesTheRenamedUser() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"user\":" + userJson("robert") + "}");
        });

        User user = newSession().changeUserId("bob", "robert").user();

        assertEquals("change-userid", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"userId\":\"bob\"", "\"newUserId\":\"robert\"");
        assertEquals("robert", user.userId());
        assertEquals("user-ern", user.ern());
    }

    @Test
    void changeUserIdSurfacesAnApplicationRunningAsTheUser() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 409, "{\"error\":\"User 'bob' is the identity application 'billing' runs as.\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newSession().changeUserId("bob", "robert"));

        assertEquals("eam", exception.service());
        assertEquals("change-userid", exception.action());
        assertEquals(409, exception.statusCode());
    }

    @Test
    void changeEmailSendsUserAndAddressAndParsesTheUser() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"user\":" + userJson("bob") + "}");
        });

        User user = newSession().changeEmail("bob", "bob@example.com").user();

        assertEquals("change-email", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"userId\":\"bob\"", "\"email\":\"bob@example.com\"");
        assertEquals("bob", user.userId());
        assertEquals("bob@example.com", user.email());
    }

    @Test
    void changeEmailSurfacesAnAddressSomebodyElseHolds() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 409, "{\"error\":\"Email address already in use by user: alice\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newSession().changeEmail("bob", "alice@example.com"));

        assertEquals("eam", exception.service());
        assertEquals("change-email", exception.action());
        assertEquals(409, exception.statusCode());
    }

    @Test
    void copyUserSendsAllFourFieldsAndParsesTheCopy() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 201, "{\"metadata\":{\"region\":\"eu-central-1\",\"accountId\":\"863459426936\",\"user\":\"alice\"},"
                    + "\"user\":" + userJson("carol") + ",\"copiedFrom\":\"bob\",\"grants\":3,\"groups\":2}");
        });

        CopyUserResponse response = newSession().copyUser("bob", "carol", "carol@example.com", "s3cret");

        assertEquals("copy-user", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"userId\":\"bob\"", "\"newUserId\":\"carol\"",
                "\"email\":\"carol@example.com\"", "\"password\":\"s3cret\"");
        assertEquals("carol", response.user().userId());
        assertEquals("bob", response.copiedFrom());
        assertEquals(3, response.grants());
        assertEquals(2, response.groups());
        assertEquals("alice", response.metadata().user());
    }

    @Test
    void copyUserSurfacesATakenId() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 409, "{\"error\":\"User already exists, userId: carol\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newSession().copyUser(CopyUserRequest.builder().userId("bob").newUserId("carol")
                        .email("carol@example.com").password("s3cret").build()));

        assertEquals("eam", exception.service());
        assertEquals("copy-user", exception.action());
        assertEquals(409, exception.statusCode());
    }

    @Test
    void copyUserGroupSendsBothNamesAndParsesTheCopy() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 201, "{\"userGroup\":" + userGroupJson("ops-copy")
                    + ",\"copiedFrom\":\"ops\",\"members\":1,\"grants\":4}");
        });

        CopyUserGroupResponse response = newSession().copyUserGroup("ern:eam:group/ops", "ops-copy");

        assertEquals("copy-user-group", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"ern:eam:group/ops\"", "\"newName\":\"ops-copy\"");
        assertEquals("ops-copy", response.userGroup().name());
        assertEquals(List.of("bob"), response.userGroup().userIds());
        assertEquals("ops", response.copiedFrom());
        assertEquals(1, response.members());
        assertEquals(4, response.grants());
        assertNull(response.metadata(), "no metadata in the answer must read as none rather than fail");
    }

    @Test
    void copyUserGroupSurfacesAGroupThatDoesNotExist() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 404, "{\"error\":\"User group not found: ops\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newSession().copyUserGroup(CopyUserGroupRequest.builder().name("ops").newName("ops-copy").build()));

        assertEquals("copy-user-group", exception.action());
        assertEquals(404, exception.statusCode());
    }

    @Test
    void regexListingsSendThePatternInThePrefixField() throws Exception {
        Map<String, String> bodies = new ConcurrentHashMap<>();
        server = startServer(exchange -> {
            CapturedRequest captured = capture(exchange);
            bodies.put(captured.header("x-euclid-action"), captured.body());
            sendResponse(exchange, 200, "{\"total\":0}");
        });

        EuclidSession session = newSession();
        session.listUsers(ListUserRequest.builder().prefix("^bo.*$").matchType("regex").build());
        session.listUserGroups(ListUserGroupsRequest.builder().prefix("ops|dev").matchType("regex").build());
        session.listRoles(ListRolesRequest.builder().prefix("^read").matchType("regex").build());

        assertBodyContains(bodies.get("list-users"), "\"prefix\":\"^bo.*$\"", "\"matchType\":\"regex\"");
        assertBodyContains(bodies.get("list-user-groups"), "\"prefix\":\"ops|dev\"", "\"matchType\":\"regex\"");
        assertBodyContains(bodies.get("list-roles"), "\"prefix\":\"^read\"", "\"matchType\":\"regex\"",
                "\"includeBuiltin\":true");
    }

    @Test
    void changeNamespaceUpdatesSessionAndSendsBody() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{}");
        });

        EuclidSession session = newSession();
        EuclidSession updated = session.changeNamespace("prod");

        assertEquals("change-namespace", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"namespace\":\"prod\"");
        assertNull(session.nameSpace(), "the original session must stay unchanged - EuclidSession is immutable");
        assertEquals("prod", updated.nameSpace());
    }

    @Test
    void namespaceScopedSessionSendsNamespaceHeaderOnSubsequentCalls() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newSessionWithNamespace("prod").deleteUser("bob");

        assertEquals("prod", received.get().header("x-euclid-namespace"));
    }

    @Test
    void eqsEsmEnsInheritTheSessionsNamespace() throws Exception {
        // Regression test: session.eqs()/.esm()/.ens() must thread the session's active
        // namespace through to the client they build - otherwise every queue/bucket/topic
        // created through them silently lands in the unnamed/default namespace regardless of
        // what namespace the session was scoped to at login.
        AtomicReference<String> eqsNamespaceHeader = new AtomicReference<>();
        AtomicReference<String> esmNamespaceHeader = new AtomicReference<>();
        AtomicReference<String> ensNamespaceHeader = new AtomicReference<>();
        server = startServer(exchange -> {
            switch (exchange.getRequestHeaders().getFirst("x-euclid-target")) {
                case "eqs" -> eqsNamespaceHeader.set(exchange.getRequestHeaders().getFirst("x-euclid-namespace"));
                case "esm" -> esmNamespaceHeader.set(exchange.getRequestHeaders().getFirst("x-euclid-namespace"));
                case "ens" -> ensNamespaceHeader.set(exchange.getRequestHeaders().getFirst("x-euclid-namespace"));
                default -> throw new IllegalStateException("unexpected target");
            }
            sendResponse(exchange, 200, "{}");
        });

        EuclidSession session = newSessionWithNamespace("prod");
        EuclidEqs eqs = session.eqs();
        EuclidEsm esm = session.esm();
        EuclidEns ens = session.ens();
        eqs.deleteQueue("queue-ern");
        esm.deleteBucket("bucket-ern");
        ens.deleteTopic("topic-ern");

        assertEquals("prod", eqsNamespaceHeader.get());
        assertEquals("prod", esmNamespaceHeader.get());
        assertEquals("prod", ensNamespaceHeader.get());
    }

    @Test
    void eadEmmAndEdsAreBuiltFromTheSession() throws Exception {
        // ead(), emm() and eds() thread the session's identity, token and namespace through exactly as
        // the other accessors do - each request lands on its own target carrying all of it.
        java.util.Map<String, CapturedRequest> byTarget = new java.util.concurrent.ConcurrentHashMap<>();
        server = startServer(exchange -> {
            CapturedRequest request = capture(exchange);
            byTarget.put(request.header("x-euclid-target"), request);
            sendResponse(exchange, 200, "{\"count\":0,\"modules\":[],\"zones\":[],\"total\":0}");
        });

        EuclidSession session = newSessionWithNamespace("prod");
        session.ead().countEvents();
        session.emm().listModules();
        session.eds().listZones();

        assertEquals("count-events", byTarget.get("ead").header("x-euclid-action"));
        assertEquals("list-modules", byTarget.get("emm").header("x-euclid-action"));
        assertEquals("list-zones", byTarget.get("eds").header("x-euclid-action"));
        for (CapturedRequest request : byTarget.values()) {
            assertEquals("prod", request.header("x-euclid-namespace"));
        }
    }

    @Test
    void createAccessKeyParsesResponse() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"accessKeyId\":\"AKIDEXAMPLE\",\"secretAccessKey\":\"s3cr3t\",\"createdAt\":\"2026-01-01\"}");
        });

        CreateAccessKeyResponse response = newSession().createAccessKey();

        assertEquals("create-access-key", received.get().header("x-euclid-action"));
        assertEquals("AKIDEXAMPLE", response.accessKeyId());
        assertEquals("s3cr3t", response.secretAccessKey());
    }

    // The caller identity the server resolved the request to travels in a nested "metadata" object
    // so a response DTO's own fields stay at the top level.
    @Test
    void createAccessKeyParsesTheResponseMetadata() throws Exception {
        server = startServer(exchange -> {
            capture(exchange);
            sendResponse(exchange, 200, "{\"metadata\":{\"region\":\"eu-central-1\",\"accountId\":\"863459426936\","
                    + "\"user\":\"alice\"},\"accessKeyId\":\"AKIDEXAMPLE\",\"secretAccessKey\":\"s3cr3t\","
                    + "\"createdAt\":\"2026-01-01\"}");
        });

        CreateAccessKeyResponse response = newSession().createAccessKey();

        assertEquals("eu-central-1", response.metadata().region());
        assertEquals("863459426936", response.metadata().accountId());
        assertEquals("alice", response.metadata().user());
    }

    @Test
    void listRequestsCarrySortDirection() throws Exception {
        Map<String, String> bodyByAction = new ConcurrentHashMap<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            bodyByAction.put(action, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            sendResponse(exchange, 200, "{\"total\":0,\"accounts\":[],\"namespaces\":[],\"userGroups\":[]}");
        });

        EuclidSession session = newSession();
        session.listAccounts("", 10, 0, "name", "desc");
        session.listNamespaces("863459426936", "", 10, 0, "name", "desc");
        session.listUserGroups("", 10, 0, "name", "desc");

        assertBodyContains(bodyByAction.get("list-accounts"), "\"sortDirection\":\"desc\"");
        assertBodyContains(bodyByAction.get("list-namespaces"), "\"sortDirection\":\"desc\"");
        assertBodyContains(bodyByAction.get("list-user-groups"), "\"sortDirection\":\"desc\"");
    }

    // The overloads without a direction have to keep sending one rather than dropping the field.
    @Test
    void listRequestsDefaultToAscending() throws Exception {
        Map<String, String> bodyByAction = new ConcurrentHashMap<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            bodyByAction.put(action, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            sendResponse(exchange, 200, "{\"total\":0,\"accounts\":[],\"namespaces\":[],\"userGroups\":[]}");
        });

        EuclidSession session = newSession();
        session.listAccounts();
        session.listNamespaces("863459426936");
        session.listUserGroups();

        assertBodyContains(bodyByAction.get("list-accounts"), "\"sortDirection\":\"asc\"");
        assertBodyContains(bodyByAction.get("list-namespaces"), "\"sortDirection\":\"asc\"");
        assertBodyContains(bodyByAction.get("list-user-groups"), "\"sortDirection\":\"asc\"");
    }

    @Test
    void listAccessKeysParsesResponse() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"accessKeys\":[{\"accessKeyId\":\"AKIDEXAMPLE\",\"active\":true,\"createdAt\":\"2026-01-01\"}]}");
        });

        List<AccessKey> keys = newSession().listAccessKeys();

        assertEquals("list-access-keys", received.get().header("x-euclid-action"));
        assertEquals(1, keys.size());
        assertEquals("AKIDEXAMPLE", keys.get(0).accessKeyId());
        assertTrue(keys.getFirst().active());
    }

    @Test
    void deleteAccessKeySendsAccessKeyId() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newSession().deleteAccessKey("AKIDEXAMPLE");

        assertEquals("delete-access-key", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"accessKeyId\":\"AKIDEXAMPLE\"");
    }

    @Test
    void createUserGroupParsesResponse() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"userGroup\":" + userGroupJson("admins") + "}");
        });

        UserGroup group = newSession().createUserGroup("admins", "administrators");

        assertEquals("create-user-group", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"admins\"", "\"description\":\"administrators\"");
        assertEquals("admins", group.name());
        assertEquals(List.of("bob"), group.userIds());
    }

    @Test
    void listUserGroupsUsesDefaultsAndParsesResponse() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"userGroups\":[" + userGroupJson("admins") + "],\"total\":1}");
        });

        ListUserGroupsResponse response = newSession().listUserGroups();
        List<UserGroup> groups = response.userGroups();
        assertEquals(1, response.total());

        assertEquals("list-user-groups", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"prefix\":\"\"", "\"pageSize\":10", "\"pageIndex\":0",
                "\"sortColumn\":\"userId\"");
        assertEquals(1, groups.size());
        assertEquals("admins", groups.getFirst().name());
    }

    @Test
    void getUserGroupSendsTheNameAndParsesTheMembers() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"userGroup\":" + userGroupJson("admins") + "}");
        });

        UserGroup group = newSession().getUserGroup("admins").userGroup();

        assertEquals("get-user-group", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"admins\"");
        assertEquals("admins", group.name());
        assertEquals(List.of("bob"), group.userIds());
    }

    @Test
    void getUserGroupAsksByErnWhenGivenOne() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"userGroup\":" + userGroupJson("admins") + "}");
        });

        // A name and an ERN are told apart here rather than by the caller, so one method serves
        // both - the ERN being what a grant's principal carries.
        newSession().getUserGroup("ern:eam:eu-central-1:1:dev:user-group:admins");

        assertBodyContains(received.get().body(), "\"ern\":\"ern:eam:eu-central-1:1:dev:user-group:admins\"");
    }

    @Test
    void listUserGroupsWithExplicitParameters() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"userGroups\":[],\"total\":0}");
        });

        newSession().listUserGroups("adm", 25, 2, "name");

        assertBodyContains(received.get().body(), "\"prefix\":\"adm\"", "\"pageSize\":25", "\"pageIndex\":2",
                "\"sortColumn\":\"name\"");
    }

    @Test
    void addUserToUserGroupSendsErns() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newSession().addUserToUserGroup("group-ern", "user-ern");

        assertEquals("user-group-add-user", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"userGroup\":\"group-ern\"", "\"user\":\"user-ern\"");
    }

    @Test
    void removeUserFromUserGroupSendsErns() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newSession().removeUserFromUserGroup("group-ern", "user-ern");

        assertEquals("user-group-remove-user", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"userGroup\":\"group-ern\"", "\"user\":\"user-ern\"");
    }

    @Test
    void deleteUserGroupSendsName() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newSession().deleteUserGroup("admins");

        assertEquals("delete-user-group", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"admins\"");
    }

    @Test
    void createAccountParsesResponse() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"account\":" + accountJson("863459426936") + "}");
        });

        Account account = newSession().createAccount("863459426936", "Acme", "Acme's account");

        assertEquals("create-account", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"accountId\":\"863459426936\"", "\"name\":\"Acme\"",
                "\"description\":\"Acme's account\"");
        assertEquals("863459426936", account.accountId());
    }

    @Test
    void getAccountSendsTheIdAndParsesTheAccount() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"account\":" + accountJson("863459426936") + "}");
        });

        Account account = newSession().getAccount("863459426936").account();

        assertEquals("get-account", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"accountId\":\"863459426936\"");
        assertEquals("863459426936", account.accountId());
    }

    @Test
    void getAccountReadsTheSameShapeAListingDoes() throws Exception {
        // One parser behind both, so a field added to the account is picked up by both calls or by
        // neither - which is why get-account returns the listing's Account.
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"account\":" + accountJson("863459426936") + "}");
        });

        Account fetched = newSession().getAccount("863459426936").account();

        server.stop(0);
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"accounts\":[" + accountJson("863459426936") + "],\"total\":1}");
        });

        assertEquals(newSession().listAccounts().accounts().getFirst(), fetched);
    }

    @Test
    void getAccountAsksByErnWhenGivenOne() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"account\":" + accountJson("863459426936") + "}");
        });

        newSession().getAccount("ern:eam:eu-central-1:863459426936::account:863459426936");

        assertBodyContains(received.get().body(),
                "\"ern\":\"ern:eam:eu-central-1:863459426936::account:863459426936\"");
    }

    @Test
    void listAccountsUsesDefaultsAndParsesResponse() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"accounts\":[" + accountJson("863459426936") + "],\"total\":1}");
        });

        ListAccountsResponse response = newSession().listAccounts();
        List<Account> accounts = response.accounts();
        assertEquals(1, response.total());

        assertEquals("list-accounts", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"prefix\":\"\"", "\"pageSize\":10", "\"pageIndex\":0",
                "\"sortColumn\":\"accountId\"");
        assertEquals(1, accounts.size());
    }

    @Test
    void listAccountsWithExplicitParameters() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"accounts\":[],\"total\":0}");
        });

        newSession().listAccounts("86", 25, 2, "name");

        assertBodyContains(received.get().body(), "\"prefix\":\"86\"", "\"pageSize\":25", "\"pageIndex\":2",
                "\"sortColumn\":\"name\"");
    }

    @Test
    void listMyAccountsParsesTheAccountsAndTheHomeAccount() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            // The second is an account named by a grant but missing from the accounts collection,
            // which the server lists under its id with nothing else.
            sendResponse(exchange, 200, "{\"accounts\":[" + accountJson("863459426936")
                    + ",{\"accountId\":\"111111111111\",\"name\":\"111111111111\"}],"
                    + "\"total\":2,\"homeAccountId\":\"863459426936\"}");
        });

        ListMyAccountsResponse response = newSession().listMyAccounts();

        assertEquals("list-my-accounts", received.get().header("x-euclid-action"));
        assertEquals("{}", received.get().body());
        assertEquals(2, response.total());
        assertEquals("863459426936", response.homeAccountId());
        assertEquals(2, response.accounts().size());
        assertEquals("Acme", response.accounts().get(0).name());
        assertEquals("111111111111", response.accounts().get(1).accountId());
        assertNull(response.accounts().get(1).ern());
    }

    @Test
    void listMyAccountsSurfacesAnUnauthenticatedSession() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 401, "{\"error\":\"Unauthorized\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newSession().listMyAccounts());

        assertEquals("eam", exception.service());
        assertEquals("list-my-accounts", exception.action());
        assertEquals(401, exception.statusCode());
    }

    @Test
    void deleteAccountSendsAccountId() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newSession().deleteAccount("863459426936");

        assertEquals("delete-account", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"accountId\":\"863459426936\"");
    }

    @Test
    void createNamespaceParsesResponse() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"namespace\":" + namespaceJson("prod") + "}");
        });

        Namespace namespace = newSession().createNamespace("863459426936", "prod", "production");

        assertEquals("create-namespace", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"accountId\":\"863459426936\"", "\"name\":\"prod\"",
                "\"description\":\"production\"");
        assertEquals("prod", namespace.name());
    }

    @Test
    void listNamespacesUsesDefaultsAndParsesResponse() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"namespaces\":[" + namespaceJson("prod") + "],\"total\":1}");
        });

        ListNamespacesResponse response = newSession().listNamespaces("863459426936");
        List<Namespace> namespaces = response.namespaces();
        assertEquals(1, response.total());

        assertEquals("list-namespaces", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"accountId\":\"863459426936\"", "\"prefix\":\"\"",
                "\"pageSize\":10", "\"pageIndex\":0", "\"sortColumn\":\"name\"");
        assertEquals(1, namespaces.size());
    }

    @Test
    void listNamespacesWithExplicitParameters() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"namespaces\":[],\"total\":0}");
        });

        newSession().listNamespaces("863459426936", "pr", 25, 2, "created");

        assertBodyContains(received.get().body(), "\"prefix\":\"pr\"", "\"pageSize\":25", "\"pageIndex\":2",
                "\"sortColumn\":\"created\"");
    }

    @Test
    void getNamespaceSendsAccountIdAndNameAndParsesTheNamespace() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"metadata\":{},\"namespace\":" + namespaceJson("prod") + "}");
        });

        Namespace namespace = newSession().getNamespace("863459426936", "prod").namespace();

        assertEquals("get-namespace", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"accountId\":\"863459426936\"", "\"name\":\"prod\"",
                "\"ern\":\"\"");
        assertEquals("prod", namespace.name());
    }

    @Test
    void getNamespaceAsksByErnWhenGivenOne() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"namespace\":" + namespaceJson("prod") + "}");
        });

        newSession().getNamespace("ignored", "ern:eam:eu-central-1:863459426936::namespace:prod");

        assertBodyContains(received.get().body(), "\"accountId\":\"\"", "\"name\":\"\"",
                "\"ern\":\"ern:eam:eu-central-1:863459426936::namespace:prod\"");
    }

    @Test
    void getNamespaceReadsTheSameShapeAListingDoes() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"namespace\":" + namespaceJson("prod") + "}");
        });

        Namespace fetched = newSession().getNamespace("863459426936", "prod").namespace();

        server.stop(0);
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"namespaces\":[" + namespaceJson("prod") + "],\"total\":1}");
        });

        assertEquals(newSession().listNamespaces("863459426936").namespaces().getFirst(), fetched);
    }

    @Test
    void getNamespaceThatIsNotVisibleThrows() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 404, "{\"error\":\"Namespace not found\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newSession().getNamespace("863459426936", "secret"));

        assertEquals(404, exception.statusCode());
    }

    @Test
    void deleteNamespaceSendsAccountIdAndName() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newSession().deleteNamespace("863459426936", "prod");

        assertEquals("delete-namespace", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"accountId\":\"863459426936\"", "\"name\":\"prod\"");
    }

    @Test
    void grantRoleSendsFieldsAndReturnsTheGrant() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"grant\":" + grantJson("grant-1") + "}");
        });

        Grant grant = newSession().grantRole(GrantRoleRequest.builder()
                .role("operator")
                .principal("user-ern")
                .accountId("863459426936")
                .namespaces(List.of("prod"))
                .build());

        assertEquals("grant-role", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"role\":\"operator\"", "\"principal\":\"user-ern\"",
                "\"accountId\":\"863459426936\"", "\"namespaces\":[\"prod\"]");
        // The builder's own default, not something the caller said: a grant that named no resources
        // would match none, so leaving it out has to mean "all of them".
        assertBodyContains(received.get().body(), "\"resources\":[\"*\"]");
        assertEquals("grant-1", grant.grantId(), "the id is the only handle revokeRole() takes");
        assertEquals("operator", grant.role());
    }

    @Test
    void revokeRoleSendsTheGrantId() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newSession().revokeRole("grant-1");

        assertEquals("revoke-role", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"grantId\":\"grant-1\"");
    }

    @Test
    void listGrantsAsksForAWholeAccountWhenGivenNoPrincipal() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"metadata\":{\"region\":\"eu-central-1\","
                    + "\"accountId\":\"863459426936\",\"user\":\"alice\"},"
                    + "\"grants\":[" + grantJson("grant-1") + "],\"total\":1}");
        });

        ListGrantsResponse response = newSession().listGrants("", "", "863459426936");

        assertEquals("list-grants", received.get().header("x-euclid-action"));
        // Empty rather than omitted: naming neither principal nor role is what asks for the whole
        // account, so the fields have to go on the wire to say so.
        assertBodyContains(received.get().body(), "\"principal\":\"\"", "\"role\":\"\"",
                "\"accountId\":\"863459426936\"");
        assertEquals(1, response.total());
        assertEquals(List.of("prod"), response.grants().getFirst().namespaces());
    }

    @Test
    void listGrantsAsksForEverythingUnlessPagedExplicitly() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"grants\":[" + grantJson("grant-1") + "],\"total\":1}");
        });

        newSession().listGrants("", "", "863459426936");

        // A page size of zero is every grant, which is what this call has always returned - so the
        // three-argument form keeps meaning what it meant before paging existed.
        assertBodyContains(received.get().body(), "\"pageSize\":0", "\"pageIndex\":0",
                "\"sortColumn\":\"principal\"", "\"sortDirection\":\"asc\"");
    }

    @Test
    void listGrantsSendsThePageAndReadsTheUnpagedTotal() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"grants\":[" + grantJson("grant-1") + "],\"total\":57}");
        });

        ListGrantsResponse response =
                newSession().listGrants("", "", "863459426936", 25, 2, "created", "desc");

        assertBodyContains(received.get().body(), "\"pageSize\":25", "\"pageIndex\":2",
                "\"sortColumn\":\"created\"", "\"sortDirection\":\"desc\"");
        // The total counts every grant matching the filter, not the page - which is what says
        // there is another page to ask for.
        assertEquals(57, response.total());
        assertEquals(1, response.grants().size());
    }

    @Test
    void checkPermissionParsesTheVerdictAndItsReason() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200,
                    "{\"allowed\":true,\"reason\":\"granted by operator\",\"role\":\"operator\"}");
        });

        PermissionCheckResponse check =
                newSession().checkPermission("bob", "ens", "publish-message", "prod", "ern:ens:topic/orders");

        assertEquals("check-permission", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"userId\":\"bob\"", "\"target\":\"ens\"",
                "\"action\":\"publish-message\"", "\"namespace\":\"prod\"",
                "\"resourceErn\":\"ern:ens:topic/orders\"");
        assertTrue(check.allowed());
        // The reason matters most on a refusal, so it must survive parsing in both directions.
        assertEquals("granted by operator", check.reason());
        assertEquals("operator", check.role());
    }

    @Test
    void listPermissionsReturnsTheVocabulary() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 200,
                "{\"permissions\":[\"ens:create-topic\",\"ens:publish-message\"],\"unbindable\":[\"emd\",\"emm\"]}"));

        List<String> permissions = newSession().listPermissions();

        assertEquals(List.of("ens:create-topic", "ens:publish-message"), permissions);
    }

    @Test
    void nonSuccessResponseThrowsEuclidServiceException() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 500, "{\"error\":\"boom\"}"));

        EuclidSession session = newSession();
        EuclidServiceException exception =
                assertThrows(EuclidServiceException.class, () -> session.deleteUser("bob"));

        assertEquals("eam", exception.service());
        assertEquals("delete-user", exception.action());
        assertEquals(500, exception.statusCode());
        assertTrue(exception.responseBody().contains("boom"));
    }

    // ── Match types, and the fields added alongside them ────────────────

    // Absent or empty is "prefix" server-side, so the positional forms keep meaning what they did.
    @Test
    void positionalListingsSendAnEmptyMatchType() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"users\":[],\"total\":0}");
        });

        newSession().listUsers("bo", 25, 2, "email");

        assertBodyContains(received.get().body(), "\"matchType\":\"\"");
    }

    @Test
    void everyListingCarriesTheMatchTypeItWasGiven() throws Exception {
        Map<String, String> bodies = new ConcurrentHashMap<>();
        server = startServer(exchange -> {
            CapturedRequest request = capture(exchange);
            bodies.put(request.header("x-euclid-action"), request.body());
            sendResponse(exchange, 200, "{\"total\":0}");
        });
        EuclidSession session = newSession();

        session.listUsers(ListUserRequest.builder().prefix("ob").matchType("endsWith").build());
        session.listUserGroups(ListUserGroupsRequest.builder().prefix("ops").matchType("contains").build());
        session.listAccounts(ListAccountsRequest.builder().prefix("^86").matchType("regex").build());
        session.listNamespaces(ListNamespacesRequest.builder().accountId("863459426936").prefix("pro")
                .matchType("prefix").pageSize(0).build());
        session.listRoles(ListRolesRequest.builder().prefix("read").matchType("contains").build());

        assertBodyContains(bodies.get("list-users"), "\"prefix\":\"ob\"", "\"matchType\":\"endsWith\"");
        assertBodyContains(bodies.get("list-user-groups"), "\"prefix\":\"ops\"", "\"matchType\":\"contains\"");
        assertBodyContains(bodies.get("list-accounts"), "\"prefix\":\"^86\"", "\"matchType\":\"regex\"");
        assertBodyContains(bodies.get("list-namespaces"), "\"accountId\":\"863459426936\"",
                "\"matchType\":\"prefix\"", "\"pageSize\":0");
        assertBodyContains(bodies.get("list-roles"), "\"prefix\":\"read\"", "\"matchType\":\"contains\"");
    }

    @Test
    void aMatchTypeTheServerCannotUseIsSurfaced() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 400, "{\"error\":\"Unknown match type: fuzzy\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newSession().listUsers(ListUserRequest.builder().matchType("fuzzy").build()));

        assertEquals("list-users", exception.action());
        assertEquals(400, exception.statusCode());
    }

    // The compatibility constructors exist so code written before matchType keeps compiling; what
    // they build has to mean what it meant then.
    @Test
    void theConstructorsWithoutAMatchTypeMatchAsAPrefix() {
        assertEquals("", new ListUserRequest("a", 1, 0, "userId", "asc").matchType());
        assertEquals("", new ListRolesRequest("a", 1, 0, "name", "asc", true).matchType());
        assertEquals("", new ListNamespacesRequest("acc", "a", 1, 0, "name", "asc").matchType());
    }

    @Test
    void registerReturnsTheUserAsStored() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 201, "{\"user\":" + userJson("bob") + ",\"metadata\":{\"region\":\"eu-central-1\","
                    + "\"accountId\":\"863459426936\",\"user\":\"alice\"}}");
        });

        RegisterResponse response = newSession().register("eu-central-1", "863459426936", "bob", "s3cret",
                "bob@example.com", false);

        assertEquals("bob", response.user().userId());
        assertEquals("user-ern", response.user().ern(), "the ERN is built server-side and only known from here");
        assertEquals("alice", response.metadata().user());
    }

    @Test
    void describePermissionsKeepsTheModulesAListOfNamesDrops() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"permissions\":[\"eqs:send-message\",\"ens:publish-message\"],"
                    + "\"modules\":[\"ens\",\"eqs\"],\"unbindableModules\":[\"emd\",\"emm\"],\"metadata\":{}}");
        });

        ListPermissionsResponse response = newSession().describePermissions();

        assertEquals("list-permissions", received.get().header("x-euclid-action"));
        assertEquals(List.of("eqs:send-message", "ens:publish-message"), response.permissions());
        assertEquals(List.of("ens", "eqs"), response.modules());
        assertEquals(List.of("emd", "emm"), response.unbindableModules());
    }

    private EuclidSession newSession() {
        return new EuclidSession("test-token", "alice", "863459426936", "eu-central-1", null, null, false, "{}",
                baseUrl(), null, null);
    }

    private EuclidSession newSessionWithNamespace(String namespace) {
        return new EuclidSession("test-token", "alice", "863459426936", "eu-central-1", null, null, false, "{}",
                baseUrl(), null, namespace);
    }

    private static String userJson(String userId) {
        return "{\"userId\":\"" + userId + "\",\"ern\":\"user-ern\",\"password\":\"hash\",\"email\":\"bob@example.com\","
                + "\"accountId\":\"863459426936\",\"region\":\"eu-central-1\","
                + "\"created\":\"2026-01-01\",\"modified\":\"2026-01-02\"}";
    }

    @Test
    void createRoleSendsNamePermissionsAndParsesTheRole() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 201, "{\"metadata\":{\"region\":\"eu-central-1\"},\"role\":"
                    + roleJson("invoice-reader", false) + "}");
        });

        Role role = newSession().createRole(RoleRequest.builder().name("invoice-reader")
                .description("reads invoices").permissions(List.of("esm:get-object", "esm:list-objects")).build());

        assertEquals("create-role", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"invoice-reader\"",
                "\"description\":\"reads invoices\"",
                "\"permissions\":[\"esm:get-object\",\"esm:list-objects\"]");
        assertEquals("invoice-reader", role.name());
        assertEquals(List.of("esm:get-object", "esm:list-objects"), role.permissions());
        assertFalse(role.builtin());
    }

    // A role that grants nothing is far more often a caller who meant to send something.
    @Test
    void createRoleSurfacesARoleWithNoPermissions() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 400, "{\"error\":\"a role with no permissions grants nothing\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newSession().createRole(RoleRequest.builder().name("empty").build()));

        assertEquals("eam", exception.service());
        assertEquals("create-role", exception.action());
        assertEquals(400, exception.statusCode());
    }

    // A grant resolves the account's own roles first, so a stored role of a built-in's name would
    // silently replace it for that account alone.
    @Test
    void createRoleSurfacesABuiltinName() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 409, "{\"error\":\"'operator' is a built-in role and cannot be redefined\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newSession().createRole(RoleRequest.builder().name("operator")
                        .permissions(List.of("esm:get-object")).build()));

        assertEquals(409, exception.statusCode());
    }

    // update-role replaces rather than merges: what is sent is what the role ends up with.
    @Test
    void updateRoleSendsTheWholePermissionList() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"role\":" + roleJson("invoice-reader", false) + "}");
        });

        newSession().updateRole(RoleRequest.builder().name("invoice-reader")
                .permissions(List.of("esm:get-object")).build());

        assertEquals("update-role", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"permissions\":[\"esm:get-object\"]");
    }

    @Test
    void getRoleSendsTheNameAndReportsWhetherItIsBuiltin() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"role\":" + roleJson("operator", true) + "}");
        });

        Role role = newSession().getRole("operator");

        assertEquals("get-role", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"operator\"");
        assertTrue(role.builtin(), "a built-in has to say so - it cannot be changed or deleted");
    }

    @Test
    void listRolesIncludesBuiltinsByDefault() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"metadata\":{\"region\":\"eu-central-1\"},\"roles\":["
                    + roleJson("operator", true) + "," + roleJson("invoice-reader", false) + "],\"total\":1}");
        });

        ListRolesResponse response = newSession().listRoles();

        assertEquals("list-roles", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"includeBuiltin\":true", "\"pageSize\":10");
        // Built-ins are not stored, so they sit outside the paging: more roles than the total.
        assertEquals(2, response.roles().size());
        assertEquals(1, response.total());
        assertTrue(response.roles().getFirst().builtin());
    }

    @Test
    void listRolesCanAskForTheAccountsOwnRolesAlone() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "{\"roles\":[],\"total\":0}");
        });

        newSession().listRoles(ListRolesRequest.builder().includeBuiltin(false).prefix("invoice").build());

        assertBodyContains(received.get().body(), "\"includeBuiltin\":false", "\"prefix\":\"invoice\"");
    }

    @Test
    void deleteRoleSendsTheName() throws Exception {
        AtomicReference<CapturedRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(capture(exchange));
            sendResponse(exchange, 200, "");
        });

        newSession().deleteRole("invoice-reader");

        assertEquals("delete-role", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"invoice-reader\"");
    }

    // Refused rather than cascading: deleting a role out from under its grants would leave grants
    // that quietly do nothing.
    @Test
    void deleteRoleSurfacesARoleThatIsStillGranted() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 409, "{\"error\":\"Role is still granted to 3 principal(s)\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newSession().deleteRole("invoice-reader"));

        assertEquals("delete-role", exception.action());
        assertEquals(409, exception.statusCode());
    }

    private static String roleJson(String name, boolean builtin) {
        return "{\"name\":\"" + name + "\",\"ern\":\"ern:eam:role/" + name + "\","
                + "\"accountId\":\"863459426936\",\"region\":\"eu-central-1\","
                + "\"description\":\"reads invoices\","
                + "\"permissions\":[\"esm:get-object\",\"esm:list-objects\"],"
                + "\"builtin\":" + builtin + ",\"created\":\"2026-01-01\",\"modified\":\"2026-01-02\"}";
    }

    private static String grantJson(String grantId) {
        return "{\"grantId\":\"" + grantId + "\",\"role\":\"operator\",\"principal\":\"user-ern\","
                + "\"accountId\":\"863459426936\",\"namespaces\":[\"prod\"],\"resources\":[\"*\"],"
                + "\"granted\":\"2026-01-01\",\"grantedBy\":\"alice\"}";
    }

    private static String userGroupJson(String name) {
        return "{\"name\":\"" + name + "\",\"ern\":\"group-ern\",\"accountId\":\"863459426936\","
                + "\"region\":\"eu-central-1\",\"description\":\"a group\",\"userIds\":[\"bob\"],"
                + "\"created\":\"2026-01-01\",\"modified\":\"2026-01-02\"}";
    }

    private static String accountJson(String accountId) {
        return "{\"accountId\":\"" + accountId + "\",\"name\":\"Acme\",\"ern\":\"account-ern\","
                + "\"description\":\"Acme's account\",\"created\":\"2026-01-01\",\"modified\":\"2026-01-02\"}";
    }

    private static String namespaceJson(String name) {
        return "{\"accountId\":\"863459426936\",\"name\":\"" + name + "\",\"ern\":\"namespace-ern\","
                + "\"description\":\"a namespace\",\"created\":\"2026-01-01\",\"modified\":\"2026-01-02\"}";
    }

    private static void assertBodyContains(String body, String... fragments) {
        for (String fragment : fragments) {
            assertTrue(body.contains(fragment), "expected body to contain " + fragment + " but was " + body);
        }
    }

    private static CapturedRequest capture(HttpExchange exchange) throws IOException {
        Headers requestHeaders = exchange.getRequestHeaders();
        CapturedRequest req = new CapturedRequest();
        for (String name : HEADERS_TO_CAPTURE) {
            String value = requestHeaders.getFirst(name);
            if (value != null) {
                req.headers.put(name.toLowerCase(), value);
            }
        }
        req.body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        return req;
    }

    private HttpServer startServer(HttpHandler handler) throws IOException {
        HttpServer httpServer = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        httpServer.createContext("/", handler);
        httpServer.start();
        return httpServer;
    }

    private String baseUrl() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    private static void sendResponse(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static final class CapturedRequest {
        private final java.util.Map<String, String> headers = new java.util.HashMap<>();
        private String body;

        String header(String name) {
            return headers.get(name.toLowerCase());
        }

        String body() {
            return body;
        }
    }
}
