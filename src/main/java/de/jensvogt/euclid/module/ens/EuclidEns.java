package de.jensvogt.euclid.module.ens;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.jensvogt.euclid.auth.CredentialsFileTokens;
import de.jensvogt.euclid.auth.SignableRequest;
import de.jensvogt.euclid.auth.SigningScheme;
import de.jensvogt.euclid.auth.SigningSchemeSelectable;
import de.jensvogt.euclid.auth.TokenRefreshable;
import de.jensvogt.euclid.dto.com.Variant;
import de.jensvogt.euclid.dto.ens.AddTopicTagRequest;
import de.jensvogt.euclid.dto.ens.CreateTopicRequest;
import de.jensvogt.euclid.dto.ens.CreateTopicResponse;
import de.jensvogt.euclid.dto.ens.DeleteTopicRequest;
import de.jensvogt.euclid.dto.ens.DeleteTopicTagRequest;
import de.jensvogt.euclid.dto.ens.GetMessageAttributeRequest;
import de.jensvogt.euclid.dto.ens.GetMessageAttributeResponse;
import de.jensvogt.euclid.dto.ens.GetMessageCountRequest;
import de.jensvogt.euclid.dto.ens.GetMessageCountResponse;
import de.jensvogt.euclid.dto.ens.GetTopicRequest;
import de.jensvogt.euclid.dto.ens.GetTopicResponse;
import de.jensvogt.euclid.dto.ens.GetMessageRequest;
import de.jensvogt.euclid.dto.ens.GetMessageResponse;
import de.jensvogt.euclid.dto.ens.GetTopicCountResponse;
import de.jensvogt.euclid.dto.ens.GetTopicErnRequest;
import de.jensvogt.euclid.dto.ens.GetTopicErnResponse;
import de.jensvogt.euclid.dto.ens.GetTopicMetadataRequest;
import de.jensvogt.euclid.dto.ens.GetTopicMetadataResponse;
import de.jensvogt.euclid.dto.ens.ListEmailsRequest;
import de.jensvogt.euclid.dto.ens.ListEmailsResponse;
import de.jensvogt.euclid.dto.ens.ListMessagesRequest;
import de.jensvogt.euclid.dto.ens.ListMessagesResponse;
import de.jensvogt.euclid.dto.ens.ListSubscriptionsRequest;
import de.jensvogt.euclid.dto.ens.ListSubscriptionsResponse;
import de.jensvogt.euclid.dto.ens.ListTopicsRequest;
import de.jensvogt.euclid.dto.ens.ListTopicsResponse;
import de.jensvogt.euclid.dto.ens.PublishMessageRequest;
import de.jensvogt.euclid.dto.ens.PublishMessageResponse;
import de.jensvogt.euclid.dto.ens.PurgeAllTopicsRequest;
import de.jensvogt.euclid.dto.ens.PurgeTopicRequest;
import de.jensvogt.euclid.dto.ens.PurgeTopicResponse;
import de.jensvogt.euclid.dto.ens.SetMessageAttributeRequest;
import de.jensvogt.euclid.dto.ens.SetSubscriptionFilterRequest;
import de.jensvogt.euclid.dto.ens.SetSubscriptionStatusRequest;
import de.jensvogt.euclid.dto.ens.SetTopicDeleteAfterDeliveryRequest;
import de.jensvogt.euclid.dto.ens.SetTopicDeleteAfterDeliveryResponse;
import de.jensvogt.euclid.dto.ens.SetTopicMaxMessageLengthRequest;
import de.jensvogt.euclid.dto.ens.SetTopicMaxMessageLengthResponse;
import de.jensvogt.euclid.dto.ens.SetTopicRetentionRequest;
import de.jensvogt.euclid.dto.ens.SetTopicRetentionResponse;
import de.jensvogt.euclid.dto.ens.SetTopicTagRequest;
import de.jensvogt.euclid.dto.ens.SubscribeRequest;
import de.jensvogt.euclid.dto.ens.SubscribeResponse;
import de.jensvogt.euclid.dto.ens.ResendMessagesResponse;
import de.jensvogt.euclid.dto.ens.TopicStatusRequest;
import de.jensvogt.euclid.dto.ens.TopicStatusResponse;
import de.jensvogt.euclid.dto.ens.UnsubscribeRequest;
import de.jensvogt.euclid.dto.ens.UpdateMessageBodyRequest;
import de.jensvogt.euclid.dto.ens.UpdateMessageBodyResponse;
import de.jensvogt.euclid.dto.ens.model.Message;
import de.jensvogt.euclid.dto.ens.model.Email;
import de.jensvogt.euclid.dto.ens.model.Subscription;
import de.jensvogt.euclid.dto.ens.model.Topic;
import de.jensvogt.euclid.exception.EuclidServiceException;
import de.jensvogt.euclid.http.EuclidHttpClient;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * ENS (pub/sub topic) operations for an authenticated {@link de.jensvogt.euclid.module.eam.EuclidSession}.
 * Mirrors euclid-cli's {@code EnsCli}.
 */
public final class EuclidEns implements TokenRefreshable, SigningSchemeSelectable {

    /**
     * The retention period that keeps every message published to a topic - see
     * {@link #setTopicRetention(String, long)}.
     *
     * <p>Not a very large number of seconds: the server stores such a message with no expiry at all,
     * which is what its TTL index ignores, so nothing is ever going to remove it. The topic then
     * grows without limit and only {@code purgeTopic} empties it.
     */
    public static final long RETENTION_FOREVER = -1;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final String TARGET = "ens";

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
    private final String region;
    private final String accountId;
    private final String userId;
    private final String accessKeyId;
    private final String secretAccessKey;
    private final String nameSpace;

    /**
     * The scheme requests are signed with when an access key is configured.
     *
     * <p>Defaults to SigV4, which is what euclid has always accepted; a caller pointed at a server
     * that understands RFC 9421 switches it with {@link #signingScheme(SigningScheme)}. Volatile
     * because that call can come from a different thread than the requests it affects.
     */
    private volatile SigningScheme signingScheme = SigningScheme.SIGV4;
    private final EuclidHttpClient httpClient;

