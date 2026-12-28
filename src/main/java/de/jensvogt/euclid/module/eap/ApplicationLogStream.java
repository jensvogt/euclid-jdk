package de.jensvogt.euclid.module.eap;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import de.jensvogt.euclid.dto.eap.LogsSubscribeRequest;
import de.jensvogt.euclid.dto.eap.model.LogBatch;
import de.jensvogt.euclid.dto.eap.model.LogEntry;
import de.jensvogt.euclid.dto.eap.model.LogTarget;
import de.jensvogt.euclid.dto.eap.model.LogsAck;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * One application's output, streamed live over the gateway's websocket - the client end of the
 * gateway's log relay ({@code GatewayLogHub}), and what {@code euclid eap logs --follow} reads.
 * Obtained from {@link EuclidEap#streamLogs}.
 * <p>
 * Logs travel over the websocket rather than HTTP because there is no HTTP action for them: what is
 * asked for is a stream, and an instance on a worker node is reached through the connection that
 * node keeps open to the gateway, which only the gateway can relay. The protocol is the CLI's: a
 * {@code logs-subscribe} frame naming the application, optionally one instance, and how many lines
 * of backlog; a {@code logs-ack} listing the instances covered; then {@code log} frames, each a
 * batch from one instance, until the socket closes.
 * <p>
 * One stream carries one subscription, and closing it is how the subscription ends - the gateway
 * drops a session's subscriptions with its socket, so there is no separate unsubscribe to forget.
 * Unlike {@link de.jensvogt.euclid.ws.EuclidEventStream} it does not reconnect: a new subscription
 * would send every instance's backlog again, which a viewer would show as the same lines twice.
 * A dropped connection is reported with {@link ApplicationLogListener#onClosed} and the caller
 * decides whether to open another.
 * <p>
 * A keepalive ping goes out every {@link #PING_INTERVAL}, since an application that writes nothing
 * would otherwise leave the connection idle long enough for the gateway's idle timeout to close it.
 */
public final class ApplicationLogStream implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(ApplicationLogStream.class.getName());

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /**
     * How often a ping goes out. Comfortably inside the gateway's
     * {@code euclid.gateway.websocket.idle-timeout-seconds} (300 by default), and the same interval
     * the event stream uses.
     */
    static final Duration PING_INTERVAL = Duration.ofSeconds(60);

    /**
     * How long a single send - the subscribe frame, a ping, the close - may take before it is given
     * up on.
     */
    private static final Duration SEND_TIMEOUT = Duration.ofSeconds(3);

    /**
     * Receives the frames, on the websocket's reading thread.
     */
    private final ApplicationLogListener listener;

    /**
     * Serializes sends: {@link WebSocket} refuses a send while another is still in progress, and the
     * keepalive runs on a thread of its own.
     */
    private final Object sendLock = new Object();

    /**
     * Set once {@link ApplicationLogListener#onClosed} has been called, so it is called only once
     * whichever of a local close, a remote close or a failure comes first.
     */
    private final AtomicBoolean ended = new AtomicBoolean();

    /**
     * Sends the keepalive pings.
     */
    private final ScheduledExecutorService keepAlive;

    /**
     * The connection, set once the handshake has completed.
     */
    private volatile WebSocket webSocket;

    /**
     * The subscription's ID, as the gateway's acknowledgement named it; {@code null} until then.
     */
    private volatile String subscription;

    /**
     * Creates a stream that reports to {@code listener}; {@link #open} is what connects it.
     *
     * @param listener the listener frames are delivered to
     */
    private ApplicationLogStream(ApplicationLogListener listener) {
        this.listener = Objects.requireNonNull(listener, "listener must not be null");
        this.keepAlive = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "euclid-application-logs");
            thread.setDaemon(true);
            return thread;
        });
    }

    /**
     * Connects, sends the subscription and starts the keepalive.
     *
     * @param httpClient     the client to open the websocket with, carrying the session's TLS trust
     * @param uri            the gateway's websocket URI
     * @param headers        the authenticated handshake headers
     * @param request        what to subscribe to
     * @param listener       the listener frames are delivered to
     * @param connectTimeout how long the handshake may take
     * @return the open stream
     * @throws IOException          if the handshake failed or the subscription could not be sent
     * @throws InterruptedException if interrupted while connecting
     */
    static ApplicationLogStream open(HttpClient httpClient, URI uri, Map<String, String> headers,
                                     LogsSubscribeRequest request, ApplicationLogListener listener,
                                     Duration connectTimeout) throws IOException, InterruptedException {
        Objects.requireNonNull(request, "request must not be null");
        if (request.applicationId() == null || request.applicationId().isEmpty()) {
            throw new IllegalArgumentException("applicationId is required");
        }
        ApplicationLogStream stream = new ApplicationLogStream(listener);
        try {
            stream.connect(httpClient, uri, headers, connectTimeout);
            stream.send(subscribeFrame(request));
        } catch (IOException | InterruptedException | RuntimeException e) {
            stream.keepAlive.shutdownNow();
            WebSocket ws = stream.webSocket;
            if (ws != null) {
                ws.abort();
            }
            throw e;
        }
        stream.keepAlive.scheduleWithFixedDelay(stream::ping, PING_INTERVAL.toMillis(), PING_INTERVAL.toMillis(),
                TimeUnit.MILLISECONDS);
        return stream;
    }

    /**
     * The subscription's ID, as the gateway acknowledged it.
     *
     * @return the ID, or {@code null} if the acknowledgement has not arrived yet
     */
    public String subscription() {
        return subscription;
    }

    /**
     * Ends the subscription by closing the connection, and stops the keepalive. Safe to call more
     * than once, and after the connection has already ended.
     */
    @Override
    public void close() {
        keepAlive.shutdownNow();
        WebSocket ws = webSocket;
        if (ws != null && !ws.isOutputClosed()) {
            try {
                synchronized (sendLock) {
                    ws.sendClose(WebSocket.NORMAL_CLOSURE, "").get(SEND_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException | TimeoutException e) {
                // Closing anyway: a connection that cannot even be closed politely is gone.
                ws.abort();
            }
        }
        end(WebSocket.NORMAL_CLOSURE, "closed by the client");
    }

    private void connect(HttpClient httpClient, URI uri, Map<String, String> headers, Duration connectTimeout)
            throws IOException, InterruptedException {
        WebSocket.Builder builder = httpClient.newWebSocketBuilder().connectTimeout(connectTimeout);
        headers.forEach(builder::header);
        try {
            webSocket = builder.buildAsync(uri, new Listener()).get(connectTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (ExecutionException e) {
            throw new IOException("failed to open the application log stream to " + uri, e.getCause());
        } catch (TimeoutException e) {
            throw new IOException("timed out opening the application log stream to " + uri);
        }
    }

    private void send(String frame) throws IOException, InterruptedException {
        try {
            synchronized (sendLock) {
                webSocket.sendText(frame, true).get(SEND_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            }
        } catch (ExecutionException | TimeoutException e) {
            throw new IOException("failed to send the log subscription", e);
        }
    }

    private void ping() {
        WebSocket ws = webSocket;
        if (ws == null || ended.get()) {
            return;
        }
        try {
            synchronized (sendLock) {
                ws.sendPing(ByteBuffer.allocate(0)).get(SEND_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            // The websocket's own onError/onClose is what reports the end; a failed ping only means
            // it is about to.
            LOG.log(Level.FINE, "application log stream keepalive failed", e);
        }
    }

    private void end(int statusCode, String reason) {
        if (ended.compareAndSet(false, true)) {
            keepAlive.shutdownNow();
            listener.onClosed(statusCode, reason);
        }
    }

    /**
     * Builds the {@code logs-subscribe} frame for a request.
     *
     * @param request what to subscribe to
     * @return the serialized frame
     * @throws IOException if it cannot be serialized
     */
    static String subscribeFrame(LogsSubscribeRequest request) throws IOException {
        ObjectNode node = OBJECT_MAPPER.createObjectNode();
        node.put("type", "logs-subscribe");
        // Echoed on the ack and on an error, which is all it is for: one stream sends one
        // subscription, so there is never a second to tell it from.
        node.put("id", "logs-" + UUID.randomUUID());
        node.put("applicationId", request.applicationId());
        node.put("instanceId", request.instanceId() == null ? "" : request.instanceId());
        // Negative is sent as none, as the CLI does; more than the maximum is the server's to clamp.
        node.put("lines", Math.max(0L, request.lines()));
        return OBJECT_MAPPER.writeValueAsString(node);
    }

    /**
     * Parses one frame and hands it to the listener. Frames of a type this client does not know are
     * ignored, so a gateway that sends more than it used to does not break an older client.
     *
     * @param frame the frame's text
     */
    void handleFrame(String frame) {
        JsonNode root;
        try {
            root = OBJECT_MAPPER.readTree(frame);
        } catch (IOException e) {
            return;
        }
        if (root == null || !root.isObject()) {
            return;
        }
        switch (root.path("type").asText("")) {
            case "logs-ack" -> {
                LogsAck ack = toLogsAck(root);
                subscription = ack.subscription();
                listener.onAck(ack);
            }
            case "log" -> listener.onLog(toLogBatch(root));
            case "lag" -> listener.onLag(root.path("dropped").asLong(0));
            case "error" -> {
                // The text arrives under both names - "error" is what older clients read, "message"
                // what the log viewer's contract names it - and either may be all a gateway sends.
                String message = textOrNull(root, "message");
                listener.onError(root.path("status").asInt(0), message != null ? message : textOrNull(root, "error"));
            }
            default -> {
            }
        }
    }

    /**
     * Builds a {@link LogsAck} from a {@code logs-ack} frame.
     *
     * @param node the frame
     * @return the parsed acknowledgement
     */
    static LogsAck toLogsAck(JsonNode node) {
        List<LogTarget> targets = new ArrayList<>();
        for (JsonNode target : node.path("targets")) {
            // Available unless it says otherwise, as the CLI reads it: a gateway that predates the
            // field only ever listed instances it could stream.
            targets.add(new LogTarget(textOrNull(target, "instanceId"), target.path("node").asText(""),
                    target.path("host").asText(""), target.path("available").asBoolean(true)));
        }
        return new LogsAck(textOrNull(node, "subscription"), textOrNull(node, "applicationId"), targets);
    }

    /**
     * Builds a {@link LogBatch} from a {@code log} frame.
     *
     * @param node the frame
     * @return the parsed batch
     */
    static LogBatch toLogBatch(JsonNode node) {
        List<LogEntry> entries = new ArrayList<>();
        for (JsonNode entry : node.path("entries")) {
            entries.add(new LogEntry(entry.path("timestamp").asText(""), entry.path("level").asText(""),
                    entry.path("stream").asText(""), entry.path("message").asText("")));
        }
        return new LogBatch(textOrNull(node, "subscription"), textOrNull(node, "applicationId"),
                textOrNull(node, "instanceId"), node.path("node").asText(""), node.path("host").asText(""),
                node.path("backlog").asBoolean(false), node.path("backlogEnd").asBoolean(false), entries);
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private final class Listener implements WebSocket.Listener {

        private final StringBuilder frameBuffer = new StringBuilder();

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            frameBuffer.append(data);
            if (last) {
                String frame = frameBuffer.toString();
                frameBuffer.setLength(0);
                try {
                    handleFrame(frame);
                } catch (RuntimeException e) {
                    // A listener that throws must not stop the reading: the next frame would never
                    // be requested and the stream would go silent with the connection still open.
                    LOG.log(Level.WARNING, "application log listener failed", e);
                }
            }
            // Requested after the frame is handled rather than before, so a slow listener holds
            // back reading - and the gateway reports the backpressure as a lag - instead of
            // frames piling up unboundedly in this process.
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            end(statusCode, reason);
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            LOG.log(Level.FINE, "application log stream failed", error);
            end(-1, error.getMessage());
        }
    }
}
