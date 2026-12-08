package de.jensvogt.euclid.module.eqs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.jensvogt.euclid.auth.CredentialsFileTokens;
import de.jensvogt.euclid.auth.TokenRefreshable;
import de.jensvogt.euclid.dto.com.Variant;
import de.jensvogt.euclid.dto.eqs.AddQueueTagRequest;
import de.jensvogt.euclid.dto.eqs.CreateQueueRequest;
import de.jensvogt.euclid.dto.eqs.CreateQueueResponse;
import de.jensvogt.euclid.dto.eqs.DeleteMessageRequest;
import de.jensvogt.euclid.dto.eqs.DeleteQueueRequest;
import de.jensvogt.euclid.dto.eqs.DeleteQueueTagRequest;
import de.jensvogt.euclid.dto.eqs.GetMessageAttributeRequest;
import de.jensvogt.euclid.dto.eqs.GetMessageAttributeResponse;
import de.jensvogt.euclid.dto.eqs.GetMessageCountRequest;
import de.jensvogt.euclid.dto.eqs.GetMessageCountResponse;
import de.jensvogt.euclid.dto.eqs.GetMessageMetadataRequest;
import de.jensvogt.euclid.dto.eqs.GetMessageMetadataResponse;
import de.jensvogt.euclid.dto.eqs.GetQueueRequest;
import de.jensvogt.euclid.dto.eqs.GetQueueResponse;
import de.jensvogt.euclid.dto.eqs.GetMessageRequest;
import de.jensvogt.euclid.dto.eqs.GetMessageResponse;
import de.jensvogt.euclid.dto.eqs.GetQueueCountResponse;
import de.jensvogt.euclid.dto.eqs.GetQueueErnRequest;
import de.jensvogt.euclid.dto.eqs.GetQueueErnResponse;
import de.jensvogt.euclid.dto.eqs.GetQueueMetadataRequest;
import de.jensvogt.euclid.dto.eqs.GetQueueMetadataResponse;
import de.jensvogt.euclid.dto.eqs.ListMessagesRequest;
import de.jensvogt.euclid.dto.eqs.ListMessagesResponse;
import de.jensvogt.euclid.dto.eqs.ListQueueRequest;
import de.jensvogt.euclid.dto.eqs.ListQueueResponse;
import de.jensvogt.euclid.dto.eqs.PurgeAllQueuesRequest;
import de.jensvogt.euclid.dto.eqs.PurgeQueueRequest;
import de.jensvogt.euclid.dto.eqs.PurgeQueueResponse;
import de.jensvogt.euclid.dto.eqs.QueueStatusRequest;
import de.jensvogt.euclid.dto.eqs.QueueStatusResponse;
import de.jensvogt.euclid.dto.eqs.ReceiveMessagesRequest;
import de.jensvogt.euclid.dto.eqs.ReceiveMessagesResponse;
import de.jensvogt.euclid.dto.eqs.RedriveDlqRequest;
import de.jensvogt.euclid.dto.eqs.RedriveDlqResponse;
import de.jensvogt.euclid.dto.eqs.SendMessageBatchRequest;
import de.jensvogt.euclid.dto.eqs.SendMessageBatchResponse;
import de.jensvogt.euclid.dto.eqs.SendMessageRequest;
import de.jensvogt.euclid.dto.eqs.SendMessageResponse;
import de.jensvogt.euclid.dto.eqs.SetMessageAttributeRequest;
import de.jensvogt.euclid.dto.eqs.SetMessageVisibilityRequest;
import de.jensvogt.euclid.dto.eqs.SetQueueTagRequest;
import de.jensvogt.euclid.dto.eqs.SetQueueDelayRequest;
import de.jensvogt.euclid.dto.eqs.SetQueueDelayResponse;
import de.jensvogt.euclid.dto.eqs.SetQueueMaxMessageLengthRequest;
import de.jensvogt.euclid.dto.eqs.SetQueueMaxMessageLengthResponse;
import de.jensvogt.euclid.dto.eqs.SetQueueMaxRetriesRequest;
import de.jensvogt.euclid.dto.eqs.SetQueueMaxRetriesResponse;
import de.jensvogt.euclid.dto.eqs.SetQueueVisibilityRequest;
import de.jensvogt.euclid.dto.eqs.SetQueueVisibilityResponse;
import de.jensvogt.euclid.dto.eqs.UpdateMessageBodyRequest;
import de.jensvogt.euclid.dto.eqs.UpdateMessageBodyResponse;
import de.jensvogt.euclid.dto.eqs.model.Message;
import de.jensvogt.euclid.dto.eqs.model.Queue;
import de.jensvogt.euclid.dto.eqs.model.RedriveTarget;
import de.jensvogt.euclid.http.EuclidHttpClient;
import de.jensvogt.euclid.exception.EuclidServiceException;
import de.jensvogt.euclid.auth.SignableRequest;
import de.jensvogt.euclid.auth.SigningScheme;
import de.jensvogt.euclid.auth.SigningSchemeSelectable;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * EQS operations for an authenticated {@link de.jensvogt.euclid.module.eam.EuclidSession}.
 */
public final class EuclidEqs implements TokenRefreshable, SigningSchemeSelectable {

    /**
     * A statically instantiated, thread-safe Jackson {@code ObjectMapper} used for
     * JSON serialization and deserialization throughout the application.
     * <p>
     * This mapper serves as the primary utility for converting between Java objects
     * and JSON representations, as well as providing additional configuration options
     * for handling JSON-specific operations such as formatting, custom serializers,
     * and deserializers.
     * <p>
     * Its static nature ensures reuse across multiple calls, improving performance
     * by avoiding repeated instantiation.
     */
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /**
     * How long {@link #receiveMessages} pauses before asking again when the server answered a long
     * poll immediately because it had no slot free to wait in.
     * <p>
     * Only reached when the server is short of threads, which is the moment to ask less often
     * rather than more: re-asking at once would spend the thread that just declined to wait.
     */
    private static final long SLOTS_BUSY_BACKOFF_MS = 500;

    /**
     * How close to its deadline a long poll may come back and still count as having been waited
     * out, rather than answered early for want of a slot. Absorbs the network and scheduling jitter
     * between the server's clock and this one, so an honoured wait is not followed by a pointless
     * extra request for the last few milliseconds of the window.
     */
    private static final long HONOURED_WAIT_TOLERANCE_MS = 250;

    /**
     * Added to a long poll's wait to give the response time to travel: the server answers at the
     * end of the window it was asked for, so a timeout of exactly that window would be a race
     * against the network every time.
     */
    private static final Duration LONG_POLL_RESPONSE_MARGIN = Duration.ofSeconds(10);

    /**
     * The size a message is measured against when a queue carries no limit of its own - one
     * mebibyte, which is what the server's {@code kDefaultMaxMessageLength} is and what a queue
     * created before the limit meant anything is held to.
     */
    private static final long DEFAULT_MAX_MESSAGE_LENGTH = 1024 * 1024;

    /**
     * Represents the constant target identifier used within the EuclidEqs class.
     * This specific string value is tied to the term "eqs" and may serve as an
     * identifier, namespace, or discriminator for operations related to its scope.
     * <p>
     * Being a static and final constant, the value of TARGET remains unchanged
     * throughout the runtime of the application.
     */
    private static final String TARGET = "eqs";

    /**
     * The base URL used as the foundational endpoint for interacting with the Euclid service APIs.
     * This URL serves as the root address for all API requests and is typically specific to the
     * region, environment, or deployment of the Euclid service being accessed.
     * Must be a valid URI format.
     */
    private final String baseUrl;

    /**
     * Supplies the bearer token for each request, used when no SigV4 access key is configured.
     *
     * <p>A supplier rather than a string so that a token which expires can be replaced without
     * rebuilding the client - see {@link TokenRefreshable#token(Supplier)}. A client built inside an
     * application euclid deployed follows the credentials file euclid rewrites; anywhere else it
     * holds a supplier returning the token it was given - see
     * {@link CredentialsFileTokens#forClient(String, String)}.
     */
    private volatile Supplier<String> token;

    /**
     * Represents the geographical region or location where the operations will be performed.
     * This field is typically used to specify a particular AWS region or datacenter for the service.
     * It is immutable and set during the initialization of the class.
     */
    private final String region;

    /**
     * The unique identifier for an account used to interact with queues via the EuclidEqs service.
     * This identifier is typically passed as a parameter to various operations within the service
     * to specify the account context under which the operation is executed. It is a required value
     * for performing actions such as queue management, message operations, and account-specific
     * configurations.
     */
    private final String accountId;

    /**
     * Represents the unique identifier for a user in the EuclidEqs system.
     * This identifier is used to associate actions, resources, and operations
     * with a specific user within the context of the application.
     */
    private final String userId;

    /**
     * Represents the access key ID used for authentication in the EuclidEqs service.
     * This key, along with the corresponding secret access key, is utilized for
     * signing requests with SigV4 for secure communication with the service.
     * It serves as a unique identifier for the credentials of the requesting user.
     * <p>
     * The access key ID is configured during the initialization of the EuclidEqs instance
     * and is required when the service is set to use SigV4-based authentication instead
     * of the bearer token.
     * <p>
     * This field is immutable and cannot be changed after the object is constructed.
     */
    private final String accessKeyId;

    /**
     * The secret access key used for authenticated communication with the service.
     * This key, in conjunction with the access key ID, is used to sign requests
     * and ensure secure access to resources.
     *
     * <p>Be cautious when handling this variable, as the exposure of the secret access key
     * could lead to unauthorized access to sensitive resources. It should be stored securely
     * and never logged or exposed in plaintext.
     */
    private final String secretAccessKey;

    /**
     * Represents an HTTP client used for sending and receiving HTTP requests
     * and responses in the EuclidEqs service. This client is responsible
     * for managing the underlying HTTP communication with the service's endpoints.
     * <p>
     * This instance is configured to support authenticated requests, utilizing
     * either SigV4 signing with access key credentials or a bearer token,
     * based on the current authentication setup provided during initialization.
     * <p>
     * The httpClient is immutable and initialized during the construction of
     * the EuclidEqs instance, ensuring a consistent configuration throughout
     * the lifecycle of the object.
     */
    private final EuclidHttpClient httpClient;

    /**
     * Path to a custom Certificate Authority (CA) certificate file for secure HTTPS connections.
     */
    private final String caCertPath;

    /**
     * The session's active namespace, or {@code null}/empty if unscoped. Sent as the
     * {@code x-euclid-namespace} header on every request, exactly as {@link
     * de.jensvogt.euclid.module.eam.EuclidSession} does for its own EAM calls - without it, every
     * queue this client creates or looks up lands in the unnamed/default namespace regardless of
     * what namespace the session was scoped to at login.
     */
    private final String nameSpace;