    /**
     * Constructs an instance of the EuclidEns class with the specified parameters for
     * interacting with the Euclid API.
     *
     * @param baseUrl         the base URL of the Euclid API
     * @param token           a bearer token for authentication
     * @param region          the region of the Euclid service instance
     * @param accountId       the account ID used for accessing the Euclid service
     * @param userId          the user ID associated with the Euclid service
     * @param accessKeyId     the access key ID for SigV4 authentication
     * @param secretAccessKey the secret access key for SigV4 authentication
     * @param caCertPath      path to a custom Certificate Authority (CA) certificate file
     *                        for secure HTTPS connections
     * @param nameSpace       the session's active namespace, or {@code null}/empty if unscoped -
     *                        sent as {@code x-euclid-namespace}; without it, every topic this
     *                        client creates or looks up lands in the unnamed/default namespace
     *                        regardless of what namespace the session was scoped to at login
     */
    public EuclidEns(String baseUrl, String token, String region, String accountId, String userId,
                      String accessKeyId, String secretAccessKey, String caCertPath, String nameSpace) {
        this.baseUrl = baseUrl;
        this.token = CredentialsFileTokens.forClient(token, userId);
        this.region = region;
        this.accountId = accountId;
        this.userId = userId;
        this.accessKeyId = accessKeyId;
        this.nameSpace = nameSpace;
        this.secretAccessKey = secretAccessKey;
        // The header factory is what lets a request whose token or signature expired in flight be
        // built again and sent once more - see EuclidHttpClient#headerFactory.
        this.httpClient = new EuclidHttpClient(caCertPath).headerFactory(this::requestHeaders);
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
     * Creates a topic with the specified name and the default maximum message length (1MB).
     *
     * @param name the name of the topic to create
     * @return a {@code CreateTopicResponse} containing details of the created topic
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public CreateTopicResponse createTopic(String name) throws IOException, InterruptedException {
        return createTopic(name, 1024 * 1024);
    }

    /**
     * Creates a new topic with the specified name and maximum message length.
     *
     * @param name             the name of the topic to create
     * @param maxMessageLength the maximum allowed size, in bytes, of a single message
     * @return a {@code CreateTopicResponse} containing details of the created topic
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public CreateTopicResponse createTopic(String name, long maxMessageLength) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                CreateTopicRequest.builder().name(name).maxMessageLength(maxMessageLength).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "create-topic",
                requestHeaders("create-topic", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "create-topic", response.statusCode(), response.body());
        }

        return extractCreateTopicResponse(response.body());
    }

    /**
     * Retrieves a list of all available topics using default filtering, pagination, and sorting.
     *
     * @return the topics
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public ListTopicsResponse listTopics() throws IOException, InterruptedException {
        return listTopics("", 10, 0, "name");
    }

    /**
     * Retrieves a paginated and optionally filtered list of topics.
     *
     * @param prefix     topic name prefix
     * @param pageSize   page size
     * @param pageIndex  page index (zero-based)
     * @param sortColumn sorting column
     * @return the matching topics
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public ListTopicsResponse listTopics(String prefix, long pageSize, long pageIndex, String sortColumn)
            throws IOException, InterruptedException {
        return listTopics(prefix, pageSize, pageIndex, sortColumn, "asc");
    }

    /**
     * Lists topics, optionally filtered by name prefix and paginated, in a chosen sort direction.
     *
     * @param prefix only topics whose name starts with this prefix are returned
     * @param pageSize the maximum number of topics to return in a single page
     * @param pageIndex the zero-based index of the page to return
     * @param sortColumn the column results are sorted by
     * @param sortDirection the direction to sort in, {@code "asc"} or {@code "desc"}
     * @return the matching topics
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public ListTopicsResponse listTopics(String prefix, long pageSize, long pageIndex, String sortColumn,
                                  String sortDirection) throws IOException, InterruptedException {
        return listTopics(prefix, "", pageSize, pageIndex, sortColumn, sortDirection);
    }

    /**
     * Lists topics whose name matches {@code prefix} the way {@code matchType} says, paginated and
     * in a chosen sort direction.
     * <p>
     * The text is passed as it is and compared by the server, so {@code "prefix"},
     * {@code "endsWith"} and {@code "contains"} take it literally - a dot in a topic name is a dot,
     * with nothing to escape - and only {@code "regex"} reads it as a pattern. An invalid regular
     * expression, or a match type the server does not know, is refused with HTTP 400 rather than
     * matching nothing, so a mistake cannot pass for an account without topics. {@code total} counts
     * every match, not just this page, under the same filter.
     *
     * @param prefix        the text topic names are matched against; empty matches every topic
     * @param matchType     {@code "prefix"}, {@code "endsWith"}, {@code "contains"} or
     *                      {@code "regex"}; empty means {@code "prefix"}
     * @param pageSize      the maximum number of topics to return in a single page
     * @param pageIndex     the zero-based index of the page to return
     * @param sortColumn    the column results are sorted by
     * @param sortDirection the direction to sort in, {@code "asc"} or {@code "desc"}
     * @return the matching topics
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public ListTopicsResponse listTopics(String prefix, String matchType, long pageSize, long pageIndex,
                                         String sortColumn, String sortDirection)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                ListTopicsRequest.builder().prefix(prefix).matchType(matchType).pageSize(pageSize)
                        .pageIndex(pageIndex).sortColumn(sortColumn).sortDirection(sortDirection).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "list-topics",
                requestHeaders("list-topics", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "list-topics", response.statusCode(), response.body());
        }

        return extractListTopicsResponse(response.body());
    }

    /**
     * Counts every topic of this client's account and namespace.
     *
     * @return the count, with no filter echoed back
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public GetTopicCountResponse getTopicCount() throws IOException, InterruptedException {
        return getTopicCount(null, null);
    }

    /**
     * Counts the topics of this client's account and namespace whose name starts with a prefix.
     *
     * @param prefix the text topic names have to start with; {@code null} or empty counts every topic
     * @return the count, with the prefix echoed back
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public GetTopicCountResponse getTopicCount(String prefix) throws IOException, InterruptedException {
        return getTopicCount(prefix, null);
    }

    /**
     * Counts the topics of this client's account and namespace, optionally only those whose name
     * starts with a prefix or matches a regular expression.
     * <p>
     * Mirrors euclid-cli's {@code ens get-topic-count}: there is no server action of its own, the
     * count is the {@code total} a one-topic page of {@code list-topics} answers with, which the
     * server counts over every match under the same filter, independent of the page.
     * <p>
     * With {@code matchType} {@code "regex"}, the expression matches anywhere in the name unless it
     * is anchored with {@code ^} or {@code $}; an invalid one is refused with HTTP 400.
     *
     * @param prefix    the prefix or regular expression; {@code null} or empty counts every topic
     * @param matchType {@code "prefix"} or {@code "regex"}; {@code null} or empty means {@code "prefix"}
     * @return the count, with the filter echoed back as {@code prefix} and {@code matchType}
     * @throws IOException if an I/O error occurs during the operation, or the server's answer carries
     * no total
     * @throws InterruptedException if the operation is interrupted
     */
    public GetTopicCountResponse getTopicCount(String prefix, String matchType)
            throws IOException, InterruptedException {
        String effectivePrefix = prefix == null ? "" : prefix;
        String effectiveMatchType = matchType == null ? "" : matchType;
        // One topic per page rather than none, since a page size of zero means "no paging" and
        // would send every topic back.
        String body = OBJECT_MAPPER.writeValueAsString(
                ListTopicsRequest.builder().prefix(effectivePrefix).matchType(effectiveMatchType).pageSize(1)
                        .pageIndex(0).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "list-topics",
                requestHeaders("list-topics", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "get-topic-count", response.statusCode(), response.body());
        }

        JsonNode root = OBJECT_MAPPER.readTree(response.body());
        JsonNode total = root == null ? null : root.get("total");
        if (total == null || !total.isNumber()) {
            throw new IOException("get-topic-count: the server's answer carries no total: " + response.body());
        }
        GetTopicCountResponse.Builder result = GetTopicCountResponse.builder().count(total.asLong());
        if (!effectivePrefix.isEmpty()) {
            result.prefix(effectivePrefix).matchType(effectiveMatchType.isEmpty() ? "prefix" : effectiveMatchType);
        }
        return result.build();
    }

    /**
     * Retrieves one topic, by name or by ERN.
     * <p>
     * The topic comes back exactly as a listing describes each of its own - ERN, owner, retention,
     * tags, how much it holds and what has been published through it - so this is the single-topic
     * form of {@code listTopics} rather than a different view of one.
     * <p>
     * A value starting with {@code "ern:"} is taken as an ERN and names one topic in the
     * installation; anything else is a name and is resolved in this client's own account and
     * namespace, the way {@link #getTopicErn} resolves one.
     *
     * @param nameOrErn the topic's name, or its ERN
     * @return the topic
     * @throws IOException If an I/O error occurs during the HTTP request.
     * @throws InterruptedException If the operation is interrupted while waiting for a response.
     */
    public GetTopicResponse getTopic(String nameOrErn) throws IOException, InterruptedException {
        GetTopicRequest.Builder request = GetTopicRequest.builder();
        if (nameOrErn != null && nameOrErn.startsWith("ern:")) {
            request.ern(nameOrErn);
        } else {
            request.name(nameOrErn);
        }

        String body = OBJECT_MAPPER.writeValueAsString(request.build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, TARGET, "get-topic",
                requestHeaders("get-topic", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException(TARGET, "get-topic", response.statusCode(), response.body());
        }

        return GetTopicResponse.builder().topic(toTopic(OBJECT_MAPPER.readTree(response.body()).path("topic"))).build();
    }

    /**
     * Retrieves one published message by its id.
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
     * Resolves a topic's ERN by name.
     * <p>
     * The name is resolved in this client's own account and namespace - the same pair
     * {@link #createTopic} built the ERN from. A bare name means "my topic of that name" and cannot
     * reach into another account's or another namespace's topic of the same name, so two namespaces
     * may each have an {@code "orders"} and each will get its own back. A name that exists only in
     * some other namespace is HTTP 404 here.
     *
     * @param name the topic name
     * @return a {@code GetTopicErnResponse} containing the topic's ERN
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public GetTopicErnResponse getTopicErn(String name) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(GetTopicErnRequest.builder().name(name).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "get-topic-ern",
                requestHeaders("get-topic-ern", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "get-topic-ern", response.statusCode(), response.body());
        }

        return extractGetTopicErnResponse(response.body());
    }

    /**
     * Whether a topic exists.
     *
     * <p>Three answers, not two. {@code true} and {@code false} are the ones a caller expects;
     * the third is a {@link EuclidServiceException}, and it is the one that matters. An expired
     * session, an unreachable gateway or a refused permission is not the same as "not there", and a
     * method that returned {@code false} for them would have callers deleting and recreating
     * things over an outage. Only HTTP 404 - the answer that actually says it is absent - becomes
     * {@code false}; everything else is thrown.
     *
     * @param name name of the topic to look for, resolved in this client's own account and namespace
     * @return {@code true} if it exists, {@code false} if the server said 404
     * @throws EuclidServiceException if the question could not be answered
     * @throws IOException if an I/O error occurs during the request
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    public boolean existsTopic(String name) throws IOException, InterruptedException {
        try {
            getTopicErn(name);
            return true;
        } catch (EuclidServiceException e) {
            if (e.statusCode() == 404) {
                return false;
            }
            throw e;
        }
    }

    /**
     * Retrieves metadata for the specified topic.
     *
     * @param ern the ERN of the topic
     * @return a {@code GetTopicMetadataResponse} containing the topic's metadata
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public GetTopicMetadataResponse getTopicMetadata(String ern) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(GetTopicMetadataRequest.builder().ern(ern).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "get-topic-metadata",
                requestHeaders("get-topic-metadata", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "get-topic-metadata", response.statusCode(), response.body());
        }

        return extractGetTopicMetadataResponse(response.body());
    }

    /**
     * Deletes a topic identified by its ERN.
     *
     * @param ern the ERN of the topic to delete
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public void deleteTopic(String ern) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(DeleteTopicRequest.builder().ern(ern).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "delete-topic",
                requestHeaders("delete-topic", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "delete-topic", response.statusCode(), response.body());
        }
    }

    /**
     * Deletes all messages from a topic identified by its ERN, answering once they are gone.
     *
     * @param ern the ERN of the topic to purge
     * @return the topic's ERN, with {@code async} false
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public PurgeTopicResponse purgeTopic(String ern) throws IOException, InterruptedException {
        return purgeTopic(ern, false);
    }

    /**
     * Deletes all messages from a topic, optionally leaving the server to it.
     * <p>
     * Asked to run in the background, the server answers HTTP 202 as soon as it has taken the purge
     * on, and the response's {@code messages} is how many the topic held at that moment rather than
     * how many have gone. That is what a large topic wants: one holding a retention period's worth
     * of messages can take longer to empty than the gateway waits, and a purge done inline then
     * reaches the caller as a timeout while it carries on regardless. Nothing tracks the background
     * work - there is nothing to resume, since a purge interrupted halfway has removed part of the
     * topic and calling this again removes the rest.
     *
     * @param ern   the ERN of the topic to purge
     * @param async whether the server answers before it has finished removing the messages
     * @return the topic's ERN, whether the purge is still running, and what it took on if so
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public PurgeTopicResponse purgeTopic(String ern, boolean async) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(PurgeTopicRequest.builder().ern(ern).async(async).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "purge-topic",
                requestHeaders("purge-topic", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "purge-topic", response.statusCode(), response.body());
        }

        return extractPurgeTopicResponse(response.body(), ern);
    }

    /**
     * Deletes all messages from every topic in this instance's region/account, across every namespace.
     *
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public void purgeAllTopics() throws IOException, InterruptedException {
        purgeAllTopics(region, accountId, "");
    }

    /**
     * Deletes all messages from every topic in the given region/account, across every namespace.
     *
     * @param region    the region of the topics to purge
     * @param accountId the account ID of the topics to purge
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public void purgeAllTopics(String region, String accountId) throws IOException, InterruptedException {
        purgeAllTopics(region, accountId, "");
    }

    /**
     * Deletes all messages from every topic in the given region/account, optionally restricted to
     * a single namespace.
     *
     * @param region    the region of the topics to purge
     * @param accountId the account ID of the topics to purge
     * @param nameSpace the namespace to restrict the purge to, or empty to purge every namespace
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public void purgeAllTopics(String region, String accountId, String nameSpace) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                PurgeAllTopicsRequest.builder().region(region).accountId(accountId).nameSpace(nameSpace).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "purge-all-topics",
                requestHeaders("purge-all-topics", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "purge-all-topics", response.statusCode(), response.body());
        }
    }

    /**
     * Publishes a message with the specified body and no attributes to a topic.
     *
     * @param ern  the ERN of the topic to publish to
     * @param body the message body
     * @return a {@code PublishMessageResponse} containing the published message's details
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public PublishMessageResponse publishMessage(String ern, String body) throws IOException, InterruptedException {
        return publishMessage(ern, body, new HashMap<>());
    }

    /**
     * Publishes a message with the specified body and attributes to a topic.
     *
     * @param ern        the ERN of the topic to publish to
     * @param body       the message body
     * @param attributes typed message attributes
     * @return a {@code PublishMessageResponse} containing the published message's details
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public PublishMessageResponse publishMessage(String ern, String body, Map<String, Variant> attributes)
            throws IOException, InterruptedException {
        return publishMessage(ern, body, attributes, "MEDIUM");
    }

    /**
     * Publishes a message with the specified body, attributes and priority to a topic.
     *
     * <p>The priority belongs to the queue messages this publish fans out to, not to the topic
     * message: a topic is not consumed from, so a priority means nothing on it. It is carried so
     * that the messages the topic's SQS-type subscriptions turn this one into are worth what the
     * message that caused them was worth - a delivery that crosses a topic would otherwise arrive
     * on the other side at MEDIUM, whatever it was sent as.
     *
     * <p>A body larger than the topic accepts is refused with HTTP 400. What is measured is the
     * body alone - attributes travel alongside it and are not counted - which is the same figure
     * {@code getTopicMetadata} reports a topic's size in. See
     * {@link #setTopicMaxMessageLength(String, long)}.
     *
     * @param ern        the ERN of the topic to publish to
     * @param body       the message body
     * @param attributes typed message attributes
     * @param priority   the priority of the fanned-out queue messages, "LOW", "MEDIUM" or "HIGH";
     *                   anything else is read by the server as the default of "MEDIUM"
     * @return a {@code PublishMessageResponse} containing the published message's details
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public PublishMessageResponse publishMessage(String ern, String body, Map<String, Variant> attributes, String priority)
            throws IOException, InterruptedException {
        String requestBody = OBJECT_MAPPER.writeValueAsString(
                PublishMessageRequest.builder().ern(ern).body(body).attributes(attributes).priority(priority).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", requestBody, "ens", "publish-message",
                requestHeaders("publish-message", requestBody));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "publish-message", response.statusCode(), response.body());
        }

        return extractPublishMessageResponse(response.body());
    }

    /**
     * Lists a topic's messages without receiving them, using default pagination and sorting.
     *
     * @param topicErn the ERN of the topic whose messages are listed
     * @return a {@code ListMessagesResponse} containing the listed messages and total count
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public ListMessagesResponse listMessages(String topicErn) throws IOException, InterruptedException {
        return listMessages(topicErn, 10, 0, "created");
    }

    /**
     * Lists a topic's messages without receiving them, paginated.
     *
     * @param topicErn   the ERN of the topic whose messages are listed
     * @param pageSize   page size
     * @param pageIndex  page index (zero-based)
     * @param sortColumn sorting column
     * @return a {@code ListMessagesResponse} containing the listed messages and total count
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public ListMessagesResponse listMessages(String topicErn, long pageSize, long pageIndex, String sortColumn)
            throws IOException, InterruptedException {
        return listMessages(topicErn, pageSize, pageIndex, sortColumn, "asc");
    }

    /**
     * Lists a topic's messages without receiving them, paginated, in a chosen sort direction.
     *
     * @param topicErn the ERN of the topic whose messages are listed
     * @param pageSize the maximum number of messages to return in a single page
     * @param pageIndex the zero-based index of the page to return
     * @param sortColumn the column results are sorted by
     * @param sortDirection the direction to sort in, {@code "asc"} or {@code "desc"}
     * @return a {@code ListMessagesResponse} containing the messages and their total
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public ListMessagesResponse listMessages(String topicErn, long pageSize, long pageIndex, String sortColumn,
                                             String sortDirection) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                ListMessagesRequest.builder().topicErn(topicErn).pageSize(pageSize).pageIndex(pageIndex)
                        .sortColumn(sortColumn).sortDirection(sortDirection).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "list-messages",
                requestHeaders("list-messages", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "list-messages", response.statusCode(), response.body());
        }

        return extractListMessagesResponse(response.body());
    }

    /**
     * Retrieves the message counters for the specified topic.
     *
     * @param ern the ERN of the topic
     * @return a {@code GetMessageCountResponse} containing the topic's message counters
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public GetMessageCountResponse getMessageCount(String ern) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(GetMessageCountRequest.builder().ern(ern).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "get-message-count",
                requestHeaders("get-message-count", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "get-message-count", response.statusCode(), response.body());
        }

        return extractGetMessageCountResponse(response.body());
    }

    /**
     * Retrieves a single message attribute by key.
     *
     * @param messageId the unique identifier of the message
     * @param key       the key of the attribute to retrieve
     * @return a {@code GetMessageAttributeResponse} containing the requested attribute
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public GetMessageAttributeResponse getMessageAttribute(String messageId, String key)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                GetMessageAttributeRequest.builder().messageId(messageId).key(key).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "get-message-attribute",
                requestHeaders("get-message-attribute", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "get-message-attribute", response.statusCode(), response.body());
        }

        return extractGetMessageAttributeResponse(response.body());
    }

    /**
     * Replaces the body of a message already published to a topic.
     *
     * <p>The whole body, not part of it - a message body is opaque to euclid, so there is nothing that
     * could merge two of them. The message keeps its ID and its attributes; the body, its size and its
     * content type are what change.
     *
     * <p>What this reaches is the copy ENS still holds - what {@link #listMessages} and
     * {@link #getMessage} answer with, and what a resend would send. A topic fans a message out to its
     * subscribers when it is published, so the copies that already left are past changing: this
     * corrects the record rather than the delivery, which is the opposite of what one would assume.
     *
     * <p>The topic's maximum message length applies exactly as it does to {@link #publishMessage}.
     *
     * @param messageId the unique identifier of the message to rewrite
     * @param body      the new body, which may be empty
     * @return an {@code UpdateMessageBodyResponse} carrying the new size and the one it replaced
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public UpdateMessageBodyResponse updateMessageBody(String messageId, String body)
            throws IOException, InterruptedException {
        String requestBody = OBJECT_MAPPER.writeValueAsString(
                UpdateMessageBodyRequest.builder().messageId(messageId).body(body).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", requestBody, "ens", "update-message-body",
                requestHeaders("update-message-body", requestBody));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "update-message-body", response.statusCode(), response.body());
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
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public GetMessageAttributeResponse setMessageAttribute(String messageId, String key, Variant value)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                SetMessageAttributeRequest.builder().messageId(messageId).key(key).value(value).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "set-message-attribute",
                requestHeaders("set-message-attribute", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "set-message-attribute", response.statusCode(), response.body());
        }

        return extractGetMessageAttributeResponse(response.body());
    }

    /**
     * Adds a tag to a topic.
     *
     * @param ern   the ERN of the topic to tag
     * @param key   the tag key
     * @param value the tag value
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public void addTopicTag(String ern, String key, String value) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(AddTopicTagRequest.builder().ern(ern).key(key).value(value).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "add-topic-tag",
                requestHeaders("add-topic-tag", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "add-topic-tag", response.statusCode(), response.body());
        }
    }

    /**
     * Sets the value of an existing topic tag. The tag must already exist.
     *
     * @param ern   the ERN of the topic to tag
     * @param key   the tag key
     * @param value the tag's new value
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public void setTopicTag(String ern, String key, String value) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(SetTopicTagRequest.builder().ern(ern).key(key).value(value).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "set-topic-tag",
                requestHeaders("set-topic-tag", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "set-topic-tag", response.statusCode(), response.body());
        }
    }

    /**
     * Deletes a tag from a topic.
     *
     * @param ern the ERN of the topic to untag
     * @param key the tag key to delete
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public void deleteTopicTag(String ern, String key) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(DeleteTopicTagRequest.builder().ern(ern).key(key).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "delete-topic-tag",
                requestHeaders("delete-topic-tag", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "delete-topic-tag", response.statusCode(), response.body());
        }
    }

    /**
     * Stops a topic delivering, so what is published to it is held instead of handed to its
     * subscribers.
     * <p>
     * A stopped topic still accepts and stores what is published to it - it simply does not fan it
     * out. That is the point: a subscriber being redeployed, or a downstream system taken down for
     * the evening, is a reason to hold delivery rather than to lose what arrives meanwhile. The
     * held messages are delivered, oldest first, when the topic is started again with
     * {@link #startTopic(String)}.
     *
     * @param ern the ERN of the topic to stop
     * @return the topic's status afterwards
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public TopicStatusResponse stopTopic(String ern) throws IOException, InterruptedException {
        return setTopicStatus("stop-topic", ern);
    }

    /**
     * Starts a topic that was stopped, handing over what it held meanwhile before this answers.
     * <p>
     * The backlog is delivered a page at a time and each message marked as it goes, so a topic that
     * collected a fortnight of traffic does not have to fit in memory - and a start interrupted
     * halfway through has delivered a prefix of the backlog rather than none of it, so running it
     * again picks up where it stopped. {@link TopicStatusResponse#released()} says how many went
     * out.
     * <p>
     * Held messages are marked delivered whatever the fan-out found, so a topic whose subscriptions
     * have since been removed does not walk past the same backlog on every later start.
     *
     * @param ern the ERN of the topic to start
     * @return the topic's status afterwards and how many held messages were delivered
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public TopicStatusResponse startTopic(String ern) throws IOException, InterruptedException {
        return setTopicStatus("start-topic", ern);
    }

    /**
     * Hands what a topic still holds to its subscribers again, for the whole topic.
     *
     * @param ern the ERN of the topic
     * @return how many were resent, and how many were passed over as held
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public ResendMessagesResponse resendMessages(String ern) throws IOException, InterruptedException {
        return resendMessages(ern, "");
    }

    /**
     * Hands what a topic still holds to its subscribers again, oldest first, each message with the
     * payload, attributes and priority it was published with.
     * <p>
     * A topic is not consumed the way a queue is: publishing fans a message out there and then, and
     * what stays behind is the record of what was published - kept for the topic's retention period,
     * and once a subscriber has consumed the queue message it received, that record is the only copy
     * left. This is the way back to it for a subscriber that was down, one subscribed after the
     * fact, or one that acknowledged a message and then failed to process it.
     * <p>
     * <strong>It goes to every subscriber</strong>, not only the one that missed something. A
     * consumer that is idempotent does not care; one that is not will double-process. On a busy
     * topic, name a single {@code messageId} rather than replaying a fortnight of traffic to
     * everybody.
     * <p>
     * Messages held because the topic was stopped are not resent - they have never been delivered at
     * all, and {@link #startTopic(String)} is what releases them and marks them delivered. Handing
     * one over from here would deliver it without the mark, so the next start would deliver it
     * twice. They are counted instead, in {@link ResendMessagesResponse#held()}. A stopped topic is
     * refused outright for the same reason.
     *
     * @param ern       the ERN of the topic
     * @param messageId resend only this message, as {@code listMessages} reports its id; empty
     *                  resends everything the topic holds. A message belonging to another topic is
     *                  refused rather than fanned out to subscriptions it was never published to
     * @return how many were resent, and how many were passed over as held
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public ResendMessagesResponse resendMessages(String ern, String messageId) throws IOException, InterruptedException {
        return resendMessages(ern, messageId, false);
    }

    /**
     * Hands what a topic still holds to its subscribers again, optionally leaving the server to it.
     * <p>
     * Asked to run in the background, the server answers HTTP 202 as soon as it has counted what it
     * is about to hand over rather than when it has finished, and
     * {@link ResendMessagesResponse#messages()} is that count while {@code resent} and {@code held}
     * are both zero. Which is what a topic with a long retention wants: resending a fortnight of
     * traffic outlasts the request, and inline the caller waits for all of it, gets a timeout
     * anyway, and the resending carries on invisibly behind the abandoned request.
     * <p>
     * Nothing is resumed if the server is stopped partway, and nothing needs to be: a resend removes
     * nothing, so a run cut short has simply handed over fewer messages, and asking again hands over
     * all of them - the ones already sent for a second time. That is the same replay this call
     * always is, and why its subscribers have to be idempotent whether it finishes or not.
     * <p>
     * {@code async} cannot be combined with a {@code messageId}: one delivery is not worth a status
     * the caller then has to chase, and the server refuses the pair rather than quietly ignoring
     * one of them.
     *
     * @param ern       the ERN of the topic
     * @param messageId resend only this message; must be empty when {@code async} is true
     * @param async     whether the server answers before it has finished resending
     * @return how many were resent and held, or how many were taken on when {@code async} is true
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public ResendMessagesResponse resendMessages(String ern, String messageId, boolean async)
            throws IOException, InterruptedException {
        // Shaped the way euclid-cli sends it: messageId only when one is named and async only when
        // asked for, so an unset value never reaches the server as a value - and a null messageId
        // means "the whole topic" here rather than a NullPointerException.
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("ern", ern);
        if (messageId != null && !messageId.isEmpty()) {
            request.put("messageId", messageId);
        }
        if (async) {
            request.put("async", true);
        }
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "resend-messages",
                requestHeaders("resend-messages", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "resend-messages", response.statusCode(), response.body());
        }

        return OBJECT_MAPPER.readValue(response.body(), ResendMessagesResponse.class);
    }

    /**
     * Sends one of the two actions that differ only in whether the topic delivers afterwards.
     *
     * @param action {@code "stop-topic"} or {@code "start-topic"}
     * @param ern    the ERN of the topic
     * @return the topic's status afterwards
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    private TopicStatusResponse setTopicStatus(String action, String ern) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(TopicStatusRequest.builder().ern(ern).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", action,
                requestHeaders(action, body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", action, response.statusCode(), response.body());
        }

        return extractTopicStatusResponse(response.body());
    }

    /**
     * Sets how long a topic keeps what is published to it.
     * <p>
     * This takes effect for messages published afterwards. The ones already stored keep the expiry
     * they were given, because that is what the database's TTL index acts on, and rewriting every
     * message of a busy topic to shorten its history is not something one call should quietly do.
     * <p>
     * Passing zero puts the topic back on the installation default and keeps it there as that
     * changes, rather than freezing a copy of whatever it is today. Passing
     * {@link #RETENTION_FOREVER} keeps every message published to the topic. A period below that is
     * refused with HTTP 400.
     *
     * @param ern             the ERN of the topic
     * @param retentionPeriod how long a published message is kept, in seconds; zero follows the
     *                        installation default, {@link #RETENTION_FOREVER} keeps everything
     * @return the retention period the topic now has
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public SetTopicRetentionResponse setTopicRetention(String ern, long retentionPeriod)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                SetTopicRetentionRequest.builder().ern(ern).retentionPeriod(retentionPeriod).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "set-topic-retention",
                requestHeaders("set-topic-retention", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "set-topic-retention", response.statusCode(), response.body());
        }

        return extractSetTopicRetentionResponse(response.body());
    }

    /**
     * Changes the largest message this topic accepts.
     * <p>
     * Applies to what is published after it: a message already in the topic is not re-checked and
     * is not removed by lowering this, because it was accepted under the rule that was in force
     * when it arrived.
     * <p>
     * Stricter than the queue equivalent - zero is refused here rather than read as "follow the
     * default", because a topic that accepts nothing is a mistake rather than a configuration.
     * {@link #stopTopic(String)} is what says "take nothing for now", reversibly and without losing
     * what arrives meanwhile.
     *
     * @param ern              the ERN of the topic
     * @param maxMessageLength the limit in bytes, which has to be positive; zero or negative is
     *                         refused with HTTP 400
     * @return the limit the topic now has
     * @throws IOException          if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public SetTopicMaxMessageLengthResponse setTopicMaxMessageLength(String ern, long maxMessageLength)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                SetTopicMaxMessageLengthRequest.builder().ern(ern).maxMessageLength(maxMessageLength).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "set-topic-max-message-length",
                requestHeaders("set-topic-max-message-length", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "set-topic-max-message-length", response.statusCode(), response.body());
        }

        return extractSetTopicMaxMessageLengthResponse(response.body());
    }

    /**
     * Sets whether a topic deletes each message as soon as it has been handed to every
     * subscription, instead of keeping it for its retention period.
     * <p>
     * Off for every topic until it is turned on here, which is how topics have always behaved. A
     * topic that only fans out - whose subscribers are queues that keep their own copy - holds
     * every message twice while it is off, and this is what gives that space back.
     * <p>
     * "Handed to" means the fan-out: one event per subscription, written to the event bus, which
     * keeps it until EQS has made it a queue message. A message held while the topic is stopped is
     * deleted when {@link #startTopic(String)} delivers it. A message on a topic with no
     * subscription is kept either way, because it has been handed to nobody.
     * <p>
     * What a topic deletes is gone for {@link #resendMessages(String)} too - that is the price of
     * the space it saves. The setting applies to what is published from here on; messages the
     * topic already holds stay until their retention runs out, since turning this on is not a
     * purge ({@link #purgeTopic(String)} is).
     *
     * @param ern                 the ERN of the topic
     * @param deleteAfterDelivery true to delete each message once every subscription has it, false
     *                            to keep it for the retention period
     * @return the setting the topic now has
     * @throws EuclidServiceException with HTTP 401 if the request is not authenticated, 400 if the
     *                                body cannot be parsed, or 404 if no topic has that ERN
     * @throws IOException            if an I/O error occurs during the operation
     * @throws InterruptedException   if the operation is interrupted
     */
    public SetTopicDeleteAfterDeliveryResponse setTopicDeleteAfterDelivery(String ern, boolean deleteAfterDelivery)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(SetTopicDeleteAfterDeliveryRequest.builder().ern(ern)
                .deleteAfterDelivery(deleteAfterDelivery).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "set-topic-delete-after-delivery",
                requestHeaders("set-topic-delete-after-delivery", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "set-topic-delete-after-delivery", response.statusCode(),
                    response.body());
        }

        return extractSetTopicDeleteAfterDeliveryResponse(response.body());
    }

    /**
     * Subscribes an EQS queue to a topic using the default "SQS" delivery protocol.
     *
     * @param sourceErn the ERN of the topic messages are published to
     * @param targetErn the ERN of the EQS queue to deliver to
     * @return a {@code SubscribeResponse} describing the newly created subscription
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public SubscribeResponse subscribe(String sourceErn, String targetErn) throws IOException, InterruptedException {
        return subscribe(sourceErn, "SQS", targetErn);
    }

    /**
     * Subscribes a target to a topic, so messages published to the topic are also delivered to the
     * target. Subscribing again without a filter keeps the filter the subscription has.
     *
     * @param sourceErn the ERN of the topic messages are published to
     * @param type      the delivery protocol: "SQS", "ESM" or "EMAIL", any case
     * @param targetErn the delivery target: an EQS queue ERN for "SQS", an ESM bucket ERN for "ESM",
     *                  an email address for "EMAIL"
     * @return a {@code SubscribeResponse} describing the subscription
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     * @see #subscribe(String, String, String, Map)
     */
    public SubscribeResponse subscribe(String sourceErn, String type, String targetErn) throws IOException, InterruptedException {
        return subscribe(sourceErn, type, targetErn, null);
    }

    /**
     * Subscribes a target to a topic, delivering only the messages whose attributes match a filter.
     * <p>
     * With type "SQS" the target is an EQS queue. With type "ESM" it is an ESM bucket: every message
     * is stored in it as an object named {@code <topic>/<yyyy>/<mm>/<dd>/<messageId>.json}, {@code .xml}
     * or {@code .txt}, with the message's attributes; this needs {@code esm:put-object} on the bucket.
     * With type "EMAIL" it is an email address, and every message is sent to it as a plain-text email
     * whose subject is the message's {@code subject} attribute, or the topic's name. EMAIL is refused
     * unless the installation has email enabled, and for domains it does not allow - see
     * {@link #listEmails(String, String, long)} for emails that are waiting or could not be sent.
     * <p>
     * The filter maps message attribute names to regular expressions; see
     * {@link #setSubscriptionFilter(String, Map)}. Subscribing again with a {@code null} or empty
     * filter keeps the filter there is; a non-empty one replaces it. The subscription's status is
     * left as it was.
     *
     * @param sourceErn the ERN of the topic messages are published to
     * @param type      the delivery protocol: "SQS", "ESM" or "EMAIL", any case
     * @param targetErn the delivery target: an EQS queue ERN for "SQS", an ESM bucket ERN for "ESM",
     *                  an email address for "EMAIL"
     * @param filter    attribute name to regular expression; {@code null} or empty for no filter
     * @return a {@code SubscribeResponse} describing the subscription, with its status and filter
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public SubscribeResponse subscribe(String sourceErn, String type, String targetErn, Map<String, String> filter)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                SubscribeRequest.builder().sourceErn(sourceErn)
                        .type(type == null ? null : type.toUpperCase(Locale.ROOT)).targetErn(targetErn)
                        .filter(filter).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "subscribe",
                requestHeaders("subscribe", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "subscribe", response.statusCode(), response.body());
        }

        return extractSubscribeResponse(response.body());
    }

    /**
     * Deletes a subscription, identified by the ERN returned by {@link #subscribe(String, String)}.
     * Deleting an ERN with no matching subscription is not an error.
     *
     * @param ern the ERN of the subscription to delete
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public void unsubscribe(String ern) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(UnsubscribeRequest.builder().ern(ern).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "unsubscribe",
                requestHeaders("unsubscribe", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "unsubscribe", response.statusCode(), response.body());
        }
    }

    /**
     * Lists the subscriptions of a topic.
     *
     * @param topicErn the ERN of the topic
     * @return a {@code ListSubscriptionsResponse} containing the topic's subscriptions and total count
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public ListSubscriptionsResponse listSubscriptions(String topicErn) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(ListSubscriptionsRequest.builder().topicErn(topicErn).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "list-subscriptions",
                requestHeaders("list-subscriptions", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "list-subscriptions", response.statusCode(), response.body());
        }

        return extractListSubscriptionsResponse(response.body());
    }

    /**
     * Switches one subscription's delivery off, and on again, without deleting it. The topic and its
     * other subscriptions carry on as before.
     * <p>
     * Messages published while a subscription is INACTIVE are not held for it and are not delivered
     * when it becomes ACTIVE again; {@link #resendMessages(String)} replays them, to every active
     * subscription of the topic. To hold messages instead, for all subscribers, use
     * {@link #stopTopic(String)}. Subscribing again does not change the status.
     *
     * @param ern    the subscription's ERN, as {@link #listSubscriptions(String)} shows it
     * @param status "ACTIVE" to deliver, "INACTIVE" to stop delivering; any case
     * @return the subscription as it is now
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     * @throws EuclidServiceException with status 400 for any other status, 404 if there is no such
     * subscription
     */
    public Subscription setSubscriptionStatus(String ern, String status) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                SetSubscriptionStatusRequest.builder().ern(ern).status(status).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "set-subscription-status",
                requestHeaders("set-subscription-status", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "set-subscription-status", response.statusCode(), response.body());
        }

