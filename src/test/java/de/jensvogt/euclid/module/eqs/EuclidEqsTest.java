package de.jensvogt.euclid.module.eqs;

import de.jensvogt.euclid.dto.eqs.SendMessageBatchResponse;
import de.jensvogt.euclid.dto.eqs.SetQueueMaxRetriesResponse;

import de.jensvogt.euclid.dto.eqs.SendMessageBatchRequest;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import de.jensvogt.euclid.auth.SigV4;
import de.jensvogt.euclid.auth.SignableRequest;
import de.jensvogt.euclid.dto.com.Variant;
import de.jensvogt.euclid.dto.eqs.CreateQueueResponse;
import de.jensvogt.euclid.dto.eqs.GetMessageAttributeResponse;
import de.jensvogt.euclid.dto.eqs.GetMessageCountResponse;
import de.jensvogt.euclid.dto.eqs.GetMessageMetadataResponse;
import de.jensvogt.euclid.dto.eqs.GetQueueCountResponse;
import de.jensvogt.euclid.dto.eqs.GetQueueErnResponse;
import de.jensvogt.euclid.dto.eqs.GetQueueMetadataResponse;
import de.jensvogt.euclid.dto.eqs.ListMessagesRequest;
import de.jensvogt.euclid.dto.eqs.ListMessagesResponse;
import de.jensvogt.euclid.dto.eqs.ListQueueRequest;
import de.jensvogt.euclid.dto.eqs.ListQueueResponse;
import de.jensvogt.euclid.dto.eqs.PurgeQueueResponse;
import de.jensvogt.euclid.dto.eqs.QueueStatusResponse;
import de.jensvogt.euclid.dto.eqs.ReceiveMessagesResponse;
import de.jensvogt.euclid.dto.eqs.RedriveDlqResponse;
import de.jensvogt.euclid.dto.eqs.SendMessageResponse;
import de.jensvogt.euclid.dto.eqs.SetQueueDelayResponse;
import de.jensvogt.euclid.dto.eqs.SetQueueMaxMessageLengthResponse;
import de.jensvogt.euclid.dto.eqs.SetQueueVisibilityResponse;
import de.jensvogt.euclid.dto.eqs.UpdateMessageBodyResponse;
import de.jensvogt.euclid.dto.eqs.model.Message;
import de.jensvogt.euclid.dto.eqs.model.Queue;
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
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Confirms EuclidEqs authenticates the way it claims to (SigV4-signed when an access key is
 * configured, bearer token otherwise, mirroring euclid-cli's HttpClient.cpp), routes every
 * operation to the right action with a correctly shaped request body, parses the corresponding
 * response, and surfaces non-2xx responses as {@link EuclidServiceException}.
 */
class EuclidEqsTest {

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

    // A batch names the queue once and carries the messages; a rejected one is reported against its
    // position and the rest still go. Two things worth pinning: an unset field stays out of the
    // entry - an empty priority would override a queue configured otherwise - and the failure's
    // index survives, since that index is the only thing mapping a rejection back to what was sent.
    @Test
    void sendMessageBatchSendsManyAndNamesWhatItWouldNot() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\": \"ern:queue/orders\", \"asked\": 3, \"sent\": 2,"
                    + " \"messageIds\": [\"id-0\", \"id-2\"],"
                    + " \"failed\": [{\"index\": 1, \"reason\": \"message is 2048 bytes, and this queue accepts 1024\"}]}");
        });

        SendMessageBatchResponse result = newClient().sendMessageBatch(SendMessageBatchRequest.builder()
                .ern("orders")
                .message("first")
                .message("second")
                .message(new SendMessageBatchRequest.Entry("third", Map.of(), Map.of(), "HIGH"))
                .build());

        assertEquals(3L, result.asked());
        assertEquals(2L, result.sent());
        assertEquals(List.of("id-0", "id-2"), result.messageIds());
        assertEquals(1, result.failed().size());
        assertEquals(1L, result.failed().getFirst().index());
        assertEquals("message is 2048 bytes, and this queue accepts 1024", result.failed().getFirst().reason());

        String body = received.get().body();
        assertBodyContains(body, "\"ern\":\"orders\"", "\"body\":\"first\"", "\"priority\":\"HIGH\"");
    }

    @Test
    void getQueueDescribesOneQueueTheWayAListingDescribesEach() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"queue\":{\"name\":\"orders\",\"ern\":\"queue-ern\",\"owner\":\"jens\","
                                                + "\"available\":7,\"delayed\":1,\"invisible\":2,\"visibility\":45,"
                                                + "\"tags\":{\"team\":\"fulfilment\"}}}");
        });

        Queue queue = newClient().getQueue("orders").queue();

        assertEquals("get-queue", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"orders\"");
        assertEquals("queue-ern", queue.ern());
        assertEquals(7, queue.available());
        assertEquals(2, queue.invisible());
        assertEquals(45, queue.visibility());
        assertEquals("fulfilment", queue.tags().get("team"));
    }

    @Test
    void getQueueAsksByErnWhenGivenOne() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"queue\":{\"name\":\"orders\",\"ern\":\"ern:eqs:x:1:dev:queue:orders\"}}");
        });

        newClient().getQueue("ern:eqs:x:1:dev:queue:orders");

        assertBodyContains(received.get().body(), "\"ern\":\"ern:eqs:x:1:dev:queue:orders\"");
    }

    @Test
    void getMessageAsksByIdRatherThanByReceiptHandle() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"message\":{\"messageId\":\"m-1\",\"queueErn\":\"queue-ern\","
                                                + "\"body\":\"hello\",\"status\":\"AVAILABLE\",\"receivedCount\":2}}");
        });

        // A receipt handle is void once its delivery's claim expires; the id names the message for
        // as long as it exists, which is what asking about one after the fact needs.
        Message message = newClient().getMessage("m-1").message();

        assertEquals("get-message", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"messageId\":\"m-1\"");
        assertEquals("hello", message.body());
        assertEquals("queue-ern", message.queueErn());
        assertEquals(2, message.receivedCount());
    }

    @Test
    void sendMessageSignsWithSigV4WhenAccessKeyConfigured() throws Exception {
        String accessKeyId = "AKIDEXAMPLE";
        String secretAccessKey = "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY";

        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"msg-1\"}");
        });

        EuclidEqs sqs = new EuclidEqs(baseUrl(), "unused-token", "eu-central-1", "863459426936", "alice",
                accessKeyId, secretAccessKey, null, null);
        sqs.sendMessage("ern:sqs:eu-central-1:863459426936:queue/test", "hello");

        SignableRequest req = received.get();
        assertTrue(req.header("authorization").startsWith("AWS4-HMAC-SHA256 "));

        Optional<SigV4.VerifyResult> result = SigV4.verify(req,
                id -> id.equals(accessKeyId) ? Optional.of(secretAccessKey) : Optional.empty());
        assertTrue(result.isPresent(), "server-side verification of the client's own signature must succeed");
        assertEquals(accessKeyId, result.get().accessKeyId());
    }

    @Test
    void sendMessageUsesBearerTokenWhenNoAccessKeyConfigured() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"msg-1\"}");
        });

        EuclidEqs sqs = new EuclidEqs(baseUrl(), "my-jwt-token", "eu-central-1", "863459426936", "alice",
                null, null, null, null);
        sqs.sendMessage("ern:sqs:eu-central-1:863459426936:queue/test", "hello");

        assertEquals("Bearer my-jwt-token", received.get().header("authorization"));
    }

    @Test
    void listQueuesUsesDefaultsAndParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"queues\":[{\"name\":\"orders\","
                    + "\"owner\":\"alice\",\"ern\":\"ern:sqs:eu-central-1:863459426936:queue/orders\","
                    + "\"tags\":{\"env\":\"prod\"},\"size\":100,\"delay\":5,\"available\":3,\"delayed\":1,"
                    + "\"invisible\":0,\"visibility\":30,\"maxMessageLength\":1048576,\"maxReceiveCount\":3,"
                    + "\"deadLetterQueueArn\":null,\"priority\":\"MEDIUM\",\"created\":\"2026-01-01\","
                    + "\"modified\":\"2026-01-02\"}],\"total\":1}");
        });

        ListQueueResponse response = newClient().listQueues();
        List<Queue> queues = response.queues();
        assertEquals(1, response.total(), "the server's total must survive rather than be dropped");

        assertEquals("list-queues", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"prefix\":\"\"", "\"pageSize\":10", "\"pageIndex\":0",
                "\"sortColumn\":\"name\"");

        assertEquals(1, queues.size());
        Queue queue = queues.getFirst();
        assertEquals("orders", queue.name());
        assertEquals("ern:sqs:eu-central-1:863459426936:queue/orders", queue.ern());
        assertEquals("prod", queue.tags().get("env"));
        assertEquals(3, queue.available());
        assertEquals(1, queue.delayed());
        assertEquals("MEDIUM", queue.priority());
        assertNullSafe(queue.deadLetterQueueArn());
    }

    @Test
    void getQueueCountAsksListQueuesForOnePageAndReturnsItsTotal() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"queues\":[{\"name\":\"orders\"}],\"total\":23}");
        });

        GetQueueCountResponse response = newClient().getQueueCount("^ord", "regex", true);

        // One queue per page, not none: a page size of zero means "no paging" and would send
        // every queue back just to read the total.
        assertEquals("list-queues", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"prefix\":\"^ord\"", "\"matchType\":\"regex\"",
                "\"pageSize\":1", "\"pageIndex\":0", "\"includeInternal\":true");
        assertEquals(23, response.count());
        assertEquals("^ord", response.prefix());
        assertEquals("regex", response.matchType());
        assertTrue(response.includeInternal());
    }

    @Test
    void getQueueCountWithoutFilterLeavesInternalQueuesOutAndEchoesNoFilter() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"queues\":[],\"total\":5}");
        });

        GetQueueCountResponse response = newClient().getQueueCount();

        assertBodyContains(received.get().body(), "\"prefix\":\"\"", "\"includeInternal\":false");
        assertEquals(5, response.count());
        assertNull(response.prefix());
        assertNull(response.matchType());
        assertFalse(response.includeInternal());
    }

    @Test
    void getQueueCountDefaultsTheEchoedMatchTypeToPrefix() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"queues\":[],\"total\":2}");
        });

        GetQueueCountResponse response = newClient().getQueueCount("ord");

        assertEquals("ord", response.prefix());
        assertEquals("prefix", response.matchType());
        assertEquals(2, response.count());
    }

    @Test
    void getQueueCountRefusesAnAnswerWithoutTotal() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"queues\":[]}");
        });

        assertThrows(EuclidServiceException.class, () -> newClient().getQueueCount());
    }

    @Test
    void listQueuesWithExplicitParameters() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"queues\":[]}");
        });

        List<Queue> queues = newClient().listQueues("ord", 25, 2, "created").queues();

        assertBodyContains(received.get().body(), "\"prefix\":\"ord\"", "\"pageSize\":25", "\"pageIndex\":2",
                "\"sortColumn\":\"created\"");
        assertTrue(queues.isEmpty());
    }

    @Test
    void listMessagesParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messages\":[" + messageJson("msg-1", "rh-1") + "],\"total\":1}");
        });

        ListMessagesResponse response = newClient().listMessages("queue-ern");

        assertEquals("list-messages", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"queueErn\":\"queue-ern\"", "\"pageSize\":10",
                "\"pageIndex\":0", "\"sortColumn\":\"created\"");
        assertEquals(1, response.total());
        assertEquals("msg-1", response.messages().getFirst().messageId());
    }

    @Test
    void createQueueUsesDefaultsAndParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"orders\",\"ern\":\"ern:sqs:eu-central-1:863459426936:queue/orders\"}");
        });

        CreateQueueResponse response = newClient().createQueue("orders");

        assertEquals("create-queue", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"orders\"", "\"visibility\":30", "\"maxRetries\":3",
                "\"maxMessageLength\":1048576", "\"dlqName\":\"\"", "\"delay\":0");
        assertEquals("orders", response.name());
        assertEquals("ern:sqs:eu-central-1:863459426936:queue/orders", response.ern());
    }

    @Test
    void createQueueWithExplicitParameters() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"orders\",\"ern\":\"ern:orders\"}");
        });

        newClient().createQueue("orders", 60, 5, 2048, "orders-dlq", 10);

        assertBodyContains(received.get().body(), "\"visibility\":60", "\"maxRetries\":5", "\"maxMessageLength\":2048",
                "\"dlqName\":\"orders-dlq\"", "\"delay\":10");
    }

    @Test
    void deleteQueueSendsErn() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().deleteQueue("queue-ern");

        assertEquals("delete-queue", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"queue-ern\"");
    }

    @Test
    void getQueueErnParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"ern:sqs:eu-central-1:863459426936:queue/orders\"}");
        });

        GetQueueErnResponse response = newClient().getQueueErn("orders");

        assertEquals("get-queue-ern", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"orders\"");
        assertEquals("ern:sqs:eu-central-1:863459426936:queue/orders", response.ern());
    }

    @Test
    void getQueueMetadataParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"region\":\"eu-central-1\",\"accountId\":\"863459426936\","
                    + "\"owner\":\"alice\",\"nameSpace\":\"default\",\"name\":\"orders\",\"ern\":\"queue-ern\","
                    + "\"size\":42,\"messages\":7}");
        });

        GetQueueMetadataResponse response = newClient().getQueueMetadata("queue-ern");

        assertEquals("get-queue-metadata", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"queue-ern\"");
        assertEquals("orders", response.name());
        assertEquals(42, response.size());
        assertEquals(7, response.messages());
    }

    @Test
    void purgeQueueSendsErn() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().purgeQueue("queue-ern");

        assertEquals("purge-queue", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"queue-ern\"");
    }

    @Test
    void purgeAllQueuesUsesInstanceRegionAndAccountByDefault() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().purgeAllQueues();

        assertEquals("purge-all-queues", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"region\":\"eu-central-1\"", "\"accountId\":\"863459426936\"");
    }

    @Test
    void purgeAllQueuesWithExplicitRegionAndAccount() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().purgeAllQueues("us-east-1", "111111111111");

        assertBodyContains(received.get().body(), "\"region\":\"us-east-1\"", "\"accountId\":\"111111111111\"");
    }

    // The account is what this action has always been scoped to, so the forms that name no
    // namespace have to keep purging every one of them rather than quietly narrowing to the
    // client's own.
    @Test
    void purgeAllQueuesWithoutANamespacePurgesEveryOne() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        new EuclidEqs(baseUrl(), "test-token", "eu-central-1", "863459426936", "alice", null, null, null, "prod")
                .purgeAllQueues();

        assertBodyContains(received.get().body(), "\"nameSpace\":\"\"");
    }

    @Test
    void purgeAllQueuesCanBeRestrictedToOneNamespace() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().purgeAllQueues("eu-central-1", "863459426936", "development");

        assertEquals("purge-all-queues", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"region\":\"eu-central-1\"",
                "\"accountId\":\"863459426936\"", "\"nameSpace\":\"development\"");
    }

    @Test
    void sendMessageWithDefaultsUsesMiddlePriorityAndEmptyAttributes() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"msg-1\"}");
        });

        SendMessageResponse response = newClient().sendMessage("queue-ern", "hello");

        assertEquals("send-message", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"queue-ern\"", "\"body\":\"hello\"",
                "\"attributes\":{}", "\"priority\":\"MEDIUM\"");
        assertEquals("msg-1", response.messageId());
    }

    @Test
    void sendMessageWithAttributesAndPriority() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"msg-1\"}");
        });

        newClient().sendMessage("queue-ern", "hello", Map.of("count", new Variant("long", 5)), "HIGH");

        assertBodyContains(received.get().body(), "\"priority\":\"HIGH\"", "\"count\":{\"type\":\"long\",\"value\":5}");
    }

    @Test
    void receiveMessagesReturnsEmptyWithoutPollingWhenNoneAvailable() throws Exception {
        AtomicInteger receiveMessagesCalls = new AtomicInteger();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            if ("get-message-count".equals(action)) {
                sendResponse(exchange, 200, "{\"ern\":\"queue-ern\",\"available\":0,\"delayed\":0,\"invisible\":0}");
            } else if ("receive-messages".equals(action)) {
                receiveMessagesCalls.incrementAndGet();
                sendResponse(exchange, 200, "{\"messages\":[]}");
            } else {
                sendResponse(exchange, 500, "{\"error\":\"unexpected action " + action + "\"}");
            }
        });

        ReceiveMessagesResponse response = newClient().receiveMessages("queue-ern", 10, 0);

        assertTrue(response.messages().isEmpty());
        assertEquals(0, receiveMessagesCalls.get(), "should short-circuit on the message count instead of polling");
    }

    /**
     * The count is EQS's counter, not the messages, and it can be wrong: one instance holding
     * increments it never wrote while another's decrements were clamped at zero left a queue of
     * 796,171 messages reading 0, and a short-polling parser fetched nothing for most of an hour.
     * A zero is believed only for a while; after that, one real receive asks the messages.
     */
    @Test
    void aCountStuckAtZeroIsNotBelievedForEver() throws Exception {
        AtomicInteger receiveMessagesCalls = new AtomicInteger();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            if ("get-message-count".equals(action)) {
                sendResponse(exchange, 200, "{\"ern\":\"queue-ern\",\"available\":0,\"delayed\":0,\"invisible\":0}");
            } else if ("receive-messages".equals(action)) {
                receiveMessagesCalls.incrementAndGet();
                sendResponse(exchange, 200, "{\"messages\":[" + messageJson("msg-1", "rh-1") + "]}");
            } else {
                sendResponse(exchange, 500, "{\"error\":\"unexpected action " + action + "\"}");
            }
        });
        EuclidEqs client = newClient();
        client.zeroCountTrustNanos = Duration.ofMillis(50).toNanos();

        // Believed at first: the window starts with the first zero.
        assertTrue(client.receiveMessages("queue-ern", 10, 0).messages().isEmpty());
        assertEquals(0, receiveMessagesCalls.get());

        // Past it, the messages are asked for themselves, and they are there.
        Thread.sleep(80);
        ReceiveMessagesResponse response = client.receiveMessages("queue-ern", 10, 0);
        assertEquals(1, receiveMessagesCalls.get());
        assertEquals(1, response.messages().size());

        // And the window starts over: the next zero is believed again.
        assertTrue(client.receiveMessages("queue-ern", 10, 0).messages().isEmpty());
        assertEquals(1, receiveMessagesCalls.get());
    }

    @Test
    void receiveMessagesReturnsMessagesWhenAvailable() throws Exception {
        AtomicReference<SignableRequest> receiveRequest = new AtomicReference<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            if ("get-message-count".equals(action)) {
                sendResponse(exchange, 200, "{\"ern\":\"queue-ern\",\"available\":1,\"delayed\":0,\"invisible\":0}");
            } else if ("receive-messages".equals(action)) {
                receiveRequest.set(captureRequest(exchange));
                sendResponse(exchange, 200, "{\"messages\":[" + messageJson("msg-1", "rh-1") + "]}");
            } else {
                sendResponse(exchange, 500, "{\"error\":\"unexpected action " + action + "\"}");
            }
        });

        ReceiveMessagesResponse response = newClient().receiveMessages("queue-ern", 5, 0);

        assertBodyContains(receiveRequest.get().body(), "\"maxCount\":5", "\"waitTime\":0");
        assertEquals(1, response.messages().size());
        assertEquals("msg-1", response.messages().getFirst().messageId());
        assertEquals("rh-1", response.messages().getFirst().receiptHandle());
        assertEquals("corr-1", response.messages().getFirst().systemAttributes().get("correlationId").value());
        assertEquals(2, response.messages().getFirst().receivedCount());
    }

    @Test
    void receiveMessagesSendsTheWaitToTheServerAndAsksOnce() throws Exception {
        AtomicInteger callCount = new AtomicInteger();
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            callCount.incrementAndGet();
            received.set(captureRequest(exchange));
            // What a server that honoured the wait does: hold the request, then answer empty.
            sleepQuietly(1200);
            sendResponse(exchange, 200, "{\"messages\":[]}");
        });

        ReceiveMessagesResponse response = newClient().receiveMessages("queue-ern", 10, 1);

        assertTrue(response.messages().isEmpty());
        assertEquals(1, callCount.get(), "the waiting is the server's, so one request covers the whole window");
        assertBodyContains(received.get().body(), "\"waitTime\":1");
    }

    @Test
    void receiveMessagesAsksAgainWhenTheServerDeclinesToWait() throws Exception {
        // A server with no long-poll slot free answers at once with whatever is in the queue
        // rather than queueing behind the waiters, so an empty answer arrives with the window
        // barely started. The wait is the caller's, so it has to be seen through.
        AtomicInteger callCount = new AtomicInteger();
        server = startServer(exchange -> {
            if (callCount.getAndIncrement() == 0) {
                sendResponse(exchange, 200, "{\"messages\":[]}");
            } else {
                sendResponse(exchange, 200, "{\"messages\":[" + messageJson("msg-1", "rh-1") + "]}");
            }
        });

        ReceiveMessagesResponse response = newClient().receiveMessages("queue-ern", 10, 5);

        assertTrue(callCount.get() >= 2, "should have asked again after the server answered early");
        assertEquals(1, response.messages().size());
        assertEquals("msg-1", response.messages().getFirst().messageId());
    }

    @Test
    void receiveMessagesBacksOffRatherThanSpinningWhenTheServerNeverWaits() throws Exception {
        AtomicInteger callCount = new AtomicInteger();
        server = startServer(exchange -> {
            callCount.incrementAndGet();
            sendResponse(exchange, 200, "{\"messages\":[]}");
        });

        ReceiveMessagesResponse response = newClient().receiveMessages("queue-ern", 10, 2);

        assertTrue(response.messages().isEmpty());
        // Two seconds at the 500ms backoff is a handful of requests. Without one it would be
        // thousands - a server already short of threads being asked as fast as it can answer.
        assertTrue(callCount.get() <= 6,
                "should have backed off between attempts, but asked " + callCount.get() + " times");
    }

    @Test
    void receiveAllMessagesDrainsMultipleBatches() throws Exception {
        AtomicInteger messageCountCalls = new AtomicInteger();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            if ("get-message-count".equals(action)) {
                long available = messageCountCalls.getAndIncrement() == 0 ? 2 : 0;
                sendResponse(exchange, 200, "{\"ern\":\"queue-ern\",\"available\":" + available + ",\"delayed\":0,\"invisible\":0}");
            } else if ("receive-messages".equals(action)) {
                sendResponse(exchange, 200, "{\"messages\":[" + messageJson("msg-1", "rh-1") + ","
                        + messageJson("msg-2", "rh-2") + "],\"total\":2}");
            } else {
                sendResponse(exchange, 500, "{\"error\":\"unexpected action " + action + "\"}");
            }
        });

        ReceiveMessagesResponse response = newClient().receiveAllMessages("queue-ern");

        assertEquals(List.of("msg-1", "msg-2"), response.messages().stream().map(Message::messageId).toList());
        assertEquals(2, messageCountCalls.get(), "should stop once the count check reports nothing left");
    }

    @Test
    void deleteMessageSendsReceiptHandle() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().deleteMessage("rh-1");

        assertEquals("delete-message", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"receiptHandle\":\"rh-1\"");
    }

    // Deleting by ID reaches a message that was never received - AVAILABLE or DELAYED - which the
    // receipt-handle route cannot, since a handle only exists once a message has been received.
    @Test
    void deleteMessageByIdSendsMessageIdWithNoReceiptHandle() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().deleteMessageById("msg-1");

        assertEquals("delete-message", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"messageId\":\"msg-1\"", "\"receiptHandle\":\"\"");
    }

    @Test
    void createQueueSendsPriority() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"orders\",\"ern\":\"queue-ern\"}");
        });

        newClient().createQueue("orders", 30, 3, 1024, "dlq", 5, "HIGH");

        assertBodyContains(received.get().body(), "\"name\":\"orders\"", "\"priority\":\"HIGH\"",
                "\"dlqName\":\"dlq\"", "\"delay\":5");
    }

    /**
     * The regression this guards against: the builder took an internal flag the record it built
     * had no room for, so {@code internal(true)} was accepted, dropped, and the queue came back
     * visible - with nothing anywhere saying the request had asked for otherwise.
     */
    @Test
    void createQueueSendsTheInternalFlag() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"orders\",\"ern\":\"queue-ern\"}");
        });

        newClient().createQueue("orders", 30, 3, 1024, "", 0, "MEDIUM", true);

        assertBodyContains(received.get().body(), "\"name\":\"orders\"", "\"internal\":true");
    }

    @Test
    void createQueueDefaultsToAVisibleQueue() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"orders\",\"ern\":\"queue-ern\"}");
        });

        newClient().createQueue("orders");

        // An ordinary caller's queue is theirs to see; only euclid's own plumbing asks to be
        // hidden, and it has to ask explicitly.
        assertBodyContains(received.get().body(), "\"internal\":false");
    }

    // The overloads without a priority still have to send one - the queue's default is set at
    // creation and every message inherits it unless send-message overrides it.
    @Test
    void createQueueDefaultsToMiddlePriority() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"orders\",\"ern\":\"queue-ern\"}");
        });

        newClient().createQueue("orders");

        assertBodyContains(received.get().body(), "\"priority\":\"MEDIUM\"");
    }

    @Test
    void listRequestsCarrySortDirection() throws Exception {
        Map<String, String> bodyByAction = new ConcurrentHashMap<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            bodyByAction.put(action, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            sendResponse(exchange, 200, "{\"total\":0,\"queues\":[],\"messages\":[]}");
        });

        EuclidEqs eqs = newClient();
        eqs.listQueues("", 10, 0, "name", "desc");
        eqs.listMessages("queue-ern", 10, 0, "created", "desc");

        assertBodyContains(bodyByAction.get("list-queues"), "\"sortDirection\":\"desc\"");
        assertBodyContains(bodyByAction.get("list-messages"), "\"sortDirection\":\"desc\"");
    }

    // The overloads without a direction have to keep sending one rather than dropping the field.
    @Test
    void listRequestsDefaultToAscending() throws Exception {
        Map<String, String> bodyByAction = new ConcurrentHashMap<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            bodyByAction.put(action, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            sendResponse(exchange, 200, "{\"total\":0,\"queues\":[],\"messages\":[]}");
        });

        EuclidEqs eqs = newClient();
        eqs.listQueues();
        eqs.listMessages("queue-ern");

        assertBodyContains(bodyByAction.get("list-queues"), "\"sortDirection\":\"asc\"");
        assertBodyContains(bodyByAction.get("list-messages"), "\"sortDirection\":\"asc\"");
    }

    @Test
    void getQueueErnParsesTheResolvedName() throws Exception {
        server = startServer(exchange -> {
            captureRequest(exchange);
            sendResponse(exchange, 200, "{\"name\":\"orders\",\"ern\":\"queue-ern\"}");
        });

        GetQueueErnResponse response = newClient().getQueueErn("orders");

        assertEquals("orders", response.name());
        assertEquals("queue-ern", response.ern());
    }

    @Test
    void getMessageCountParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"queue-ern\",\"available\":3,\"delayed\":2,\"invisible\":1,\"total\":6}");
        });

        GetMessageCountResponse response = newClient().getMessageCount("queue-ern");

        assertEquals("get-message-count", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"queue-ern\"");
        assertEquals(3, response.available());
        assertEquals(2, response.delayed());
        assertEquals(1, response.invisible());
        // The server sends the total rather than the client re-deriving it from the three counts.
        assertEquals(6, response.total());
    }

    @Test
    void setVisibilitySendsMessageIdAndVisibility() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().setVisibility("msg-1", 45);

        assertEquals("set-message-visibility", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"messageId\":\"msg-1\"", "\"visibility\":45");
    }

    @Test
    void getMessageAttributeParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"msg-1\",\"name\":\"count\","
                    + "\"value\":{\"type\":\"long\",\"value\":5}}");
        });

        GetMessageAttributeResponse response = newClient().getMessageAttribute("msg-1", "count");

        assertEquals("get-message-attribute", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"messageId\":\"msg-1\"", "\"name\":\"count\"");
        assertEquals("count", response.name());
        assertEquals("long", response.value().type());
        assertEquals("5", response.value().value());
    }

    @Test
    void getMessageMetadataParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"msg-1\",\"queueErn\":\"queue-ern\","
                    + "\"receiptHandle\":\"rh-1\",\"status\":\"VISIBLE\",\"priority\":\"MEDIUM\",\"size\":11,"
                    + "\"receivedCount\":2,\"visibilityTimeout\":30,\"contentType\":\"text/plain\","
                    + "\"created\":\"2026-01-01\",\"modified\":\"2026-01-02\"}");
        });

        GetMessageMetadataResponse response = newClient().getMessageMetadata("msg-1");

        assertEquals("get-message-metadata", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"messageId\":\"msg-1\"");
        assertEquals("queue-ern", response.queueErn());
        assertEquals("VISIBLE", response.status());
        assertEquals(2, response.receivedCount());
        assertEquals(30, response.visibilityTimeout());
    }

    @Test
    void updateMessageBodyParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"msg-1\",\"queueErn\":\"ern:eqs:queue:orders\","
                    + "\"size\":25,\"previousSize\":10,\"contentType\":\"text/plain\"}");
        });

        UpdateMessageBodyResponse response = newClient().updateMessageBody("msg-1", "0123456789012345678901234");

        assertEquals("update-message-body", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"messageId\":\"msg-1\"",
                "\"body\":\"0123456789012345678901234\"");
        assertEquals("msg-1", response.messageId());
        assertEquals("ern:eqs:queue:orders", response.queueErn());
        assertEquals(25, response.size());
        // The size it replaced, which is the one thing a caller cannot go back and check.
        assertEquals(10, response.previousSize());
        assertEquals("text/plain", response.contentType());
    }

    @Test
    void setMessageAttributeParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"msg-1\",\"name\":\"count\","
                    + "\"value\":{\"type\":\"long\",\"value\":5}}");
        });

        GetMessageAttributeResponse response = newClient().setMessageAttribute("msg-1", "count", new Variant("long", 5));

        assertEquals("set-message-attribute", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"messageId\":\"msg-1\"", "\"key\":\"count\"",
                "\"value\":{\"type\":\"long\",\"value\":5}");
        assertEquals("count", response.name());
        assertEquals("5", response.value().value());
    }

    @Test
    void addQueueTagSendsErnKeyAndValue() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().addQueueTag("queue-ern", "env", "prod");

        assertEquals("add-queue-tag", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"queue-ern\"", "\"key\":\"env\"", "\"value\":\"prod\"");
    }

    @Test
    void setQueueTagSendsErnKeyAndValue() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().setQueueTag("queue-ern", "env", "staging");

        assertEquals("set-queue-tag", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"queue-ern\"", "\"key\":\"env\"", "\"value\":\"staging\"");
    }

    @Test
    void deleteQueueTagSendsErnAndKey() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().deleteQueueTag("queue-ern", "env");

        assertEquals("delete-queue-tag", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"queue-ern\"", "\"key\":\"env\"");
    }

    @Test
    void nonSuccessResponseThrowsEuclidServiceException() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 500, "{\"error\":\"boom\"}"));

        EuclidEqs sqs = newClient();
        EuclidServiceException exception =
                assertThrows(EuclidServiceException.class, () -> sqs.createQueue("orders"));

        assertEquals("eqs", exception.service());
        assertEquals("create-queue", exception.action());
        assertEquals(500, exception.statusCode());
        assertTrue(exception.responseBody().contains("boom"));
    }

    @Test
    void createQueueSendsNamespaceHeaderWhenConfigured() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"orders\",\"ern\":\"ern:orders\"}");
        });

        new EuclidEqs(baseUrl(), "test-token", "eu-central-1", "863459426936", "alice", null, null, null, "prod")
                .createQueue("orders");

        assertEquals("prod", received.get().header("x-euclid-namespace"));
    }

    @Test
    void createQueueOmitsNamespaceHeaderWhenUnset() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"orders\",\"ern\":\"ern:orders\"}");
        });

        newClient().createQueue("orders");

        assertEquals("", received.get().header("x-euclid-namespace"));
    }

    @Test
    void stopQueueSendsStopActionAndParsesStatus() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"queue-ern\",\"status\":\"STOPPED\",\"available\":7}");
        });

        QueueStatusResponse response = newClient().stopQueue("queue-ern");

        assertEquals("stop-queue", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"queue-ern\"");
        assertEquals("queue-ern", response.ern());
        assertEquals("STOPPED", response.status());
        assertEquals(7, response.available());
    }

    @Test
    void startQueueSendsStartActionAndParsesStatus() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"queue-ern\",\"status\":\"AVAILABLE\",\"available\":0}");
        });

        QueueStatusResponse response = newClient().startQueue("queue-ern");

        assertEquals("start-queue", received.get().header("x-euclid-action"));
        assertEquals("AVAILABLE", response.status());
    }

    @Test
    void stopQueueSurfacesErrorResponse() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 404, "{\"message\":\"Queue not found\"}"));

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().stopQueue("missing-ern"));

        assertEquals(404, exception.statusCode());
    }

    @Test
    void setQueueVisibilitySendsErnAndVisibility() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"queue-ern\",\"visibility\":90}");
        });

        SetQueueVisibilityResponse response = newClient().setQueueVisibility("queue-ern", 90);

        assertEquals("set-queue-visibility", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"queue-ern\"", "\"visibility\":90");
        assertEquals(90, response.visibility());
    }

    @Test
    void setQueueDelaySendsErnAndDelay() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"queue-ern\",\"delay\":45}");
        });

        SetQueueDelayResponse response = newClient().setQueueDelay("queue-ern", 45);

        assertEquals("set-queue-delay", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"queue-ern\"", "\"delay\":45");
        assertEquals(45, response.delay());
    }

    @Test
    void setQueueDelaySurfacesADelayOutOfRange() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 400, "{\"error\":\"Delay must be between 0 and 900 seconds\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().setQueueDelay("queue-ern", 901));

        assertEquals("eqs", exception.service());
        assertEquals("set-queue-delay", exception.action());
        assertEquals(400, exception.statusCode());
    }

    @Test
    void setQueueMaxMessageLengthSendsErnAndLimit() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"queue-ern\",\"maxMessageLength\":262144,"
                    + "\"effectiveMaxMessageLength\":262144}");
        });

        SetQueueMaxMessageLengthResponse response = newClient().setQueueMaxMessageLength("queue-ern", 262144);

        assertEquals("set-queue-max-message-length", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"queue-ern\"", "\"maxMessageLength\":262144");
        assertEquals(262144, response.maxMessageLength());
        assertEquals(262144, response.effectiveMaxMessageLength());
    }

    // Zero is not "accept nothing" but "carry no limit of your own", and the effective figure is
    // the only thing that says what a send is then measured against.
    @Test
    void setQueueMaxMessageLengthZeroReportsTheDefaultAsEffective() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"queue-ern\",\"maxMessageLength\":0,"
                    + "\"effectiveMaxMessageLength\":1048576}");
        });

        SetQueueMaxMessageLengthResponse response = newClient().setQueueMaxMessageLength("queue-ern", 0);

        assertBodyContains(received.get().body(), "\"maxMessageLength\":0");
        assertEquals(0, response.maxMessageLength());
        assertEquals(1048576, response.effectiveMaxMessageLength());
    }

    // A server from before this action reports no effective figure; resolving it the way the server
    // would beats answering zero, which would read as "this queue accepts nothing".
    @Test
    void setQueueMaxMessageLengthResolvesAMissingEffectiveFigure() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"ern\":\"queue-ern\",\"maxMessageLength\":0}");
        });

        assertEquals(1048576, newClient().setQueueMaxMessageLength("queue-ern", 0).effectiveMaxMessageLength());
    }

    @Test
    void setQueueMaxMessageLengthSurfacesANegativeLimit() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 400, "{\"error\":\"maxMessageLength cannot be negative\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().setQueueMaxMessageLength("queue-ern", -1));

        assertEquals("set-queue-max-message-length", exception.action());
        assertEquals(400, exception.statusCode());
    }

    @Test
    void setQueueMaxRetriesSendsErnAndLimit() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"queue-ern\",\"maxRetries\":5}");
        });

        SetQueueMaxRetriesResponse response = newClient().setQueueMaxRetries("queue-ern", 5);

        assertEquals("set-queue-max-retries", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"queue-ern\"", "\"maxRetries\":5");
        assertEquals("queue-ern", response.ern());
        assertEquals(5, response.maxRetries());
    }

    @Test
    void setQueueMaxRetriesSurfacesAnOutOfRangeLimit() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 400, "{\"error\":\"maxRetries must be between 1 and 1000\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().setQueueMaxRetries("queue-ern", 0));

        assertEquals("set-queue-max-retries", exception.action());
        assertEquals(400, exception.statusCode());
    }

    // New enforcement: the server now measures the body against the queue's limit.
    @Test
    void sendMessageSurfacesABodyOverTheQueueLimit() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 400, "{\"error\":\"message is 2000 bytes, and this queue accepts 1024\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().sendMessage("queue-ern", "x".repeat(2000)));

        assertEquals("send-message", exception.action());
        assertEquals(400, exception.statusCode());
    }

    @Test
    void redriveDlqWithoutTargetReturnsEveryMessageToItsOwnQueue() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"dlq-ern\",\"messages\":5,\"remaining\":0,"
                    + "\"targets\":[{\"queueErn\":\"orders-ern\",\"messages\":3},"
                    + "{\"queueErn\":\"invoices-ern\",\"messages\":2}]}");
        });

        RedriveDlqResponse response = newClient().redriveDlq("dlq-ern");

        assertEquals("redrive-dlq", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"dlq-ern\"", "\"targetErn\":\"\"");
        assertEquals(5, response.messages());
        assertEquals(0, response.remaining());
        assertEquals(2, response.targets().size());
        assertEquals("orders-ern", response.targets().getFirst().queueErn());
        assertEquals(3, response.targets().getFirst().messages());
        assertNullSafe(response.note());
    }

    @Test
    void redriveDlqWithTargetCarriesTheTargetAndTheNoteForWhatIsLeft() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"dlq-ern\",\"messages\":1,\"remaining\":2,"
                    + "\"targets\":[{\"queueErn\":\"orders-ern\",\"messages\":1}],"
                    + "\"note\":\"Messages remain in the dead letter queue\"}");
        });

        RedriveDlqResponse response = newClient().redriveDlq("dlq-ern", "orders-ern");

        assertBodyContains(received.get().body(), "\"targetErn\":\"orders-ern\"");
        assertEquals(2, response.remaining());
        assertEquals("Messages remain in the dead letter queue", response.note());
    }

    @Test
    void redriveDlqToleratesAResponseWithoutTargets() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 200,
                "{\"ern\":\"dlq-ern\",\"messages\":0,\"remaining\":0}"));

        RedriveDlqResponse response = newClient().redriveDlq("dlq-ern");

        assertTrue(response.targets().isEmpty());
    }

    private EuclidEqs newClient() {
        return new EuclidEqs(baseUrl(), "test-token", "eu-central-1", "863459426936", "alice", null, null, null, null);
    }

    private static String messageJson(String messageId, String receiptHandle) {
        return "{\"ern\":\"msg-ern\",\"queueErn\":\"queue-ern\",\"messageId\":\"" + messageId + "\","
                + "\"status\":\"VISIBLE\",\"priority\":\"MEDIUM\",\"body\":\"hello\","
                + "\"receiptHandle\":\"" + receiptHandle + "\",\"receivedCount\":2,\"attributes\":{},"
                + "\"systemAttributes\":{\"correlationId\":{\"type\":\"string\",\"value\":\"corr-1\"}},"
                + "\"lastReceived\":null,\"created\":\"2026-01-01\",\"modified\":\"2026-01-02\"}";
    }

    private static void assertBodyContains(String body, String... fragments) {
        for (String fragment : fragments) {
            assertTrue(body.contains(fragment), "expected body to contain " + fragment + " but was " + body);
        }
    }

    private static void assertNullSafe(String value) {
        assertFalse(value != null && !value.isEmpty(), "expected null/empty but was " + value);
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

    /** Stands in for a server that holds a long poll open for the window it was asked for. */
    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void sendResponse(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
    @Test
    void existsQueueAnswersTrueWhenTheErnResolves() throws Exception {
        server = startServer(exchange ->
                sendResponse(exchange, 200, "{\"ern\":\"ern:eqs:x:1:dev:queue:orders\"}"));

        assertTrue(newClient().existsQueue("orders"));
    }

    @Test
    void existsQueueAnswersFalseOnlyForA404() throws Exception {
        server = startServer(exchange ->
                sendResponse(exchange, 404, "{\"error\":\"Queue not found, name: nope\"}"));

        assertFalse(newClient().existsQueue("nope"));
    }

    @Test
    void existsQueueThrowsWhenItCouldNotTell() throws Exception {
        // The third answer, and the reason this is not a two-state method. A caller that got false
        // from an expired session would delete and recreate a queue that was there all along, so
        // anything that is not a 404 has to be thrown rather than answered.
        for (int status : new int[] {401, 403, 500}) {
            server = startServer(exchange -> sendResponse(exchange, status, "{\"error\":\"not today\"}"));

            EuclidEqs eqs = newClient();
            EuclidServiceException exception =
                    assertThrows(EuclidServiceException.class, () -> eqs.existsQueue("orders"));
            assertEquals(status, exception.statusCode());

            server.stop(0);
        }
    }

    @Test
    void deleteQueueIfEmptyAsksTheServerToRefuseAQueueInUse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 409, "{\"error\":\"Queue is not empty: 3 message(s) remain.\"}");
        });

        EuclidEqs eqs = newClient();
        EuclidServiceException exception =
                assertThrows(EuclidServiceException.class, () -> eqs.deleteQueue("queue-ern", true));

        assertEquals(409, exception.statusCode());
        assertEquals("delete-queue", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"queue-ern\"", "\"ifEmpty\":true");
    }

    @Test
    void deleteQueueWithoutIfEmptyStaysUnconditional() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().deleteQueue("queue-ern");

        assertBodyContains(received.get().body(), "\"ifEmpty\":false");
    }

    @Test
    void purgeQueueAsyncReportsWhatWasThereWhenAccepted() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 202, "{\"ern\":\"queue-ern\",\"async\":true,\"messages\":796171}");
        });

        PurgeQueueResponse response = newClient().purgeQueue("queue-ern", true);

        assertEquals("purge-queue", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"queue-ern\"", "\"async\":true");
        assertEquals("queue-ern", response.ern());
        assertTrue(response.async());
        assertEquals(796171L, response.messages());
    }

    @Test
    void purgeQueueInlineReadsAnEmptyAnswerAsDone() throws Exception {
        // A server from before purge-queue answered with a body says nothing at all; that purge was
        // inline by definition, and the queue asked about is the one it was.
        server = startServer(exchange -> sendResponse(exchange, 200, ""));

        PurgeQueueResponse response = newClient().purgeQueue("queue-ern", false);

        assertEquals("queue-ern", response.ern());
        assertFalse(response.async());
        assertEquals(0L, response.messages());
    }

    @Test
    void listQueuesCarriesTheMatchType() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"queues\":[{\"name\":\"orders-dlq\",\"ern\":\"q\",\"status\":\"STOPPED\","
                    + "\"internal\":true}],\"total\":1}");
        });

        ListQueueResponse response = newClient().listQueues(ListQueueRequest.builder()
                .prefix("-dlq").matchType("endsWith").includeInternal(true).build());

        assertEquals("list-queues", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"prefix\":\"-dlq\"", "\"matchType\":\"endsWith\"",
                "\"includeInternal\":true");
        Queue queue = response.queues().getFirst();
        assertEquals("STOPPED", queue.status());
        assertTrue(queue.internal());
    }

    @Test
    void listQueuesLeavesTheMatchTypeToTheServerByDefault() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"queues\":[{\"name\":\"orders\",\"ern\":\"q\"}],\"total\":1}");
        });

        ListQueueResponse response = newClient().listQueues();

        assertBodyContains(received.get().body(), "\"matchType\":\"\"");
        assertFalse(response.queues().getFirst().internal());
    }

    @Test
    void listMessagesCarriesTheBodyFilter() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messages\":[" + messageJson("msg-7", "rh-7") + "],\"total\":1}");
        });

        ListMessagesResponse response = newClient().listMessages(ListMessagesRequest.builder()
                .queueErn("queue-ern").prefix("FAILED|ERROR").matchType("regex")
                .pageSize(25).pageIndex(1).sortColumn("modified").sortDirection("desc").build());

        assertEquals("list-messages", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"queueErn\":\"queue-ern\"", "\"prefix\":\"FAILED|ERROR\"",
                "\"matchType\":\"regex\"", "\"pageSize\":25", "\"pageIndex\":1", "\"sortColumn\":\"modified\"",
                "\"sortDirection\":\"desc\"");
        assertEquals(1, response.total());
        assertEquals("msg-7", response.messages().getFirst().messageId());
    }

    @Test
    void listMessagesSendsNoBodyFilterByDefault() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messages\":[],\"total\":0}");
        });

        newClient().listMessages("queue-ern", 10, 0, "created", "asc");

        assertBodyContains(received.get().body(), "\"prefix\":\"\"", "\"matchType\":\"\"");
    }

    @Test
    void listMessagesRequestKeepsTheUnfilteredConstructor() {
        ListMessagesRequest request = new ListMessagesRequest("queue-ern", 5, 2, "created", "asc");

        assertEquals("", request.prefix());
        assertEquals("", request.matchType());
        assertEquals(5, request.pageSize());
        assertEquals(2, request.pageIndex());
    }

    @Test
    void listMessagesWithFilterFailsOnHttpError() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 400, "{\"error\":\"bad regex\"}"));

        EuclidServiceException ex = assertThrows(EuclidServiceException.class, () -> newClient().listMessages(
                ListMessagesRequest.builder().queueErn("queue-ern").prefix("(").matchType("regex").build()));

        assertEquals(400, ex.statusCode());
    }

    @Test
    void sendMessageCarriesSystemAttributesApartFromTheCallersOwn() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"messageId\":\"m-2\"}");
        });

        SendMessageResponse response = newClient().sendMessage("queue-ern", "hello",
                Map.of("kind", new Variant("string", "reply")),
                Map.of("correlationId", new Variant("string", "corr-1")), "HIGH");

        assertEquals("m-2", response.messageId());
        assertBodyContains(received.get().body(),
                "\"attributes\":{\"kind\":{\"type\":\"string\",\"value\":\"reply\"}}",
                "\"systemAttributes\":{\"correlationId\":{\"type\":\"string\",\"value\":\"corr-1\"}}",
                "\"priority\":\"HIGH\"");
    }

}