    /**
     * The scheme requests are signed with when an access key is configured.
     *
     * <p>Defaults to SigV4, which is what euclid has always accepted; a caller pointed at a server
     * that understands RFC 9421 switches it with {@link #signingScheme(SigningScheme)}. Volatile
     * because that call can come from a different thread than the requests it affects.
     */
    private volatile SigningScheme signingScheme = SigningScheme.SIGV4;

    /**
     * Whether requests from this client are the system talking to itself rather than work being
     * asked of it. Sent as {@code x-euclid-internal}, which keeps such a request out of the
     * autoscaler's load signal - see {@link #asInternal()}.
     */
    private boolean internal;

    /**
     * How long a short poll believes a message count of zero before it receives anyway - see
     * {@link #receiveMessages(String, long, long)}. Package-private and not final only so a test
     * does not have to wait it out.
     */
    volatile long zeroCountTrustNanos = Duration.ofSeconds(10).toNanos();

    /**
     * Since when each queue has read as empty, by ERN, for short polls - the start of the window a
     * zero count is believed for. Cleared by every real receive.
     */
    private final Map<String, Long> zeroCountSince = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Constructs an instance of the EuclidEqs class with the specified parameters for
     * interacting with the Euclid API.
     *
     * @param baseUrl        The base URL of the Euclid API.
     * @param token          A bearer token for authentication.
     * @param region         The region of the Euclid service instance.
     * @param accountId      The account ID used for accessing the Euclid service.
     * @param userId         The user ID associated with the Euclid service.
     * @param accessKeyId    The access key ID for SigV4 authentication.
     * @param secretAccessKey The secret access key for SigV4 authentication.
     * @param caCertPath     Path to a custom Certificate Authority (CA) certificate file
     *                       for secure HTTPS connections.
     * @param nameSpace      The session's active namespace, or {@code null}/empty if unscoped.
     */
    public EuclidEqs(String baseUrl, String token, String region, String accountId, String userId,
                     String accessKeyId, String secretAccessKey, String caCertPath, String nameSpace) {
        this.baseUrl = baseUrl;
        this.token = CredentialsFileTokens.forClient(token, userId);
        this.region = region;
        this.accountId = accountId;
        this.userId = userId;
        this.accessKeyId = accessKeyId;
        this.secretAccessKey = secretAccessKey;
        this.caCertPath = caCertPath;
        this.nameSpace = nameSpace;
        // The header factory is what lets a request whose token or signature expired in flight be
        // built again and sent once more - see EuclidHttpClient#headerFactory.
        this.httpClient = new EuclidHttpClient(caCertPath).headerFactory(this::requestHeaders);
    }

    /**
     * A view of this client whose requests are marked as internal traffic.
     *
     * <p>Some calls observe the system rather than use it: reading a queue's depth to report it,
     * writing a heartbeat tag to keep a delivery queue alive. They are indistinguishable from real
     * work by their action alone - the same {@code get-message-count} is a user's question one
     * moment and a metric collector's poll the next - so the caller says which it is.
     *
     * <p>It matters because euclid scales a module on the traffic it receives. Instrumentation
     * that polls every few seconds would otherwise keep a pool permanently awake and, under load,
     * make an idle one look busy - the monitoring preventing the very thing it exists to measure.
     *
     * <p>Returns a separate client rather than changing this one, so a single instance is never
     * half-marked and no call has to remember to set it back. Hold on to the result: it builds its
     * own HTTP client, which is worth doing once rather than per call.
     *
     * @return an equivalent client whose requests carry {@code x-euclid-internal}
     */
    public EuclidEqs asInternal() {
        EuclidEqs copy = new EuclidEqs(baseUrl, null, region, accountId, userId,
                                       accessKeyId, secretAccessKey, caCertPath, nameSpace);
        copy.token = token;// the same supplier, so a refreshed token reaches both
        copy.signingScheme = signingScheme;
        copy.internal = true;
        return copy;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void token(Supplier<String> token) {
        this.token = Objects.requireNonNull(token, "token supplier must not be null");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void signingScheme(SigningScheme signingScheme) {
        this.signingScheme = Objects.requireNonNull(signingScheme, "signing scheme must not be null");
    }

    /**
     * Retrieves a list of all available queues.
     *
     * @return A list of Queue objects representing the queues currently available.
     * @throws IOException If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    public ListQueueResponse listQueues() throws IOException, InterruptedException {
        return listQueues("", 10, 0, "name");
    }

    /**
     * Retrieves a paginated and optionally filtered list of queues.
     *
     * @param prefix A string to filter queues by their prefix. Use null or an empty string for no filtering.
     * @param pageSize The number of queues to include in each page of the result.
     * @param pageIndex The index of the page to retrieve, starting from 0.
     * @param sortColumn The field by which the queues should be sorted. Use null or an empty string for default sorting.
     * @return A list of {@code Queue} objects representing the queues matching the specified criteria.
     * @throws IOException If an I/O error occurs during the request.
     * @throws InterruptedException If the operation is interrupted while waiting for a response.
     */
    public ListQueueResponse listQueues(String prefix, long pageSize, long pageIndex, String sortColumn)
            throws IOException, InterruptedException {
        return listQueues(prefix, pageSize, pageIndex, sortColumn, "asc");
    }

    /**
     * Retrieves a paginated and optionally filtered list of queues, in a chosen sort direction.
     *
     * @param prefix A string to filter queues by their prefix. Use null or an empty string for no filtering.
     * @param pageSize The number of queues to include in each page of the result.
     * @param pageIndex The index of the page to retrieve, starting from 0.
     * @param sortColumn The field by which the queues should be sorted. Use null or an empty string for default sorting.
     * @param sortDirection The direction to sort in, {@code "asc"} or {@code "desc"}.
     * @return A list of {@code Queue} objects representing the queues matching the specified criteria.
     * @throws IOException If an I/O error occurs during the request.
     * @throws InterruptedException If the operation is interrupted while waiting for a response.
     */
    public ListQueueResponse listQueues(String prefix, long pageSize, long pageIndex, String sortColumn,
                                        String sortDirection)
            throws IOException, InterruptedException {
        return listQueues(prefix, pageSize, pageIndex, sortColumn, sortDirection, false);
    }

    /**
     * Retrieves a paginated and optionally filtered list of queues, including euclid's own.
     *
     * <p>An internal queue is one a component made for itself rather than one somebody asked for -
     * the delivery queue behind a bucket listener, for instance. They are left out of a listing by
     * default, so a listing shows what a person would recognise; a component looking for queues it
     * created has to ask for them, and gets nothing back otherwise.
     *
     * @param prefix only queues whose name starts with this prefix are returned
     * @param pageSize the maximum number of queues to return in a single page
     * @param pageIndex the zero-based index of the page to return
     * @param sortColumn the name of the column results are sorted by
     * @param sortDirection the sort direction, {@code "asc"} or {@code "desc"}
     * @param includeInternal whether euclid's own queues are listed as well
     * @return the queues
     * @throws IOException If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted during execution.
     */
    public ListQueueResponse listQueues(String prefix, long pageSize, long pageIndex, String sortColumn,
                                        String sortDirection, boolean includeInternal)
            throws IOException, InterruptedException {
        return listQueues(ListQueueRequest.builder().prefix(prefix).pageSize(pageSize).pageIndex(pageIndex)
                .sortColumn(sortColumn).sortDirection(sortDirection).includeInternal(includeInternal).build());
    }

    /**
     * Retrieves a page of queues described by a complete request - the form that reaches every
     * option list-queues has, including how the name filter is matched.
     * <p>
     * A request rather than one more overload: the filter has grown a match type
     * ({@code "prefix"}, {@code "endsWith"}, {@code "contains"} or {@code "regex"}), and a
     * seven-argument call with three adjacent strings is one nobody reads correctly. The shorter
     * overloads remain for the common cases and all end up here.
     * <p>
     * A match type the server does not know, or a regular expression it cannot compile, is refused
     * with HTTP 400 rather than quietly treated as a prefix. Asking for internal queues without
     * being an administrator is not refused - they are simply left out.
     *
     * @param request the filter, page, sort order and whether to include euclid's own queues
     * @return the queues on the requested page, and how many match in total
     * @throws IOException If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted during execution.
     */
    public ListQueueResponse listQueues(ListQueueRequest request) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "list-queues",
                requestHeaders("list-queues", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "list-queues", response.statusCode(), response.body());
        }

        return extractListQueueResponse(response.body());
    }

    /**
     * Counts the queues of this client's account and namespace, without euclid's own.
     *
     * @return the number of queues
     * @throws IOException If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted during execution.
     * @see #getQueueCount(String, String, boolean)
     */
    public GetQueueCountResponse getQueueCount() throws IOException, InterruptedException {
        return getQueueCount("", "", false);
    }

    /**
     * Counts the queues whose name starts with {@code prefix}, without euclid's own.
     *
     * @param prefix the text queue names must start with; empty counts every queue
     * @return the number of matching queues, with the prefix echoed back
     * @throws IOException If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted during execution.
     * @see #getQueueCount(String, String, boolean)
     */
    public GetQueueCountResponse getQueueCount(String prefix) throws IOException, InterruptedException {
        return getQueueCount(prefix, "", false);
    }

    /**
     * Counts the queues whose name matches {@code prefix} the way {@code matchType} says - the
     * counterpart of {@code euclid-cli eqs get-queue-count}.
     * <p>
     * There is no count operation of its own: this is the total {@code list-queues} already
     * answers with, which the server counts under the filter independently of the page. One queue
     * per page is asked for rather than none, since a page size of zero means "no paging" and would
     * send every queue back. An answer without a total is refused rather than read as zero.
     * <p>
     * Euclid's own queues - the plumbing behind listeners and deliveries - are left out unless
     * {@code includeInternal} is set, and that is honoured for administrators only: the same rule
     * {@link #listQueues(ListQueueRequest)} follows.
     *
     * @param prefix          the text queue names are matched against; empty counts every queue
     * @param matchType       {@code "prefix"}, {@code "endsWith"}, {@code "contains"} or
     *                        {@code "regex"}; empty or null means {@code "prefix"}
     * @param includeInternal whether euclid's own queues are counted as well
     * @return the number of matching queues, with the filter echoed back
     * @throws IOException If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted during execution.
     * @throws EuclidServiceException if the server refused the request (HTTP 400 for an unknown
     * match type or an invalid regex), or answered without a total
     */
    public GetQueueCountResponse getQueueCount(String prefix, String matchType, boolean includeInternal)
            throws IOException, InterruptedException {
        String filter = prefix == null ? "" : prefix;
        String match = matchType == null ? "" : matchType;
        String body = OBJECT_MAPPER.writeValueAsString(ListQueueRequest.builder().prefix(filter).matchType(match)
                .pageSize(1).pageIndex(0).includeInternal(includeInternal).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "list-queues",
                requestHeaders("list-queues", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "list-queues", response.statusCode(), response.body());
        }

        JsonNode total = OBJECT_MAPPER.readTree(response.body()).path("total");
        if (!total.isNumber()) {
            throw new EuclidServiceException("eqs", "list-queues", response.statusCode(),
                    "get-queue-count: the server's answer carries no total: " + response.body());
        }
        return filter.isEmpty()
                ? new GetQueueCountResponse(null, null, includeInternal, total.asLong())
                : new GetQueueCountResponse(filter, match.isEmpty() ? "prefix" : match, includeInternal,
                total.asLong());
    }