        return toSubscription(OBJECT_MAPPER.readTree(response.body()));
    }

    /**
     * Delivers only the messages whose attributes match to one subscription, replacing the filter
     * there was.
     * <p>
     * The filter maps attribute names to regular expressions, for example
     * {@code {"source": "shop|web", "region": "eu-.*"}}. Every attribute named has to be on the
     * message, and its whole value has to match: {@code "shop"} does not match {@code "workshop"},
     * {@code ".*shop"} does. Matching is case-sensitive unless the pattern starts with {@code (?i)}.
     * A message that does not match is not held for the subscription. Bucket notifications carry no
     * attributes, so they never match a filter.
     *
     * @param ern    the subscription's ERN, as {@link #listSubscriptions(String)} shows it
     * @param filter attribute name to regular expression; {@code null} or empty removes the filter
     * @return the subscription as it is now
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     * @throws EuclidServiceException with status 400 for a pattern that does not compile, 404 if there
     * is no such subscription
     */
    public Subscription setSubscriptionFilter(String ern, Map<String, String> filter)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                SetSubscriptionFilterRequest.builder().ern(ern).filter(filter).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "set-subscription-filter",
                requestHeaders("set-subscription-filter", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "set-subscription-filter", response.statusCode(), response.body());
        }

        return toSubscription(OBJECT_MAPPER.readTree(response.body()));
    }

    /**
     * Lists every email a topic's EMAIL subscriptions have not sent yet, or gave up on, up to 100.
     *
     * @param topicErn the ERN of the topic
     * @return the emails, newest first
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     * @see #listEmails(String, String, long)
     */
    public ListEmailsResponse listEmails(String topicErn) throws IOException, InterruptedException {
        return listEmails(topicErn, null, 100);
    }

    /**
     * Lists the emails a topic's EMAIL subscriptions still have to send, or gave up on.
     * <p>
     * A sent email is deleted, so an empty list means everything went out. PENDING emails wait for
     * their next attempt ({@code nextAttemptAt}), after the mail server refused them for now or could
     * not be reached; SENDING ones are being sent; FAILED ones were refused for good or ran out of
     * attempts, and are kept until {@code expireAt} with the reason in {@code lastError}. The bodies
     * are left out - they are the topic's messages, which {@link #listMessages(String)} shows.
     *
     * @param topicErn the ERN of the topic
     * @param status   "PENDING", "SENDING" or "FAILED"; {@code null} or empty for all of them
     * @param limit    the most emails to list, newest first; the server clamps it to 1..1000
     * @return the emails, newest first
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     * @throws EuclidServiceException with status 400 for any other status, 404 if there is no such topic
     */
    public ListEmailsResponse listEmails(String topicErn, String status, long limit)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                ListEmailsRequest.builder().topicErn(topicErn).status(status).limit(limit).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "ens", "list-emails",
                requestHeaders("list-emails", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("ens", "list-emails", response.statusCode(), response.body());
        }

        return extractListEmailsResponse(response.body());
    }

    private static CreateTopicResponse extractCreateTopicResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return CreateTopicResponse.builder().name(textOrNull(root, "name")).ern(textOrNull(root, "ern")).build();
    }

    private static GetTopicErnResponse extractGetTopicErnResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return GetTopicErnResponse.builder().name(textOrNull(root, "name")).ern(textOrNull(root, "ern")).build();
    }

    private static GetTopicMetadataResponse extractGetTopicMetadataResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return GetTopicMetadataResponse.builder().region(textOrNull(root, "region")).accountId(textOrNull(root, "accountId"))
                .owner(textOrNull(root, "owner")).nameSpace(textOrNull(root, "nameSpace")).name(textOrNull(root, "name"))
                .ern(textOrNull(root, "ern")).size(root.path("size").asLong(0)).messages(root.path("messages").asLong(0))
                .status(textOrNull(root, "status")).retentionPeriod(root.path("retentionPeriod").asLong(0))
                .deleteAfterDelivery(root.path("deleteAfterDelivery").asBoolean(false))
                .held(root.path("held").asLong(0)).build();
    }

    private static TopicStatusResponse extractTopicStatusResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return TopicStatusResponse.builder().ern(textOrNull(root, "ern")).status(textOrNull(root, "status"))
                .released(root.path("released").asLong(0)).build();
    }

    private static SetTopicRetentionResponse extractSetTopicRetentionResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return SetTopicRetentionResponse.builder().ern(textOrNull(root, "ern"))
                .retentionPeriod(root.path("retentionPeriod").asLong(0)).build();
    }

    private static SetTopicMaxMessageLengthResponse extractSetTopicMaxMessageLengthResponse(String responseBody)
            throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return SetTopicMaxMessageLengthResponse.builder().ern(textOrNull(root, "ern"))
                .maxMessageLength(root.path("maxMessageLength").asLong(0)).build();
    }

    private static SetTopicDeleteAfterDeliveryResponse extractSetTopicDeleteAfterDeliveryResponse(String responseBody)
            throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return SetTopicDeleteAfterDeliveryResponse.builder().ern(textOrNull(root, "ern"))
                .deleteAfterDelivery(root.path("deleteAfterDelivery").asBoolean(false)).build();
    }

    private static PublishMessageResponse extractPublishMessageResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return PublishMessageResponse.builder().messageId(textOrNull(root, "messageId")).build();
    }

    private static ListMessagesResponse extractListMessagesResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return ListMessagesResponse.builder().messages(toMessageList(root.get("messages")))
                .total(root.path("total").asLong(0)).build();
    }

    private static GetMessageCountResponse extractGetMessageCountResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return GetMessageCountResponse.builder().ern(textOrNull(root, "ern")).available(root.path("available").asLong(0))
                .send(root.path("send").asLong(0)).resend(root.path("resend").asLong(0)).build();
    }

    private static UpdateMessageBodyResponse extractUpdateMessageBodyResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return UpdateMessageBodyResponse.builder().messageId(textOrNull(root, "messageId"))
                .topicErn(textOrNull(root, "topicErn")).size(root.path("size").asLong(0))
                .previousSize(root.path("previousSize").asLong(0))
                .contentType(textOrNull(root, "contentType")).build();
    }

    private static GetMessageAttributeResponse extractGetMessageAttributeResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        JsonNode valueNode = root.get("value");
        Variant value = valueNode == null ? null : new Variant(textOrNull(valueNode, "type"), textOrNull(valueNode, "value"));
        return GetMessageAttributeResponse.builder().messageId(textOrNull(root, "messageId")).key(textOrNull(root, "key"))
                .value(value).build();
    }

    private static SubscribeResponse extractSubscribeResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return SubscribeResponse.builder().ern(textOrNull(root, "ern")).sourceErn(textOrNull(root, "sourceErn"))
                .type(textOrNull(root, "type")).targetErn(textOrNull(root, "targetErn"))
                .status(textOrNull(root, "status")).filter(toStringMap(root.get("filter"))).build();
    }

    private static ListSubscriptionsResponse extractListSubscriptionsResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return ListSubscriptionsResponse.builder().subscriptions(toSubscriptionList(root.get("subscriptions")))
                .total(root.path("total").asLong(0)).build();
    }

    private static List<Subscription> toSubscriptionList(JsonNode subscriptionsNode) {
        List<Subscription> subscriptions = new ArrayList<>();
        if (subscriptionsNode != null && subscriptionsNode.isArray()) {
            for (JsonNode subscriptionNode : subscriptionsNode) {
                subscriptions.add(toSubscription(subscriptionNode));
            }
        }
        return subscriptions;
    }

    /**
     * Builds a {@link Subscription} from the JSON the server describes one with - a listing's entries
     * and the answers of set-subscription-status and set-subscription-filter alike.
     *
     * @param subscriptionNode the subscription's JSON
     * @return the subscription
     */
    private static Subscription toSubscription(JsonNode subscriptionNode) {
        return new Subscription(
                textOrNull(subscriptionNode, "ern"),
                textOrNull(subscriptionNode, "sourceErn"),
                textOrNull(subscriptionNode, "type"),
                textOrNull(subscriptionNode, "targetErn"),
                textOrNull(subscriptionNode, "status"),
                toStringMap(subscriptionNode.get("filter")),
                textOrNull(subscriptionNode, "created"),
                textOrNull(subscriptionNode, "modified"));
    }

    private static ListEmailsResponse extractListEmailsResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        List<Email> emails = new ArrayList<>();
        JsonNode emailsNode = root.get("emails");
        if (emailsNode != null && emailsNode.isArray()) {
            for (JsonNode emailNode : emailsNode) {
                emails.add(new Email(
                        textOrNull(emailNode, "emailId"),
                        textOrNull(emailNode, "messageId"),
                        textOrNull(emailNode, "subscriptionErn"),
                        textOrNull(emailNode, "recipient"),
                        textOrNull(emailNode, "subject"),
                        textOrNull(emailNode, "status"),
                        emailNode.path("attempts").asLong(0),
                        textOrNull(emailNode, "lastError"),
                        textOrNull(emailNode, "created"),
                        textOrNull(emailNode, "nextAttemptAt"),
                        textOrNull(emailNode, "expireAt")));
            }
        }
        return ListEmailsResponse.builder().emails(emails).total(root.path("total").asLong(emails.size())).build();
    }

    /**
     * Builds the headers for one request/action: routing headers plus authentication.
     * <p>
     * Signs with the configured {@link SigningScheme} - SigV4 unless
     * {@link #signingScheme(SigningScheme)} says otherwise - when accessKeyId and secretAccessKey
     * are both set, mirroring how euclid-cli authenticates service calls; falls back to the bearer token otherwise.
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

    // The literal "Host" header java.net.http will put on the wire, derived the same way it
    // derives it (from the URI's authority) so the value we sign here matches what the server
    // actually receives.
    private String hostHeader() {
        URI uri = URI.create(baseUrl);
        int port = uri.getPort();
        return port == -1 ? uri.getHost() : uri.getHost() + ":" + port;
    }

    private static List<Message> toMessageList(JsonNode messagesNode) {
        List<Message> messages = new ArrayList<>();
        if (messagesNode != null && messagesNode.isArray()) {
            for (JsonNode messageNode : messagesNode) {
                messages.add(toMessage(messageNode));
            }
        }
        return messages;
    }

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
     * Reads a purge-topic answer.
     * <p>
     * An older server answered with an empty body, and one that does still means the purge is
     * done - so an empty or non-object body is read as a finished, inline purge of the topic that
     * was asked for rather than as an error.
     *
     * @param responseBody the response body
     * @param ern          the ERN that was purged, used when the body does not name it
     * @return the purge's outcome
     * @throws IOException if the body is not JSON
     */
    private static PurgeTopicResponse extractPurgeTopicResponse(String responseBody, String ern) throws IOException {
        if (responseBody == null || responseBody.isBlank()) {
            return PurgeTopicResponse.builder().ern(ern).build();
        }
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        if (root == null || !root.isObject()) {
            return PurgeTopicResponse.builder().ern(ern).build();
        }
        String answeredErn = textOrNull(root, "ern");
        return PurgeTopicResponse.builder().ern(answeredErn == null ? ern : answeredErn)
                .async(root.path("async").asBoolean(false))
                .messages(root.path("messages").asLong(0)).build();
    }

    private static ListTopicsResponse extractListTopicsResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        JsonNode topicsNode = root.get("topics");
        List<Topic> topics = new ArrayList<>();
        if (topicsNode != null && topicsNode.isArray()) {
            for (JsonNode topicNode : topicsNode) {
                topics.add(toTopic(topicNode));
            }
        }
        return ListTopicsResponse.builder().topics(topics).total(root.path("total").asLong(0)).build();
    }

    /**
     * Builds a {@link Topic} from the JSON the server describes one with.
     * <p>
     * One reader for the one representation: a listing and {@link #getTopic} are answered with the
     * same topic, so a field added to it is picked up by both or by neither.
     *
     * @param topicNode the topic's JSON
     * @return the topic
     */
    private static Topic toTopic(JsonNode topicNode) {
        return new Topic(
                textOrNull(topicNode, "name"),
                textOrNull(topicNode, "owner"),
                textOrNull(topicNode, "ern"),
                toStringMap(topicNode.get("tags")),
                topicNode.path("size").asLong(0),
                topicNode.path("messages").asLong(0),
                topicNode.path("maxMessageLength").asLong(1024 * 1024),
                topicNode.path("send").asLong(0),
                topicNode.path("resend").asLong(0),
                textOrNull(topicNode, "status"),
                topicNode.path("retentionPeriod").asLong(0),
                topicNode.path("deleteAfterDelivery").asBoolean(false),
                textOrNull(topicNode, "created"),
                textOrNull(topicNode, "modified"));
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
                textOrNull(messageNode, "topicErn"),
                textOrNull(messageNode, "messageId"),
                textOrNull(messageNode, "status"),
                textOrNull(messageNode, "body"),
                toVariantMap(messageNode.get("attributes")),
                textOrNull(messageNode, "contentType"),
                textOrNull(messageNode, "lastReceived"),
                textOrNull(messageNode, "created"),
                textOrNull(messageNode, "modified"));
    }

    private static Map<String, String> toStringMap(JsonNode node) {
        Map<String, String> map = new LinkedHashMap<>();
        if (node != null && node.isObject()) {
            node.properties().forEach(entry -> map.put(entry.getKey(), entry.getValue().asText()));
        }
        return map;
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
