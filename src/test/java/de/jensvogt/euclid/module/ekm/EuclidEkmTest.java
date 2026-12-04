package de.jensvogt.euclid.module.ekm;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import de.jensvogt.euclid.auth.SigV4;
import de.jensvogt.euclid.auth.SignableRequest;
import de.jensvogt.euclid.dto.ekm.CreateCertificateRequest;
import de.jensvogt.euclid.dto.ekm.CreateKeyResponse;
import de.jensvogt.euclid.dto.ekm.DeleteCertificateResponse;
import de.jensvogt.euclid.dto.ekm.DeleteKeyResponse;
import de.jensvogt.euclid.dto.ekm.ListCertificatesRequest;
import de.jensvogt.euclid.dto.ekm.ListCertificatesResponse;
import de.jensvogt.euclid.dto.ekm.ListKeysRequest;
import de.jensvogt.euclid.dto.ekm.ListKeysResponse;
import de.jensvogt.euclid.dto.ekm.RevokeKeyResponse;
import de.jensvogt.euclid.dto.ekm.SetKeyDescriptionResponse;
import de.jensvogt.euclid.dto.ekm.model.Certificate;
import de.jensvogt.euclid.dto.ekm.model.Key;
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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Confirms EuclidEkm authenticates the way it claims to (SigV4-signed when an access key is
 * configured, bearer token otherwise, mirroring euclid-cli's HttpClient.cpp), routes every key
 * action to the right request with a correctly-shaped body, parses the corresponding response, and
 * surfaces non-2xx responses as {@link EuclidServiceException}.
 */
class EuclidEkmTest {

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
    void createKeySignsWithSigV4WhenAccessKeyConfigured() throws Exception {
        String accessKeyId = "AKIDEXAMPLE";
        String secretAccessKey = "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY";

        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"key-ern\",\"name\":\"key-1\",\"status\":\"AVAILABLE\"}");
        });

        EuclidEkm ekm = new EuclidEkm(baseUrl(), "unused-token", "eu-central-1", "863459426936", "alice",
                accessKeyId, secretAccessKey, null, null);
        ekm.createKey();

        SignableRequest req = received.get();
        assertTrue(req.header("authorization").startsWith("AWS4-HMAC-SHA256 "));

        Optional<SigV4.VerifyResult> result = SigV4.verify(req,
                id -> id.equals(accessKeyId) ? Optional.of(secretAccessKey) : Optional.empty());
        assertTrue(result.isPresent(), "server-side verification of the client's own signature must succeed");
        assertEquals(accessKeyId, result.get().accessKeyId());
    }

    @Test
    void createKeyUsesBearerTokenWhenNoAccessKeyConfigured() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"key-ern\",\"name\":\"key-1\",\"status\":\"AVAILABLE\"}");
        });

        newClient().createKey();

        assertEquals("Bearer test-token", received.get().header("authorization"));
    }

    @Test
    void createKeyUsesAes128ByDefaultAndParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"key-ern\",\"name\":\"key-1\",\"algorithm\":\"AES\","
                    + "\"length\":128,\"status\":\"AVAILABLE\"}");
        });

        CreateKeyResponse response = newClient().createKey();

        assertEquals("create-key", received.get().header("x-euclid-action"));
        assertEquals("ekm", received.get().header("x-euclid-target"));
        assertBodyContains(received.get().body(), "\"algorithm\":\"AES\"", "\"length\":128");
        assertEquals("key-ern", response.ern());
        // The server mints the key ID; there is no name field on the request to choose one.
        assertEquals("key-1", response.name());
        assertEquals("AVAILABLE", response.status());
    }

    @Test
    void createKeyWithExplicitAlgorithmAndLength() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"key-ern\",\"name\":\"key-1\",\"status\":\"AVAILABLE\"}");
        });

        newClient().createKey("AES", 256);

        assertBodyContains(received.get().body(), "\"algorithm\":\"AES\"", "\"length\":256");
    }

    @Test
    void createKeyCarriesTheDescriptionBothWays() throws Exception {
        // A key is identified by an ID the server mints, which says nothing about what it
        // protects - the description is the only thing that will, months later, answer whether
        // the key can be deleted.
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"key-ern\",\"name\":\"key-1\","
                    + "\"description\":\"payroll exports\",\"algorithm\":\"AES\",\"length\":256,"
                    + "\"status\":\"AVAILABLE\"}");
        });

        CreateKeyResponse response = newClient().createKey("AES", 256, "payroll exports");

        assertBodyContains(received.get().body(), "\"description\":\"payroll exports\"");
        assertEquals("payroll exports", response.description());
    }

    @Test
    void createKeyWithoutADescriptionSendsAnEmptyOne() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"key-ern\",\"name\":\"key-1\",\"status\":\"AVAILABLE\"}");
        });

        // The two-argument call is what existed before descriptions did, and it still has to
        // produce a request the server accepts.
        CreateKeyResponse response = newClient().createKey("AES", 128);

        assertBodyContains(received.get().body(), "\"description\":\"\"");
        // A server too old to return the field leaves this unset rather than inventing one.
        assertNull(response.description());
    }

    @Test
    void listKeysUsesDefaultsAndParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"total\":1,\"keys\":[{\"ern\":\"key-ern\",\"name\":\"key-1\","
                    + "\"description\":\"payroll exports\",\"algorithm\":\"AES\",\"length\":256,"
                    + "\"status\":\"AVAILABLE\",\"tags\":{\"env\":\"prod\"},"
                    + "\"created\":\"2026-01-01\",\"modified\":\"2026-01-02\"}]}");
        });

        ListKeysResponse response = newClient().listKeys();

        assertEquals("list-keys", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"prefix\":\"\"", "\"pageSize\":10", "\"pageIndex\":0",
                "\"sortColumn\":\"name\"", "\"sortDirection\":\"asc\"");

        assertEquals(1, response.total());
        Key key = response.keys().getFirst();
        assertEquals("key-1", key.name());
        assertEquals("key-ern", key.ern());
        assertEquals("payroll exports", key.description());
        assertEquals("AES", key.algorithm());
        assertEquals(256, key.length());
        assertEquals("prod", key.tags().get("env"));
        // The server leaves deletionDate out entirely unless the key is scheduled for deletion.
        assertNull(key.deletionDate());
    }

    @Test
    void getKeySendsTheNameAndParsesTheKey() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"key\":{\"ern\":\"key-ern\",\"name\":\"key-1\","
                    + "\"description\":\"payroll exports\",\"algorithm\":\"AES\",\"length\":256,"
                    + "\"status\":\"AVAILABLE\",\"tags\":{\"env\":\"prod\"},"
                    + "\"created\":\"2026-01-01\",\"modified\":\"2026-01-02\"}}");
        });

        Key key = newClient().getKey("key-1").key();

        assertEquals("get-key", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"key-1\"");
        assertEquals("key-1", key.name());
        assertEquals("key-ern", key.ern());
        assertEquals("payroll exports", key.description());
        assertEquals(256, key.length());
        assertEquals("prod", key.tags().get("env"));
        // What this returns is the key's description; the material never leaves the module, so
        // there is no field here that could carry it.
        assertNull(key.deletionDate());
    }

    @Test
    void getKeyAsksByErnWhenGivenOne() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200,
                    "{\"key\":{\"name\":\"key-1\",\"ern\":\"ern:ekm:eu-central-1:1:dev:key:key-1\"}}");
        });

        // A name and an ERN are told apart here rather than by the caller, so one method serves
        // both - and a name is resolved in this client's own namespace, which an ERN is not.
        newClient().getKey("ern:ekm:eu-central-1:1:dev:key:key-1");

        assertBodyContains(received.get().body(), "\"ern\":\"ern:ekm:eu-central-1:1:dev:key:key-1\"");
    }

    @Test
    void existsKeyIsTrueWhenGetKeyAnswers() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"key\":{\"name\":\"key-1\",\"ern\":\"key-ern\",\"status\":\"REVOKED\"}}");
        });

        // A revoked key still exists - euclid-cli's exists-key says so, and so does this.
        assertTrue(newClient().existsKey("key-1"));
        assertEquals("get-key", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"key-1\"");
    }

    @Test
    void existsKeyAsksByErnWhenGivenOne() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"key\":{\"name\":\"key-1\",\"ern\":\"ern:ekm:eu-central-1:1:dev:key:key-1\"}}");
        });

        assertTrue(newClient().existsKey("ern:ekm:eu-central-1:1:dev:key:key-1"));
        assertBodyContains(received.get().body(), "\"ern\":\"ern:ekm:eu-central-1:1:dev:key:key-1\"");
    }

    @Test
    void existsKeyIsFalseOnlyForNotFound() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 404, "{\"error\":\"Key not found\"}"));

        assertFalse(newClient().existsKey("missing"));
    }

    // Anything but 404 means the question could not be answered, which must not read as "absent" -
    // the same three-way answer euclid-cli's exit codes 0, 1 and 2 give.
    @Test
    void existsKeyThrowsWhenTheQuestionCannotBeAnswered() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 403, "{\"error\":\"denied\"}"));

        EuclidEkm ekm = newClient();
        EuclidServiceException exception = assertThrows(EuclidServiceException.class, () -> ekm.existsKey("key-1"));

        assertEquals("get-key", exception.action());
        assertEquals(403, exception.statusCode());
    }

    @Test
    void listKeysWithExplicitParameters() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"total\":0,\"keys\":[]}");
        });

        ListKeysResponse response = newClient().listKeys("pro", 25, 2, "created", "desc");

        assertBodyContains(received.get().body(), "\"prefix\":\"pro\"", "\"pageSize\":25", "\"pageIndex\":2",
                "\"sortColumn\":\"created\"", "\"sortDirection\":\"desc\"");
        assertTrue(response.keys().isEmpty());
    }

    // An empty matchType is a prefix match server-side, which is what every listing did before the
    // field existed - so the positional overload has to keep sending exactly that.
    @Test
    void listKeysSendsAPrefixMatchByDefault() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"total\":0,\"keys\":[]}");
        });

        newClient().listKeys("pro", 25, 2, "created", "desc");

        assertBodyContains(received.get().body(), "\"matchType\":\"\"");
    }

    @Test
    void listKeysSendsTheMatchTypeOfARequest() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"total\":4,\"keys\":[]}");
        });

        ListKeysResponse response = newClient().listKeys(ListKeysRequest.builder().prefix("-prod")
                .matchType("endsWith").pageSize(50).build());

        assertEquals("list-keys", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"prefix\":\"-prod\"", "\"matchType\":\"endsWith\"",
                "\"pageSize\":50", "\"sortColumn\":\"name\"");
        assertEquals(4, response.total());
    }

    @Test
    void listKeysCarriesDeletionDateForAKeyScheduledForDeletion() throws Exception {
        server = startServer(exchange -> {
            captureRequest(exchange);
            sendResponse(exchange, 200, "{\"total\":1,\"keys\":[{\"ern\":\"key-ern\",\"name\":\"key-1\","
                    + "\"algorithm\":\"AES\",\"length\":128,\"status\":\"PENDING_DELETION\",\"tags\":{},"
                    + "\"deletionDate\":\"2026-09-08T00:00:00Z\",\"created\":\"2026-01-01\","
                    + "\"modified\":\"2026-01-02\"}]}");
        });

        Key key = newClient().listKeys().keys().getFirst();

        assertEquals("PENDING_DELETION", key.status());
        assertEquals("2026-09-08T00:00:00Z", key.deletionDate());
    }

    @Test
    void deleteKeyDefaultsToASevenDayPendingWindow() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"key-ern\",\"name\":\"key-1\","
                    + "\"deletionDate\":\"2026-09-08T00:00:00Z\",\"status\":\"PENDING_DELETION\"}");
        });

        DeleteKeyResponse response = newClient().deleteKey("key-1");

        assertEquals("delete-key", received.get().header("x-euclid-action"));
        // delete-key addresses the key by ID, unlike revoke-key which takes the ERN.
        assertBodyContains(received.get().body(), "\"keyId\":\"key-1\"", "\"pendingWindowInDays\":7");
        assertEquals("2026-09-08T00:00:00Z", response.deletionDate());
        assertEquals("PENDING_DELETION", response.status());
    }

    @Test
    void deleteKeyWithExplicitPendingWindow() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"key-ern\",\"name\":\"key-1\",\"status\":\"PENDING_DELETION\"}");
        });

        newClient().deleteKey("key-1", 30);

        assertBodyContains(received.get().body(), "\"keyId\":\"key-1\"", "\"pendingWindowInDays\":30");
    }

    @Test
    void revokeKeyTakesTheErnAndParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"key-ern\",\"name\":\"key-1\",\"status\":\"REVOKED\"}");
        });

        RevokeKeyResponse response = newClient().revokeKey("key-ern");

        assertEquals("revoke-key", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"key-ern\"");
        assertEquals("REVOKED", response.status());
    }

    @Test
    void setKeyDescriptionTakesTheErnAndParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"key-ern\",\"name\":\"key-1\","
                    + "\"description\":\"payroll exports\"}");
        });

        SetKeyDescriptionResponse response = newClient().setKeyDescription("key-ern", "payroll exports");

        assertEquals("set-key-description", received.get().header("x-euclid-action"));
        // The ERN, like revoke-key and unlike delete-key - getting that wrong is the easy mistake
        // here, and it would fail as a key that cannot be found rather than as a bad request.
        assertBodyContains(received.get().body(), "\"ern\":\"key-ern\"", "\"description\":\"payroll exports\"");
        assertEquals("payroll exports", response.description());
        assertEquals("key-1", response.name());
    }

    @Test
    void anEmptyDescriptionIsSentRatherThanOmitted() throws Exception {
        // The server reads an empty description as "clear it" rather than "leave it alone", which
        // is the only way to remove one - so the field has to go on the wire, not be dropped.
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"key-ern\",\"name\":\"key-1\",\"description\":\"\"}");
        });

        SetKeyDescriptionResponse response = newClient().setKeyDescription("key-ern", "");

        assertBodyContains(received.get().body(), "\"description\":\"\"");
        assertEquals("", response.description());
    }

    @Test
    void aNullDescriptionClearsRatherThanFailing() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"key-ern\",\"name\":\"key-1\",\"description\":\"\"}");
        });

        newClient().setKeyDescription("key-ern", null);

        // Jackson would otherwise write a JSON null, which the server reads as no description at
        // all - the same outcome, but by accident rather than because anything decided it.
        assertBodyContains(received.get().body(), "\"description\":\"\"");
    }

    // Plaintext and ciphertext travel as the raw body with the key named in a header, rather than
    // base64 in a JSON field - so the bytes have to survive the round trip untouched.
    @Test
    void encryptAndDecryptSendRawBytesWithTheKeyIdInAHeader() throws Exception {
        byte[] plaintext = {0x00, 0x01, (byte) 0xFE, (byte) 0xFF};
        byte[] ciphertext = {0x7F, (byte) 0x80, 0x00, 0x2A};

        Map<String, byte[]> bodyByAction = new ConcurrentHashMap<>();
        Map<String, String> keyIdByAction = new ConcurrentHashMap<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            keyIdByAction.put(action, exchange.getRequestHeaders().getFirst("x-euclid-key-id"));
            bodyByAction.put(action, exchange.getRequestBody().readAllBytes());
            sendBinaryResponse(exchange, 200, "encrypt".equals(action) ? ciphertext : plaintext);
        });

        EuclidEkm ekm = newClient();
        assertArrayEquals(ciphertext, ekm.encrypt("key-1", plaintext));
        assertArrayEquals(plaintext, ekm.decrypt("key-1", ciphertext));

        assertArrayEquals(plaintext, bodyByAction.get("encrypt"));
        assertArrayEquals(ciphertext, bodyByAction.get("decrypt"));
        assertEquals("key-1", keyIdByAction.get("encrypt"));
        assertEquals("key-1", keyIdByAction.get("decrypt"));
    }

    // SigV4 hashes the body as a UTF-8 String, which is lossy for arbitrary bytes, so the two
    // payload-carrying actions authenticate with the bearer token even when a key is configured.
    @Test
    void encryptUsesBearerTokenEvenWhenAccessKeyConfigured() throws Exception {
        AtomicReference<Headers> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(exchange.getRequestHeaders());
            exchange.getRequestBody().readAllBytes();
            sendBinaryResponse(exchange, 200, new byte[]{1});
        });

        EuclidEkm ekm = new EuclidEkm(baseUrl(), "test-token", "eu-central-1", "863459426936", "alice",
                "AKIDEXAMPLE", "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY", null, null);
        ekm.encrypt("key-1", new byte[]{0});

        assertEquals("Bearer test-token", received.get().getFirst("Authorization"));
    }

    @Test
    void tagActionsSendTheKeyErnAndTag() throws Exception {
        Map<String, String> bodyByAction = new ConcurrentHashMap<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            bodyByAction.put(action, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            sendResponse(exchange, 200, "{}");
        });

        EuclidEkm ekm = newClient();
        ekm.addKeyTag("key-ern", "env", "prod");
        ekm.deleteKeyTag("key-ern", "env");

        assertBodyContains(bodyByAction.get("add-key-tag"), "\"ern\":\"key-ern\"", "\"key\":\"env\"",
                "\"value\":\"prod\"");
        assertBodyContains(bodyByAction.get("delete-key-tag"), "\"ern\":\"key-ern\"", "\"key\":\"env\"");
    }

    @Test
    void namespaceIsSentWhenTheSessionIsScoped() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"total\":0,\"keys\":[]}");
        });

        new EuclidEkm(baseUrl(), "test-token", "eu-central-1", "863459426936", "alice", null, null, null, "prod")
                .listKeys();

        assertEquals("prod", received.get().header("x-euclid-namespace"));
    }

    @Test
    void nonSuccessResponseThrowsEuclidServiceException() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 500, "{\"error\":\"boom\"}"));

        EuclidEkm ekm = newClient();
        EuclidServiceException exception = assertThrows(EuclidServiceException.class, ekm::createKey);

        assertEquals("ekm", exception.service());
        assertEquals("create-key", exception.action());
        assertEquals(500, exception.statusCode());
        assertTrue(exception.responseBody().contains("boom"));
    }

    // An encrypt/decrypt failure comes back as a JSON error body in a response the client is
    // otherwise reading as raw bytes, so it has to be decoded before it can be reported.
    @Test
    void nonSuccessBinaryResponseCarriesTheServersErrorBody() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 403, "{\"error\":\"Key 'key-1' is REVOKED and cannot be used for encryption\"}");
        });

        EuclidEkm ekm = newClient();
        EuclidServiceException exception =
                assertThrows(EuclidServiceException.class, () -> ekm.encrypt("key-1", new byte[]{0}));

        assertEquals("ekm", exception.service());
        assertEquals("encrypt", exception.action());
        assertEquals(403, exception.statusCode());
        assertTrue(exception.responseBody().contains("REVOKED"));
    }

    @Test
    void importCertificateSendsBothHalvesAndParsesTheStoredCertificate() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"certificate\":" + certificateJson(false) + "}");
        });

        Certificate certificate = newClient()
                .importCertificate("edge", "the edge listener", "-----BEGIN CERTIFICATE-----\nMII\n-----END CERTIFICATE-----",
                        "-----BEGIN PRIVATE KEY-----\nMII\n-----END PRIVATE KEY-----");

        assertEquals("import-certificate", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"edge\"", "\"description\":\"the edge listener\"",
                "BEGIN CERTIFICATE", "BEGIN PRIVATE KEY");
        assertEquals("edge", certificate.name());
        assertEquals("CN=edge.example.com", certificate.subject());
        assertEquals(List.of("edge.example.com", "edge"), certificate.subjectAltNames());
        assertFalse(certificate.generated());
    }

    // The private key goes in on an import and is never handed back, so there is nothing on the
    // parsed certificate that could leak it.
    @Test
    void importedCertificateCarriesNoPrivateKeyBack() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"certificate\":" + certificateJson(false) + "}");
        });

        Certificate certificate = newClient().importCertificate("edge", "", "cert-pem", "key-pem");

        assertTrue(certificate.certificate().contains("BEGIN CERTIFICATE"));
        assertFalse(certificate.certificate().contains("PRIVATE KEY"));
    }

    @Test
    void createCertificateWithJustANameUsesTheServerDefaults() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"certificate\":" + certificateJson(true) + "}");
        });

        Certificate certificate = newClient().createCertificate("edge");

        assertEquals("create-certificate", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"edge\"", "\"commonName\":\"\"",
                "\"validDays\":825", "\"keyBits\":2048");
        assertTrue(certificate.generated(), "a generated certificate says so, and is not to be trusted blindly");
    }

    @Test
    void createCertificateCarriesTheSubjectAltNamesAndValidity() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"certificate\":" + certificateJson(true) + "}");
        });

        newClient().createCertificate(CreateCertificateRequest.builder().name("edge")
                .commonName("edge.example.com").subjectAltNames(List.of("edge.example.com", "edge"))
                .validDays(90).keyBits(4096).build());

        assertBodyContains(received.get().body(), "\"commonName\":\"edge.example.com\"",
                "\"subjectAltNames\":[\"edge.example.com\",\"edge\"]", "\"validDays\":90", "\"keyBits\":4096");
    }

    @Test
    void listCertificatesParsesThePageAndTheTotal() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"certificates\":[" + certificateJson(false) + "],\"total\":3}");
        });

        ListCertificatesResponse response = newClient().listCertificates("ed", 5, 1, "name", "desc");

        assertEquals("list-certificates", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"prefix\":\"ed\"", "\"pageSize\":5", "\"pageIndex\":1",
                "\"sortDirection\":\"desc\"");
        assertEquals(1, response.certificates().size());
        assertEquals(3, response.total());
        assertEquals("edge", response.certificates().getFirst().name());
        assertEquals(Map.of("env", "prod"), response.certificates().getFirst().tags());
    }

    @Test
    void listCertificatesSendsTheMatchTypeOfARequest() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"certificates\":[" + certificateJson(false) + "],\"total\":1}");
        });

        ListCertificatesResponse response = newClient().listCertificates(ListCertificatesRequest.builder()
                .prefix("^ed(ge)?$").matchType("regex").build());

        assertEquals("list-certificates", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"prefix\":\"^ed(ge)?$\"", "\"matchType\":\"regex\"");
        assertEquals("edge", response.certificates().getFirst().name());
    }

    @Test
    void listCertificatesToleratesAnEmptyResult() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"total\":0}");
        });

        ListCertificatesResponse response = newClient().listCertificates();

        assertTrue(response.certificates().isEmpty());
        assertEquals(0, response.total());
    }

    @Test
    void getCertificateSendsOnlyTheName() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"certificate\":" + certificateJson(false) + "}");
        });

        Certificate certificate = newClient().getCertificate("edge");

        assertEquals("get-certificate", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"edge\"");
        assertEquals("2027-01-01T00:00:00Z", certificate.notAfter());
    }

    @Test
    void getCertificateSurfacesNotFound() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 404, "{\"error\":\"Certificate not found, name: missing\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().getCertificate("missing"));

        assertEquals("ekm", exception.service());
        assertEquals("get-certificate", exception.action());
        assertEquals(404, exception.statusCode());
    }

    @Test
    void deleteCertificateReturnsTheErnAndName() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"ern:ekm:certificate/edge\",\"name\":\"edge\"}");
        });

        DeleteCertificateResponse response = newClient().deleteCertificate("edge");

        assertEquals("delete-certificate", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"edge\"");
        assertEquals("ern:ekm:certificate/edge", response.ern());
        assertEquals("edge", response.name());
    }

    private static String certificateJson(boolean generated) {
        return "{\"name\":\"edge\",\"ern\":\"ern:ekm:certificate/edge\",\"description\":\"the edge listener\","
                + "\"certificate\":\"-----BEGIN CERTIFICATE-----\\nMII\\n-----END CERTIFICATE-----\","
                + "\"subject\":\"CN=edge.example.com\",\"issuer\":\"CN=edge.example.com\","
                + "\"serialNumber\":\"0A1B2C\",\"fingerprint\":\"ab:cd:ef\","
                + "\"subjectAltNames\":[\"edge.example.com\",\"edge\"],\"generated\":" + generated + ","
                + "\"notBefore\":\"2026-01-01T00:00:00Z\",\"notAfter\":\"2027-01-01T00:00:00Z\","
                + "\"tags\":{\"env\":\"prod\"},\"created\":\"2026-01-01\",\"modified\":\"2026-01-02\"}";
    }

    private EuclidEkm newClient() {
        return new EuclidEkm(baseUrl(), "test-token", "eu-central-1", "863459426936", "alice", null, null, null, null);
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

    private static void sendBinaryResponse(HttpExchange exchange, int status, byte[] bytes) throws IOException {
        exchange.getResponseHeaders().add("Content-Type", "application/octet-stream");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