    /**
     * Retrieves a list of messages from a specific queue using default pagination and sorting options.
     *
     * @param queueErn The unique identifier (ARN) of the queue from which messages are to be retrieved.
     * @return A {@code ListMessagesResponse} object containing the messages retrieved from the queue.
     * @throws IOException If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted during execution.
     */
    public ListMessagesResponse listMessages(String queueErn) throws IOException, InterruptedException {
        return listMessages(queueErn, 10, 0, "created");
    }

    /**
     * Retrieves a paginated list of messages from a specified queue with optional sorting.
     *
     * @param queueErn     The unique resource name (ERN) of the queue to fetch messages from.
     * @param pageSize     The number of messages to retrieve per page.
     * @param pageIndex    The index of the page to retrieve, starting from 0.
     * @param sortColumn   The column used to sort the messages, may be null to use default sorting.
     * @return A ListMessagesResponse object containing the retrieved messages and metadata.
     * @throws IOException              If an I/O error occurs during the operation.
     * @throws InterruptedException     If the operation is interrupted.
     */
    public ListMessagesResponse listMessages(String queueErn, long pageSize, long pageIndex, String sortColumn)
            throws IOException, InterruptedException {
        return listMessages(queueErn, pageSize, pageIndex, sortColumn, "asc");
    }

    /**
     * Retrieves a paginated list of messages from a specified queue, in a chosen sort direction.
     *
     * @param queueErn      The unique resource name (ERN) of the queue to fetch messages from.
     * @param pageSize      The number of messages to retrieve per page.
     * @param pageIndex     The index of the page to retrieve, starting from 0.
     * @param sortColumn    The column used to sort the messages, may be null to use default sorting.
     * @param sortDirection The direction to sort in, {@code "asc"} or {@code "desc"}.
     * @return A ListMessagesResponse object containing the retrieved messages and metadata.
     * @throws IOException              If an I/O error occurs during the operation.
     * @throws InterruptedException     If the operation is interrupted.
     */
    public ListMessagesResponse listMessages(String queueErn, long pageSize, long pageIndex, String sortColumn,
                                             String sortDirection) throws IOException, InterruptedException {
        return listMessages(ListMessagesRequest.builder().queueErn(queueErn).pageSize(pageSize).pageIndex(pageIndex)
                .sortColumn(sortColumn).sortDirection(sortDirection).build());
    }

    /**
     * Retrieves a page of a queue's messages described by a complete request - the form that
     * reaches every option list-messages has, including a filter over the message body.
     * <p>
     * Listing does not receive: no message changes its status, visibility or receive count. The
     * body filter is matched the way {@link ListMessagesRequest#matchType()} says; with
     * {@code "regex"} the server (MongoDB, PCRE syntax) finds bodies containing a match anywhere
     * unless anchored with {@code ^} or {@code $} - {@code "FAILED|ERROR"} for either word. Every
     * message of the queue is looked at to answer, so a filtered listing of a large queue is slow,
     * and {@code total} in the answer counts the matching messages.
     * <p>
     * A match type the server does not know, or a regular expression it cannot compile, is refused
     * with HTTP 400 rather than quietly treated as a prefix.
     *
     * @param request the queue, body filter, page and sort order
     * @return the messages on the requested page, and how many match in total
     * @throws IOException          If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    public ListMessagesResponse listMessages(ListMessagesRequest request) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "list-messages",
                requestHeaders("list-messages", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "list-messages", response.statusCode(), response.body());
        }

        return extractListMessagesResponse(response.body());
    }

    /**
     * Creates a queue with the specified name and default parameters.
     *
     * @param name the name of the queue to be created
     * @return a CreateQueueResponse object containing details of the created queue
     * @throws IOException if an I/O error occurs during queue creation
     * @throws InterruptedException if the operation is interrupted
     */
    public CreateQueueResponse createQueue(String name) throws IOException, InterruptedException {
        return createQueue(name, 30, 3, 1024 * 1024, "", 0);
    }

    /**
     * Creates a new queue with the specified properties.
     *
     * @param name           The name of the queue to be created.
     * @param visibility     The visibility timeout for the queue in seconds.
     * @param maxRetries     The maximum number of retry attempts for messages in the queue.
     * @param maxMessageLength The maximum allowed length of messages in the queue.
     * @param dlqName        The name of the dead-letter queue associated with this queue.
     * @return A CreateQueueResponse object containing details of the created queue.
     * @throws IOException              If an I/O error occurs during the operation.
     * @throws InterruptedException     If the thread executing the method is interrupted.
     */
    public CreateQueueResponse createQueue(String name, long visibility, long maxRetries, long maxMessageLength,
                                            String dlqName) throws IOException, InterruptedException {
        return createQueue(name, visibility, maxRetries, maxMessageLength, dlqName, 0);
    }

    /**
     * Creates a queue with the specified parameters.
     *
     * @param name                The name of the queue to be created.
     * @param visibility          The visibility timeout for the queue in seconds.
     * @param maxRetries          The maximum number of retry attempts for failed messages.
     * @param maxMessageLength    The maximum allowed length of messages in the queue.
     * @param dlqName             The name of the dead-letter queue associated with this queue.
     * @param delay               The delay in seconds before a message becomes visible in the queue.
     * @return                    A {@link CreateQueueResponse} object containing details of the created queue.
     * @throws IOException        If an I/O error occurs during the request.
     * @throws InterruptedException If the request is interrupted.
     */
    public CreateQueueResponse createQueue(String name, long visibility, long maxRetries, long maxMessageLength,
                                            String dlqName, long delay) throws IOException, InterruptedException {
        return createQueue(name, visibility, maxRetries, maxMessageLength, dlqName, delay, "MEDIUM");
    }

    /**
     * Creates a queue with the specified parameters and a default message priority.
     *
     * @param name                The name of the queue to be created.
     * @param visibility          The visibility timeout for the queue in seconds.
     * @param maxRetries          The maximum number of retry attempts for failed messages.
     * @param maxMessageLength    The maximum allowed length of messages in the queue.
     * @param dlqName             The name of the dead-letter queue associated with this queue.
     * @param delay               The delay in seconds before a message becomes visible in the queue.
     * @param priority            The priority every message of this queue gets unless
     *                            {@link #sendMessage(String, String, Map, String)} overrides it.
     * @return                    A {@link CreateQueueResponse} object containing details of the created queue.
     * @throws IOException        If an I/O error occurs during the request.
     * @throws InterruptedException If the request is interrupted.
     */
    public CreateQueueResponse createQueue(String name, long visibility, long maxRetries, long maxMessageLength,
                                            String dlqName, long delay, String priority)
            throws IOException, InterruptedException {
        return createQueue(name, visibility, maxRetries, maxMessageLength, dlqName, delay, priority, false);
    }

