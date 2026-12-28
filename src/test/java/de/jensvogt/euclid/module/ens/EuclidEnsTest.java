package de.jensvogt.euclid.module.ens;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import de.jensvogt.euclid.auth.SigV4;
import de.jensvogt.euclid.auth.SignableRequest;
import de.jensvogt.euclid.dto.com.Variant;
import de.jensvogt.euclid.dto.ens.CreateTopicResponse;
import de.jensvogt.euclid.dto.ens.GetMessageAttributeResponse;
import de.jensvogt.euclid.dto.ens.GetMessageCountResponse;
import de.jensvogt.euclid.dto.ens.GetTopicCountResponse;
import de.jensvogt.euclid.dto.ens.GetTopicErnResponse;
import de.jensvogt.euclid.dto.ens.GetTopicMetadataResponse;
import de.jensvogt.euclid.dto.ens.ListEmailsResponse;
import de.jensvogt.euclid.dto.ens.ListMessagesResponse;
import de.jensvogt.euclid.dto.ens.ListSubscriptionsResponse;
import de.jensvogt.euclid.dto.ens.ListTopicsResponse;
import de.jensvogt.euclid.dto.ens.PublishMessageResponse;
import de.jensvogt.euclid.dto.ens.PurgeTopicResponse;
import de.jensvogt.euclid.dto.ens.SetTopicDeleteAfterDeliveryResponse;
import de.jensvogt.euclid.dto.ens.SetTopicMaxMessageLengthResponse;
import de.jensvogt.euclid.dto.ens.SetTopicRetentionResponse;
import de.jensvogt.euclid.dto.ens.SubscribeResponse;
import de.jensvogt.euclid.dto.ens.ResendMessagesResponse;
import de.jensvogt.euclid.dto.ens.TopicStatusResponse;
import de.jensvogt.euclid.dto.ens.UpdateMessageBodyResponse;
import de.jensvogt.euclid.dto.ens.model.Topic;
import de.jensvogt.euclid.dto.ens.model.Email;
import de.jensvogt.euclid.dto.ens.model.Message;
import de.jensvogt.euclid.dto.ens.model.Subscription;
import de.jensvogt.euclid.exception.EuclidServiceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Confirms EuclidEns authenticates the way it claims to (SigV4-signed when an access key is
 * configured, bearer token otherwise, mirroring euclid-cli's HttpClient.cpp), routes every
 * topic/message/subscription action to the right request with a correctly-shaped body, parses
 * the corresponding response, and surfaces non-2xx responses as {@link EuclidServiceException}.
 */
class EuclidEnsTest {

    private static final List<String> SIGNED_HEADERS = List.of("host", "x-amz-content-sha256", "x-amz-date",
            "x-euclid-account-id", "x-euclid-action", "x-euclid-region", "x-euclid-target", "x-euclid-user-id",
            "x-euclid-namespace");

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void getTopicDescribesOneTopicTheWayAListingDescribesEach() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"topic\":{\"name\":\"orders\",\"ern\":\"topic-ern\",\"owner\":\"jens\","
                                                + "\"messages\":12,\"retentionPeriod\":86400,\"tags\":{\"team\":\"fulfilment\"}}}");
        });

        Topic topic = newClient().getTopic("orders").topic();

        assertEquals("get-topic", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"orders\"");
        assertEquals("topic-ern", topic.ern());
        assertEquals(12, topic.messages());
        assertEquals(86400, topic.retentionPeriod());
    }

    @Test
    void getTopicAsksByErnWhenGivenOne() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"topic\":{\"name\":\"orders\",\"ern\":\"ern:ens:x:1:dev:topic:orders\"}}");
        });

        newClient().getTopic("ern:ens:x:1:dev:topic:orders");

        assertBodyContains(received.get().body(), "\"ern\":\"ern:ens:x:1:dev:topic:orders\"");
    }

    @Test
    void getMessageParsesThePublishedMessage() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"message\":{\"messageId\":\"m-1\",\"topicErn\":\"topic-ern\","
                                                + "\"body\":\"hello\",\"status\":\"PUBLISHED\"}}");
        });

        Message message = newClient().getMessage("m-1").message();

        assertEquals("get-message", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"messageId\":\"m-1\"");
        assertEquals("hello", message.body());
        assertEquals("topic-ern", message.topicErn());
    }

    @Test
    void publishMessageSignsWithSigV4WhenAccessKeyConfigured() throws Exception {
        String accessKeyId = "AKIDEXAMPLE";
        String secretAccessKey = "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY";

        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"msg-1\"}");
        });

        EuclidEns ens = new EuclidEns(baseUrl(), "unused-token", "eu-central-1", "863459426936", "alice",
                accessKeyId, secretAccessKey, null, null);
        ens.publishMessage("ern:ens:eu-central-1:863459426936:topic/test", "hello");

        SignableRequest req = received.get();
        assertTrue(req.header("authorization").startsWith("AWS4-HMAC-SHA256 "));

        Optional<SigV4.VerifyResult> result = SigV4.verify(req,
                id -> id.equals(accessKeyId) ? Optional.of(secretAccessKey) : Optional.empty());
        assertTrue(result.isPresent(), "server-side verification of the client's own signature must succeed");
        assertEquals(accessKeyId, result.get().accessKeyId());
    }

    @Test
    void publishMessageUsesBearerTokenWhenNoAccessKeyConfigured() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"msg-1\"}");
        });

        EuclidEns ens = new EuclidEns(baseUrl(), "my-jwt-token", "eu-central-1", "863459426936", "alice",
                null, null, null, null);
        ens.publishMessage("ern:ens:eu-central-1:863459426936:topic/test", "hello");

        assertEquals("Bearer my-jwt-token", received.get().header("authorization"));
    }

    @Test
    void createTopicUsesDefaultsAndParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"orders\",\"ern\":\"ern:ens:eu-central-1:863459426936:topic/orders\"}");
        });

        CreateTopicResponse response = newClient().createTopic("orders");

        assertEquals("create-topic", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"orders\"", "\"maxMessageLength\":1048576");
        assertEquals("orders", response.name());
        assertEquals("ern:ens:eu-central-1:863459426936:topic/orders", response.ern());
    }

    @Test
    void createTopicWithExplicitMaxMessageLength() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"orders\",\"ern\":\"ern:orders\"}");
        });

        newClient().createTopic("orders", 2048);

        assertBodyContains(received.get().body(), "\"maxMessageLength\":2048");
    }

    @Test
    void listTopicsUsesDefaultsAndParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"topics\":[{\"name\":\"orders\",\"owner\":\"alice\","
                    + "\"ern\":\"ern:ens:eu-central-1:863459426936:topic/orders\",\"tags\":{\"env\":\"prod\"},"
                    + "\"size\":100,\"messages\":3,\"maxMessageLength\":1048576,"
                    + "\"created\":\"2026-01-01\",\"modified\":\"2026-01-02\"}],\"total\":1}");
        });

        ListTopicsResponse response = newClient().listTopics();
        List<Topic> topics = response.topics();
        assertEquals(1, response.total(), "the server's total must survive rather than be dropped");

        assertEquals("list-topics", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"prefix\":\"\"", "\"pageSize\":10", "\"pageIndex\":0",
                "\"sortColumn\":\"name\"");
        assertEquals(1, topics.size());
        Topic topic = topics.getFirst();
        assertEquals("orders", topic.name());
        assertEquals("prod", topic.tags().get("env"));
        assertEquals(3, topic.messages());
    }

    @Test
    void getTopicCountAsksListTopicsForOnePageAndReturnsItsTotal() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"topics\":[{\"name\":\"orders\"}],\"total\":17}");
        });

        GetTopicCountResponse response = newClient().getTopicCount("^ord", "regex");

        // One topic per page, not none: a page size of zero means "no paging" and would send
        // every topic back just to read the total.
        assertEquals("list-topics", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"prefix\":\"^ord\"", "\"matchType\":\"regex\"",
                "\"pageSize\":1", "\"pageIndex\":0");
        assertEquals(17, response.count());
        assertEquals("^ord", response.prefix());
        assertEquals("regex", response.matchType());
    }

    @Test
    void getTopicCountWithoutFilterEchoesNoFilter() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"topics\":[],\"total\":0}");
        });

        GetTopicCountResponse response = newClient().getTopicCount();

        assertEquals(0, response.count());
        assertNull(response.prefix());
        assertNull(response.matchType());
    }

    @Test
    void getTopicCountDefaultsTheEchoedMatchTypeToPrefix() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"topics\":[],\"total\":3}");
        });

        GetTopicCountResponse response = newClient().getTopicCount("ord");

        assertEquals("ord", response.prefix());
        assertEquals("prefix", response.matchType());
        assertEquals(3, response.count());
    }

    @Test
    void getTopicCountRefusesAnAnswerWithoutTotal() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"topics\":[]}");
        });

        assertThrows(EuclidServiceException.class, () -> newClient().getTopicCount());
    }

    @Test
    void listTopicsWithExplicitParameters() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"topics\":[]}");
        });

        List<Topic> topics = newClient().listTopics("ord", 25, 2, "created").topics();

        assertBodyContains(received.get().body(), "\"prefix\":\"ord\"", "\"pageSize\":25", "\"pageIndex\":2",
                "\"sortColumn\":\"created\"");
        assertTrue(topics.isEmpty());
    }

    @Test
    void getTopicErnParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"orders\",\"ern\":\"ern:ens:eu-central-1:863459426936:topic/orders\"}");
        });

        GetTopicErnResponse response = newClient().getTopicErn("orders");

        assertEquals("get-topic-ern", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"orders\"");
        assertEquals("ern:ens:eu-central-1:863459426936:topic/orders", response.ern());
    }

    @Test
    void getTopicMetadataParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"region\":\"eu-central-1\",\"accountId\":\"863459426936\","
                    + "\"owner\":\"alice\",\"nameSpace\":\"prod\",\"name\":\"orders\",\"ern\":\"topic-ern\","
                    + "\"size\":42,\"messages\":7}");
        });

        GetTopicMetadataResponse response = newClient().getTopicMetadata("topic-ern");

        assertEquals("get-topic-metadata", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"topic-ern\"");
        assertEquals("orders", response.name());
        assertEquals(42, response.size());
        assertEquals(7, response.messages());
    }

    @Test
    void deleteTopicSendsErn() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().deleteTopic("topic-ern");

        assertEquals("delete-topic", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"topic-ern\"");
    }

    @Test
    void purgeTopicSendsErn() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().purgeTopic("topic-ern");

        assertEquals("purge-topic", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"topic-ern\"");
    }

    @Test
    void purgeAllTopicsUsesInstanceRegionAndAccountByDefault() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().purgeAllTopics();

        assertEquals("purge-all-topics", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"region\":\"eu-central-1\"", "\"accountId\":\"863459426936\"",
                "\"nameSpace\":\"\"");
    }

    @Test
    void purgeAllTopicsWithExplicitRegionAndAccount() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().purgeAllTopics("us-east-1", "111111111111");

        assertBodyContains(received.get().body(), "\"region\":\"us-east-1\"", "\"accountId\":\"111111111111\"",
                "\"nameSpace\":\"\"");
    }

    @Test
    void purgeAllTopicsWithExplicitNamespace() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().purgeAllTopics("us-east-1", "111111111111", "prod");

        assertBodyContains(received.get().body(), "\"nameSpace\":\"prod\"");
    }

    @Test
    void publishMessageWithDefaultsSendsEmptyAttributes() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"msg-1\"}");
        });

        PublishMessageResponse response = newClient().publishMessage("topic-ern", "hello");

        assertEquals("publish-message", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"topic-ern\"", "\"body\":\"hello\"", "\"attributes\":{}");
        assertEquals("msg-1", response.messageId());
    }

    @Test
    void publishMessageWithAttributes() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"msg-1\"}");
        });

        newClient().publishMessage("topic-ern", "hello", Map.of("count", new Variant("long", 5)));

        assertBodyContains(received.get().body(), "\"count\":{\"type\":\"long\",\"value\":5}");
    }

    /**
     * The priority the topic's subscriptions hand on to the queues they fan out to. A publish that
     * does not ask for one says so explicitly rather than leaving the field off, so the server is
     * never left guessing what an older client meant.
     */
    @Test
    void publishMessageSendsMiddlePriorityByDefault() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"msg-1\"}");
        });

        newClient().publishMessage("topic-ern", "hello");

        assertBodyContains(received.get().body(), "\"priority\":\"MEDIUM\"");
    }

    @Test
    void publishMessageSendsTheGivenPriority() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"msg-1\"}");
        });

        newClient().publishMessage("topic-ern", "hello", Map.of(), "LOW");

        assertBodyContains(received.get().body(), "\"priority\":\"LOW\"");
    }

    @Test
    void listMessagesUsesDefaultsAndParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messages\":[" + messageJson("msg-1") + "],\"total\":1}");
        });

        ListMessagesResponse response = newClient().listMessages("topic-ern");

        assertEquals("list-messages", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"topicErn\":\"topic-ern\"", "\"pageSize\":10",
                "\"pageIndex\":0", "\"sortColumn\":\"created\"");
        assertEquals(1, response.total());
        assertEquals("msg-1", response.messages().getFirst().messageId());
    }

    @Test
    void listMessagesWithExplicitParameters() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messages\":[],\"total\":0}");
        });

        newClient().listMessages("topic-ern", 25, 2, "messageId");

        assertBodyContains(received.get().body(), "\"pageSize\":25", "\"pageIndex\":2", "\"sortColumn\":\"messageId\"");
    }

    @Test
    void getMessageCountParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"topic-ern\",\"available\":3,\"send\":10,\"resend\":2}");
        });

        GetMessageCountResponse response = newClient().getMessageCount("topic-ern");

        assertEquals("get-message-count", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"topic-ern\"");
        assertEquals(3, response.available());
        assertEquals(10, response.send());
        assertEquals(2, response.resend());
    }

    @Test
    void getMessageAttributeParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"msg-1\",\"key\":\"count\","
                    + "\"value\":{\"type\":\"long\",\"value\":5}}");
        });

        GetMessageAttributeResponse response = newClient().getMessageAttribute("msg-1", "count");

        assertEquals("get-message-attribute", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"messageId\":\"msg-1\"", "\"key\":\"count\"");
        assertEquals("count", response.key());
        assertEquals("long", response.value().type());
        assertEquals("5", response.value().value());
    }

    @Test
    void updateMessageBodyParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"msg-1\",\"topicErn\":\"ern:ens:topic:order-events\","
                    + "\"size\":25,\"previousSize\":10,\"contentType\":\"text/plain\"}");
        });

        UpdateMessageBodyResponse response = newClient().updateMessageBody("msg-1", "0123456789012345678901234");

        assertEquals("update-message-body", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"messageId\":\"msg-1\"",
                "\"body\":\"0123456789012345678901234\"");
        assertEquals("msg-1", response.messageId());
        // topicErn, not queueErn: the two modules answer the same action with different field names.
        assertEquals("ern:ens:topic:order-events", response.topicErn());
        assertEquals(25, response.size());
        assertEquals(10, response.previousSize());
        assertEquals("text/plain", response.contentType());
    }

    @Test
    void setMessageAttributeParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"msg-1\",\"key\":\"count\","
                    + "\"value\":{\"type\":\"long\",\"value\":5}}");
        });

        GetMessageAttributeResponse response = newClient().setMessageAttribute("msg-1", "count", new Variant("long", 5));

        assertEquals("set-message-attribute", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"messageId\":\"msg-1\"", "\"key\":\"count\"",
                "\"value\":{\"type\":\"long\",\"value\":5}");
        assertEquals("count", response.key());
    }

    @Test
    void addTopicTagSendsErnKeyAndValue() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().addTopicTag("topic-ern", "env", "prod");

        assertEquals("add-topic-tag", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"topic-ern\"", "\"key\":\"env\"", "\"value\":\"prod\"");
    }

    @Test
    void setTopicTagSendsErnKeyAndValue() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().setTopicTag("topic-ern", "env", "staging");

        assertEquals("set-topic-tag", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"topic-ern\"", "\"key\":\"env\"", "\"value\":\"staging\"");
    }

    @Test
    void deleteTopicTagSendsErnAndKeyToEnsTarget() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().deleteTopicTag("topic-ern", "env");

        assertEquals("ens", received.get().header("x-euclid-target"));
        assertEquals("delete-topic-tag", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"topic-ern\"", "\"key\":\"env\"");
    }

    @Test
    void subscribeUsesDefaultSqsType() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"sub-ern\",\"sourceErn\":\"topic-ern\",\"type\":\"SQS\","
                    + "\"targetErn\":\"queue-ern\"}");
        });

        SubscribeResponse response = newClient().subscribe("topic-ern", "queue-ern");

        assertEquals("subscribe", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"sourceErn\":\"topic-ern\"", "\"type\":\"SQS\"",
                "\"targetErn\":\"queue-ern\"");
        assertEquals("sub-ern", response.ern());
    }

    @Test
    void subscribeWithExplicitType() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"sub-ern\"}");
        });

        newClient().subscribe("topic-ern", "HTTP", "https://example.com/webhook");

        assertBodyContains(received.get().body(), "\"type\":\"HTTP\"", "\"targetErn\":\"https://example.com/webhook\"");
    }

    @Test
    void subscribeWithoutFilterSendsAnEmptyOneSoAnExistingFilterIsKept() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"sub-ern\"}");
        });

        newClient().subscribe("topic-ern", "queue-ern");

        assertBodyContains(received.get().body(), "\"filter\":{}");
    }

    @Test
    void subscribeEmailWithFilterUppercasesTypeAndParsesStatusAndFilter() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"sub-ern\",\"sourceErn\":\"topic-ern\",\"type\":\"EMAIL\","
                    + "\"targetErn\":\"ops@example.com\",\"status\":\"ACTIVE\",\"filter\":{\"source\":\"shop|web\"}}");
        });

        SubscribeResponse response = newClient().subscribe("topic-ern", "email", "ops@example.com",
                Map.of("source", "shop|web"));

        assertEquals("subscribe", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"type\":\"EMAIL\"", "\"targetErn\":\"ops@example.com\"",
                "\"filter\":{\"source\":\"shop|web\"}");
        assertEquals("ACTIVE", response.status());
        assertEquals(Map.of("source", "shop|web"), response.filter());
    }

    @Test
    void subscribeBucketSendsEsmType() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"sub-ern\",\"type\":\"ESM\"}");
        });

        newClient().subscribe("topic-ern", "ESM", "ern:esm:eu-central-1:000000000000:default:bucket:archive");

        assertBodyContains(received.get().body(), "\"type\":\"ESM\"",
                "\"targetErn\":\"ern:esm:eu-central-1:000000000000:default:bucket:archive\"");
    }

    @Test
    void setSubscriptionStatusSendsErnAndStatusAndParsesSubscription() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"sub-ern\",\"sourceErn\":\"topic-ern\",\"type\":\"SQS\","
                    + "\"targetErn\":\"queue-ern\",\"status\":\"INACTIVE\",\"filter\":{}}");
        });

        Subscription subscription = newClient().setSubscriptionStatus("sub-ern", "INACTIVE");

        assertEquals("ens", received.get().header("x-euclid-target"));
        assertEquals("set-subscription-status", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"sub-ern\"", "\"status\":\"INACTIVE\"");
        assertEquals("INACTIVE", subscription.status());
        assertTrue(subscription.filter().isEmpty());
    }

    @Test
    void setSubscriptionFilterSendsFilterAndParsesSubscription() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"sub-ern\",\"status\":\"ACTIVE\","
                    + "\"filter\":{\"region\":\"eu-.*\"}}");
        });

        Subscription subscription = newClient().setSubscriptionFilter("sub-ern", Map.of("region", "eu-.*"));

        assertEquals("set-subscription-filter", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"sub-ern\"", "\"filter\":{\"region\":\"eu-.*\"}");
        assertEquals("eu-.*", subscription.filter().get("region"));
    }

    @Test
    void setSubscriptionFilterWithNullSendsEmptyFilterToRemoveIt() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"sub-ern\"}");
        });

        newClient().setSubscriptionFilter("sub-ern", null);

        assertBodyContains(received.get().body(), "\"filter\":{}");
    }

    @Test
    void listEmailsSendsTopicStatusAndLimitAndParsesEmails() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"emails\":[{\"emailId\":\"e-1\",\"messageId\":\"m-1\","
                    + "\"subscriptionErn\":\"sub-ern\",\"recipient\":\"ops@example.com\",\"subject\":\"orders\","
                    + "\"status\":\"FAILED\",\"attempts\":5,\"lastError\":\"550 no such user\","
                    + "\"created\":\"2026-12-27T10:00:00Z\",\"expireAt\":\"2027-01-03T10:00:00Z\"}],\"total\":1}");
        });

        ListEmailsResponse response = newClient().listEmails("topic-ern", "FAILED", 10);

        assertEquals("list-emails", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"topicErn\":\"topic-ern\"", "\"status\":\"FAILED\"",
                "\"limit\":10");
        assertEquals(1, response.total());
        Email email = response.emails().getFirst();
        assertEquals("e-1", email.emailId());
        assertEquals(5, email.attempts());
        assertEquals("550 no such user", email.lastError());
        assertEquals("2027-01-03T10:00:00Z", email.expireAt());
        assertNull(email.nextAttemptAt());
    }

    @Test
    void listEmailsWithoutStatusLeavesItOut() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"emails\":[],\"total\":0}");
        });

        ListEmailsResponse response = newClient().listEmails("topic-ern");

        assertFalse(received.get().body().contains("\"status\""));
        assertBodyContains(received.get().body(), "\"limit\":100");
        assertTrue(response.emails().isEmpty());
    }

    @Test
    void unsubscribeSendsErn() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().unsubscribe("sub-ern");

        assertEquals("unsubscribe", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"sub-ern\"");
    }

    @Test
    void listSubscriptionsParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"subscriptions\":[{\"ern\":\"sub-ern\",\"sourceErn\":\"topic-ern\","
                    + "\"type\":\"SQS\",\"targetErn\":\"queue-ern\",\"created\":\"2026-01-01\","
                    + "\"modified\":\"2026-01-02\",\"status\":\"ACTIVE\",\"filter\":{\"source\":\"shop\"}}],\"total\":1}");
        });

        ListSubscriptionsResponse response = newClient().listSubscriptions("topic-ern");

        assertEquals("list-subscriptions", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"topicErn\":\"topic-ern\"");
        assertEquals(1, response.total());
        assertEquals("sub-ern", response.subscriptions().getFirst().ern());
        assertEquals("ACTIVE", response.subscriptions().getFirst().status());
        assertEquals("shop", response.subscriptions().getFirst().filter().get("source"));
        assertEquals("2026-01-02", response.subscriptions().getFirst().modified());
    }

    @Test
    void nonSuccessResponseThrowsEuclidServiceException() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 500, "{\"error\":\"boom\"}"));

        EuclidEns ens = newClient();
        EuclidServiceException exception =
                assertThrows(EuclidServiceException.class, () -> ens.createTopic("orders"));

        assertEquals("ens", exception.service());
        assertEquals("create-topic", exception.action());
        assertEquals(500, exception.statusCode());
        assertTrue(exception.responseBody().contains("boom"));
    }

    @Test
    void createTopicSendsNamespaceHeaderWhenConfigured() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"orders\",\"ern\":\"ern:orders\"}");
        });

        new EuclidEns(baseUrl(), "test-token", "eu-central-1", "863459426936", "alice", null, null, null, "prod")
                .createTopic("orders");

        assertEquals("prod", received.get().header("x-euclid-namespace"));
    }

    @Test
    void createTopicOmitsNamespaceHeaderWhenUnset() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"orders\",\"ern\":\"ern:orders\"}");
        });

        newClient().createTopic("orders");

        assertEquals("", received.get().header("x-euclid-namespace"));
    }

    @Test
    void listRequestsCarrySortDirection() throws Exception {
        Map<String, String> bodyByAction = new ConcurrentHashMap<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            bodyByAction.put(action, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            sendResponse(exchange, 200, "{\"total\":0,\"topics\":[],\"messages\":[]}");
        });

        EuclidEns ens = newClient();
        ens.listTopics("", 10, 0, "name", "desc");
        ens.listMessages("topic-ern", 10, 0, "created", "desc");

        assertBodyContains(bodyByAction.get("list-topics"), "\"sortDirection\":\"desc\"");
        assertBodyContains(bodyByAction.get("list-messages"), "\"sortDirection\":\"desc\"");
    }

    // The overloads without a direction have to keep sending one rather than dropping the field.
    @Test
    void listRequestsDefaultToAscending() throws Exception {
        Map<String, String> bodyByAction = new ConcurrentHashMap<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            bodyByAction.put(action, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            sendResponse(exchange, 200, "{\"total\":0,\"topics\":[],\"messages\":[]}");
        });

        EuclidEns ens = newClient();
        ens.listTopics();
        ens.listMessages("topic-ern");

        assertBodyContains(bodyByAction.get("list-topics"), "\"sortDirection\":\"asc\"");
        assertBodyContains(bodyByAction.get("list-messages"), "\"sortDirection\":\"asc\"");
    }

    // Stopping is a way of holding what arrives, not of losing it: the topic keeps accepting
    // publishes and simply stops fanning them out.
    @Test
    void stopTopicRecordsTheStatusAndReleasesNothing() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"topic-ern\",\"status\":\"STOPPED\",\"released\":0}");
        });

        TopicStatusResponse response = newClient().stopTopic("topic-ern");

        assertEquals("stop-topic", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"topic-ern\"");
        assertEquals("topic-ern", response.ern());
        assertEquals("STOPPED", response.status());
        assertEquals(0, response.released());
    }

    // The other half of the pair: starting hands over the backlog before it answers, and says how
    // much went out - a start that delivered nothing would make a stop a quiet way of losing
    // messages.
    @Test
    void startTopicReportsTheHeldMessagesItDelivered() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"topic-ern\",\"status\":\"RUNNING\",\"released\":1200}");
        });

        TopicStatusResponse response = newClient().startTopic("topic-ern");

        assertEquals("start-topic", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"topic-ern\"");
        assertEquals("RUNNING", response.status());
        assertEquals(1200, response.released());
    }

    @Test
    void resendMessagesReportsWhatWentAndWhatWasHeld() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"topic-ern\",\"resent\":42,\"held\":3}");
        });

        ResendMessagesResponse response = newClient().resendMessages("topic-ern");

        assertEquals("resend-messages", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"topic-ern\"");
        assertEquals(42, response.resent());

        // The number that tells an operator a resend was not the right command: those messages have
        // never been delivered at all, and startTopic is what releases them.
        assertEquals(3, response.held());
    }

    @Test
    void resendMessagesCanNameASingleMessage() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"topic-ern\",\"resent\":1,\"held\":0}");
        });

        // What a busy topic wants: a resend goes to every subscriber, so replaying one message is
        // usually the right size of blast radius.
        ResendMessagesResponse response = newClient().resendMessages("topic-ern", "message-7");

        assertBodyContains(received.get().body(), "\"ern\":\"topic-ern\"", "\"messageId\":\"message-7\"");
        assertEquals(1, response.resent());
    }

    @Test
    void resendMessagesForTheWholeTopicSendsOnlyTheErn() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"topic-ern\",\"resent\":0,\"held\":0}");
        });

        // The shape euclid-cli sends: no messageId when none is named, no async unless asked for.
        newClient().resendMessages("topic-ern", null);

        assertEquals("{\"ern\":\"topic-ern\"}", received.get().body());
    }

    @Test
    void resendMessagesInTheBackgroundReportsWhatItTookOn() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 202, "{\"ern\":\"topic-ern\",\"async\":true,\"messages\":5000}");
        });

        ResendMessagesResponse response = newClient().resendMessages("topic-ern", "", true);

        assertBodyContains(received.get().body(), "\"ern\":\"topic-ern\"", "\"async\":true");
        assertFalse(received.get().body().contains("messageId"), received.get().body());
        assertTrue(response.async());
        assertEquals(5000, response.messages());
        assertEquals(0, response.resent());
        assertEquals(0, response.held());
    }

    @Test
    void existsTopicIsTrueWhenTheErnResolves() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"orders\",\"ern\":\"ern:ens:eu-central-1:863459426936:topic/orders\"}");
        });

        assertTrue(newClient().existsTopic("orders"));
        assertEquals("get-topic-ern", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"orders\"");
    }

    @Test
    void existsTopicIsFalseOnlyForNotFound() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 404, "{\"error\":\"Topic not found\"}");
        });

        assertFalse(newClient().existsTopic("missing"));
    }

    @Test
    void existsTopicSurfacesAnAnswerThatIsNotNotFound() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 403, "{\"error\":\"Forbidden\"}");
        });

        // A refused permission is "could not tell", not "absent" - euclid-cli's exit code 2.
        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().existsTopic("orders"));

        assertEquals("get-topic-ern", exception.action());
        assertEquals(403, exception.statusCode());
    }

    @Test
    void resendMessagesSurfacesAStoppedTopic() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 409, "{\"error\":\"Topic is stopped and delivers nothing\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().resendMessages("topic-ern"));

        assertEquals("ens", exception.service());
        assertEquals("resend-messages", exception.action());
        assertEquals(409, exception.statusCode());
    }

    @Test
    void startTopicSurfacesATopicThatDoesNotExist() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 404, "{\"error\":\"Topic not found, ern: nope\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().startTopic("nope"));

        assertEquals("ens", exception.service());
        assertEquals("start-topic", exception.action());
        assertEquals(404, exception.statusCode());
    }

    @Test
    void setTopicRetentionSendsTheErnAndPeriod() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"topic-ern\",\"retentionPeriod\":86400}");
        });

        SetTopicRetentionResponse response = newClient().setTopicRetention("topic-ern", 86400);

        assertEquals("set-topic-retention", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"topic-ern\"", "\"retentionPeriod\":86400");
        assertEquals(86400, response.retentionPeriod());
    }

    // Zero is not "keep nothing": it puts the topic back on the installation default and keeps it
    // there as that changes, so it has to reach the server rather than being treated as unset.
    @Test
    void setTopicRetentionSendsZeroToFollowTheInstallationDefault() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"topic-ern\",\"retentionPeriod\":0}");
        });

        assertEquals(0, newClient().setTopicRetention("topic-ern", 0).retentionPeriod());
        assertBodyContains(received.get().body(), "\"retentionPeriod\":0");
    }

    // Minus one is the one negative that means something: the server stores such a message with no
    // expiry at all rather than with a very distant one, so it has to reach the server as -1.
    @Test
    void setTopicRetentionSendsMinusOneToKeepEverything() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"topic-ern\",\"retentionPeriod\":-1}");
        });

        assertEquals(EuclidEns.RETENTION_FOREVER,
                newClient().setTopicRetention("topic-ern", EuclidEns.RETENTION_FOREVER).retentionPeriod());
        assertBodyContains(received.get().body(), "\"retentionPeriod\":-1");
    }

    @Test
    void setTopicRetentionSurfacesAPeriodBelowMinusOne() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 400, "{\"error\":\"retentionPeriod has to be seconds, 0 to follow the "
                    + "installation default, or -1 to keep messages forever\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().setTopicRetention("topic-ern", -2));

        assertEquals("set-topic-retention", exception.action());
        assertEquals(400, exception.statusCode());
    }

    @Test
    void setTopicMaxMessageLengthSendsErnAndLimit() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"topic-ern\",\"maxMessageLength\":262144}");
        });

        SetTopicMaxMessageLengthResponse response = newClient().setTopicMaxMessageLength("topic-ern", 262144);

        assertEquals("set-topic-max-message-length", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"topic-ern\"", "\"maxMessageLength\":262144");
        assertEquals(262144, response.maxMessageLength());
    }

    // Stricter than the queue equivalent, deliberately: zero there means "carry no limit of your
    // own", here it would mean a topic that accepts nothing - which stop-topic says reversibly.
    @Test
    void setTopicMaxMessageLengthRefusesZero() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 400, "{\"error\":\"maxMessageLength has to be a positive number of bytes\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().setTopicMaxMessageLength("topic-ern", 0));

        assertEquals("ens", exception.service());
        assertEquals("set-topic-max-message-length", exception.action());
        assertEquals(400, exception.statusCode());
    }

    @Test
    void setTopicDeleteAfterDeliverySendsTheErnAndFlag() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"topic-ern\",\"deleteAfterDelivery\":true}");
        });

        SetTopicDeleteAfterDeliveryResponse response = newClient().setTopicDeleteAfterDelivery("topic-ern", true);

        assertEquals("set-topic-delete-after-delivery", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"topic-ern\"", "\"deleteAfterDelivery\":true");
        assertEquals("topic-ern", response.ern());
        assertTrue(response.deleteAfterDelivery());
    }

    // Turning it off again is a request of its own, not an absent field: false has to reach the
    // server explicitly, or a topic once switched on could never go back to keeping its messages.
    @Test
    void setTopicDeleteAfterDeliverySendsFalseToKeepMessagesAgain() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"topic-ern\",\"deleteAfterDelivery\":false}");
        });

        assertFalse(newClient().setTopicDeleteAfterDelivery("topic-ern", false).deleteAfterDelivery());
        assertBodyContains(received.get().body(), "\"deleteAfterDelivery\":false");
    }

    @Test
    void setTopicDeleteAfterDeliverySurfacesATopicThatDoesNotExist() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 404, "{\"error\":\"Topic not found, ern: nope\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().setTopicDeleteAfterDelivery("nope", true));

        assertEquals("ens", exception.service());
        assertEquals("set-topic-delete-after-delivery", exception.action());
        assertEquals(404, exception.statusCode());
    }

    // New enforcement: the server now measures the published body against the topic's limit.
    @Test
    void publishMessageSurfacesABodyOverTheTopicLimit() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 400, "{\"error\":\"message is 2000 bytes, and this topic accepts 1024"
                    + " - see set-topic-max-message-length\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().publishMessage("topic-ern", "x".repeat(2000)));

        assertEquals("publish-message", exception.action());
        assertEquals(400, exception.statusCode());
    }

    // A stopped topic reports what it is holding; a running one reports zero, because there is
    // nothing being held then and the count is not one the server pays for.
    @Test
    void getTopicMetadataReportsStatusRetentionAndHeld() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"region\":\"eu-central-1\",\"accountId\":\"863459426936\","
                    + "\"owner\":\"alice\",\"nameSpace\":\"prod\",\"name\":\"orders\",\"ern\":\"topic-ern\","
                    + "\"size\":42,\"messages\":7,\"status\":\"STOPPED\",\"retentionPeriod\":1209600,"
                    + "\"deleteAfterDelivery\":true,\"held\":5}");
        });

        GetTopicMetadataResponse response = newClient().getTopicMetadata("topic-ern");

        assertEquals("STOPPED", response.status());
        assertEquals(1209600, response.retentionPeriod());
        assertTrue(response.deleteAfterDelivery());
        assertEquals(5, response.held());
    }

    @Test
    void listTopicsCarriesStatusAndRetention() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"topics\":[{\"name\":\"orders\",\"owner\":\"alice\","
                    + "\"ern\":\"topic-ern\",\"tags\":{},\"size\":100,\"messages\":3,"
                    + "\"maxMessageLength\":1048576,\"status\":\"STOPPED\",\"retentionPeriod\":604800,"
                    + "\"deleteAfterDelivery\":true,\"created\":\"2026-01-01\",\"modified\":\"2026-01-02\"}],\"total\":1}");
        });

        Topic topic = newClient().listTopics().topics().getFirst();

        assertEquals("STOPPED", topic.status());
        assertEquals(604800, topic.retentionPeriod());
        assertTrue(topic.deleteAfterDelivery());
    }

    // A topic written before either field existed answers without them, and has to stay readable:
    // an absent retention period is zero, which is what "follow the installation default" is.
    @Test
    void aTopicWithoutStatusOrRetentionIsStillReadable() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"topics\":[{\"name\":\"orders\",\"ern\":\"topic-ern\"}],\"total\":1}");
        });

        Topic topic = newClient().listTopics().topics().getFirst();

        assertNull(topic.status());
        assertEquals(0, topic.retentionPeriod());
        assertFalse(topic.deleteAfterDelivery());
    }

    // Lifetime totals, next to the current count they are easy to confuse with: a purged topic
    // holds nothing and has still had everything published to it.
    @Test
    void aTopicCarriesItsLifetimeSendAndResendTotals() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"topic\":{\"name\":\"orders\",\"ern\":\"topic-ern\","
                    + "\"messages\":0,\"send\":1200,\"resend\":35}}");
        });

        Topic topic = newClient().getTopic("orders").topic();

        assertEquals(0, topic.messages());
        assertEquals(1200, topic.send());
        assertEquals(35, topic.resend());
    }

    @Test
    void listTopicsSendsTheMatchTypeWithTheText() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"topics\":[],\"total\":0}");
        });

        newClient().listTopics(".v1", "endsWith", 10, 0, "name", "asc");

        assertBodyContains(received.get().body(), "\"prefix\":\".v1\"", "\"matchType\":\"endsWith\"");
    }

    // Left empty rather than spelled out, so the server's own default decides what an unqualified
    // prefix means - which is what every caller that predates the field was getting.
    @Test
    void listTopicsWithoutAMatchTypeLeavesItToTheServer() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"topics\":[],\"total\":0}");
        });

        newClient().listTopics("ord", 25, 2, "created");

        assertBodyContains(received.get().body(), "\"matchType\":\"\"");
    }

    @Test
    void purgeTopicInlineAsksForNoBackgroundWork() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"topic-ern\",\"async\":false}");
        });

        PurgeTopicResponse response = newClient().purgeTopic("topic-ern");

        assertBodyContains(received.get().body(), "\"async\":false");
        assertEquals("topic-ern", response.ern());
        assertFalse(response.async());
        assertEquals(0, response.messages());
    }

    // 202 with what the topic held when the purge was taken on - the one figure that still means
    // something once the background thread has started removing messages.
    @Test
    void purgeTopicInTheBackgroundReportsWhatItTookOn() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 202, "{\"ern\":\"topic-ern\",\"async\":true,\"messages\":5000}");
        });

        PurgeTopicResponse response = newClient().purgeTopic("topic-ern", true);

        assertEquals("purge-topic", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"topic-ern\"", "\"async\":true");
        assertTrue(response.async());
        assertEquals(5000, response.messages());
    }

    // An older server answered a purge with no body at all; that still means it is done.
    @Test
    void purgeTopicAnsweredWithAnEmptyBodyIsAFinishedPurge() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "");
        });

        PurgeTopicResponse response = newClient().purgeTopic("topic-ern");

        assertEquals("topic-ern", response.ern());
        assertFalse(response.async());
    }

    private EuclidEns newClient() {
        return new EuclidEns(baseUrl(), "test-token", "eu-central-1", "863459426936", "alice", null, null, null, null);
    }

    private static String messageJson(String messageId) {
        return "{\"ern\":\"msg-ern\",\"topicErn\":\"topic-ern\",\"messageId\":\"" + messageId + "\","
                + "\"status\":\"AVAILABLE\",\"body\":\"hello\",\"attributes\":{},"
                + "\"contentType\":\"text/plain\",\"lastReceived\":null,\"created\":\"2026-01-01\","
                + "\"modified\":\"2026-01-02\"}";
    }

    private static void assertBodyContains(String body, String... fragments) {
        for (String fragment : fragments) {
            assertTrue(body.contains(fragment), "expected body to contain " + fragment + " but was " + body);
        }
    }

    private static SignableRequest captureRequest(HttpExchange exchange) throws IOException {
        SignableRequest req = new SignableRequest(exchange.getRequestMethod(), exchange.getRequestURI().toString());
        Headers requestHeaders = exchange.getRequestHeaders();
        for (String name : SIGNED_HEADERS) {
            String value = requestHeaders.getFirst(name);
            if (value != null) {
                req.header(name, value);
            }
        }
        String authorization = requestHeaders.getFirst("Authorization");
        if (authorization != null) {
            req.header("authorization", authorization);
        }
        req.body(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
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
}
