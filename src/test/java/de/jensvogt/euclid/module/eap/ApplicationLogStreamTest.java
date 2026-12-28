package de.jensvogt.euclid.module.eap;

import com.fasterxml.jackson.databind.JsonNode;
import de.jensvogt.euclid.auth.SigV4;
import de.jensvogt.euclid.auth.SignableRequest;
import de.jensvogt.euclid.dto.eap.ApplicationLogsResponse;
import de.jensvogt.euclid.dto.eap.LogsSubscribeRequest;
import de.jensvogt.euclid.dto.eap.model.LogBatch;
import de.jensvogt.euclid.dto.eap.model.LogEntry;
import de.jensvogt.euclid.dto.eap.model.LogsAck;
import de.jensvogt.euclid.exception.EuclidServiceException;
import de.jensvogt.euclid.testutil.FakeGatewayServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Confirms the application-logs relay client speaks the protocol euclid-cli's {@code eap logs}
 * does: an authenticated, namespaced handshake, one {@code logs-subscribe} frame, and then
 * {@code logs-ack}, {@code log}, {@code lag} and {@code error} frames read the way
 * {@code WsFrame::BuildLogsAckFrame()}/{@code BuildLogFrame()} write them. {@link EuclidEap#tailLogs}
 * is held to the CLI's rules for when a backlog is complete: every available instance has sent
 * {@code backlogEnd}, an instance whose node is not connected is not waited for, and silence ends
 * the call rather than hanging it.
 */
class ApplicationLogStreamTest {

    @Test
    void tailLogsSubscribesAndCollectsEveryAvailableInstancesBacklog() throws Exception {
        try (FakeGatewayServer server = new FakeGatewayServer((headers, body) -> "{}")) {
            CompletableFuture<JsonNode> subscribe = answer(server, frame -> List.of(
                    ack(frame, "{\"instanceId\":\"billing-0\",\"node\":\"\",\"host\":\"mgr\",\"available\":true},"
                            + "{\"instanceId\":\"billing-1\",\"node\":\"worker-1\",\"host\":\"w1\",\"available\":true},"
                            + "{\"instanceId\":\"billing-2\",\"node\":\"worker-2\",\"host\":\"w2\",\"available\":false}"),
                    logFrame("billing-0", true, false, entry("info", "started")),
                    logFrame("billing-1", true, true, entry("error", "boom")),
                    "{\"type\":\"lag\",\"dropped\":3}",
                    logFrame("billing-0", true, true, entry("warning", "slow"))));

            ApplicationLogsResponse response = newClient(server, null, null).tailLogs(LogsSubscribeRequest.builder()
                    .applicationId("billing").lines(50).build(), Duration.ofSeconds(5));

            JsonNode sent = subscribe.get(5, TimeUnit.SECONDS);
            assertEquals("logs-subscribe", sent.path("type").asText());
            assertEquals("billing", sent.path("applicationId").asText());
            assertEquals("", sent.path("instanceId").asText());
            assertEquals(50, sent.path("lines").asLong());
            assertTrue(sent.path("id").asText().startsWith("logs-"));

            Map<String, String> handshake = server.awaitHandshake(5);
            assertEquals("Bearer test-token", handshake.get("authorization"));
            // The gateway resolves the application in the session's namespace.
            assertEquals("payments", handshake.get("x-euclid-namespace"));

            assertEquals("billing", response.applicationId());
            assertEquals(3, response.targets().size());
            assertEquals(3, response.batches().size());
            assertEquals(3, response.dropped());
            assertEquals(List.of("started", "slow"),
                    response.entries("billing-0").stream().map(LogEntry::message).toList());
            assertEquals("error", response.entries("billing-1").getFirst().level());
            // Not waited for, but reported - the CLI's "not connected to the gateway; skipped".
            assertEquals(List.of("billing-2"), response.skipped().stream().map(t -> t.instanceId()).toList());
        }
    }

    @Test
    void tailLogsReturnsAtOnceForAnApplicationWithNoInstances() throws Exception {
        try (FakeGatewayServer server = new FakeGatewayServer((headers, body) -> "{}")) {
            answer(server, frame -> List.of(ack(frame, "")));

            ApplicationLogsResponse response = newClient(server, null, null).tailLogs(LogsSubscribeRequest.builder()
                    .applicationId("billing").build(), Duration.ofSeconds(5));

            assertTrue(response.targets().isEmpty());
            assertTrue(response.batches().isEmpty());
        }
    }

    @Test
    void tailLogsSurfacesARefusedSubscriptionAsAServiceException() throws Exception {
        try (FakeGatewayServer server = new FakeGatewayServer((headers, body) -> "{}")) {
            answer(server, frame -> List.of("{\"type\":\"error\",\"id\":\"" + frame.path("id").asText()
                    + "\",\"status\":403,\"error\":\"Administrator privileges required\","
                    + "\"message\":\"Administrator privileges required\"}"));

            EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                    () -> newClient(server, null, null).tailLogs(LogsSubscribeRequest.builder()
                            .applicationId("billing").build(), Duration.ofSeconds(5)));

            assertEquals(403, exception.statusCode());
            assertTrue(exception.getMessage().contains("Administrator privileges required"), exception.getMessage());
        }
    }

    // A node that stops answering mid-backlog must end the call after the timeout, not hang it.
    @Test
    void tailLogsTimesOutWhenABacklogNeverEnds() throws Exception {
        try (FakeGatewayServer server = new FakeGatewayServer((headers, body) -> "{}")) {
            answer(server, frame -> List.of(
                    ack(frame, "{\"instanceId\":\"billing-0\",\"node\":\"\",\"host\":\"mgr\",\"available\":true}"),
                    logFrame("billing-0", true, false, entry("info", "partial"))));

            IOException exception = assertThrows(IOException.class,
                    () -> newClient(server, null, null).tailLogs(LogsSubscribeRequest.builder()
                            .applicationId("billing").build(), Duration.ofMillis(500)));

            assertTrue(exception.getMessage().contains("timed out"), exception.getMessage());
        }
    }

    @Test
    void streamLogsDeliversBacklogLiveOutputAndLagToTheListener() throws Exception {
        try (FakeGatewayServer server = new FakeGatewayServer((headers, body) -> "{}")) {
            answer(server, frame -> List.of(
                    ack(frame, "{\"instanceId\":\"billing-0\",\"node\":\"\",\"host\":\"mgr\"}"),
                    logFrame("billing-0", true, true, entry("info", "old")),
                    "{\"type\":\"some-future-frame\"}",
                    "{\"type\":\"lag\",\"dropped\":2}",
                    logFrame("billing-0", false, false, entry("debug", "new"))));

            AtomicReference<LogsAck> ack = new AtomicReference<>();
            List<LogBatch> batches = new CopyOnWriteArrayList<>();
            AtomicLong dropped = new AtomicLong();
            AtomicInteger closes = new AtomicInteger();
            CountDownLatch live = new CountDownLatch(1);
            ApplicationLogListener listener = new ApplicationLogListener() {
                @Override
                public void onAck(LogsAck received) {
                    ack.set(received);
                }

                @Override
                public void onLog(LogBatch batch) {
                    batches.add(batch);
                    if (!batch.backlog()) {
                        live.countDown();
                    }
                }

                @Override
                public void onLag(long count) {
                    dropped.addAndGet(count);
                }

                @Override
                public void onClosed(int statusCode, String reason) {
                    closes.incrementAndGet();
                }
            };

            ApplicationLogStream stream = newClient(server, null, null).streamLogs(LogsSubscribeRequest.builder()
                    .applicationId("billing").instanceId("billing-0").build(), listener);
            assertTrue(live.await(5, TimeUnit.SECONDS), "live output never arrived");

            assertEquals("sub-1", stream.subscription());
            // A gateway that predates "available" only listed instances it could stream.
            assertTrue(ack.get().targets().getFirst().available());
            assertEquals(2, batches.size());
            assertTrue(batches.get(0).backlogEnd());
            assertFalse(batches.get(1).backlog());
            assertEquals("new", batches.get(1).entries().getFirst().message());
            assertEquals(2, dropped.get());

            stream.close();
            stream.close();
            assertEquals(1, closes.get(), "onClosed must be called exactly once");
        }
    }

    @Test
    void streamLogsSignsTheHandshakeWithSigV4WhenAccessKeyConfigured() throws Exception {
        String accessKeyId = "AKIDEXAMPLE";
        String secretAccessKey = "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY";

        try (FakeGatewayServer server = new FakeGatewayServer((headers, body) -> "{}")) {
            ApplicationLogStream stream = newClient(server, accessKeyId, secretAccessKey).streamLogs(
                    LogsSubscribeRequest.builder().applicationId("billing").build(), new ApplicationLogListener() {
                    });
            Map<String, String> headers = server.awaitHandshake(5);
            stream.close();

            assertTrue(headers.get("authorization").startsWith("AWS4-HMAC-SHA256 "));
            assertEquals("gateway", headers.get("x-euclid-target"));
            SignableRequest req = new SignableRequest("GET", "/");
            headers.forEach(req::header);
            Optional<SigV4.VerifyResult> result = SigV4.verify(req,
                    id -> id.equals(accessKeyId) ? Optional.of(secretAccessKey) : Optional.empty());
            assertTrue(result.isPresent(), "server-side verification of the client's own handshake signature must succeed");
        }
    }

    @Test
    void subscribeFrameSendsANegativeBacklogAsNone() throws Exception {
        String frame = ApplicationLogStream.subscribeFrame(new LogsSubscribeRequest("billing", null, -5));

        assertTrue(frame.contains("\"lines\":0"), frame);
        assertTrue(frame.contains("\"instanceId\":\"\""), frame);
    }

    @Test
    void streamLogsRequiresAnApplication() {
        assertThrows(IllegalArgumentException.class, () -> new EuclidEap("http://localhost:1", "t", null, null, null,
                null, null, null, null).streamLogs(LogsSubscribeRequest.builder().build(), new ApplicationLogListener() {
        }));
    }

    @Test
    void logEntryFiltersByLevel() {
        LogEntry warning = new LogEntry("2026-12-20T02:00:00.000Z", "warning", "stdout", "slow");

        assertTrue(warning.atLeast("info"));
        assertTrue(warning.atLeast("WARNING"));
        assertFalse(warning.atLeast("error"));
        assertTrue(warning.atLeast(null));
        assertTrue(warning.atLeast("verbose"), "an unknown minimum keeps everything");
        assertTrue(new LogEntry("t", "", "stdout", "m").atLeast("fatal"), "an unknown level is kept");
    }

    /**
     * Answers the client's next frame with {@code reply}'s frames, on a thread of its own, the way
     * the gateway answers a logs-subscribe.
     */
    private static CompletableFuture<JsonNode> answer(FakeGatewayServer server,
                                                      java.util.function.Function<JsonNode, List<String>> reply) {
        CompletableFuture<JsonNode> received = new CompletableFuture<>();
        Thread thread = new Thread(() -> {
            try {
                JsonNode frame = server.awaitClientFrame(5);
                received.complete(frame);
                for (String out : reply.apply(frame)) {
                    server.sendRawFrame(out);
                }
            } catch (Exception e) {
                received.completeExceptionally(e);
            }
        });
        thread.setDaemon(true);
        thread.start();
        return received;
    }

    private static String ack(JsonNode subscribe, String targets) {
        return "{\"type\":\"logs-ack\",\"id\":\"" + subscribe.path("id").asText() + "\",\"subscription\":\"sub-1\","
                + "\"applicationId\":\"" + subscribe.path("applicationId").asText() + "\",\"targets\":[" + targets + "]}";
    }

    private static String logFrame(String instanceId, boolean backlog, boolean backlogEnd, String entries) {
        return "{\"type\":\"log\",\"subscription\":\"sub-1\",\"applicationId\":\"billing\",\"instanceId\":\""
                + instanceId + "\",\"node\":\"\",\"host\":\"mgr\",\"backlog\":" + backlog + ",\"backlogEnd\":"
                + backlogEnd + ",\"entries\":[" + entries + "]}";
    }

    private static String entry(String level, String message) {
        return "{\"timestamp\":\"2026-12-20T02:00:00.000Z\",\"level\":\"" + level + "\",\"stream\":\"stdout\","
                + "\"message\":\"" + message + "\"}";
    }

    private static EuclidEap newClient(FakeGatewayServer server, String accessKeyId, String secretAccessKey) {
        return new EuclidEap("http://localhost:" + server.port(), "test-token", "eu-central-1", "863459426936",
                "alice", accessKeyId, secretAccessKey, null, "payments");
    }
}