    /**
     * Creates a queue with the specified parameters and a default message priority.
     *
     * @param name                The name of the queue to be created.
     * @param visibility          The visibility timeout for the queue in seconds.
     * @param maxRetries          The maximum number of retry attempts for failed messages.
     * @param maxMessageLength    The maximum allowed length of messages in the queue.
     * @param dlqName             The name of the dead-letter queue associated with this queue.
     * @param delay               The delay in seconds before a message becomes visible in the queue.
     * @param priority            The priority every message of this queue gets unless
     *                            {@link #sendMessage(String, String, Map, String)} overrides it.
     * @param internal            The internal flag, if true, the queue is not visible for the users
     * @return                    A {@link CreateQueueResponse} object containing details of the created queue.
     * @throws IOException        If an I/O error occurs during the request.
     * @throws InterruptedException If the request is interrupted.
     */
    public CreateQueueResponse createQueue(String name, long visibility, long maxRetries, long maxMessageLength,
                                           String dlqName, long delay, String priority, boolean internal)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                CreateQueueRequest.builder().name(name).visibility(visibility).maxRetries(maxRetries)
                        .maxMessageLength(maxMessageLength).dlqName(dlqName).delay(delay).priority(priority)
                        .internal(internal).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "create-queue",
                requestHeaders("create-queue", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "create-queue", response.statusCode(), response.body());
        }

        return extractCreateQueueResponse(response.body());
    }

    /**
     * Deletes a queue specified by its ERN (Entity Resource Name).
     *
     * @param ern The Entity Resource Name (ERN) of the queue to be deleted.
     * @throws IOException If an I/O error occurs during the request.
     * @throws InterruptedException If the operation is interrupted.
     * @throws EuclidServiceException If the server responds with a failure status code.
     */
    public void deleteQueue(String ern) throws IOException, InterruptedException {
        deleteQueue(ern, false);
    }

    /**
     * Deletes a queue, optionally only if nothing is using it.
     * <p>
     * With {@code ifEmpty} the server refuses the delete with HTTP 409 while the queue still holds
     * messages, and equally while events are on their way into it - a bucket or topic delivery not
     * yet turned into a message is about to become one, and the delete would discard it. It also
     * refuses when it cannot establish whether such deliveries are pending, rather than deleting a
     * queue because the database did not answer. The count is taken from the messages themselves,
     * not from the queue's counters, so a counter that has drifted cannot decide this. A queue that
     * does not exist cannot be shown to be unused either, and is HTTP 404.
     *
     * @param ern     the ERN (Entity Resource Name) of the queue to delete
     * @param ifEmpty {@code true} to delete only an unused queue, {@code false} to delete it whatever
     *                it holds
     * @throws IOException If an I/O error occurs during the request.
     * @throws InterruptedException If the operation is interrupted.
     * @throws EuclidServiceException If the server refuses - with status 409 when {@code ifEmpty}
     *                                found the queue in use.
     */
    public void deleteQueue(String ern, boolean ifEmpty) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(DeleteQueueRequest.builder().ern(ern).ifEmpty(ifEmpty).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "delete-queue",
                requestHeaders("delete-queue", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "delete-queue", response.statusCode(), response.body());
        }
    }

    /**
     * Retrieves one queue, by name or by ERN.
     * <p>
     * The queue comes back exactly as a listing describes each of its own - ERN, owner, visibility,
     * delay, retention, dead letter queue, tags and the available/delayed/in-flight counts - so
     * this is the single-queue form of {@link #listQueues} rather than a different view of one.
     * <p>
     * A value starting with {@code "ern:"} is taken as an ERN and names one queue in the
     * installation; anything else is a name and is resolved in this client's own account and
     * namespace, the way {@link #getQueueErn} resolves one.
     *
     * @param nameOrErn the queue's name, or its ERN
     * @return the queue
     * @throws IOException If an I/O error occurs during the HTTP request.
     * @throws InterruptedException If the operation is interrupted while waiting for a response.
     */
    public GetQueueResponse getQueue(String nameOrErn) throws IOException, InterruptedException {
        GetQueueRequest.Builder request = GetQueueRequest.builder();
        if (nameOrErn != null && nameOrErn.startsWith("ern:")) {
            request.ern(nameOrErn);
        } else {
            request.name(nameOrErn);
        }

        String body = OBJECT_MAPPER.writeValueAsString(request.build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, TARGET, "get-queue",
                requestHeaders("get-queue", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException(TARGET, "get-queue", response.statusCode(), response.body());
        }

        return GetQueueResponse.builder().queue(toQueue(OBJECT_MAPPER.readTree(response.body()).path("queue"))).build();
    }

    /**
     * Retrieves one message by its id.
     * <p>
     * By message id, not by receipt handle: a receipt handle belongs to one delivery and is void
     * once that delivery's claim has expired, while the id names the message for as long as it
     * exists - and asking about a message is something one does after the fact.
     *
     * @param messageId the message's id
     * @return the message
     * @throws IOException If an I/O error occurs during the HTTP request.
     * @throws InterruptedException If the operation is interrupted while waiting for a response.
     */
    public GetMessageResponse getMessage(String messageId) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(GetMessageRequest.builder().messageId(messageId).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, TARGET, "get-message",
                requestHeaders("get-message", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException(TARGET, "get-message", response.statusCode(), response.body());
        }

        return GetMessageResponse.builder().message(toMessage(OBJECT_MAPPER.readTree(response.body()).path("message"))).build();
    }

    /**
     * Resolves a queue's ERN by name.
     * <p>
     * The name is resolved in this client's own account and namespace - the same pair
     * {@link #createQueue} built the ERN from. A bare name means "my queue of that name" and cannot
     * reach into another account's or another namespace's queue of the same name, so two namespaces
     * may each have an {@code "orders"} and each will get its own back. A name that exists only in
     * some other namespace is HTTP 404 here.
     *
     * @param name the name of the queue whose ERN is to be retrieved
     * @return a {@code GetQueueErnResponse} object containing details about the queue's ERN
     * @throws IOException if an I/O error occurs during the request
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    public GetQueueErnResponse getQueueErn(String name) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(GetQueueErnRequest.builder().name(name).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "get-queue-ern",
                requestHeaders("get-queue-ern", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "get-queue-ern", response.statusCode(), response.body());
        }

        return extractGetQueueErnResponse(response.body());
    }

    /**
     * Whether a queue exists.
     *
     * <p>Three answers, not two. {@code true} and {@code false} are the ones a caller expects;
     * the third is a {@link EuclidServiceException}, and it is the one that matters. An expired
     * session, an unreachable gateway or a refused permission is not the same as "not there", and a
     * method that returned {@code false} for them would have callers deleting and recreating
     * things over an outage. Only HTTP 404 - the answer that actually says it is absent - becomes
     * {@code false}; everything else is thrown.
     *
     * @param name name of the queue to look for, resolved in this client's own account and namespace
     * @return {@code true} if it exists, {@code false} if the server said 404
     * @throws EuclidServiceException if the question could not be answered
     * @throws IOException if an I/O error occurs during the request
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    public boolean existsQueue(String name) throws IOException, InterruptedException {
        try {
            getQueueErn(name);
            return true;
        } catch (EuclidServiceException e) {
            if (e.statusCode() == 404) {
                return false;
            }
            throw e;
        }
    }

    /**
     * Retrieves metadata information for the specified queue.
     *
     * @param ern The identifier of the queue whose metadata is to be retrieved.
     * @return A {@link GetQueueMetadataResponse} object containing the metadata of the specified queue.
     * @throws IOException If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted during execution.
     */
    public GetQueueMetadataResponse getQueueMetadata(String ern) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(GetQueueMetadataRequest.builder().ern(ern).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "get-queue-metadata",
                requestHeaders("get-queue-metadata", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "get-queue-metadata", response.statusCode(), response.body());
        }

        return extractGetQueueMetadataResponse(response.body());
    }

    /**
     * Purges the specified queue identified by the provided ERN (External Resource Name).
     * This method sends a request to the server to clear all messages in the queue.
     *
     * @param ern The External Resource Name of the queue to be purged. It must not be null or empty.
     * @throws IOException If there is an issue with the input/output during the process.
     * @throws InterruptedException If the thread executing the method is interrupted.
     */
    public void purgeQueue(String ern) throws IOException, InterruptedException {
        purgeQueue(ern, false);
    }

    /**
     * Purges a queue, optionally in the background.
     * <p>
     * A queue with a large backlog takes longer to empty than the gateway will wait, so an inline
     * purge of one hands the caller a timeout while the purge runs on regardless. With
     * {@code async} the server answers HTTP 202 at once instead, and the response carries how many
     * messages were waiting when it accepted the purge. Nothing tracks the background work: a purge
     * interrupted halfway has removed part of the queue, and asking again removes the rest.
     *
     * @param ern   the ERN (Entity Resource Name) of the queue to purge
     * @param async {@code true} to have the server answer before the purge has finished
     * @return whether the purge is still running, and the messages there were when it was accepted
     * @throws IOException If there is an issue with the input/output during the process.
     * @throws InterruptedException If the thread executing the method is interrupted.
     */
    public PurgeQueueResponse purgeQueue(String ern, boolean async) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(PurgeQueueRequest.builder().ern(ern).async(async).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "purge-queue",
                requestHeaders("purge-queue", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "purge-queue", response.statusCode(), response.body());
        }

        return extractPurgeQueueResponse(response.body(), ern);
    }

    /**
     * Deletes all messages from every queue in this instance's region/account, across every
     * namespace.
     * <p>
     * Across every namespace rather than this client's own: the account is what this action has
     * always been scoped to, and narrowing it here would quietly stop purging queues a caller
     * expects it to. Name a namespace with {@link #purgeAllQueues(String, String, String)} to
     * restrict it.
     *
     * @throws IOException if an I/O error occurs during the purging process.
     * @throws InterruptedException if the thread executing the operation is interrupted.
     */
    public void purgeAllQueues() throws IOException, InterruptedException {
        purgeAllQueues(region, accountId, "");
    }

    /**
     * Deletes all messages from every queue in the given region/account, across every namespace.
     *
     * @param region    The region for which queues need to be purged.
     * @param accountId The account ID for which queues need to be purged.
     * @throws IOException          If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    public void purgeAllQueues(String region, String accountId) throws IOException, InterruptedException {
        purgeAllQueues(region, accountId, "");
    }

    /**
     * Deletes all messages from every queue in the given region/account, optionally restricted to
     * a single namespace.
     *
     * @param region    The region for which queues need to be purged.
     * @param accountId The account ID for which queues need to be purged.
     * @param nameSpace the namespace to restrict the purge to, or empty to purge every namespace
     * @throws IOException          If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    public void purgeAllQueues(String region, String accountId, String nameSpace)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                PurgeAllQueuesRequest.builder().region(region).accountId(accountId).nameSpace(nameSpace).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "purge-all-queues",
                requestHeaders("purge-all-queues", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "purge-all-queues", response.statusCode(), response.body());
        }
    }

    /**
     * Stops a queue, so it stops handing messages out.
     * <p>
     * Messages already in flight are left alone: their consumer took them before the queue was
     * stopped and is still entitled to finish, so deleting one still works. Only new receives are
     * refused.
     *
     * @param ern the ERN (Entity Resource Name) of the queue to stop
     * @return the queue's status afterwards and how many messages are waiting on it
     * @throws IOException          If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    public QueueStatusResponse stopQueue(String ern) throws IOException, InterruptedException {
        return setQueueStatus("stop-queue", ern);
    }

    /**
     * Starts a queue that was stopped, so it hands messages out again.
     *
     * @param ern the ERN (Entity Resource Name) of the queue to start
     * @return the queue's status afterwards and how many messages are waiting on it
     * @throws IOException          If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    public QueueStatusResponse startQueue(String ern) throws IOException, InterruptedException {
        return setQueueStatus("start-queue", ern);
    }

    /**
     * Sends one of the two actions that differ only in the status they record.
     *
     * @param action  {@code "stop-queue"} or {@code "start-queue"}
     * @param ern     the ERN of the queue
     * @return the queue's status afterwards
     * @throws IOException          If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    private QueueStatusResponse setQueueStatus(String action, String ern) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(QueueStatusRequest.builder().ern(ern).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", action,
                requestHeaders(action, body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", action, response.statusCode(), response.body());
        }

        return extractQueueStatusResponse(response.body());
    }

    /**
     * Changes a queue's default visibility timeout - the window a message is held invisible for
     * after it has been received, unless {@link #receiveMessages(String, long, long)} overrides it.
     * <p>
     * Only the default changes. Messages already in flight keep the window they were given when
     * they were received, so this cannot expire a lease a consumer is still working on, nor hold
     * back a message its consumer has already given up on.
     *
     * @param ern        the ERN (Entity Resource Name) of the queue
     * @param visibility the new default visibility timeout in seconds, between 0 and 43200
     * @return the ERN and the visibility timeout the queue now has
     * @throws IOException          If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    public SetQueueVisibilityResponse setQueueVisibility(String ern, long visibility)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                SetQueueVisibilityRequest.builder().ern(ern).visibility(visibility).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "set-queue-visibility",
                requestHeaders("set-queue-visibility", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "set-queue-visibility", response.statusCode(), response.body());
        }

        return extractSetQueueVisibilityResponse(response.body());
    }

    /**
     * Changes how long a message sent to this queue is held back before it can be received.
     * <p>
     * Only what is sent from here on. A message already waiting keeps the moment it was given when
     * it arrived - its delay was turned into a timestamp then, and changing the queue's figure does
     * not go back and move it.
     *
     * @param ern   the ERN (Entity Resource Name) of the queue
     * @param delay the new delay, in seconds, between 0 and 900; anything outside that is refused
     *              with HTTP 400
     * @return the delay the queue now has
     * @throws IOException          If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    public SetQueueDelayResponse setQueueDelay(String ern, long delay) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                SetQueueDelayRequest.builder().ern(ern).delay(delay).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "set-queue-delay",
                requestHeaders("set-queue-delay", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "set-queue-delay", response.statusCode(), response.body());
        }

        return extractSetQueueDelayResponse(response.body());
    }

    /**
     * Changes the largest message this queue accepts.
     * <p>
     * Only what is sent from here on. A message already in the queue was measured against the limit
     * in force when it arrived and is not measured again, so lowering this does not remove
     * anything.
     * <p>
     * Zero is not "accept nothing" but "carry no limit of your own", which puts the queue back on
     * the 1 MiB default - the same figure a queue created before the limit meant anything is
     * measured against. Because of that the answer carries two numbers: what the queue now holds,
     * and {@link SetQueueMaxMessageLengthResponse#effectiveMaxMessageLength()}, which is what a
     * send is actually measured against. A negative value is refused with HTTP 400.
     *
     * @param ern              the ERN (Entity Resource Name) of the queue
     * @param maxMessageLength the limit in bytes, or zero to follow the default
     * @return the limit the queue now carries and the one sends are measured against
     * @throws IOException          If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    public SetQueueMaxMessageLengthResponse setQueueMaxMessageLength(String ern, long maxMessageLength)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                SetQueueMaxMessageLengthRequest.builder().ern(ern).maxMessageLength(maxMessageLength).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "set-queue-max-message-length",
                requestHeaders("set-queue-max-message-length", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "set-queue-max-message-length", response.statusCode(), response.body());
        }

        return extractSetQueueMaxMessageLengthResponse(response.body());
    }

    /**
     * Changes how often this queue hands out a message before moving it to its dead letter queue -
     * the {@code maxReceiveCount} given as {@code maxRetries} when the queue was created.
     * <p>
     * A message keeps the receive count it has and is measured against the new limit on its next
     * receive, so lowering the limit below a message's count moves it to the dead letter queue then,
     * not now. Values outside 1 to 1000 are refused with HTTP 400, an unknown queue with 404.
     *
     * @param ern        the ERN (Entity Resource Name) of the queue
     * @param maxRetries the new limit, between 1 and 1000
     * @return the limit the queue now carries
     * @throws IOException          If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    public SetQueueMaxRetriesResponse setQueueMaxRetries(String ern, long maxRetries)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                SetQueueMaxRetriesRequest.builder().ern(ern).maxRetries(maxRetries).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "set-queue-max-retries",
                requestHeaders("set-queue-max-retries", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "set-queue-max-retries", response.statusCode(), response.body());
        }

        JsonNode root = OBJECT_MAPPER.readTree(response.body());
        return SetQueueMaxRetriesResponse.builder().ern(textOrNull(root, "ern"))
                .maxRetries(root.path("maxRetries").asLong(maxRetries))
                .build();
    }

    /**
     * Moves messages out of a dead letter queue and back onto the queues they came from.
     *
     * @param ern the ERN (Entity Resource Name) of the dead letter queue to drain
     * @return how many messages moved, where they went, and how many were left behind
     * @throws IOException          If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    public RedriveDlqResponse redriveDlq(String ern) throws IOException, InterruptedException {
        return redriveDlq(ern, "");
    }

    /**
     * Moves messages out of a dead letter queue, optionally all onto one named queue.
     * <p>
     * {@code ern} has to name a queue that some other queue points at as its dead letter queue; an
     * ordinary queue is refused rather than redriven into itself or into nothing. A named
     * {@code targetErn} has to be one of the queues that feed it, since anything else would be a
     * move rather than a redrive, and would put messages somewhere they were never sent.
     * <p>
     * Left unnamed, each message goes back where it came from. Several queues can share a dead
     * letter queue, in which case a message that predates the recording of its origin has no answer
     * to that question and is left alone rather than guessed at - the response says how many, so a
     * caller can name a target and deal with them deliberately.
     *
     * @param ern       the ERN of the dead letter queue to drain
     * @param targetErn the ERN of the single queue to move every message to, or {@code null}/empty
     *                  to return each message to the queue it came from
     * @return how many messages moved, where they went, and how many were left behind
     * @throws IOException          If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    public RedriveDlqResponse redriveDlq(String ern, String targetErn) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                RedriveDlqRequest.builder().ern(ern).targetErn(targetErn).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "redrive-dlq",
                requestHeaders("redrive-dlq", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "redrive-dlq", response.statusCode(), response.body());
        }

        return extractRedriveDlqResponse(response.body());
    }

    /**
     * Sends a message with the specified content to the specified endpoint.
     *
     * @param ern  The endpoint resource name to which the message will be sent.
     * @param body The content of the message to be sent.
     * @return A SendMessageResponse object containing the response details of the message.
     * @throws IOException If an I/O exception occurs during the operation.
     * @throws InterruptedException If the thread is interrupted while waiting for a response.
     */
    public SendMessageResponse sendMessage(String ern, String body) throws IOException, InterruptedException {
        return sendMessage(ern, body, new HashMap<>());
    }

    /**
     * Sends a message to the specified endpoint with the provided body and attributes.
     *
     * @param ern The endpoint ARN (Amazon Resource Name) to which the message will be sent.
     * @param body The content of the message to be sent.
     * @param attributes A map containing additional attributes for the message.
     * @return A SendMessageResponse object containing the result of the send message operation.
     * @throws IOException If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    public SendMessageResponse sendMessage(String ern, String body, Map<String, Variant> attributes)
            throws IOException, InterruptedException {
        return sendMessage(ern, body, attributes, "MEDIUM");
    }

    /**
     * Sends a message to the specified endpoint with the provided details.
     * <p>
     * A body larger than the queue accepts is refused with HTTP 400. What is measured is the body
     * alone - attributes travel alongside it and are not counted - against the queue's own limit,
     * or against the 1 MiB default where it carries none. See
     * {@link #setQueueMaxMessageLength(String, long)}.
     *
     * @param ern The endpoint resource name to which the message will be sent.
     * @param body The message content to be transmitted.
     * @param attributes A map of additional attributes to include with the message.
     * @param priority The priority level of the message.
     * @return A SendMessageResponse object containing the response details from the operation.
     * @throws IOException If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    public SendMessageResponse sendMessage(String ern, String body, Map<String, Variant> attributes, String priority)
            throws IOException, InterruptedException {
        return sendMessage(ern, body, attributes, new HashMap<>(), priority);
    }

    /**
     * Sends a message carrying euclid's own envelope along with the caller's attributes.
     * <p>
     * For a service in the middle of a chain. The message it received carried system attributes -
     * a correlation id most of all - and the next message has to carry them on, or they identify
     * only the first hop. They travel apart from {@code attributes} the whole way, so a consumer's
     * own attribute names can never collide with them. A priority among them does not set this
     * message's priority; {@code priority} does.
     *
     * @param ern              The endpoint resource name to which the message will be sent.
     * @param body             The message content to be transmitted.
     * @param attributes       A map of additional attributes to include with the message.
     * @param systemAttributes Euclid's envelope to carry on, typically
     *                         {@link Message#systemAttributes()} of the message being answered.
     * @param priority         The priority level of the message.
     * @return A SendMessageResponse object containing the response details from the operation.
     * @throws IOException If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    public SendMessageResponse sendMessage(String ern, String body, Map<String, Variant> attributes,
                                           Map<String, Variant> systemAttributes, String priority)
            throws IOException, InterruptedException {
        String requestBody = OBJECT_MAPPER.writeValueAsString(
                SendMessageRequest.builder().ern(ern).body(body).attributes(attributes)
                        .systemAttributes(systemAttributes).priority(priority).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", requestBody, "eqs", "send-message",
                requestHeaders("send-message", requestBody));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "send-message", response.statusCode(), response.body());
        }

        return extractSendMessageResponse(response.body());
    }

    /**
     * Sends several messages to one queue in a single call.
     * <p>
     * The saving over calling {@link #sendMessage(String, String, Map, String)} in a loop is mostly
     * in the database rather than the round trips: the whole batch is written in one insert, and
     * the queue's counters are adjusted once instead of once per message.
     * <p>
     * A message that cannot be sent - a body over the queue's limit, a priority that is not one of
     * the three - does not stop the others. The response says how many were asked for and how many
     * went, lists the ids of those that went in request order, and names each rejection by its
     * position in the list you sent, so a producer can retry exactly those rather than the whole
     * batch and duplicate everything else.
     * <p>
     * Every message being rejected is still a successful call: the request was well formed and has
     * been answered, with a reason for each. Check {@code sent} rather than the absence of an
     * exception.
     *
     * @param request the queue and the messages to send
     * @return what was sent, and what was not
     * @throws IOException If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     * @throws EuclidServiceException with status 400 if the batch is empty or over the
     * installation's euclid.modules.eqs.max-batch-size - those are mistakes in the request rather
     * than in a message, so there is no partial outcome to report
     */
    public SendMessageBatchResponse sendMessageBatch(SendMessageBatchRequest request)
            throws IOException, InterruptedException {
        String requestBody = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = httpClient.post(baseUrl + "/", requestBody, "eqs", "send-message-batch",
                requestHeaders("send-message-batch", requestBody));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "send-message-batch", response.statusCode(), response.body());
        }

        return extractSendMessageBatchResponse(response.body());
    }

    /**
     * Retrieves messages from a specified resource.
     *
     * @param ern The endpoint resource name (ERN) from which messages are to be received.
     * @return A ReceiveMessagesResponse object containing the messages and associated metadata.
     * @throws IOException If an I/O error occurs during the retrieval process.
     * @throws InterruptedException If the operation is interrupted while waiting for messages.
     */
    public ReceiveMessagesResponse receiveMessages(String ern) throws IOException, InterruptedException {
        return receiveMessages(ern, 10, 0);
    }

    /**
     * Retrieves messages from a message queue, waiting up to {@code waitTime} seconds for one to
     * arrive.
     *
     * <p>The waiting is the server's, not this client's: {@code receive-messages} carries the wait
     * and the server holds the request open until a message lands or the time runs out, so an idle
     * queue costs one request for the whole window rather than one per poll tick, and a message
     * comes back the instant it is sent.
     *
     * <p>The one case that still loops is the server declining to wait. It keeps a bounded number
     * of long-poll slots - one fewer than it has threads - so that consumers sitting in a wait
     * cannot starve the producers trying to send to them; with none free it answers immediately
     * with whatever is in the queue rather than queueing behind the waiters. That comes back empty
     * with time still on the clock, and the answer is to wait a moment and ask again, since asking
     * again at once is exactly what a server short of threads does not need.
     *
     * @param ern         The external resource name (ERN) identifying the message queue or topic.
     * @param maxMessages The maximum number of messages to retrieve in a single call.
     * @param waitTime    The time in seconds to wait for messages if none are immediately available.
     *                    If the value is less than or equal to 0, the method will return immediately
     *                    with any available messages.
     * @return A {@code ReceiveMessagesResponse} object containing the list of messages received
     *         and the total number of messages retrieved.
     * @throws IOException              If an I/O error occurs while attempting to retrieve messages.
     * @throws InterruptedException     If the thread is interrupted while waiting for messages.
     */
    public ReceiveMessagesResponse receiveMessages(String ern, long maxMessages, long waitTime)
            throws IOException, InterruptedException {

        if (waitTime <= 0) {
            long available = getMessageCount(ern).available();
            long now = System.nanoTime();
            if (available <= 0) {
                // The count is a counter EQS keeps beside the messages, not the messages: it trails
                // them, and it can be wrong - one EQS instance holding increments it has not written
                // while another's decrements are clamped at zero. Believed for ever, a queue holding
                // 796,171 messages read as empty for the best part of an hour, the parser fetched
                // nothing and the autoscaler scaled it down. So a zero is trusted only for so long:
                // past that, one real receive asks the messages themselves.
                Long since = zeroCountSince.putIfAbsent(ern, now);
                if (since == null || now - since < zeroCountTrustNanos) {
                    return ReceiveMessagesResponse.builder().messages(new ArrayList<>()).build();
                }
            }
            zeroCountSince.remove(ern);
            return doReceiveMessages(ern, maxMessages, 0);
        }

        long deadline = System.currentTimeMillis() + waitTime * 1000;
        while (true) {
            long remaining = deadline - System.currentTimeMillis();
            ReceiveMessagesResponse response =
                    doReceiveMessages(ern, maxMessages, Math.max(1, remaining / 1000));
            if (!response.messages().isEmpty()) {
                return response;
            }

            remaining = deadline - System.currentTimeMillis();
            if (remaining <= HONOURED_WAIT_TOLERANCE_MS) {
                return response;
            }
            Thread.sleep(Math.min(SLOTS_BUSY_BACKOFF_MS, remaining));
        }
    }


    /**
     * Retrieves all messages associated with the specified entity reference number (ERN).
     * This method provides a default timeout of 10 seconds for message retrieval.
     *
     * @param ern the entity reference number used to identify the messages to retrieve
     * @return a {@code ReceiveMessagesResponse} object containing the messages retrieved
     * @throws IOException if an I/O error occurs during message retrieval
     * @throws InterruptedException if the thread is interrupted during the operation
     */
    public ReceiveMessagesResponse receiveAllMessages(String ern) throws IOException, InterruptedException {
        return receiveAllMessages(ern, 10);
    }

    /**
     * Retrieves all messages from a specified endpoint in batches until no more messages are available.
     *
     * @param ern The endpoint resource name from which to receive messages.
     * @param batchSize The maximum number of messages to receive in a single batch.
     * @return A {@code ReceiveMessagesResponse} containing all messages retrieved.
     * @throws IOException If an input or output exception occurs during message retrieval.
     * @throws InterruptedException If the operation is interrupted while waiting for the response.
     */
    public ReceiveMessagesResponse receiveAllMessages(String ern, long batchSize) throws IOException, InterruptedException {
        List<Message> messages = new ArrayList<>();
        while (true) {
            List<Message> batch = receiveMessages(ern, batchSize, 0).messages();
            if (batch.isEmpty()) {
                break;
            }
            messages.addAll(batch);
        }
        return ReceiveMessagesResponse.builder().messages(messages).build();
    }

    /**
     * Receives messages from the specified endpoint.
     *
     * @param ern The endpoint resource name (ERN) from which to receive messages.
     * @param maxMessages The maximum number of messages to retrieve in a single request.
     * @return A {@code ReceiveMessagesResponse} containing the messages retrieved from the endpoint.
     * @throws IOException If an I/O error occurs during the request.
     * @throws InterruptedException If the request is interrupted.
     */
    private ReceiveMessagesResponse doReceiveMessages(String ern, long maxMessages, long waitTime)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                ReceiveMessagesRequest.builder().ern(ern).maxCount(maxMessages).waitTime(waitTime).build());
        // The request is meant to take as long as the server was asked to hold it, so the
        // client-wide timeout - sized for an answer that comes straight back - would abandon a
        // request that is being served correctly.
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "receive-messages",
                requestHeaders("receive-messages", body),
                Duration.ofSeconds(waitTime).plus(LONG_POLL_RESPONSE_MARGIN));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "receive-messages", response.statusCode(), response.body());
        }

        return extractReceiveMessagesResponse(response.body());
    }

    /**
     * Deletes a message from the queue using the provided receipt handle. This is the
     * SQS-compatible way to delete, and only works for a message that was received: the handle is
     * a lease, and the delete fails once its visibility timeout has expired.
     *
     * @param receiptHandle The unique identifier associated with the message to be deleted.
     * @throws IOException If an I/O error occurs during the deletion request.
     * @throws InterruptedException If the request is interrupted while waiting for a response.
     */
    public void deleteMessage(String receiptHandle) throws IOException, InterruptedException {
        deleteMessage(DeleteMessageRequest.builder().receiptHandle(receiptHandle).build());
    }

    /**
     * Deletes a message by its ID, including one that has never been received - a message still
     * AVAILABLE or DELAYED. This bypasses the receipt-handle lease {@link #deleteMessage(String)}
     * goes through, and is a Euclid extension with no AWS SQS equivalent.
     *
     * @param messageId The ID of the message to be deleted.
     * @throws IOException If an I/O error occurs during the deletion request.
     * @throws InterruptedException If the request is interrupted while waiting for a response.
     */
    public void deleteMessageById(String messageId) throws IOException, InterruptedException {
        deleteMessage(DeleteMessageRequest.builder().messageId(messageId).build());
    }

    /**
     * Sends a delete-message action. The server takes either a receipt handle or a message ID and
     * rejects a request carrying neither, so the two public entry points each fill in one.
     *
     * @param request the delete request, addressing the message one way or the other
     * @throws IOException If an I/O error occurs during the deletion request.
     * @throws InterruptedException If the request is interrupted while waiting for a response.
     */
    private void deleteMessage(DeleteMessageRequest request) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "delete-message",
                requestHeaders("delete-message", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "delete-message", response.statusCode(), response.body());
        }
    }

    /**
     * Retrieves the message count for the specified identifier (ERN).
     *
     * @param ern A string representing the unique identifier for which the message count is to be retrieved.
     *            This parameter cannot be null or empty.
     * @return A {@code GetMessageCountResponse} object containing the message count and other related details.
     * @throws IOException If an I/O error occurs during the HTTP request.
     * @throws InterruptedException If the operation is interrupted while waiting for the HTTP response.
     */
    public GetMessageCountResponse getMessageCount(String ern) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(GetMessageCountRequest.builder().ern(ern).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "get-message-count",
                requestHeaders("get-message-count", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "get-message-count", response.statusCode(), response.body());
        }

        return extractGetMessageCountResponse(response.body());
    }

    /**
     * Updates the visibility timeout for a specific message identified by its messageId.
     * <p>
     * Sent as {@code set-message-visibility}, the name that says what it changes and pairs with
     * {@link #setQueueVisibility(String, long)}. euclid answers to {@code set-visibility} as well,
     * which is what this sent first and what servers from that era know it by - a server older than
     * the alias will refuse this with HTTP 404 "Action not implemented".
     *
     * @param messageId The unique identifier of the message for which the visibility timeout is being updated.
     * @param visibility The new visibility timeout value, in seconds.
     * @throws IOException If an I/O error occurs while sending the request or processing the response.
     * @throws InterruptedException If the operation is interrupted while waiting for a response.
     */
    public void setVisibility(String messageId, long visibility) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                SetMessageVisibilityRequest.builder().messageId(messageId).visibility(visibility).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "set-message-visibility",
                requestHeaders("set-message-visibility", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "set-message-visibility", response.statusCode(), response.body());
        }
    }

    /**
     * Retrieves the specified attribute of a message by its message ID and attribute name.
     *
     * @param messageId the unique identifier of the message whose attribute needs to be fetched
     * @param name the name of the attribute to retrieve for the specified message
     * @return a {@code GetMessageAttributeResponse} object containing the requested attribute's details
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    public GetMessageAttributeResponse getMessageAttribute(String messageId, String name)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                GetMessageAttributeRequest.builder().messageId(messageId).name(name).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "get-message-attribute",
                requestHeaders("get-message-attribute", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "get-message-attribute", response.statusCode(), response.body());
        }

        return extractGetMessageAttributeResponse(response.body());
    }

    /**
     * Retrieves the metadata for a specific message by its identifier.
     *
     * @param messageId the unique identifier of the message whose metadata is to be retrieved
     * @return a {@link GetMessageMetadataResponse} object containing the metadata of the requested message
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted
     */
    public GetMessageMetadataResponse getMessageMetadata(String messageId) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                GetMessageMetadataRequest.builder().messageId(messageId).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "get-message-metadata",
                requestHeaders("get-message-metadata", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "get-message-metadata", response.statusCode(), response.body());
        }

        return extractGetMessageMetadataResponse(response.body());
    }

    /**
     * Replaces the body of a message already on a queue.
     *
     * <p>The whole body, not part of it - a message body is opaque to euclid, so there is nothing that
     * could merge two of them. The message keeps its ID, status, priority, visibility and attributes;
     * the body, its size and its content type are what change.
     *
     * <p>The queue's maximum message length applies exactly as it does to
     * {@link #sendMessage}, so a body that could not have been sent cannot be reached by sending
     * something short and then growing it.
     *
     * @param messageId the unique identifier of the message to rewrite
     * @param body      the new body, which may be empty
     * @return an {@code UpdateMessageBodyResponse} carrying the new size and the one it replaced
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    public UpdateMessageBodyResponse updateMessageBody(String messageId, String body)
            throws IOException, InterruptedException {
        String requestBody = OBJECT_MAPPER.writeValueAsString(
                UpdateMessageBodyRequest.builder().messageId(messageId).body(body).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", requestBody, "eqs", "update-message-body",
                requestHeaders("update-message-body", requestBody));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "update-message-body", response.statusCode(), response.body());
        }

        return extractUpdateMessageBodyResponse(response.body());
    }

    /**
     * Sets the value of a single message attribute, creating it if it doesn't exist yet.
     *
     * @param messageId the unique identifier of the message to update
     * @param key       the key of the attribute to set
     * @param value     the attribute's new value
     * @return a {@code GetMessageAttributeResponse} reflecting the attribute's new value
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    public GetMessageAttributeResponse setMessageAttribute(String messageId, String key, Variant value)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                SetMessageAttributeRequest.builder().messageId(messageId).key(key).value(value).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "set-message-attribute",
                requestHeaders("set-message-attribute", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "set-message-attribute", response.statusCode(), response.body());
        }

        return extractGetMessageAttributeResponse(response.body());
    }

    /**
     * Adds a tag to a queue.
     *
     * @param ern   the ERN of the queue to tag
     * @param key   the tag key
     * @param value the tag value
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    public void addQueueTag(String ern, String key, String value) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(AddQueueTagRequest.builder().ern(ern).key(key).value(value).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "add-queue-tag",
                requestHeaders("add-queue-tag", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "add-queue-tag", response.statusCode(), response.body());
        }
    }

    /**
     * Sets the value of an existing queue tag. The tag must already exist.
     *
     * @param ern   the ERN of the queue to tag
     * @param key   the tag key
     * @param value the tag's new value
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    public void setQueueTag(String ern, String key, String value) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(SetQueueTagRequest.builder().ern(ern).key(key).value(value).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "set-queue-tag",
                requestHeaders("set-queue-tag", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "set-queue-tag", response.statusCode(), response.body());
        }
    }

    /**
     * Deletes a tag from a queue.
     *
     * @param ern the ERN of the queue to untag
     * @param key the tag key to delete
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    public void deleteQueueTag(String ern, String key) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(DeleteQueueTagRequest.builder().ern(ern).key(key).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "eqs", "delete-queue-tag",
                requestHeaders("delete-queue-tag", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("eqs", "delete-queue-tag", response.statusCode(), response.body());
        }
    }

    /**
     * Extracts a SendMessageResponse object from the provided JSON response body.
     *
     * @param responseBody the JSON string containing the response data
     * @return a SendMessageResponse object constructed from the parsed JSON
     * @throws IOException if an error occurs while processing the JSON string
     */
    private static SendMessageResponse extractSendMessageResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return SendMessageResponse.builder().messageId(textOrNull(root, "messageId")).build();
    }

    /**
     * Extracts a {@link SendMessageBatchResponse} from the provided JSON response body.
     *
     * @param responseBody the JSON response body as a string
     * @return the response, with both lists present but possibly empty
     * @throws IOException if an error occurs while parsing the JSON response body
     */
    private static SendMessageBatchResponse extractSendMessageBatchResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);

        List<String> messageIds = new ArrayList<>();
        JsonNode ids = root.get("messageIds");
        if (ids != null && ids.isArray()) {
            ids.forEach(id -> messageIds.add(id.asText()));
        }

        List<SendMessageBatchResponse.Failure> failed = new ArrayList<>();
        JsonNode failures = root.get("failed");
        if (failures != null && failures.isArray()) {
            failures.forEach(failure -> failed.add(new SendMessageBatchResponse.Failure(
                    failure.path("index").asLong(), failure.path("reason").asText(""))));
        }

        return new SendMessageBatchResponse(textOrNull(root, "ern"),
                root.path("asked").asLong(), root.path("sent").asLong(),
                List.copyOf(messageIds), List.copyOf(failed));
    }

    /**
     * Extracts a {@link CreateQueueResponse} object from the provided JSON response body.
     *
     * @param responseBody the JSON response body as a string
     * @return the {@link CreateQueueResponse} built from the extracted fields in the JSON response
     * @throws IOException if an error occurs while parsing the JSON response body
     */
    private static CreateQueueResponse extractCreateQueueResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return CreateQueueResponse.builder().name(textOrNull(root, "name")).ern(textOrNull(root, "ern")).build();
    }

    /**
     * Extracts a GetQueueErnResponse object from the given JSON response body.
     *
     * @param responseBody The JSON response body as a String, from which the GetQueueErnResponse will be extracted.
     * @return A GetQueueErnResponse object containing the extracted data.
     * @throws IOException If an error occurs while parsing the JSON response body.
     */
    private static GetQueueErnResponse extractGetQueueErnResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return GetQueueErnResponse.builder().name(textOrNull(root, "name")).ern(textOrNull(root, "ern")).build();
    }

    /**
     * Extracts and constructs a {@link GetMessageCountResponse} object from the given JSON response body.
     *
     * @param responseBody the JSON response body as a string from which to extract message count details
     * @return a {@link GetMessageCountResponse} object containing the parsed message count details
     * @throws IOException if an error occurs while parsing the JSON response body
     */
    private static GetMessageCountResponse extractGetMessageCountResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return GetMessageCountResponse.builder().ern(textOrNull(root, "ern")).available(root.path("available").asLong(0))
                .delayed(root.path("delayed").asLong(0)).invisible(root.path("invisible").asLong(0))
                .total(root.path("total").asLong(0)).build();
    }

    /**
     * Extracts a ListMessagesResponse object from a JSON response body.
     *
     * @param responseBody The JSON response body as a String.
     * @return A ListMessagesResponse object containing the parsed messages and total count.
     * @throws IOException If an error occurs during JSON parsing.
     */
    private static ListMessagesResponse extractListMessagesResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return ListMessagesResponse.builder().messages(toMessageList(root.get("messages")))
                .total(root.path("total").asLong(0)).build();
    }

    /**
     * Extracts and constructs a {@link GetQueueMetadataResponse} object from the provided JSON response body.
     *
     * @param responseBody The JSON response body as a string containing metadata about the queue.
     *                     It must be a valid JSON string for proper processing.
     * @return A {@link GetQueueMetadataResponse} object constructed using the extracted metadata information
     *         from the response body.
     * @throws IOException If there is an issue with parsing the response body, such as invalid JSON format.
     */
    private static GetQueueMetadataResponse extractGetQueueMetadataResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return GetQueueMetadataResponse.builder().region(textOrNull(root, "region")).accountId(textOrNull(root, "accountId"))
                .owner(textOrNull(root, "owner")).nameSpace(textOrNull(root, "nameSpace")).name(textOrNull(root, "name"))
                .ern(textOrNull(root, "ern")).size(root.path("size").asLong(0)).messages(root.path("messages").asLong(0)).build();
    }

    /**
     * Extracts the {@code GetMessageAttributeResponse} object from the provided response body.
     *
     * @param responseBody The JSON response body as a string.
     * @return The {@code GetMessageAttributeResponse} object constructed from the response body.
     * @throws IOException If there is an error processing the JSON response.
     */
    private static GetMessageAttributeResponse extractGetMessageAttributeResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        JsonNode valueNode = root.get("value");
        Variant value = valueNode == null ? null : new Variant(textOrNull(valueNode, "type"), textOrNull(valueNode, "value"));
        return GetMessageAttributeResponse.builder().messageId(textOrNull(root, "messageId")).name(textOrNull(root, "name"))
                .value(value).build();
    }

    /**
     * Extracts an {@link UpdateMessageBodyResponse} object from the provided JSON response body.
     *
     * @param responseBody the JSON response body
     * @return an {@link UpdateMessageBodyResponse} with the new size and the size it replaced
     * @throws IOException if an error occurs while reading or parsing the JSON response body
     */
    private static UpdateMessageBodyResponse extractUpdateMessageBodyResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return UpdateMessageBodyResponse.builder().messageId(textOrNull(root, "messageId"))
                .queueErn(textOrNull(root, "queueErn")).size(root.path("size").asLong(0))
                .previousSize(root.path("previousSize").asLong(0))
                .contentType(textOrNull(root, "contentType")).build();
    }

    /**
     * Extracts and constructs a {@link GetMessageMetadataResponse} object from the
     * provided JSON response body.
     *
     * @param responseBody the JSON response body containing message metadata
     * @return a {@link GetMessageMetadataResponse} object populated with the metadata
     *         extracted from the response body
     * @throws IOException if an error occurs while reading or parsing the JSON response body
     */
    private static GetMessageMetadataResponse extractGetMessageMetadataResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return GetMessageMetadataResponse.builder().messageId(textOrNull(root, "messageId")).queueErn(textOrNull(root, "queueErn"))
                .receiptHandle(textOrNull(root, "receiptHandle")).status(textOrNull(root, "status"))
                .priority(textOrNull(root, "priority"))
                .size(root.path("size").asLong(0)).receivedCount(root.path("receivedCount").asLong(0))
                .visibilityTimeout(root.path("visibilityTimeout").asLong(0)).contentType(textOrNull(root, "contentType"))
                .created(textOrNull(root, "created")).modified(textOrNull(root, "modified")).build();
    }

    /**
     * Extracts a {@link PurgeQueueResponse} from the provided JSON response string.
     * <p>
     * A server from before purge-queue answered with a body answers with an empty one; that purge
     * was done inline by definition, so it reads as such for the queue that was asked about.
     *
     * @param responseBody The JSON response body as a string.
     * @param ern          The queue that was asked about, for a server that does not name it.
     * @return A {@link PurgeQueueResponse} saying whether the purge is still running.
     * @throws IOException If an error occurs while parsing the JSON response.
     */
    private static PurgeQueueResponse extractPurgeQueueResponse(String responseBody, String ern) throws IOException {
        JsonNode root = responseBody == null || responseBody.isBlank()
                ? OBJECT_MAPPER.createObjectNode() : OBJECT_MAPPER.readTree(responseBody);
        String reported = textOrNull(root, "ern");
        return PurgeQueueResponse.builder().ern(reported != null ? reported : ern)
                .async(root.path("async").asBoolean(false)).messages(root.path("messages").asLong(0)).build();
    }

    /**
     * Extracts a {@link QueueStatusResponse} object from the provided JSON response string.
     *
     * @param responseBody The JSON response body as a string.
     * @return A {@link QueueStatusResponse} object with the queue's status and message count.
     * @throws IOException If an error occurs while parsing the JSON response.
     */
    private static QueueStatusResponse extractQueueStatusResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return QueueStatusResponse.builder().ern(textOrNull(root, "ern")).status(textOrNull(root, "status"))
                .available(root.path("available").asLong(0)).build();
    }

    /**
     * Extracts a {@link SetQueueVisibilityResponse} object from the provided JSON response string.
     *
     * @param responseBody The JSON response body as a string.
     * @return A {@link SetQueueVisibilityResponse} object with the queue's new default visibility.
     * @throws IOException If an error occurs while parsing the JSON response.
     */
    private static SetQueueVisibilityResponse extractSetQueueVisibilityResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return SetQueueVisibilityResponse.builder().ern(textOrNull(root, "ern"))
                .visibility(root.path("visibility").asLong(0)).build();
    }

    private static SetQueueDelayResponse extractSetQueueDelayResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return SetQueueDelayResponse.builder().ern(textOrNull(root, "ern"))
                .delay(root.path("delay").asLong(0)).build();
    }

    private static SetQueueMaxMessageLengthResponse extractSetQueueMaxMessageLengthResponse(String responseBody)
            throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        long configured = root.path("maxMessageLength").asLong(0);
        return SetQueueMaxMessageLengthResponse.builder().ern(textOrNull(root, "ern"))
                .maxMessageLength(configured)
                // A server that does not report the effective figure is one from before this
                // action existed; resolving it the same way the server does beats answering zero.
                .effectiveMaxMessageLength(root.path("effectiveMaxMessageLength")
                        .asLong(configured > 0 ? configured : DEFAULT_MAX_MESSAGE_LENGTH))
                .build();
    }

    /**
     * Extracts a {@link RedriveDlqResponse} object from the provided JSON response string.
     *
     * @param responseBody The JSON response body as a string.
     * @return A {@link RedriveDlqResponse} object with the counts and the per-queue breakdown.
     * @throws IOException If an error occurs while parsing the JSON response.
     */
    private static RedriveDlqResponse extractRedriveDlqResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return RedriveDlqResponse.builder().ern(textOrNull(root, "ern")).messages(root.path("messages").asLong(0))
                .remaining(root.path("remaining").asLong(0)).targets(toRedriveTargetList(root.get("targets")))
                .note(textOrNull(root, "note")).build();
    }

    /**
     * Converts a JSON array node of redrive targets into a list of {@link RedriveTarget} objects.
     *
     * @param targetsNode the JSON node representing the array of targets.
     * @return a list of {@link RedriveTarget} objects, or an empty list if the node is null or not an array.
     */
    private static List<RedriveTarget> toRedriveTargetList(JsonNode targetsNode) {
        List<RedriveTarget> targets = new ArrayList<>();
        if (targetsNode != null && targetsNode.isArray()) {
            for (JsonNode targetNode : targetsNode) {
                targets.add(new RedriveTarget(textOrNull(targetNode, "queueErn"), targetNode.path("messages").asLong(0)));
            }
        }
        return targets;
    }

    /**
     * Constructs a map of HTTP request headers based on the provided action and body parameters,
     * and signs the request using the appropriate authentication mechanism.
     *
     * @param action the action to be performed, typically used for specifying the API operation.
     * @param body the body of the request to be sent, used in signing the request if applicable.
     * @return a map of HTTP headers constructed for the request, including required authentication and metadata headers.
     */
    private Map<String, String> requestHeaders(String action, String body) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json");
        if (region != null) {
            headers.put("x-euclid-region", region);
        }
        if (accountId != null) {
            headers.put("x-euclid-account-id", accountId);
        }
        if (userId != null) {
            headers.put("x-euclid-user-id", userId);
        }
        if (nameSpace != null && !nameSpace.isEmpty()) {
            headers.put("x-euclid-namespace", nameSpace);
        }
        if (internal) {
            headers.put("x-euclid-internal", "true");
        }

        if (accessKeyId != null && !accessKeyId.isEmpty() && secretAccessKey != null && !secretAccessKey.isEmpty()) {
            SignableRequest signable = new SignableRequest("POST", "/");
            headers.forEach(signable::header);
            signable.header("host", hostHeader());
            signable.header("x-euclid-target", TARGET);
            signable.header("x-euclid-action", action);
            signable.body(body);
            signSignatureHeaders(signable, TARGET, headers);
        } else {
            headers.put("Authorization", "Bearer " + token.get());
        }
        return headers;
    }

    /**
     * Signs {@code signable} with the configured scheme and copies the headers it produced onto the
     * outgoing request.
     * <p>
     * Which headers those are is the scheme's business rather than this method's: SigV4 signs into
     * Authorization alongside two {@code x-amz-*} headers, RFC 9421 into Signature and
     * Signature-Input alongside Content-Digest. The scheme is read once into a local so that a
     * {@link #signingScheme(SigningScheme)} call arriving mid-request cannot sign with one scheme
     * and then copy the header names of the other.
     *
     * @param signable the request to sign, with every header the signature covers and the body
     *                 already set on it
     * @param service  the service to scope the signature to
     * @param headers  the outgoing headers, which the signature headers are added to in place
     */
    private void signSignatureHeaders(SignableRequest signable, String service, Map<String, String> headers) {
        signable.scheme(URI.create(baseUrl).getScheme());
        SigningScheme scheme = signingScheme;
        scheme.sign(signable, accessKeyId, secretAccessKey, region, service);
        for (String header : scheme.signatureHeaderNames()) {
            headers.put(header, signable.header(header));
        }
    }

    /**
     * Generates the value for the "Host" header based on the authority portion of the URI.
     * This ensures the "Host" header used for signing matches the value that will be sent by
     * the Java HTTP client to the server.
     *
     * @return The "Host" header value, including the port if specified in the URI.
     */
    private String hostHeader() {
        URI uri = URI.create(baseUrl);
        int port = uri.getPort();
        return port == -1 ? uri.getHost() : uri.getHost() + ":" + port;
    }

    /**
     * Extracts a {@link ReceiveMessagesResponse} object from the provided JSON response string.
     *
     * @param responseBody The JSON response body as a string.
     * @return A {@link ReceiveMessagesResponse} object containing the list of messages.
     * @throws IOException If an error occurs while parsing the JSON response.
     */
    private static ReceiveMessagesResponse extractReceiveMessagesResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return ReceiveMessagesResponse.builder().messages(toMessageList(root.get("messages"))).build();
    }

    /**
     * Builds a {@link Queue} from the JSON the server describes one with.
     * <p>
     * One reader for the one representation: a listing and {@link #getQueue} are answered with the
     * same queue, so a field added to it is picked up by both or by neither.
     *
     * @param queueNode the queue's JSON
     * @return the queue
     */
    private static Queue toQueue(JsonNode queueNode) {
        return new Queue(
                textOrNull(queueNode, "name"),
                textOrNull(queueNode, "owner"),
                textOrNull(queueNode, "ern"),
                toStringMap(queueNode.get("tags")),
                queueNode.path("size").asLong(0),
                queueNode.path("delay").asLong(0),
                queueNode.path("available").asLong(0),
                queueNode.path("delayed").asLong(0),
                queueNode.path("invisible").asLong(0),
                queueNode.path("visibility").asLong(30),
                queueNode.path("maxMessageLength").asLong(1024 * 1024),
                queueNode.path("maxReceiveCount").asLong(3),
                textOrNull(queueNode, "deadLetterQueueArn"),
                textOrNull(queueNode, "priority"),
                textOrNull(queueNode, "status"),
                queueNode.path("internal").asBoolean(false),
                textOrNull(queueNode, "created"),
                textOrNull(queueNode, "modified"));
    }

    /**
     * Builds a {@link Message} from the JSON the server describes one with, the same way a listing
     * reads each of its own.
     *
     * @param messageNode the message's JSON
     * @return the message
     */
    private static Message toMessage(JsonNode messageNode) {
        return new Message(
                textOrNull(messageNode, "ern"),
                textOrNull(messageNode, "queueErn"),
                textOrNull(messageNode, "messageId"),
                textOrNull(messageNode, "status"),
                textOrNull(messageNode, "priority"),
                textOrNull(messageNode, "body"),
                textOrNull(messageNode, "receiptHandle"),
                messageNode.path("size").asLong(0),
                messageNode.path("receivedCount").asLong(0),
                textOrNull(messageNode, "contentType"),
                toVariantMap(messageNode.get("attributes")),
                toVariantMap(messageNode.get("systemAttributes")),
                textOrNull(messageNode, "lastReceived"),
                textOrNull(messageNode, "created"),
                textOrNull(messageNode, "modified"));
    }

    /**
     * Converts a JSON array node containing message data into a list of {@link Message} objects.
     *
     * @param messagesNode the JSON node representing an array of message data.
     *                      Each element in the array is expected to contain fields required to
     *                      construct a {@link Message} object.
     * @return a list of {@link Message} objects constructed from the input JSON node. If the input
     *         node is null or not an array, an empty list is returned.
     */
    private static List<Message> toMessageList(JsonNode messagesNode) {
        List<Message> messages = new ArrayList<>();
        if (messagesNode != null && messagesNode.isArray()) {
            for (JsonNode messageNode : messagesNode) {
                messages.add(toMessage(messageNode));
            }
        }
        return messages;
    }

    /**
     * Converts a given JsonNode into a map where keys are strings and values are Variant objects.
     * Each entry in the resulting map corresponds to a field in the JSON node.
     *
     * @param node the JsonNode to be converted to a map; must represent a JSON object, otherwise an empty map is returned
     * @return a map containing the JSON node's fields as keys and their corresponding Variant objects as values
     */
    private static Map<String, Variant> toVariantMap(JsonNode node) {
        Map<String, Variant> map = new LinkedHashMap<>();
        if (node != null && node.isObject()) {
            node.properties().forEach(entry -> {
                JsonNode valueNode = entry.getValue();
                map.put(entry.getKey(), new Variant(textOrNull(valueNode, "type"), textOrNull(valueNode, "value")));
            });
        }
        return map;
    }

    /**
     * Extracts a list of queues from the provided JSON response body.
     *
     * @param responseBody the JSON response body containing the queue information
     * @return a list of {@code Queue} objects parsed from the response body
     * @throws IOException if an error occurs while parsing the JSON response
     */
    private static ListQueueResponse extractListQueueResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        JsonNode queuesNode = root.get("queues");
        List<Queue> queues = new ArrayList<>();
        if (queuesNode != null && queuesNode.isArray()) {
            for (JsonNode queueNode : queuesNode) {
                queues.add(toQueue(queueNode));
            }
        }
        return ListQueueResponse.builder().queues(queues).total(root.path("total").asLong(0)).build();
    }

    /**
     * Converts a JsonNode object to a Map<String, String> by extracting all the fields
     * and their corresponding text values from the JsonNode.
     *
     * @param node the JsonNode to be converted, expected to be an object node. If the node
     *             is null or not an object, an empty map will be returned.
     * @return a map containing the field names as keys and their text values as values.
     *         Returns an empty map if the input node is null or not an object.
     */
    private static Map<String, String> toStringMap(JsonNode node) {
        Map<String, String> map = new LinkedHashMap<>();
        if (node != null && node.isObject()) {
            node.properties().forEach(entry -> map.put(entry.getKey(), entry.getValue().asText()));
        }
        return map;
    }

    /**
     * Retrieves the text value of a specified field from a given JSON node.
     * If the field is not present or its value is null, the method returns null.
     *
     * @param node the JSON node from which the field is to be read
     * @param field the name of the field to retrieve
     * @return the text value of the specified field, or null if the field is not present or its value is null
     */
    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
