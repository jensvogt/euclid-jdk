package de.jensvogt.euclid.module.eam;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.jensvogt.euclid.dto.Metadata;
import de.jensvogt.euclid.dto.eam.ChangeEmailRequest;
import de.jensvogt.euclid.dto.eam.ChangeNamespaceRequest;
import de.jensvogt.euclid.dto.eam.ChangePasswordRequest;
import de.jensvogt.euclid.dto.eam.ChangeUserIdRequest;
import de.jensvogt.euclid.dto.eam.CopyUserGroupRequest;
import de.jensvogt.euclid.dto.eam.CopyUserGroupResponse;
import de.jensvogt.euclid.dto.eam.CopyUserRequest;
import de.jensvogt.euclid.dto.eam.CopyUserResponse;
import de.jensvogt.euclid.dto.eam.CreateAccessKeyResponse;
import de.jensvogt.euclid.dto.eam.CreateAccountRequest;
import de.jensvogt.euclid.dto.eam.CreateNamespaceRequest;
import de.jensvogt.euclid.dto.eam.CreateUserGroupRequest;
import de.jensvogt.euclid.dto.eam.DeleteAccessKeyRequest;
import de.jensvogt.euclid.dto.eam.DeleteAccountRequest;
import de.jensvogt.euclid.dto.eam.DeleteNamespaceRequest;
import de.jensvogt.euclid.dto.eam.DeleteUserGroupRequest;
import de.jensvogt.euclid.dto.eam.DeleteUserRequest;
import de.jensvogt.euclid.dto.eam.GetAccountRequest;
import de.jensvogt.euclid.dto.eam.GetAccountResponse;
import de.jensvogt.euclid.dto.eam.GetNamespaceRequest;
import de.jensvogt.euclid.dto.eam.GetNamespaceResponse;
import de.jensvogt.euclid.dto.eam.GetUserGroupRequest;
import de.jensvogt.euclid.dto.eam.GetUserGroupResponse;
import de.jensvogt.euclid.dto.eam.GetUserRequest;
import de.jensvogt.euclid.dto.eam.GetUserResponse;
import de.jensvogt.euclid.dto.eam.GrantRoleRequest;
import de.jensvogt.euclid.dto.eam.ListAccountsRequest;
import de.jensvogt.euclid.dto.eam.ListAccountsResponse;
import de.jensvogt.euclid.dto.eam.ListMyAccountsResponse;
import de.jensvogt.euclid.dto.eam.ListNamespacesRequest;
import de.jensvogt.euclid.dto.eam.ListNamespacesResponse;
import de.jensvogt.euclid.dto.eam.ListUserGroupsRequest;
import de.jensvogt.euclid.dto.eam.ListUserGroupsResponse;
import de.jensvogt.euclid.dto.eam.ListUserRequest;
import de.jensvogt.euclid.dto.eam.ListUserResponse;
import de.jensvogt.euclid.dto.eam.RegisterRequest;
import de.jensvogt.euclid.dto.eam.RegisterResponse;
import de.jensvogt.euclid.dto.eam.ListPermissionsResponse;
import de.jensvogt.euclid.dto.eam.ListGrantsResponse;
import de.jensvogt.euclid.dto.eam.ListRolesRequest;
import de.jensvogt.euclid.dto.eam.ListRolesResponse;
import de.jensvogt.euclid.dto.eam.RoleRequest;
import de.jensvogt.euclid.dto.eam.PermissionCheckResponse;
import de.jensvogt.euclid.dto.eam.UserGroupAddUserRequest;
import de.jensvogt.euclid.dto.eam.UserGroupRemoveUserRequest;
import de.jensvogt.euclid.exception.EuclidServiceException;
import de.jensvogt.euclid.http.EuclidHttpClient;
import de.jensvogt.euclid.dto.eam.model.Account;
import de.jensvogt.euclid.dto.eam.model.AccessKey;
import de.jensvogt.euclid.dto.eam.model.Namespace;
import de.jensvogt.euclid.dto.eam.model.Grant;
import de.jensvogt.euclid.dto.eam.model.Role;
import de.jensvogt.euclid.dto.eam.model.User;
import de.jensvogt.euclid.dto.eam.model.UserGroup;
import de.jensvogt.euclid.module.ead.EuclidEad;
import de.jensvogt.euclid.module.eag.EuclidEag;
import de.jensvogt.euclid.module.eap.EuclidEap;
import de.jensvogt.euclid.module.eds.EuclidEds;
import de.jensvogt.euclid.module.ees.EuclidEes;
import de.jensvogt.euclid.module.ekm.EuclidEkm;
import de.jensvogt.euclid.module.ekv.EuclidEkv;
import de.jensvogt.euclid.module.emm.EuclidEmm;
import de.jensvogt.euclid.module.ens.EuclidEns;
import de.jensvogt.euclid.module.eqs.EuclidEqs;
import de.jensvogt.euclid.module.esm.EuclidEsm;
import de.jensvogt.euclid.module.ess.EuclidEss;
import de.jensvogt.euclid.module.emo.EuclidEmo;
import de.jensvogt.euclid.module.ets.EuclidEts;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Result of a successful {@link EuclidEam#login()} call.
 *
 * @param token           the authentication token issued by the server
 * @param userId          the id of the authenticated user
 * @param accountId       the account the session is scoped to
 * @param region          the region the session is scoped to
 * @param accessKeyId     public identifier of the caller's SigV4 access key, e.g. "AKIA...".
 *                        Reused from an existing active key if the user already has one,
 *                        otherwise provisioned on login. Empty if the server didn't return one.
 * @param secretAccessKey secret used to sign requests, paired with accessKeyId. Empty if the
 *                        server didn't return one.
 * @param isAdmin         whether the logged-in user has administrator privileges. Carried alongside
 *                        the token - as euclid-cli does - so admin-only work can be turned away
 *                        locally without a round trip, though the server enforces this independently
 *                        regardless.
 * @param rawResponse     the raw JSON response body, for callers that need fields
 *                        beyond the ones above
 * @param baseUrl         the server this session was issued by, used for follow-up requests
 * @param caCertPath      path to an additional PEM CA certificate trusted for TLS connections to
 *                        {@code baseUrl}, or {@code null} to trust only the system store
 * @param nameSpace       the session's active namespace, or {@code null} if unscoped. Set via
 *                        {@link EuclidEam#namespace(String)} at login or {@link #changeNamespace(String)}
 *                        afterward; sent as the {@code x-euclid-namespace} header on every
 *                        subsequent request from this session, mirroring euclid-cli's HttpClient.cpp
 */
public record EuclidSession(String token, String userId, String accountId, String region, String accessKeyId,
                            String secretAccessKey, boolean isAdmin, String rawResponse, String baseUrl,
                            String caCertPath, String nameSpace) {

    /**
     * A static and immutable instance of {@link ObjectMapper} used for JSON serialization
     * and deserialization within the {@code EuclidSession} class.
     * <p>
     * This mapper is configured for generic-purpose JSON processing tasks and enables conversion
     * between Java objects and their JSON representations.
     * <p>
     * Being a shared constant, this instance ensures consistent behavior and reduces the
     * overhead of repeatedly instantiating an {@link ObjectMapper}.
     */
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /**
     * EQS operations for this session. Requests are signed with SigV4 using
     * {@link #accessKeyId()}/{@link #secretAccessKey()} when both are present, falling back to
     * the bearer token otherwise - mirroring how euclid-cli authenticates service calls.
     *
     * @return EuclidEqs instance
     */
    public EuclidEqs eqs() {
        return new EuclidEqs(baseUrl, token, region, accountId, userId, accessKeyId, secretAccessKey, caCertPath, nameSpace);
    }

    /**
     * ESM (storage) operations for this session. Requests are signed with SigV4 using
     * {@link #accessKeyId()}/{@link #secretAccessKey()} when both are present, falling back to
     * the bearer token otherwise - mirroring how euclid-cli authenticates service calls.
     *
     * @return EuclidEsm instance
     */
    public EuclidEsm esm() {
        return new EuclidEsm(baseUrl, token, region, accountId, userId, accessKeyId, secretAccessKey, caCertPath, nameSpace);
    }

    /**
     * ENS (pub/sub topic) operations for this session. Requests are signed with SigV4 using
     * {@link #accessKeyId()}/{@link #secretAccessKey()} when both are present, falling back to
     * the bearer token otherwise - mirroring how euclid-cli authenticates service calls.
     *
     * @return EuclidEns instance
     */
    public EuclidEns ens() {
        return new EuclidEns(baseUrl, token, region, accountId, userId, accessKeyId, secretAccessKey, caCertPath, nameSpace);
    }

    /**
     * EKM (key management) operations for this session. Requests are signed with SigV4 using
     * {@link #accessKeyId()}/{@link #secretAccessKey()} when both are present, falling back to
     * the bearer token otherwise - mirroring how euclid-cli authenticates service calls.
     *
     * @return EuclidEkm instance
     */
    public EuclidEkm ekm() {
        return new EuclidEkm(baseUrl, token, region, accountId, userId, accessKeyId, secretAccessKey, caCertPath, nameSpace);
    }

    /**
     * ETS (transfer server) operations for this session. Requests are signed with SigV4 using
     * {@link #accessKeyId()}/{@link #secretAccessKey()} when both are present, falling back to
     * the bearer token otherwise - mirroring how euclid-cli authenticates service calls.
     * <p>
     * Every ETS action is administrator-only server-side, so a session whose {@link #isAdmin()} is
     * false gets HTTP 403 from all of them.
     *
     * @return EuclidEts instance
     */
    public EuclidEts ets() {
        return new EuclidEts(baseUrl, token, region, accountId, userId, accessKeyId, secretAccessKey, caCertPath, nameSpace);
    }

    /**
     * EMO (monitoring) operations for this session, for pushing metrics a process has measured
     * about itself. Requests are signed with the session's access key when it has one, falling
     * back to the bearer token otherwise.
     * <p>
     * Unlike the administrative modules this is meant to be called by ordinary principals: an
     * application reporting its own load is the intended caller, and it holds no more privilege
     * than any other application.
     *
     * @return EuclidEmo instance
     */
    public EuclidEmo emo() {
        return new EuclidEmo(baseUrl, token, region, accountId, userId, accessKeyId, secretAccessKey, caCertPath, nameSpace);
    }

    /**
     * EAP (application platform) operations for this session. Requests are signed with SigV4 using
     * {@link #accessKeyId()}/{@link #secretAccessKey()} when both are present, falling back to
     * the bearer token otherwise - mirroring how euclid-cli authenticates service calls.
     * <p>
     * Every EAP action is administrator-only server-side, so a session whose {@link #isAdmin()} is
     * false gets HTTP 403 from all of them.
     *
     * @return EuclidEap instance
     */
    public EuclidEap eap() {
        return new EuclidEap(baseUrl, token, region, accountId, userId, accessKeyId, secretAccessKey, caCertPath, nameSpace);
    }

    /**
     * EES (event service) operations for this session - the event bus, for consumers that are not
     * euclid modules. Requests are signed with SigV4 using
     * {@link #accessKeyId()}/{@link #secretAccessKey()} when both are present, falling back to
     * the bearer token otherwise - mirroring how euclid-cli authenticates service calls.
     * <p>
     * This is how an application watches what happens in ESM and the other modules: subscribe a
     * durable name to an event type with a filter, then claim and acknowledge events. See
     * {@link EuclidEes} for the ESM event types and their payloads.
     *
     * @return EuclidEes instance
     */
    public EuclidEes ees() {
        return new EuclidEes(baseUrl, token, region, accountId, userId, accessKeyId, secretAccessKey, caCertPath, nameSpace);
    }

    /**
     * ESS (secret store) operations for this session - named secrets, stored encrypted under an EKM
     * key. Requests are signed with SigV4 using
     * {@link #accessKeyId()}/{@link #secretAccessKey()} when both are present, falling back to
     * the bearer token otherwise - mirroring how euclid-cli authenticates service calls.
     * <p>
     * Secrets are looked up per account and namespace, so a session scoped to a namespace reaches
     * that namespace's secrets and no others - and a secret created without a key of its own is
     * protected by that namespace's key.
     *
     * @return EuclidEss instance
     */
    public EuclidEss ess() {
        return new EuclidEss(baseUrl, token, region, accountId, userId, accessKeyId, secretAccessKey, caCertPath, nameSpace);
    }

    /**
     * EKV (key/value store) operations for this session - tables of items, looked up by key and
     * queried by sort-key range. Requests are signed with SigV4 using
     * {@link #accessKeyId()}/{@link #secretAccessKey()} when both are present, falling back to
     * the bearer token otherwise - mirroring how euclid-cli authenticates service calls.
     * <p>
     * Tables are looked up per account and namespace, so a session scoped to a namespace reaches
     * that namespace's tables and no others - and a table created here is created into it.
     *
     * @return EuclidEkv instance
     */
    public EuclidEkv ekv() {
        return new EuclidEkv(baseUrl, token, region, accountId, userId, accessKeyId, secretAccessKey, caCertPath, nameSpace);
    }

    /**
     * EAG (API gateway) operations for this session - the routes the gateway publishes to the
     * outside world, and the listeners it publishes them on. Requests are signed with SigV4 using
     * {@link #accessKeyId()}/{@link #secretAccessKey()} when both are present, falling back to
     * the bearer token otherwise - mirroring how euclid-cli authenticates service calls.
     * <p>
     * Every EAG action decides what is exposed to the outside world and on what terms, so every one
     * of them is administrator-only server-side: a session whose {@link #isAdmin()} is false gets
     * HTTP 403 from all of them.
     *
     * @return EuclidEag instance
     */
    public EuclidEag eag() {
        return new EuclidEag(baseUrl, token, region, accountId, userId, accessKeyId, secretAccessKey, caCertPath, nameSpace);
    }

    /**
     * EAD (audit) operations for this session - the trail of what was run, by whom, in which
     * account and namespace, and the status it was answered with. Requests are signed with SigV4
     * using {@link #accessKeyId()}/{@link #secretAccessKey()} when both are present, falling back to
     * the bearer token otherwise - mirroring how euclid-cli authenticates service calls.
     * <p>
     * Reads are confined to the session's own account whatever a filter says. EAD is role-gated, so
     * each action needs the matching {@code ead:*} permission and is answered with HTTP 403 without
     * it.
     *
     * @return EuclidEad instance
     */
    public EuclidEad ead() {
        return new EuclidEad(baseUrl, token, region, accountId, userId, accessKeyId, secretAccessKey, caCertPath, nameSpace);
    }

    /**
     * EDS (domain name service) operations for this session - the zones the name server answers
     * for, the record sets in them, and what it would answer for a name. Requests are signed with
     * SigV4 using {@link #accessKeyId()}/{@link #secretAccessKey()} when both are present, falling
     * back to the bearer token otherwise - mirroring how euclid-cli authenticates service calls.
     * <p>
     * Zones are owned by the session's account and namespace, but a zone's name is unique across
     * the installation. Each action needs the matching {@code eds:*} permission and is answered
     * with HTTP 403 without it.
     *
     * @return EuclidEds instance
     */
    public EuclidEds eds() {
        return new EuclidEds(baseUrl, token, region, accountId, userId, accessKeyId, secretAccessKey, caCertPath, nameSpace);
    }

    /**
     * EMM (module manager) operations for this session - every module's process pool, limits and
     * desired state, and the backup, export and import of the installation's data. Requests are
     * signed with SigV4 using {@link #accessKeyId()}/{@link #secretAccessKey()} when both are
     * present, falling back to the bearer token otherwise - mirroring how euclid-cli authenticates
     * service calls.
     * <p>
     * Every EMM action is administrator-only server-side, and no role can grant one, so a session
     * whose {@link #isAdmin()} is false gets HTTP 403 from all of them.
     *
     * @return EuclidEmm instance
     */
    public EuclidEmm emm() {
        return new EuclidEmm(baseUrl, token, region, accountId, userId, accessKeyId, secretAccessKey, caCertPath, nameSpace);
    }

    /**
     * Retrieves the account ID associated with this session.
     *
     * @return the account ID as a {@code String}.
     */
    public String getAccountId() {
        return accountId;
    }

    /**
     * Retrieves the region associated with this session.
     *
     * @return the region as a {@code String}.
     */
    public String getRegion() {
        return region;
    }

    /**
     * Retrieves a list of all available users using default filtering, pagination, and sorting parameters.
     *
     * @return a {@code ListUserResponse} carrying the users and how many exist in total.
     * @throws IOException           if an I/O error occurs during the operation.
     * @throws InterruptedException  if the operation is interrupted while waiting for a response.
     */
    public ListUserResponse listUsers() throws IOException, InterruptedException {
        return listUsers("", 10, 0, "userId");
    }

    /**
     * Retrieves a list of users based on the provided filtering and pagination parameters.
     *
     * @param prefix      a string used to filter users whose identifiers start with the specified prefix
     * @param pageSize    the maximum number of users to retrieve per page
     * @param pageIndex   the index of the page to retrieve (zero-based)
     * @param sortColumn  the name of the column by which the user list should be sorted
     * @return a {@code ListUserResponse} carrying the matching users and their total
     * @throws IOException              if an I/O error occurs when sending or receiving the HTTP request
     * @throws InterruptedException     if the operation is interrupted while waiting for the HTTP response
     */
    public ListUserResponse listUsers(String prefix, long pageSize, long pageIndex, String sortColumn)
            throws IOException, InterruptedException {
        return listUsers(prefix, pageSize, pageIndex, sortColumn, "asc");
    }

    /**
     * Retrieves a list of users based on the provided filtering and pagination parameters, in a
     * chosen sort direction.
     *
     * @param prefix        a string used to filter users whose identifiers start with the specified prefix
     * @param pageSize      the maximum number of users to retrieve per page
     * @param pageIndex     the index of the page to retrieve (zero-based)
     * @param sortColumn    the name of the column by which the user list should be sorted
     * @param sortDirection sort direction, {@code "asc"} or {@code "desc"}
     * @return a {@code ListUserResponse} carrying the matching users and their total
     * @throws IOException              if an I/O error occurs when sending or receiving the HTTP request
     * @throws InterruptedException     if the operation is interrupted while waiting for the HTTP response
     */
    public ListUserResponse listUsers(String prefix, long pageSize, long pageIndex, String sortColumn,
                                      String sortDirection) throws IOException, InterruptedException {
        return listUsers(ListUserRequest.builder().prefix(prefix).pageSize(pageSize).pageIndex(pageIndex)
                .sortColumn(sortColumn).sortDirection(sortDirection).build());
    }

    /**
     * Retrieves users with every listing option spelled out, including how the search text is
     * matched - {@link ListUserRequest#matchType()} turns the prefix filter into a suffix,
     * substring or regular-expression search, which the positional forms cannot ask for.
     * Requires administrator privileges.
     *
     * @param request what to list
     * @return a {@code ListUserResponse} carrying the matching users and their total
     * @throws EuclidServiceException if the caller is not an administrator (403), or the match type
     *                                or pattern is not one the server can use (400)
     * @throws IOException            if an I/O error occurs when sending or receiving the HTTP request
     * @throws InterruptedException   if the operation is interrupted while waiting for the HTTP response
     */
    public ListUserResponse listUsers(ListUserRequest request) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "list-users",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "list-users", response.statusCode(), response.body());
        }

        return extractListUserResponse(response.body());
    }

    /**
     * Retrieves one user, by the id they are known by.
     * <p>
     * The user comes back exactly as a listing describes each of its own, so this is the
     * single-user form of {@link #listUsers} rather than a different view of one.
     * <p>
     * The id rather than the ERN, because that is what everything else names a user with: a grant's
     * principal, an application's technical identity, the audit trail's {@code userId} column. A
     * user of another account is HTTP 404, the same way a listing would not have shown them.
     *
     * @param userId the user's id
     * @return the user
     * @throws IOException          if an I/O error occurs when sending or receiving the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for the HTTP response
     */
    public GetUserResponse getUser(String userId) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(GetUserRequest.builder().userId(userId).build());
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "get-user",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "get-user", response.statusCode(), response.body());
        }

        return GetUserResponse.builder().user(toUser(OBJECT_MAPPER.readTree(response.body()).path("user"))).build();
    }

    /**
     * Registers a new user in the system by sending an HTTP POST request with the user details.
     *
     * @param region    the region where the user is being registered
     * @param accountId the unique identifier of the account associated with the user
     * @param userId    the unique identifier of the user being registered
     * @param password  the password for the new user
     * @param email     the email address of the user being registered
     * @param isAdmin   indicates whether the user should have administrative privileges
     * @return the user as the server stored them - their ERN in particular, which is built
     *         server-side from the account and user ID rather than sent
     * @throws EuclidServiceException if the caller is not an administrator (403), the user ID or
     *                                password is missing (400), or the user ID is taken (409)
     * @throws IOException          if an I/O error occurs during the registration process
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public RegisterResponse register(String region, String accountId, String userId, String password, String email, boolean isAdmin)
            throws IOException, InterruptedException {
        RegisterRequest request = RegisterRequest.builder().region(region).accountId(accountId).userId(userId).password(password).email(email).isAdmin(isAdmin).build();
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "register",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "register", response.statusCode(), response.body());
        }

        JsonNode root = OBJECT_MAPPER.readTree(response.body());
        return RegisterResponse.builder().metadata(toMetadata(root.get("metadata"))).user(toUser(root.path("user"))).build();
    }

    /**
     * Deletes a user identified by the specified user ID.
     *
     * @param userId the unique identifier of the user to be deleted
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public void deleteUser(String userId)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(DeleteUserRequest.builder().userId(userId).build());
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "delete-user",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "delete-user", response.statusCode(), response.body());
        }
    }

    /**
     * Changes this session's own password.
     *
     * <p>The old password is what proves the change may be made - a token alone is not enough, so
     * that one left behind cannot be turned into the account itself.
     *
     * <p>This session keeps working. Its bearer token is verified against the server's signing
     * secret rather than against the password, so it stays valid until it expires; the new password
     * is what the next login wants. Access keys are untouched.
     *
     * @param oldPassword the current password
     * @param newPassword the password to replace it with
     * @throws EuclidServiceException if the old password is wrong (403), or if this user does not
     *                                log in with a password at all (409) - a federated identity or
     *                                an application's technical principal
     * @throws IOException            if an I/O error occurs during the operation
     * @throws InterruptedException   if the operation is interrupted while waiting for a response
     */
    public void changePassword(String oldPassword, String newPassword) throws IOException, InterruptedException {
        // No userId: the server reads an absent one as "mine", which is the only thing this method
        // means.
        ChangePasswordRequest request = ChangePasswordRequest.builder().oldPassword(oldPassword).newPassword(newPassword).build();
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "change-password",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "change-password", response.statusCode(), response.body());
        }
    }

    /**
     * Resets another user's password. Administrator only.
     *
     * <p>No old password, because an administrator is not supposed to know one; being an
     * administrator is the proof instead. Aiming this at yourself is refused here rather than at the
     * server, which reads a request naming yourself as the <em>change</em> and would refuse it for
     * the old password it did not get - a confusing way to learn you wanted
     * {@link #changePassword(String, String)}.
     *
     * @param userId      the user whose password to reset
     * @param newPassword the password to give them
     * @throws IllegalArgumentException if userId names this session's own user
     * @throws EuclidServiceException   if the caller is not an administrator (403), the user does
     *                                  not exist (404), or that user does not log in with a
     *                                  password (409)
     * @throws IOException              if an I/O error occurs during the operation
     * @throws InterruptedException     if the operation is interrupted while waiting for a response
     */
    public void resetPassword(String userId, String newPassword) throws IOException, InterruptedException {
        if (userId != null && userId.equals(this.userId)) {
            throw new IllegalArgumentException("resetPassword() is for another user's password; use changePassword(oldPassword, newPassword) for your own");
        }

        ChangePasswordRequest request = ChangePasswordRequest.builder().userId(userId).newPassword(newPassword).build();
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "change-password",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "change-password", response.statusCode(), response.body());
        }
    }

    /**
     * Gives a user a different user ID. Administrator only.
     *
     * <p>Both ids are named outright, even when renaming yourself: unlike
     * {@link #changePassword(String, String)}, which means "mine" by naming nobody, a rename that
     * could mean the caller by saying nothing is one keystroke from renaming the wrong account.
     *
     * <p>What moves with the name: the user's ERN, every grant written to it, and their membership of
     * any user group - a group's membership is a list of user ids. Without that the user would
     * authenticate perfectly and hold nothing. What does not move is the history: an audit record
     * says who did something under the name they did it under, and the owner recorded on a bucket,
     * a queue or an object names who made it. Access keys travel with the user and keep their ids,
     * so anything signing with one goes on working.
     *
     * <p>A session already open is not ended: its bearer token names the old id and stays valid
     * until it expires, and cannot be refreshed after that. That includes this one when it renames
     * itself - every call made through it afterwards is refused once the token runs out, so log in
     * again under the new id rather than keep using it.
     *
     * @param userId    the user to rename
     * @param newUserId the id they should have from now on
     * @return the renamed user, as {@link #getUser(String)} would report them - so the new ERN can be
     *         read from the answer rather than built
     * @throws EuclidServiceException if either id is missing or both are the same (400), the caller
     *                                is not an administrator (403), the user does not exist (404),
     *                                or another user already holds the new id, an application runs
     *                                as this user, or the user was renamed or deleted concurrently
     *                                (409) - point such an application at another user with
     *                                {@code updateApplication} first
     * @throws IOException            if an I/O error occurs during the operation
     * @throws InterruptedException   if the operation is interrupted while waiting for a response
     */
    public GetUserResponse changeUserId(String userId, String newUserId) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(ChangeUserIdRequest.builder().userId(userId).newUserId(newUserId).build());
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "change-userid",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "change-userid", response.statusCode(), response.body());
        }

        return GetUserResponse.builder().user(toUser(OBJECT_MAPPER.readTree(response.body()).path("user"))).build();
    }

    /**
     * Gives a user a different email address. Administrator only.
     *
     * <p>An address is a way in and not merely a detail recorded about a user: login accepts one in
     * place of a user id. Which is why this names the user outright rather than meaning "me" when it
     * names nobody, and why it asks for the privilege the other ways of changing who a user is ask
     * for.
     *
     * <p>Nothing else about the user changes: the user id, the ERN built from it, their grants, their
     * group memberships and their access keys all stay as they were. A session already open keeps
     * working, and the next login has to use the new address - or the user id, which never stopped
     * working.
     *
     * <p>There is no way to clear an address here. An empty one is refused rather than stored,
     * because an account with no address and an account stored with an empty one are not the same
     * thing to the index that keeps addresses unique. The server checks only that the value is
     * plainly an address - a name, an {@code @}, a domain with a dot, no whitespace - and leaves the
     * rest to whoever delivers mail to it.
     *
     * @param userId the user whose address is changing
     * @param email  the address they should have from now on
     * @return the user as {@link #getUser(String)} would report them, so what was stored can be read
     *         back rather than assumed
     * @throws EuclidServiceException if either value is missing, the address is not one, or it is
     *                                the address the user already has (400), the caller is not an
     *                                administrator (403), the user does not exist (404), or another
     *                                user already holds the address - including one who took it a
     *                                moment before this write (409)
     * @throws IOException            if an I/O error occurs during the operation
     * @throws InterruptedException   if the operation is interrupted while waiting for a response
     */
    public GetUserResponse changeEmail(String userId, String email) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(ChangeEmailRequest.builder().userId(userId).email(email).build());
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "change-email",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "change-email", response.statusCode(), response.body());
        }

        return GetUserResponse.builder().user(toUser(OBJECT_MAPPER.readTree(response.body()).path("user"))).build();
    }

    /**
     * Creates a new user who stands where an existing one stands. Administrator only.
     *
     * @param userId    the user to copy
     * @param newUserId the new user's id
     * @param email     the new user's email address; must not be used by anybody else
     * @param password  the new user's password
     * @return the new user, and how many grants and group memberships came along
     * @throws EuclidServiceException see {@link #copyUser(CopyUserRequest)}
     * @throws IOException            if an I/O error occurs during the operation
     * @throws InterruptedException   if the operation is interrupted while waiting for a response
     * @see #copyUser(CopyUserRequest)
     */
    public CopyUserResponse copyUser(String userId, String newUserId, String email, String password)
            throws IOException, InterruptedException {
        return copyUser(CopyUserRequest.builder().userId(userId).newUserId(newUserId).email(email).password(password).build());
    }

    /**
     * Creates a new user who stands where an existing one stands ({@code copy-user}).
     * Administrator only.
     *
     * <p>Copied: the account and region, whether login is enabled, every role grant the user holds -
     * same role, namespaces and resources, recorded as granted by this session's user - and
     * membership of every user group they are in, the administrators group included, so a copy of
     * an administrator is one.
     *
     * <p>Not copied: the user id and password, which are the new user's own; the email, which is
     * unique across users and so has to be given; the access keys, the federated identity and the
     * sessions, each of which is a way of being the original rather than standing where they stand.
     * A user whose login is disabled, such as an application's identity, is copied with login
     * disabled. If copying the grants or groups fails partway, the new user is removed again rather
     * than left holding half the rights.
     *
     * @param request the user to copy, and the new user's id, password and email
     * @return the new user as {@link #getUser(String)} would report them, the id copied from, and
     *         how many grants and group memberships came along
     * @throws EuclidServiceException if a field is missing or both ids are the same (400), the
     *                                caller is not an administrator (403), the user does not exist
     *                                (404), or the new id or the email is already taken, or the user
     *                                was renamed or deleted concurrently (409)
     * @throws IOException            if an I/O error occurs during the operation
     * @throws InterruptedException   if the operation is interrupted while waiting for a response
     */
    public CopyUserResponse copyUser(CopyUserRequest request) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "copy-user",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "copy-user", response.statusCode(), response.body());
        }

        JsonNode root = OBJECT_MAPPER.readTree(response.body());
        return CopyUserResponse.builder().metadata(toMetadata(root.get("metadata"))).user(toUser(root.path("user")))
                .copiedFrom(textOrNull(root, "copiedFrom")).grants(root.path("grants").asLong(0))
                .groups(root.path("groups").asLong(0)).build();
    }

    /**
     * Switches the active namespace for this session: validated by the server against the
     * current account (and the caller's namespace grants, unless an account administrator) and,
     * on success, persisted to the local credentials cache alongside the returned session -
     * mirroring euclid-cli's "eam change-namespace" action. Every namespace-scoped call made
     * through the returned session is automatically restricted to it, until changed again.
     *
     * @param namespace the namespace to switch to; empty clears it back to unscoped
     * @return a new session, identical to this one except with the namespace switched
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public EuclidSession changeNamespace(String namespace) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(ChangeNamespaceRequest.builder().namespace(namespace).build());
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "change-namespace",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "change-namespace", response.statusCode(), response.body());
        }

        EuclidSession updated = new EuclidSession(token, userId, accountId, region, accessKeyId, secretAccessKey,
                isAdmin, rawResponse, baseUrl, caCertPath, namespace);
        EuclidEam.updateCachedNamespace(baseUrl, namespace);
        return updated;
    }

    /**
     * Renews this session before its token runs out ({@code refresh-session}), and returns the
     * renewed one.
     * <p>
     * A token lasts an hour and nothing about that is negotiable, so a program that stays open for
     * longer has to renew - without this the only way back is a fresh login, which for a password
     * means asking for it again and for a federated login means another trip through the browser.
     * The server answers with the same response a login gives, so the renewed session carries a new
     * token with a full hour on it and the same access key: the server reuses the user's active key
     * rather than minting one, so nothing signing with it elsewhere is invalidated.
     * <p>
     * Deliberately not a way <em>in</em>: it authenticates like every other action, with this
     * session's still-valid token, so it extends a session rather than creating one. An expired
     * token is refused with HTTP 401 here exactly as everywhere else - renewing is something to do
     * before the token runs out, not after.
     * <p>
     * What this session chose for itself survives: the account it works in (which may not be the
     * home account the server's answer names - see {@link EuclidEam#account(String)}) and its
     * active namespace. The cached copy in {@code $HOME/.euclid/credentials} is replaced too, but
     * only when it holds this same user's session on this same server - a refresh does not take
     * over a cache that belongs to somebody else.
     * <p>
     * This session object is left as it is; records are immutable. Use the one returned.
     *
     * @return the renewed session
     * @throws EuclidServiceException if the token has expired or is otherwise refused (401)
     * @throws IOException            if an I/O error occurs during the operation
     * @throws InterruptedException   if the operation is interrupted while waiting for a response
     */
    public EuclidSession refreshSession() throws IOException, InterruptedException {
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", "{}", "eam", "refresh-session",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "refresh-session", response.statusCode(), response.body());
        }

        EuclidSession issued = EuclidEam.extractSession(response.body(), baseUrl, caCertPath);
        EuclidSession refreshed = new EuclidSession(issued.token(), issued.userId() == null ? userId : issued.userId(),
                accountId == null ? issued.accountId() : accountId, region == null ? issued.region() : region,
                issued.accessKeyId() == null ? accessKeyId : issued.accessKeyId(),
                issued.secretAccessKey() == null ? secretAccessKey : issued.secretAccessKey(),
                issued.isAdmin(), response.body(), baseUrl, caCertPath, nameSpace);
        EuclidEam.updateCachedSession(refreshed);
        return refreshed;
    }

    /**
     * This session, working in another account. Package-private: the only way to choose an account
     * is {@link EuclidEam#account(String)}, which checks it against the accounts the user may work
     * in first.
     *
     * @param accountId the account to work in
     * @return a new session, identical to this one except for the account
     */
    EuclidSession withAccountId(String accountId) {
        return new EuclidSession(token, userId, accountId, region, accessKeyId, secretAccessKey, isAdmin, rawResponse,
                baseUrl, caCertPath, nameSpace);
    }

    /**
     * Creates a new SigV4 access key for this session's user and returns it. The secret is only
     * ever returned once, right here - it is not retrievable again via {@link #listAccessKeys()}.
     *
     * @return the newly created access key, including its secret
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public CreateAccessKeyResponse createAccessKey() throws IOException, InterruptedException {
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", "{}", "eam", "create-access-key",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "create-access-key", response.statusCode(), response.body());
        }

        JsonNode root = OBJECT_MAPPER.readTree(response.body());
        return CreateAccessKeyResponse.builder().metadata(toMetadata(root.get("metadata")))
                .accessKeyId(textOrNull(root, "accessKeyId")).secretAccessKey(textOrNull(root, "secretAccessKey"))
                .createdAt(textOrNull(root, "createdAt")).build();
    }

    /**
     * Lists this session's user's own access keys. Secrets are never returned after creation.
     *
     * @return the caller's access keys
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public List<AccessKey> listAccessKeys() throws IOException, InterruptedException {
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", "{}", "eam", "list-access-keys",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "list-access-keys", response.statusCode(), response.body());
        }

        List<AccessKey> keys = new ArrayList<>();
        JsonNode node = OBJECT_MAPPER.readTree(response.body()).get("accessKeys");
        if (node != null && node.isArray()) {
            for (JsonNode keyNode : node) {
                keys.add(new AccessKey(textOrNull(keyNode, "accessKeyId"), keyNode.path("active").asBoolean(true),
                        textOrNull(keyNode, "createdAt")));
            }
        }
        return keys;
    }

    /**
     * Deletes one of this session's user's own access keys.
     *
     * @param accessKeyId the access key ID to delete, e.g. "AKIA..."
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public void deleteAccessKey(String accessKeyId) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(DeleteAccessKeyRequest.builder().accessKeyId(accessKeyId).build());
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "delete-access-key",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "delete-access-key", response.statusCode(), response.body());
        }
    }

    /**
     * Creates a new, empty user group. Requires administrator privileges.
     *
     * @param name        group name, unique across the deployment
     * @param description free-text description of the group's purpose
     * @return the newly created group
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public UserGroup createUserGroup(String name, String description) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                CreateUserGroupRequest.builder().name(name).description(description).build());
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "create-user-group",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "create-user-group", response.statusCode(), response.body());
        }

        return toUserGroup(OBJECT_MAPPER.readTree(response.body()).get("userGroup"));
    }

    /**
     * Creates a new user group that is everything an existing one is, under another name.
     * Administrator only.
     *
     * @param nameOrErn the group to copy, by name or by ERN
     * @param newName   the new group's name
     * @return the new group, and how many members and grants came along
     * @throws EuclidServiceException see {@link #copyUserGroup(CopyUserGroupRequest)}
     * @throws IOException            if an I/O error occurs during the operation
     * @throws InterruptedException   if the operation is interrupted while waiting for a response
     * @see #copyUserGroup(CopyUserGroupRequest)
     */
    public CopyUserGroupResponse copyUserGroup(String nameOrErn, String newName) throws IOException, InterruptedException {
        return copyUserGroup(CopyUserGroupRequest.builder().name(nameOrErn).newName(newName).build());
    }

    /**
     * Creates a new user group that is everything an existing one is, under another name
     * ({@code copy-user-group}). Administrator only.
     *
     * <p>Copied: the account, region and description; every member; and every role grant the group
     * holds - same role, namespaces and resources, recorded as granted by this session's user. A
     * group's rights are its grants, which its members hold through it, so a copy without them would
     * give its members nothing.
     *
     * <p>Not copied: the name and the ERN built from it - and what a name means rather than holds.
     * Administrator status is membership of the group called "administrator", so a copy of it has
     * the same members and grants and makes nobody an administrator. The original is not changed. If
     * copying the grants fails partway, the new group is removed again.
     *
     * @param request the group to copy (by name or ERN) and the new group's name
     * @return the new group as {@link #getUserGroup(String)} would report it, the name copied from,
     *         and how many members and grants came along
     * @throws EuclidServiceException if a field is missing, the new name is an ERN or the original's
     *                                own name (400), the caller is not an administrator (403), the
     *                                group does not exist (404), or the new name is taken or the
     *                                group was deleted concurrently (409)
     * @throws IOException            if an I/O error occurs during the operation
     * @throws InterruptedException   if the operation is interrupted while waiting for a response
     */
    public CopyUserGroupResponse copyUserGroup(CopyUserGroupRequest request) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "copy-user-group",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "copy-user-group", response.statusCode(), response.body());
        }

        JsonNode root = OBJECT_MAPPER.readTree(response.body());
        return CopyUserGroupResponse.builder().metadata(toMetadata(root.get("metadata")))
                .userGroup(toUserGroup(root.get("userGroup"))).copiedFrom(textOrNull(root, "copiedFrom"))
                .members(root.path("members").asLong(0)).grants(root.path("grants").asLong(0)).build();
    }

    /**
     * Lists user groups using default filtering, pagination, and sorting parameters.
     *
     * @return the user groups
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ListUserGroupsResponse listUserGroups() throws IOException, InterruptedException {
        return listUserGroups("", 10, 0, "userId");
    }

    /**
     * Lists user groups, optionally filtered by name prefix and paginated.
     *
     * @param prefix     user group name prefix
     * @param pageSize   page size
     * @param pageIndex  page index (zero-based)
     * @param sortColumn sorting column
     * @return a {@code ListUserGroupsResponse} carrying the matching user groups and their total
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ListUserGroupsResponse listUserGroups(String prefix, long pageSize, long pageIndex, String sortColumn)
            throws IOException, InterruptedException {
        return listUserGroups(prefix, pageSize, pageIndex, sortColumn, "asc");
    }

    /**
     * Lists user groups, optionally filtered by name prefix and paginated, in a chosen sort direction.
     *
     * @param prefix        user group name prefix
     * @param pageSize      page size
     * @param pageIndex     page index (zero-based)
     * @param sortColumn    sorting column
     * @param sortDirection sort direction, {@code "asc"} or {@code "desc"}
     * @return a {@code ListUserGroupsResponse} carrying the matching user groups and their total
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ListUserGroupsResponse listUserGroups(String prefix, long pageSize, long pageIndex, String sortColumn,
                                          String sortDirection) throws IOException, InterruptedException {
        return listUserGroups(ListUserGroupsRequest.builder().prefix(prefix).pageSize(pageSize).pageIndex(pageIndex)
                .sortColumn(sortColumn).sortDirection(sortDirection).build());
    }

    /**
     * Lists user groups with every listing option spelled out, including how the search text is
     * matched - see {@link ListUserGroupsRequest#matchType()}.
     * <p>
     * Not administrator-only: the server gates this on the {@code eam:list-user-groups} permission
     * like any other action, so an application whose role carries it may list groups - which is
     * what one resolving its own callers' group memberships needs. What comes back is the same
     * either way.
     *
     * @param request what to list
     * @return a {@code ListUserGroupsResponse} carrying the matching user groups and their total
     * @throws EuclidServiceException if the caller holds no role allowing it (403), or the match
     *                                type or pattern is not one the server can use (400)
     * @throws IOException            if an I/O error occurs during the operation
     * @throws InterruptedException   if the operation is interrupted while waiting for a response
     */
    public ListUserGroupsResponse listUserGroups(ListUserGroupsRequest request) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "list-user-groups",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "list-user-groups", response.statusCode(), response.body());
        }

        List<UserGroup> groups = new ArrayList<>();
        JsonNode root = OBJECT_MAPPER.readTree(response.body());
        JsonNode node = root.get("userGroups");
        if (node != null && node.isArray()) {
            for (JsonNode groupNode : node) {
                groups.add(toUserGroup(groupNode));
            }
        }
        return ListUserGroupsResponse.builder().userGroups(groups).total(root.path("total").asLong(0)).build();
    }

    /**
     * Retrieves one user group, by name or by ERN, with its members.
     * <p>
     * The group comes back exactly as a listing describes each of its own - member ids included -
     * so this is the single-group form of {@link #listUserGroups} rather than a different view of
     * one.
     * <p>
     * A value starting with {@code "ern:"} is taken as an ERN; anything else is a name. Groups are
     * installation-wide rather than scoped to an account, so a name identifies one without further
     * qualification, and the ERN is accepted only because that is what a grant's principal carries.
     *
     * @param nameOrErn the group's name, or its ERN
     * @return the group
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public GetUserGroupResponse getUserGroup(String nameOrErn) throws IOException, InterruptedException {
        GetUserGroupRequest.Builder request = GetUserGroupRequest.builder();
        if (nameOrErn != null && nameOrErn.startsWith("ern:")) {
            request.ern(nameOrErn);
        } else {
            request.name(nameOrErn);
        }

        String body = OBJECT_MAPPER.writeValueAsString(request.build());
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam",
                "get-user-group",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "get-user-group", response.statusCode(), response.body());
        }

        return GetUserGroupResponse.builder()
                .userGroup(toUserGroup(OBJECT_MAPPER.readTree(response.body()).get("userGroup"))).build();
    }

    /**
     * Adds a user to a user group. Requires administrator privileges.
     * <p>
     * Both may be given either way they are spelled elsewhere: the group by name or by ERN, the
     * user by user ID or by ERN. A value starting with {@code "ern:"} is taken as an ERN - a name
     * cannot begin that way without being one - so the name a listing shows and the ERN a grant
     * carries both work.
     *
     * @param userGroup the group's name, or its ERN
     * @param user      the user's ID, or their ERN
     * @throws EuclidServiceException if either does not exist (404), or the user is already a member
     *                                (409)
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public void addUserToUserGroup(String userGroup, String user) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                UserGroupAddUserRequest.builder().userGroup(userGroup).user(user).build());
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "user-group-add-user",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "user-group-add-user", response.statusCode(), response.body());
        }
    }

    /**
     * Removes a user from a user group. Requires administrator privileges.
     * <p>
     * Accepts the same spellings {@link #addUserToUserGroup(String, String)} does: the group by name
     * or ERN, the user by user ID or ERN. Removing a user who is not a member is not an error - the
     * group simply ends up without them, which is what was asked for.
     *
     * @param userGroup the group's name, or its ERN
     * @param user      the user's ID, or their ERN
     * @throws EuclidServiceException if either does not exist (404)
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public void removeUserFromUserGroup(String userGroup, String user) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                UserGroupRemoveUserRequest.builder().userGroup(userGroup).user(user).build());
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "user-group-remove-user",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "user-group-remove-user", response.statusCode(), response.body());
        }
    }

    /**
     * Deletes an existing user group. Requires administrator privileges.
     *
     * @param name group name to delete
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public void deleteUserGroup(String name) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(DeleteUserGroupRequest.builder().name(name).build());
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "delete-user-group",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "delete-user-group", response.statusCode(), response.body());
        }
    }

    /**
     * Creates a new account. Requires administrator privileges.
     *
     * @param accountId   account ID, unique across the deployment
     * @param name        human-readable account name
     * @param description free-text description of the account's purpose
     * @return the newly created account
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public Account createAccount(String accountId, String name, String description) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                CreateAccountRequest.builder().accountId(accountId).name(name).description(description).build());
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "create-account",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "create-account", response.statusCode(), response.body());
        }

        return toAccount(OBJECT_MAPPER.readTree(response.body()).get("account"));
    }

    /**
     * Retrieves one account, by account ID or by ERN.
     * <p>
     * The account comes back exactly as a listing describes each of its own, so this is the
     * single-account form of {@link #listAccounts} rather than a different view of one.
     * <p>
     * An account is named by its ID rather than by its name: the ID is what an ERN's fourth field
     * carries and what every resource in the installation is scoped by, while the name is
     * descriptive and addresses nothing. A value starting with {@code "ern:"} is taken as an ERN
     * and names the same account. Requires administrator privileges.
     *
     * @param accountIdOrErn the account's ID, or its ERN
     * @return the account
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public GetAccountResponse getAccount(String accountIdOrErn) throws IOException, InterruptedException {
        GetAccountRequest.Builder request = GetAccountRequest.builder();
        if (accountIdOrErn != null && accountIdOrErn.startsWith("ern:")) {
            request.ern(accountIdOrErn);
        } else {
            request.accountId(accountIdOrErn);
        }

        String body = OBJECT_MAPPER.writeValueAsString(request.build());
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "get-account",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "get-account", response.statusCode(), response.body());
        }

        return GetAccountResponse.builder()
                .account(toAccount(OBJECT_MAPPER.readTree(response.body()).get("account"))).build();
    }

    /**
     * Lists accounts using default filtering, pagination, and sorting parameters.
     *
     * @return the accounts
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ListAccountsResponse listAccounts() throws IOException, InterruptedException {
        return listAccounts("", 10, 0, "accountId");
    }

    /**
     * Lists accounts, optionally filtered by accountId prefix and paginated.
     *
     * @param prefix     account ID prefix
     * @param pageSize   page size
     * @param pageIndex  page index (zero-based)
     * @param sortColumn sorting column
     * @return a {@code ListAccountsResponse} carrying the matching accounts and their total
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ListAccountsResponse listAccounts(String prefix, long pageSize, long pageIndex, String sortColumn)
            throws IOException, InterruptedException {
        return listAccounts(prefix, pageSize, pageIndex, sortColumn, "asc");
    }

    /**
     * Lists accounts, optionally filtered by accountId prefix and paginated, in a chosen sort direction.
     *
     * @param prefix        account ID prefix
     * @param pageSize      page size
     * @param pageIndex     page index (zero-based)
     * @param sortColumn    sorting column
     * @param sortDirection sort direction, {@code "asc"} or {@code "desc"}
     * @return a {@code ListAccountsResponse} carrying the matching accounts and their total
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ListAccountsResponse listAccounts(String prefix, long pageSize, long pageIndex, String sortColumn,
                                      String sortDirection) throws IOException, InterruptedException {
        return listAccounts(ListAccountsRequest.builder().prefix(prefix).pageSize(pageSize).pageIndex(pageIndex)
                .sortColumn(sortColumn).sortDirection(sortDirection).build());
    }

    /**
     * Lists accounts with every listing option spelled out, including how the search text is
     * matched - see {@link ListAccountsRequest#matchType()}. Requires administrator privileges;
     * {@link #listMyAccounts()} is the listing anybody may ask for.
     *
     * @param request what to list
     * @return a {@code ListAccountsResponse} carrying the matching accounts and their total
     * @throws EuclidServiceException if the caller is not an administrator (403), or the match type
     *                                or pattern is not one the server can use (400)
     * @throws IOException            if an I/O error occurs during the operation
     * @throws InterruptedException   if the operation is interrupted while waiting for a response
     */
    public ListAccountsResponse listAccounts(ListAccountsRequest request) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "list-accounts",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "list-accounts", response.statusCode(), response.body());
        }

        List<Account> accounts = new ArrayList<>();
        JsonNode root = OBJECT_MAPPER.readTree(response.body());
        JsonNode node = root.get("accounts");
        if (node != null && node.isArray()) {
            for (JsonNode accountNode : node) {
                accounts.add(toAccount(accountNode));
            }
        }
        return ListAccountsResponse.builder().accounts(accounts).total(root.path("total").asLong(0)).build();
    }

    /**
     * Lists the accounts this session's user may work in.
     *
     * <p>The one listing of accounts that is not administrator-only, because it is not a listing of
     * the installation: it is the answer to "where may I work", and the caller is entitled to know
     * that about themselves. {@link #listAccounts()} stays what it was - every account there is, for
     * whoever runs the place.
     *
     * <p>What is in it: the home account, always - that is where the caller's own things live - and
     * then one per account named by a grant they hold, their own and their groups' alike. That is
     * the same set the server consults when they actually try something there, so the list cannot
     * offer an account that then refuses them outright. An administrator gets every account, because
     * being an administrator is permission everywhere rather than a grant anywhere.
     *
     * <p>An account named by a grant but missing from the installation's accounts is still listed,
     * under its id and with its id as its name: the grant is what authorization reads, so hiding it
     * would hide an account the caller can nonetheless work in. Such an entry has no ERN,
     * description or dates.
     *
     * <p>Not paginated: the list is bounded by the caller's own grants, and euclid-cli reads it whole
     * to check an account named at login before storing a session that would be refused everywhere.
     *
     * @return the accounts, ordered by account id, their total, and the caller's home account - the
     *         one to select when the user has not said otherwise
     * @throws EuclidServiceException if the session is not authenticated (401)
     * @throws IOException            if an I/O error occurs during the operation
     * @throws InterruptedException   if the operation is interrupted while waiting for a response
     */
    public ListMyAccountsResponse listMyAccounts() throws IOException, InterruptedException {
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", "{}", "eam", "list-my-accounts",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "list-my-accounts", response.statusCode(), response.body());
        }

        List<Account> accounts = new ArrayList<>();
        JsonNode root = OBJECT_MAPPER.readTree(response.body());
        JsonNode node = root.get("accounts");
        if (node != null && node.isArray()) {
            for (JsonNode accountNode : node) {
                accounts.add(toAccount(accountNode));
            }
        }
        return ListMyAccountsResponse.builder().accounts(accounts).total(root.path("total").asLong(0))
                .homeAccountId(textOrNull(root, "homeAccountId")).build();
    }

    /**
     * Deletes an existing account. Requires administrator privileges, and the account must have
     * no remaining namespaces or user grants.
     *
     * @param accountId account ID to delete
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public void deleteAccount(String accountId) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(DeleteAccountRequest.builder().accountId(accountId).build());
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "delete-account",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "delete-account", response.statusCode(), response.body());
        }
    }

    /**
     * Creates a new namespace under an account. Requires administrator privileges on that account.
     *
     * @param accountId   the account the namespace belongs to
     * @param name        namespace name, unique within accountId
     * @param description free-text description of the namespace's purpose
     * @return the newly created namespace
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public Namespace createNamespace(String accountId, String name, String description) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                CreateNamespaceRequest.builder().accountId(accountId).name(name).description(description).build());
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "create-namespace",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "create-namespace", response.statusCode(), response.body());
        }

        return toNamespace(OBJECT_MAPPER.readTree(response.body()).get("namespace"));
    }

    /**
     * Retrieves one namespace, by account ID and name or by ERN.
     * <p>
     * A namespace's name is unique only within its account, so it is named by the pair, or by its
     * ERN alone: a {@code nameOrErn} starting with {@code "ern:"} is taken as an ERN and
     * {@code accountId} is not sent - which is what {@code euclid-cli eam get-namespace --name}
     * does with one.
     *
     * @param accountId the account the namespace belongs to; ignored when {@code nameOrErn} is an ERN
     * @param nameOrErn the namespace name, or its full ERN
     * @return the namespace
     * @throws EuclidServiceException if the namespace does not exist or is not visible to this
     *                                session (404), or if a name is given without an account (400)
     * @throws IOException            if an I/O error occurs during the operation
     * @throws InterruptedException   if the operation is interrupted while waiting for a response
     * @see #getNamespace(GetNamespaceRequest)
     */
    public GetNamespaceResponse getNamespace(String accountId, String nameOrErn) throws IOException, InterruptedException {
        GetNamespaceRequest.Builder request = GetNamespaceRequest.builder();
        if (nameOrErn != null && nameOrErn.startsWith("ern:")) {
            request.ern(nameOrErn);
        } else {
            request.accountId(accountId == null ? "" : accountId).name(nameOrErn == null ? "" : nameOrErn);
        }
        return getNamespace(request.build());
    }

    /**
     * Retrieves one namespace, named as the request says.
     * <p>
     * The namespace comes back exactly as a listing describes each of its own, so this is the
     * single-namespace form of {@link #listNamespaces(ListNamespacesRequest)} - and it answers for
     * the same set: an account administrator sees every namespace of the account, anybody else
     * those a grant of theirs names (or covers with {@code "*"}). Any other namespace is reported
     * as not found, exactly like one that does not exist, so asking cannot be used to learn which
     * namespaces an account has.
     *
     * @param request the account ID and name, or the ERN, of the namespace
     * @return the namespace
     * @throws EuclidServiceException if the namespace does not exist or is not visible to this
     *                                session (404), or if neither the pair nor an ERN is given, or
     *                                only half of the pair (400)
     * @throws IOException            if an I/O error occurs during the operation
     * @throws InterruptedException   if the operation is interrupted while waiting for a response
     */
    public GetNamespaceResponse getNamespace(GetNamespaceRequest request) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "get-namespace",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "get-namespace", response.statusCode(), response.body());
        }

        return GetNamespaceResponse.builder()
                .namespace(toNamespace(OBJECT_MAPPER.readTree(response.body()).get("namespace"))).build();
    }

    /**
     * Lists namespaces under an account using default filtering, pagination, and sorting parameters.
     *
     * @param accountId only namespaces belonging to this account are returned
     * @return the namespaces
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ListNamespacesResponse listNamespaces(String accountId) throws IOException, InterruptedException {
        return listNamespaces(accountId, "", 10, 0, "name");
    }

    /**
     * Lists namespaces under an account, optionally filtered by name prefix and paginated.
     *
     * @param accountId  only namespaces belonging to this account are returned
     * @param prefix     namespace name prefix
     * @param pageSize   page size
     * @param pageIndex  page index (zero-based)
     * @param sortColumn sorting column
     * @return a {@code ListNamespacesResponse} carrying the matching namespaces and their total
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ListNamespacesResponse listNamespaces(String accountId, String prefix, long pageSize, long pageIndex,
                                                 String sortColumn)
            throws IOException, InterruptedException {
        return listNamespaces(accountId, prefix, pageSize, pageIndex, sortColumn, "asc");
    }

    /**
     * Lists the namespaces of an account, optionally filtered by name prefix and paginated, in a
     * chosen sort direction.
     *
     * @param accountId     only namespaces belonging to this account are returned
     * @param prefix        namespace name prefix
     * @param pageSize      page size
     * @param pageIndex     page index (zero-based)
     * @param sortColumn    sorting column
     * @param sortDirection sort direction, {@code "asc"} or {@code "desc"}
     * @return a {@code ListNamespacesResponse} carrying the matching namespaces and their total
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ListNamespacesResponse listNamespaces(String accountId, String prefix, long pageSize, long pageIndex,
                                          String sortColumn, String sortDirection)
            throws IOException, InterruptedException {
        return listNamespaces(ListNamespacesRequest.builder().accountId(accountId).prefix(prefix).pageSize(pageSize)
                .pageIndex(pageIndex).sortColumn(sortColumn).sortDirection(sortDirection).build());
    }

    /**
     * Lists the namespaces of an account with every listing option spelled out, including how the
     * search text is matched - see {@link ListNamespacesRequest#matchType()}.
     * <p>
     * What comes back is what this session's user may work in, not everything the account holds:
     * an account administrator sees every namespace, anybody else only those a grant of theirs or
     * of one of their groups names (or all of them, for a grant scoped to {@code "*"}). That is the
     * choice somebody picking a namespace at sign-in is making, and offering the rest would offer a
     * choice that is refused the moment it is acted on. {@link ListNamespacesResponse#total()}
     * counts the same visible set, so it stays an honest guide to paging.
     *
     * @param request what to list; {@link ListNamespacesRequest#accountId()} is required
     * @return a {@code ListNamespacesResponse} carrying the visible namespaces and their total
     * @throws EuclidServiceException if no account was named, or the match type or pattern is not
     *                                one the server can use (400)
     * @throws IOException            if an I/O error occurs during the operation
     * @throws InterruptedException   if the operation is interrupted while waiting for a response
     */
    public ListNamespacesResponse listNamespaces(ListNamespacesRequest request) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "list-namespaces",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "list-namespaces", response.statusCode(), response.body());
        }

        List<Namespace> namespaces = new ArrayList<>();
        JsonNode root = OBJECT_MAPPER.readTree(response.body());
        JsonNode node = root.get("namespaces");
        if (node != null && node.isArray()) {
            for (JsonNode namespaceNode : node) {
                namespaces.add(toNamespace(namespaceNode));
            }
        }
        return ListNamespacesResponse.builder().namespaces(namespaces).total(root.path("total").asLong(0)).build();
    }

    /**
     * Deletes an existing namespace. Requires administrator privileges on the account, and the
     * namespace must have no remaining user grants.
     *
     * @param accountId the account the namespace belongs to
     * @param name      namespace name to delete
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public void deleteNamespace(String accountId, String name) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                DeleteNamespaceRequest.builder().accountId(accountId).name(name).build());
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "delete-namespace",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "delete-namespace", response.statusCode(), response.body());
        }
    }

    /**
     * Merges the provided headers with additional session-specific headers like region, account ID, and user ID,
     * if they are available.
     *
     * @param headers a map of custom headers to be included in the request. These headers are merged
     *                with session-specific headers managed by the instance.
     * @return a map containing the combined headers, including the provided headers and any additional
     *         session-specific headers such as "x-euclid-region", "x-euclid-account-id", and "x-euclid-user-id".
     */
    private Map<String, String> requestHeaders(Map<String, String> headers) {
        Map<String, String> merged = new LinkedHashMap<>(headers);
        if (region != null) {
            merged.put("x-euclid-region", region);
        }
        if (accountId != null) {
            merged.put("x-euclid-account-id", accountId);
        }
        if (userId != null) {
            merged.put("x-euclid-user-id", userId);
        }
        if (nameSpace != null && !nameSpace.isEmpty()) {
            merged.put("x-euclid-namespace", nameSpace);
        }
        return merged;
    }

    /**
     * Extracts and constructs a {@code ListUserResponse} object from a given JSON response string.
     *
     * @param responseBody the JSON response body as a {@code String}, containing user-related data.
     * @return a {@code ListUserResponse} object containing a list of {@code User} records
     *         and the total count of users.
     * @throws IOException if an error occurs while processing the JSON response.
     */
    private static ListUserResponse extractListUserResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        JsonNode usersNode = root.get("users");
        List<User> users = new ArrayList<>();
        if (usersNode != null && usersNode.isArray()) {
            for (JsonNode userNode : usersNode) {
                users.add(toUser(userNode));
            }
        }
        return ListUserResponse.builder().users(users).total(root.path("total").asLong(0)).build();
    }

    /**
     * Builds a {@code User} from its JSON representation.
     *
     * @param userNode the user's JSON representation
     * @return the parsed {@code User}
     */
    private static User toUser(JsonNode userNode) {
        return new User(
                textOrNull(userNode, "userId"),
                textOrNull(userNode, "ern"),
                textOrNull(userNode, "password"),
                textOrNull(userNode, "email"),
                textOrNull(userNode, "accountId"),
                textOrNull(userNode, "region"),
                textOrNull(userNode, "created"),
                textOrNull(userNode, "modified"));
    }

    /**
     * Builds a {@code UserGroup} from its JSON representation.
     *
     * @param node the group's JSON representation, or {@code null}
     * @return the parsed {@code UserGroup}, or {@code null} if {@code node} is {@code null}
     */
    private static UserGroup toUserGroup(JsonNode node) {
        if (node == null) {
            return null;
        }
        List<String> userIds = new ArrayList<>();
        JsonNode userIdsNode = node.get("userIds");
        if (userIdsNode != null && userIdsNode.isArray()) {
            for (JsonNode userIdNode : userIdsNode) {
                userIds.add(userIdNode.asText());
            }
        }
        return new UserGroup(textOrNull(node, "name"), textOrNull(node, "ern"), textOrNull(node, "accountId"),
                textOrNull(node, "region"), textOrNull(node, "description"), userIds,
                textOrNull(node, "created"), textOrNull(node, "modified"));
    }

    /**
     * Builds an {@code Account} from its JSON representation.
     *
     * @param node the account's JSON representation, or {@code null}
     * @return the parsed {@code Account}, or {@code null} if {@code node} is {@code null}
     */
    private static Account toAccount(JsonNode node) {
        if (node == null) {
            return null;
        }
        return new Account(textOrNull(node, "accountId"), textOrNull(node, "name"), textOrNull(node, "ern"),
                textOrNull(node, "description"), textOrNull(node, "created"), textOrNull(node, "modified"));
    }

    /**
     * Builds a {@code Namespace} from its JSON representation.
     *
     * @param node the namespace's JSON representation, or {@code null}
     * @return the parsed {@code Namespace}, or {@code null} if {@code node} is {@code null}
     */
    private static Namespace toNamespace(JsonNode node) {
        if (node == null) {
            return null;
        }
        return new Namespace(textOrNull(node, "accountId"), textOrNull(node, "name"), textOrNull(node, "ern"),
                textOrNull(node, "description"), textOrNull(node, "created"), textOrNull(node, "modified"));
    }

    /**
     * Retrieves the text value of a specified field from a given {@code JsonNode}.
     * If the field is missing or has a null value, this method returns {@code null}.
     *
     * @param node  the {@code JsonNode} from which to extract the field value
     * @param field the name of the field to retrieve
     * @return the text value of the specified field as a {@code String}, or {@code null} if the field
     *         is missing or has a null value
     */
    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    /**
     * Reads the nested {@code "metadata"} object a response carries the caller's identity in.
     *
     * @param node the metadata node, or {@code null} if the response has none
     * @return the parsed metadata, or {@code null} if there was no metadata object
     */
    private static Metadata toMetadata(JsonNode node) {
        if (node == null || !node.isObject()) {
            return null;
        }
        return new Metadata(textOrNull(node, "region"), textOrNull(node, "accountId"), textOrNull(node, "user"));
    }
    /**
     * Gives a role to a user or a user group, scoped.
     *
     * <p>Replaced {@code grantNamespaceAccess}: access to a namespace is now a role granted in it,
     * so the same call says <em>what</em> the principal may do there as well as <em>where</em>.
     *
     * @param request the role, the principal, and how it is scoped
     * @return the grant, whose {@code grantId} is what {@link #revokeRole(String)} takes
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public Grant grantRole(GrantRoleRequest request) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "grant-role",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "grant-role", response.statusCode(), response.body());
        }

        return OBJECT_MAPPER.readValue(OBJECT_MAPPER.readTree(response.body()).path("grant").toString(), Grant.class);
    }

    /**
     * Removes one grant, by its own id.
     *
     * <p>Not by role and principal: the same role may be granted to the same principal twice with
     * different scope, and revoking has to say which. {@link #listGrants(String, String, String)}
     * shows the ids.
     *
     * @param grantId the grant's own id
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public void revokeRole(String grantId) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(Map.of("grantId", grantId));
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "revoke-role",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "revoke-role", response.statusCode(), response.body());
        }
    }

    /**
     * Lists grants: by principal, by role, or - giving neither - a whole account.
     *
     * <p>The two questions this model exists to answer are "what may they do" and "who can do
     * this"; giving neither answers a third, "what is granted here at all", which is what an
     * overview wants and what one request per user would otherwise cost.
     *
     * <p>Note that {@code principal} shows that principal's <em>own</em> grants and not those of
     * the groups it belongs to, which is a different question.
     *
     * @param principal a user or user-group ERN, or empty
     * @param role      a role name, or empty
     * @param accountId the account to look in; the caller's own when empty
     * @return the matching grants
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ListGrantsResponse listGrants(String principal, String role, String accountId)
            throws IOException, InterruptedException {
        return listGrants(principal, role, accountId, 0, 0, "principal", "asc");
    }

    /**
     * Lists grants as {@link #listGrants(String, String, String)} does, one page at a time.
     *
     * <p>The whole-account listing is the one that grows: it is one row per principal per role, so
     * an account with many users and several roles each has more grants than is useful to read at
     * once. A {@code pageSize} of {@code 0} returns all of them, which is what the three-argument
     * form asks for.
     *
     * <p>{@link ListGrantsResponse#total()} is how many grants match the filter, not how many this
     * page holds - so it is what says whether there is another page, and it does not change as you
     * page through them.
     *
     * <p>Results are ordered by {@code sortColumn} whether or not they are paged: paging an
     * unordered collection can show the same grant on two pages and never show another.
     *
     * @param principal     a user or user-group ERN, or empty
     * @param role          a role name, or empty
     * @param accountId     the account to look in; the caller's own when empty
     * @param pageSize      how many grants to return; {@code 0} or less is all of them
     * @param pageIndex     the zero-based page, applied when {@code pageSize} is set
     * @param sortColumn    the field to order by: {@code principal}, {@code role},
     *                      {@code accountId} or {@code created}
     * @param sortDirection the direction to sort in, {@code "asc"} or {@code "desc"}
     * @return the matching grants, and how many match in total
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ListGrantsResponse listGrants(String principal, String role, String accountId, long pageSize,
                                         long pageIndex, String sortColumn, String sortDirection)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                Map.of("principal", principal, "role", role, "accountId", accountId,
                        "pageSize", pageSize, "pageIndex", pageIndex,
                        "sortColumn", sortColumn, "sortDirection", sortDirection));
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "list-grants",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "list-grants", response.statusCode(), response.body());
        }

        return OBJECT_MAPPER.readValue(response.body(), ListGrantsResponse.class);
    }

    /**
     * Asks whether a user would be allowed to do something, and says why.
     *
     * <p>Counts the grants of every group the user belongs to, the way a real request would - which
     * is why this exists next to {@link #listGrants(String, String, String)} rather than being
     * derivable from it.
     *
     * @param userId      the user to ask about
     * @param target      the module, e.g. {@code "ens"}
     * @param action      the action, e.g. {@code "publish-message"}
     * @param namespace   the namespace to ask about; empty is the account root
     * @param resourceErn the resource, for the actions that name one; may be empty
     * @return the verdict, the reason, and the deciding role
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public PermissionCheckResponse checkPermission(String userId, String target, String action, String namespace,
                                                   String resourceErn) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(Map.of("userId", userId, "target", target, "action", action,
                "namespace", namespace, "resourceErn", resourceErn));
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam",
                "check-permission",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "check-permission", response.statusCode(), response.body());
        }

        return OBJECT_MAPPER.readValue(response.body(), PermissionCheckResponse.class);
    }

    /**
     * Every permission a role can hold, as {@code "<module>:<action>"}.
     *
     * <p>Generated from what the modules actually dispatch, so it is exactly what can be granted -
     * and the two modules that are never grantable, {@code emd} and {@code emm}, are named
     * separately rather than being silently missing.
     *
     * @return the permission names
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public List<String> listPermissions() throws IOException, InterruptedException {
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", "{}", "eam",
                "list-permissions",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "list-permissions", response.statusCode(), response.body());
        }

        List<String> permissions = new ArrayList<>();
        for (JsonNode permission : OBJECT_MAPPER.readTree(response.body()).path("permissions")) {
            permissions.add(permission.asText());
        }
        return permissions;
    }

    /**
     * The whole answer {@code list-permissions} gives: every permission, and the modules they come
     * from - including the ones that are never grantable, named rather than silently missing.
     * <p>
     * {@link #listPermissions()} is the permission names alone, which is what validating a role
     * needs. This is for a caller that has to explain the vocabulary as well - offering a
     * {@code "<module>:*"} permission per module, or saying why {@code emm} has no entries - which
     * the names alone cannot do. Readable by anybody logged in: it is the vocabulary, not anybody's
     * access.
     *
     * @return the permissions, the modules that have them, and the modules that never will
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ListPermissionsResponse describePermissions() throws IOException, InterruptedException {
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", "{}", "eam",
                "list-permissions",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "list-permissions", response.statusCode(), response.body());
        }

        return OBJECT_MAPPER.readValue(response.body(), ListPermissionsResponse.class);
    }

    /**
     * Defines a role: a named set of permissions a {@link #grantRole(GrantRoleRequest)} can bind to
     * a principal.
     *
     * <p>The role says what may be done and carries no scope - where, and to which resources, is
     * the grant's business. Requires administrator privileges.
     *
     * <p>Refused with HTTP 409 if the account already has a role of that name, or if the name is
     * one euclid ships: a grant resolves the account's own roles first, so a stored role shadowing
     * a built-in would silently replace it for that account alone. A permission no module answers
     * is HTTP 400 - see {@link #listPermissions()} for the list.
     *
     * @param request the role's name, description and permissions
     * @return the role as it was stored
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public Role createRole(RoleRequest request) throws IOException, InterruptedException {
        return postRole("create-role", OBJECT_MAPPER.writeValueAsString(request));
    }

    /**
     * Redefines a role that exists. Requires administrator privileges.
     *
     * <p>This <em>replaces</em> rather than merges: a permission left out of
     * {@link RoleRequest#permissions()} is taken away, which is the only way to narrow a role at
     * all. Everything a grant of this role allows changes with it, everywhere it is granted.
     *
     * <p>A built-in role cannot be changed and is refused with HTTP 403; a name the account has not
     * defined is HTTP 404.
     *
     * @param request the role's name, and the description and permissions it should have from now on
     * @return the role as it now stands
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public Role updateRole(RoleRequest request) throws IOException, InterruptedException {
        return postRole("update-role", OBJECT_MAPPER.writeValueAsString(request));
    }

    /**
     * Reads one role by name. Requires administrator privileges.
     *
     * <p>The account's own roles are looked at first and the built-ins second - the same order a
     * grant resolves in, so what comes back is the role a grant of that name would actually use.
     * {@link Role#builtin()} says which it was.
     *
     * @param name the role's name
     * @return the role
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public Role getRole(String name) throws IOException, InterruptedException {
        return postRole("get-role", OBJECT_MAPPER.writeValueAsString(Map.of("name", name)));
    }

    /**
     * Lists the roles this account can bind, built-ins included, with default paging. Requires
     * administrator privileges.
     *
     * @return the roles
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ListRolesResponse listRoles() throws IOException, InterruptedException {
        return listRoles(ListRolesRequest.builder().build());
    }

    /**
     * Lists roles, with the prefix, the paging and whether built-ins are included spelled out.
     * Requires administrator privileges.
     *
     * <p>Built-in roles are not stored, so they sit outside the paging and arrive first. That does
     * mean {@link ListRolesResponse#roles()} can hold more entries than
     * {@link ListRolesResponse#total()} counts - the total is how many roles the account has
     * defined.
     *
     * @param request what to list
     * @return the matching roles
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ListRolesResponse listRoles(ListRolesRequest request) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "list-roles",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "list-roles", response.statusCode(), response.body());
        }

        return OBJECT_MAPPER.readValue(response.body(), ListRolesResponse.class);
    }

    /**
     * Deletes a role. Requires administrator privileges.
     *
     * <p>Refused with HTTP 409 while anything still holds it, rather than cascading: deleting a
     * role out from under its grants would leave grants that quietly do nothing, and taking away
     * somebody's access is a decision to make on purpose.
     * {@link #listGrants(String, String, String)} with the role name shows who holds it. A built-in
     * cannot be deleted and is refused with HTTP 403.
     *
     * @param name the role's name
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public void deleteRole(String name) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(Map.of("name", name));
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", "delete-role",
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", "delete-role", response.statusCode(), response.body());
        }
    }

    /**
     * Posts one of the three role actions that answer with a single role, and reads it out of the
     * {@code "role"} the response wraps it in.
     *
     * @param action the EAM action to post
     * @param body   the JSON request body
     * @return the role the server answered with
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    private Role postRole(String action, String body) throws IOException, InterruptedException {
        HttpResponse<String> response = new EuclidHttpClient(caCertPath).post(baseUrl + "/", body, "eam", action,
                requestHeaders(Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token)));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eam", action, response.statusCode(), response.body());
        }

        return OBJECT_MAPPER.readValue(OBJECT_MAPPER.readTree(response.body()).path("role").toString(), Role.class);
    }

}
