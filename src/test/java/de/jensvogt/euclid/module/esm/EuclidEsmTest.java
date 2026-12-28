package de.jensvogt.euclid.module.esm;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import de.jensvogt.euclid.auth.SigV4;
import de.jensvogt.euclid.auth.SignableRequest;
import de.jensvogt.euclid.dto.com.Variant;
import de.jensvogt.euclid.dto.esm.AbortUploadResponse;
import de.jensvogt.euclid.dto.esm.BucketLifecycleResponse;
import de.jensvogt.euclid.dto.esm.BucketStoppedResponse;
import de.jensvogt.euclid.dto.esm.DeleteObjectVersionResponse;
import de.jensvogt.euclid.dto.esm.ListObjectVersionsResponse;
import de.jensvogt.euclid.dto.esm.ObjectLifecycleResponse;
import de.jensvogt.euclid.dto.esm.SetBucketVersioningResponse;
import de.jensvogt.euclid.dto.esm.VerifyObjectsResponse;
import de.jensvogt.euclid.dto.esm.model.LifecycleRule;
import de.jensvogt.euclid.dto.esm.model.ObjectProblem;
import de.jensvogt.euclid.dto.esm.GetObjectSizeResponse;
import de.jensvogt.euclid.dto.esm.CompleteUploadResponse;
import de.jensvogt.euclid.dto.esm.CopyBucketResponse;
import de.jensvogt.euclid.dto.esm.CopyJobResponse;
import de.jensvogt.euclid.dto.esm.CreateBucketResponse;
import de.jensvogt.euclid.dto.esm.DeleteObjectsResponse;
import de.jensvogt.euclid.dto.esm.DisableEncryptionResponse;
import de.jensvogt.euclid.dto.esm.EnableEncryptionResponse;
import de.jensvogt.euclid.dto.esm.GetBucketCountResponse;
import de.jensvogt.euclid.dto.esm.GetBucketErnResponse;
import de.jensvogt.euclid.dto.esm.GetBucketSizeResponse;
import de.jensvogt.euclid.dto.esm.CountObjectsResponse;
import de.jensvogt.euclid.dto.esm.GetObjectCountResponse;
import de.jensvogt.euclid.dto.esm.ListBucketsRequest;
import de.jensvogt.euclid.dto.esm.ListBucketsResponse;
import de.jensvogt.euclid.dto.esm.ListObjectAttributesResponse;
import de.jensvogt.euclid.dto.esm.ListObjectsRequest;
import de.jensvogt.euclid.dto.esm.ListObjectsResponse;
import de.jensvogt.euclid.dto.esm.ListSubscriptionsResponse;
import de.jensvogt.euclid.dto.esm.ObjectAttributeResponse;
import de.jensvogt.euclid.dto.esm.DeleteBucketResponse;
import de.jensvogt.euclid.dto.esm.PurgeBucketResponse;
import de.jensvogt.euclid.dto.esm.RenameBucketResponse;
import de.jensvogt.euclid.dto.esm.SetBucketInternalResponse;
import de.jensvogt.euclid.dto.esm.SetBucketPriorityResponse;
import de.jensvogt.euclid.dto.esm.SubscribeResponse;
import de.jensvogt.euclid.dto.esm.TouchObjectResponse;
import de.jensvogt.euclid.dto.esm.model.Bucket;
import de.jensvogt.euclid.dto.esm.model.BucketEvent;
import de.jensvogt.euclid.dto.esm.model.EsmObject;
import de.jensvogt.euclid.exception.EuclidServiceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Confirms EuclidEsm authenticates the way it claims to (SigV4-signed when an access key is
 * configured, bearer token otherwise, mirroring euclid-cli's HttpClient.cpp), routes every
 * bucket/object action to the right request with a correctly-shaped body, parses the
 * corresponding response, surfaces non-2xx responses as {@link EuclidServiceException},
 * and - for {@code uploadFile} - correctly orchestrates create-upload/upload-part/complete-upload
 * including splitting, retrying, and always using the bearer token for the binary part uploads.
 */
class EuclidEsmTest {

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
    void createBucketSignsWithSigV4WhenAccessKeyConfigured() throws Exception {
        String accessKeyId = "AKIDEXAMPLE";
        String secretAccessKey = "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY";

        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"photos\",\"ern\":\"bucket-ern\"}");
        });

        EuclidEsm esm = new EuclidEsm(baseUrl(), "unused-token", "eu-central-1", "863459426936", "alice",
                accessKeyId, secretAccessKey, null, null);
        esm.createBucket("photos");

        SignableRequest req = received.get();
        assertTrue(req.header("authorization").startsWith("AWS4-HMAC-SHA256 "));

        Optional<SigV4.VerifyResult> result = SigV4.verify(req,
                id -> id.equals(accessKeyId) ? Optional.of(secretAccessKey) : Optional.empty());
        assertTrue(result.isPresent(), "server-side verification of the client's own signature must succeed");
        assertEquals(accessKeyId, result.get().accessKeyId());
    }

    @Test
    void createBucketUsesBearerTokenWhenNoAccessKeyConfigured() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"photos\",\"ern\":\"bucket-ern\"}");
        });

        EuclidEsm esm = new EuclidEsm(baseUrl(), "my-jwt-token", "eu-central-1", "863459426936", "alice",
                null, null, null, null);
        esm.createBucket("photos");

        assertEquals("Bearer my-jwt-token", received.get().header("authorization"));
    }

    @Test
    void createBucketParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"photos\",\"ern\":\"ern:esm:eu-central-1:863459426936:bucket/photos\"}");
        });

        CreateBucketResponse response = newClient().createBucket("photos");

        assertEquals("create-bucket", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"photos\"");
        assertEquals("photos", response.name());
        assertEquals("ern:esm:eu-central-1:863459426936:bucket/photos", response.ern());
    }

    @Test
    void deleteBucketSendsErn() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().deleteBucket("bucket-ern");

        assertEquals("delete-bucket", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"bucket-ern\"");
    }

    @Test
    void listBucketsUsesDefaultsAndParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"buckets\":[{\"region\":\"eu-central-1\",\"owner\":\"alice\","
                    + "\"name\":\"photos\",\"ern\":\"bucket-ern\",\"size\":1024,\"objects\":3,"
                    + "\"created\":\"2026-01-01\",\"modified\":\"2026-01-02\"}],\"total\":1}");
        });

        ListBucketsResponse response = newClient().listBuckets();
        List<Bucket> buckets = response.buckets();
        assertEquals(1, response.total(), "the server's total must survive rather than be dropped");

        assertEquals("list-buckets", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"prefix\":\"\"", "\"pageSize\":10", "\"pageIndex\":0",
                "\"sortColumn\":\"name\"");
        assertEquals(1, buckets.size());
        assertEquals("photos", buckets.getFirst().name());
        assertEquals(3, buckets.getFirst().objects());
    }

    @Test
    void listBucketsWithExplicitParameters() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"buckets\":[]}");
        });

        List<Bucket> buckets = newClient().listBuckets("pho", 25, 2, "created").buckets();

        assertBodyContains(received.get().body(), "\"prefix\":\"pho\"", "\"pageSize\":25", "\"pageIndex\":2",
                "\"sortColumn\":\"created\"");
        assertTrue(buckets.isEmpty());
    }

    @Test
    void getBucketErnParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\"}");
        });

        GetBucketErnResponse response = newClient().getBucketErn("photos");

        assertEquals("get-bucket-ern", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"photos\"");
        assertEquals("bucket-ern", response.ern());
    }

    @Test
    void getBucketAsksByNameAndParsesTheBucket() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"bucket\":{\"owner\":\"jens\",\"name\":\"photos\","
                                                + "\"ern\":\"bucket-ern\",\"size\":2048,\"objects\":7,"
                                                + "\"tags\":{\"team\":\"media\"},\"created\":\"2026-09-19T10:00:00Z\","
                                                + "\"modified\":\"2026-09-19T11:00:00Z\"}}");
        });

        Bucket bucket = newClient().getBucket("photos").bucket();

        assertEquals("get-bucket", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"name\":\"photos\"");
        assertEquals("bucket-ern", bucket.ern());
        assertEquals(2048, bucket.size());
        assertEquals(7, bucket.objects());
        assertEquals("media", bucket.tags().get("team"));
    }

    @Test
    void getBucketParsesWhetherTheBucketIsStoppedEncryptedAndInternal() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 200, "{\"bucket\":{\"name\":\"photos\",\"ern\":\"bucket-ern\","
                + "\"objects\":7,\"directories\":2,\"encrypted\":true,\"encryptionKeyErn\":\"key-ern\","
                + "\"internal\":true,\"stopped\":true}}"));

        Bucket bucket = newClient().getBucket("photos").bucket();

        assertEquals(2, bucket.directories());
        assertTrue(bucket.encrypted());
        assertEquals("key-ern", bucket.encryptionKeyErn());
        assertTrue(bucket.internal());
        assertTrue(bucket.stopped());
    }

    @Test
    void stopBucketParsesHowManyDeliveriesAreHeld() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"name\":\"photos\",\"stopped\":true,\"held\":12}");
        });

        BucketStoppedResponse response = newClient().stopBucket("bucket-ern");

        assertEquals("stop-bucket", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"bucket-ern\"");
        assertTrue(response.stopped());
        assertEquals(12, response.held());
        assertEquals(0, response.released());
    }

    @Test
    void startBucketParsesHowManyEventsWereReleased() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"name\":\"photos\",\"stopped\":false,\"released\":12}");
        });

        BucketStoppedResponse response = newClient().startBucket("bucket-ern");

        assertEquals("start-bucket", received.get().header("x-euclid-action"));
        assertFalse(response.stopped());
        assertEquals(12, response.released());
    }

    @Test
    void getObjectSizeAsksByBucketAndKey() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\",\"key\":\"a.xml\",\"size\":4096}");
        });

        GetObjectSizeResponse response = newClient().getObjectSize("incoming", "a.xml");

        assertEquals("get-object-size", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"bucketErn\":\"incoming\"", "\"key\":\"a.xml\"");
        assertEquals(4096, response.size());
        assertEquals("obj-ern", response.ern());
    }

    @Test
    void getObjectSizeAsksByErn() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\",\"key\":\"a.xml\",\"size\":1}");
        });

        newClient().getObjectSize("obj-ern");

        assertEquals("{\"ern\":\"obj-ern\"}", received.get().body());
    }

    @Test
    void getObjectSizeOfAnUnfinishedUploadIsAConflict() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 409, "{\"message\":\"Object has no final size yet\"}"));

        EuclidEsm esm = newClient();
        EuclidServiceException thrown = assertThrows(EuclidServiceException.class, () -> esm.getObjectSize("obj-ern"));

        assertEquals(409, thrown.statusCode());
    }

    @Test
    void setBucketVersioningSendsTheFlagAndParsesTheAnswer() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"name\":\"photos\",\"versioning\":true}");
        });

        SetBucketVersioningResponse response = newClient().setBucketVersioning("photos", true);

        assertEquals("set-bucket-versioning", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"photos\"", "\"enabled\":true");
        assertTrue(response.versioning());
        assertEquals("bucket-ern", response.ern());
    }

    @Test
    void getBucketParsesWhetherTheBucketKeepsVersions() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 200,
                "{\"bucket\":{\"name\":\"photos\",\"ern\":\"bucket-ern\",\"versioning\":true}}"));

        assertTrue(newClient().getBucket("photos").bucket().versioning());
    }

    @Test
    void listObjectVersionsParsesTheCurrentOneFirst() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"bucketErn\":\"bucket-ern\",\"key\":\"a.xml\",\"ern\":\"obj-ern\","
                    + "\"versioning\":true,\"total\":2,\"versions\":["
                    + "{\"versionId\":\"v2\",\"latest\":true,\"size\":20,\"md5Sum\":\"m2\",\"contentType\":\"text/xml\","
                    + "\"status\":\"COMPLETED\",\"lifecycleState\":\"STANDARD\",\"owner\":\"jens\",\"modified\":\"2026-11-06T10:00:00Z\"},"
                    + "{\"versionId\":\"v1\",\"latest\":false,\"size\":10,\"md5Sum\":\"m1\",\"lifecycleState\":\"ARCHIVED\"}]}");
        });

        ListObjectVersionsResponse response = newClient().listObjectVersions("incoming", "a.xml");

        assertEquals("list-object-versions", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"bucketErn\":\"incoming\"", "\"key\":\"a.xml\"");
        assertEquals("obj-ern", response.ern());
        assertEquals(2, response.total());
        assertTrue(response.versions().getFirst().latest());
        assertEquals("v2", response.versions().getFirst().versionId());
        assertFalse(response.versions().get(1).latest());
        assertEquals("ARCHIVED", response.versions().get(1).lifecycleState());
    }

    @Test
    void deleteObjectVersionSendsTheVersionAndParsesWhatIsCurrentNow() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"obj-ern\",\"versionId\":\"v2\",\"currentVersionId\":\"v1\"}");
        });

        DeleteObjectVersionResponse response = newClient().deleteObjectVersion("obj-ern", "v2");

        assertEquals("delete-object", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"obj-ern\"", "\"versionId\":\"v2\"");
        assertEquals("v1", response.currentVersionId());
    }

    /** Without a version, delete-object deletes every version - so none must be sent, not even null. */
    @Test
    void deleteObjectSendsNoVersion() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().deleteObject("obj-ern");

        assertEquals("{\"ern\":\"obj-ern\"}", received.get().body());
    }

    @Test
    void anUnchangedUploadIsReportedWithTheVersionAlreadyHeld(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("same.bin");
        Files.writeString(file, "ABC", StandardCharsets.US_ASCII);
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"ern\":\"obj-ern\",\"key\":\"same.bin\",\"size\":3,\"status\":\"COMPLETED\","
                    + "\"versionId\":\"v1\",\"unchanged\":true}");
        });

        CompleteUploadResponse response = newClient().uploadFile("bucket-ern", "same.bin", file, 1024, 1);

        assertTrue(response.unchanged());
        assertEquals("v1", response.versionId());
    }

    @Test
    void listObjectsParsesVersionAndLifecycle() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 200, "{\"objects\":[{\"ern\":\"obj-ern\",\"key\":\"a.xml\","
                + "\"versionId\":\"v3\",\"encrypted\":true,\"lifecycleState\":\"ARCHIVED\",\"restoredUntil\":\"\"}],\"total\":1}"));

        EsmObject object = newClient().listObjects("bucket-ern").objects().getFirst();

        assertEquals("v3", object.versionId());
        assertTrue(object.encrypted());
        assertEquals("ARCHIVED", object.lifecycleState());
        assertNull(object.restoredUntil(), "an empty restoredUntil means not restored");
    }

    @Test
    void setBucketLifecycleSendsEveryRuleAndParsesTheRules() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"name\":\"photos\",\"rules\":["
                    + "{\"id\":\"cold\",\"prefix\":\"\",\"archiveAfterDays\":90,\"restoreDays\":7,\"enabled\":true},"
                    + "{\"id\":\"logs\",\"prefix\":\"logs/\",\"archiveAfterDays\":14,\"restoreDays\":2,\"enabled\":false}]}");
        });

        BucketLifecycleResponse response = newClient().setBucketLifecycle("bucket-ern", List.of(
                LifecycleRule.of("cold", null, 90, 7),
                new LifecycleRule("logs", "logs/", 14, 2, false)));

        assertEquals("set-bucket-lifecycle", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"bucket-ern\"", "\"id\":\"cold\"", "\"prefix\":\"\"",
                "\"archiveAfterDays\":90", "\"restoreDays\":7", "\"prefix\":\"logs/\"", "\"enabled\":false");
        assertEquals(2, response.rules().size());
        assertEquals(new LifecycleRule("logs", "logs/", 14, 2, false), response.rules().get(1));
    }

    @Test
    void getAndDeleteBucketLifecycleSendTheirActions() throws Exception {
        List<String> actions = Collections.synchronizedList(new ArrayList<>());
        server = startServer(exchange -> {
            actions.add(exchange.getRequestHeaders().getFirst("x-euclid-action"));
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"name\":\"photos\",\"rules\":[]}");
        });

        EuclidEsm esm = newClient();
        assertTrue(esm.getBucketLifecycle("bucket-ern").rules().isEmpty());
        esm.deleteBucketLifecycle("bucket-ern");

        assertEquals(List.of("get-bucket-lifecycle", "delete-bucket-lifecycle"), actions);
    }

    @Test
    void anInternalBucketCannotHaveLifecycleRules() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 409, "{\"message\":\"Internal buckets cannot have lifecycle rules\"}"));

        EuclidEsm esm = newClient();
        EuclidServiceException thrown = assertThrows(EuclidServiceException.class,
                () -> esm.setBucketLifecycle("bucket-ern", List.of(LifecycleRule.of("cold", "", 90, 7))));

        assertEquals(409, thrown.statusCode());
    }

    @Test
    void archiveObjectByBucketAndKeyParsesTheLifecycle() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\",\"key\":\"a.xml\","
                    + "\"lifecycleState\":\"ARCHIVED\",\"archivedAt\":\"2026-11-06T10:00:00Z\",\"archiveFile\":\"2026-11.zip\"}");
        });

        ObjectLifecycleResponse response = newClient().archiveObject("incoming", "a.xml");

        assertEquals("archive-object", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"bucketErn\":\"incoming\"", "\"key\":\"a.xml\"");
        assertEquals("ARCHIVED", response.lifecycleState());
        assertEquals("2026-11.zip", response.archiveFile());
        assertNull(response.restoredUntil());
    }

    @Test
    void restoreObjectSendsDaysOnlyWhenGiven() throws Exception {
        List<String> bodies = Collections.synchronizedList(new ArrayList<>());
        server = startServer(exchange -> {
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            sendResponse(exchange, 200, "{\"ern\":\"obj-ern\",\"lifecycleState\":\"STANDARD\","
                    + "\"restoredUntil\":\"2026-11-13T10:00:00Z\"}");
        });

        EuclidEsm esm = newClient();
        ObjectLifecycleResponse response = esm.restoreObject("obj-ern", 7L);
        esm.restoreObject("incoming", "a.xml", null);

        assertEquals("{\"ern\":\"obj-ern\",\"days\":7}", bodies.get(0));
        // Left out rather than sent as null: the server falls back to the covering rule's days.
        assertFalse(bodies.get(1).contains("days"));
        assertEquals("2026-11-13T10:00:00Z", response.restoredUntil());
    }

    @Test
    void verifyObjectsParsesThePageAndWhereTheNextStarts() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"bucketErn\":\"bucket-ern\",\"afterKey\":\"\",\"scanned\":3,\"checked\":2,"
                    + "\"skipped\":1,\"nextKey\":\"c.xml\",\"problems\":[{\"key\":\"b.xml\",\"ern\":\"obj-b\","
                    + "\"problem\":\"short\",\"recordedSize\":100,\"fileSize\":40,\"expectedFileSize\":100,"
                    + "\"internalName\":\"abc\",\"internalDir\":\"/data/1\",\"created\":\"2026-11-01T00:00:00Z\"}]}");
        });

        VerifyObjectsResponse page = newClient().verifyObjects("bucket-ern", null, 3);

        assertEquals("verify-objects", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"bucketErn\":\"bucket-ern\"", "\"afterKey\":\"\"", "\"limit\":3");
        assertEquals(2, page.checked());
        assertEquals(1, page.skipped());
        assertEquals("c.xml", page.nextKey());
        ObjectProblem problem = page.problems().getFirst();
        assertEquals("short", problem.problem());
        assertEquals(40, problem.fileSize());
        assertNull(problem.detail());
    }

    @Test
    void getBucketAsksByErnWhenGivenOne() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"bucket\":{\"name\":\"photos\",\"ern\":\"ern:esm:eu-central-1:1:dev:bucket:photos\"}}");
        });

        // A name and an ERN are told apart here rather than by the caller, so one method serves
        // both - and a name is resolved in this client's own namespace, which an ERN is not.
        newClient().getBucket("ern:esm:eu-central-1:1:dev:bucket:photos");

        assertBodyContains(received.get().body(), "\"ern\":\"ern:esm:eu-central-1:1:dev:bucket:photos\"");
    }

    @Test
    void getBucketSizeParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"size\":2048}");
        });

        GetBucketSizeResponse response = newClient().getBucketSize("bucket-ern");

        assertEquals("get-bucket-size", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"bucket-ern\"");
        assertEquals(2048, response.size());
    }

    @Test
    void listObjectsUsesDefaultsAndParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"objects\":[{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\","
                    + "\"key\":\"a.txt\",\"size\":11,\"status\":\"AVAILABLE\",\"contentType\":\"text/plain\","
                    + "\"md5Sum\":\"abc\",\"created\":\"2026-01-01\",\"modified\":\"2026-01-02\"}],\"total\":1}");
        });

        ListObjectsResponse response = newClient().listObjects("bucket-ern");

        assertEquals("list-objects", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"bucketErn\":\"bucket-ern\"", "\"prefix\":\"\"",
                "\"pageSize\":10", "\"pageIndex\":0", "\"sortColumn\":\"name\"");
        assertEquals(1, response.total());
        assertEquals("a.txt", response.objects().getFirst().key());
    }

    @Test
    void listObjectsWithExplicitParameters() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"objects\":[],\"total\":0}");
        });

        newClient().listObjects("bucket-ern", "a", 25, 2, "created");

        assertBodyContains(received.get().body(), "\"prefix\":\"a\"", "\"pageSize\":25", "\"pageIndex\":2",
                "\"sortColumn\":\"created\"");
    }

    @Test
    void deleteObjectSendsErn() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{}");
        });

        newClient().deleteObject("obj-ern");

        assertEquals("delete-object", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"obj-ern\"");
    }

    @Test
    void abortUploadSendsTheIdAndReadsWhatWasDiscarded() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"uploadId\":\"upload-1\",\"bucketErn\":\"bucket-ern\","
                    + "\"key\":\"onix/big.xml\",\"parts\":12,\"objectRemoved\":true}");
        });

        AbortUploadResponse response = newClient().abortUpload("upload-1");

        assertEquals("abort-upload", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"uploadId\":\"upload-1\"");
        assertEquals("onix/big.xml", response.key());
        assertEquals(12, response.parts());
        assertTrue(response.objectRemoved());
    }

    @Test
    void abortUploadReportsAnObjectThatSurvivedTheAbandonedReUpload() throws Exception {
        // A re-upload's row is the previous version - still published, still readable - so it is
        // not removed, and the difference is what a caller cleaning up has to be able to see.
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"uploadId\":\"upload-1\",\"parts\":3,\"objectRemoved\":false}");
        });

        assertFalse(newClient().abortUpload("upload-1").objectRemoved());
    }

    @Test
    void abortUploadSurfacesAnUploadThatIsNotThere() throws Exception {
        // Also what a completed upload answers, since completing it takes the staging with it.
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 404, "{\"error\":\"Upload not found, id: gone\"}");
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().abortUpload("gone"));

        assertEquals("esm", exception.service());
        assertEquals("abort-upload", exception.action());
        assertEquals(404, exception.statusCode());
    }

    @Test
    void deleteBucketInTheBackgroundReportsTheJobItStarted() throws Exception {
        // A bucket goes with its objects, and a large one is emptied in the background first. The
        // job is what outlives the instance that took it on.
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 202, "{\"ern\":\"bucket-ern\",\"async\":true,"
                    + "\"jobId\":\"job-7\",\"objects\":40000}");
        });

        DeleteBucketResponse response = newClient().deleteBucket("bucket-ern", true);

        assertEquals("delete-bucket", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"async\":true");
        assertEquals(40000, response.count());
        assertEquals("job-7", response.jobId());
        assertTrue(response.async());
    }

    @Test
    void deleteBucketInlineAnswersWithAnEmptyBody() throws Exception {
        // 200 and nothing to read: the bucket is gone by then, so there is nothing to say and
        // nothing wrong with saying nothing. The extractor must not treat that as malformed.
        server = startServer(exchange -> sendResponse(exchange, 200, ""));

        DeleteBucketResponse response = newClient().deleteBucket("bucket-ern", false);

        assertFalse(response.async());
        assertEquals(0, response.count());
    }

    @Test
    void purgeBucketInTheBackgroundReadsObjectsAsTheCount() throws Exception {
        // "objects" when it is taken on, "count" when it runs inline: the same figure at two points
        // in the same work, and count() reads it either way.
        server = startServer(exchange -> sendResponse(exchange, 202,
                "{\"ern\":\"bucket-ern\",\"async\":true,\"jobId\":\"job-42\",\"objects\":120000}"));

        PurgeBucketResponse response = newClient().purgeBucket("bucket-ern", "", true);

        assertEquals(120000, response.count());
        assertEquals("job-42", response.jobId());
        assertTrue(response.async());
    }

    @Test
    void purgeBucketParsesResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"count\":5}");
        });

        PurgeBucketResponse response = newClient().purgeBucket("bucket-ern");

        assertEquals("purge-bucket", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"bucket-ern\"");
        assertEquals(5, response.count());
    }

    @Test
    void nonSuccessResponseThrowsEuclidServiceException() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 500, "{\"error\":\"boom\"}"));

        EuclidEsm esm = newClient();
        EuclidServiceException exception =
                assertThrows(EuclidServiceException.class, () -> esm.createBucket("photos"));

        assertEquals("esm", exception.service());
        assertEquals("create-bucket", exception.action());
        assertEquals(500, exception.statusCode());
        assertTrue(exception.responseBody().contains("boom"));
    }

    /**
     * Attributes belong on the upload, not on a call after it. EsmServer::handleCompleteUpload is
     * what reads the x-euclid-attributes header, and the object row its background pass writes at
     * the end is built from it - so an attribute added once the upload returns is written to a row
     * that pass then replaces. Asserted on complete-upload rather than create-upload because that
     * is the request the server actually looks at; sending it on the other one is silently
     * ignored, which looks exactly like the attributes never being set.
     */
    @Test
    void uploadFileCarriesItsAttributesOnCompleteUpload(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("data.bin");
        Files.writeString(file, "ABCDEFGHIJ", StandardCharsets.US_ASCII);

        AtomicReference<String> attributesHeader = new AtomicReference<>();

        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            switch (action) {
                case "create-upload" -> {
                    exchange.getRequestBody().readAllBytes();
                    sendResponse(exchange, 200, "{\"uploadId\":\"upload-1\",\"bucketErn\":\"bucket-ern\",\"key\":\"data.bin\"}");
                }
                case "upload-part" -> {
                    exchange.getRequestBody().readAllBytes();
                    sendResponse(exchange, 200, "{}");
                }
                case "complete-upload" -> {
                    attributesHeader.set(exchange.getRequestHeaders().getFirst("x-euclid-attributes"));
                    sendResponse(exchange, 200,
                        "{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\",\"key\":\"data.bin\","
                                + "\"size\":10,\"status\":\"AVAILABLE\",\"contentType\":\"application/octet-stream\",\"md5Sum\":\"abc\"}");
                }
                default -> sendResponse(exchange, 500, "{\"error\":\"unexpected action " + action + "\"}");
            }
        });

        // Part size 4 against a 10-byte file: three parts, so this stays a multipart upload.
        // Below the part size uploadFile sends one put-object instead and never calls
        // complete-upload, which is what this asserts on.
        newClient().uploadFile("bucket-ern", "data.bin", file, 4, 1,
                Map.of("file_origin", new Variant("string", "FTP_UPLOAD")));

        assertEquals("{\"file_origin\":{\"type\":\"string\",\"value\":\"FTP_UPLOAD\"}}", attributesHeader.get());
    }

    /**
     * A producer's priority has to survive a hop through a bucket, and a bucket has no notion of
     * one - so it rides in euclid's own attribute map, kept apart from the caller's so that a user
     * attribute called "priority" means nothing and euclid can add a system attribute later without
     * colliding with something already stored. EsmServer reads x-euclid-system-attributes, puts
     * them on the object, and sends them with the bucket notification; the message that lands in
     * the subscribed queue takes its priority from there.
     */
    @Test
    void putObjectSendsSystemAttributesSeparatelyFromTheCallersOwn() throws Exception {
        AtomicReference<String> attributesHeader = new AtomicReference<>();
        AtomicReference<String> systemAttributesHeader = new AtomicReference<>();

        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            attributesHeader.set(exchange.getRequestHeaders().getFirst("x-euclid-attributes"));
            systemAttributesHeader.set(exchange.getRequestHeaders().getFirst("x-euclid-system-attributes"));
            sendResponse(exchange, 200, "{}");
        });

        newClient().putObject("bucket-ern", "data.bin", "ABC".getBytes(StandardCharsets.US_ASCII),
                Map.of("file_origin", new Variant("string", "FTP_UPLOAD")),
                Map.of("priority", new Variant("string", "LOW")));

        assertEquals("{\"file_origin\":{\"type\":\"string\",\"value\":\"FTP_UPLOAD\"}}", attributesHeader.get());
        assertEquals("{\"priority\":{\"type\":\"string\",\"value\":\"LOW\"}}", systemAttributesHeader.get());
    }

    /**
     * A file large enough to be split into parts is exactly the one whose priority somebody
     * bothered to decide, so losing the envelope here would make the priority depend on the file's
     * size. Asserted on complete-upload for the same reason the attribute test is.
     */
    @Test
    void uploadFileCarriesSystemAttributesOnCompleteUpload(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("data.bin");
        Files.writeString(file, "ABCDEFGHIJ", StandardCharsets.US_ASCII);

        AtomicReference<String> systemAttributesHeader = new AtomicReference<>();

        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            switch (action) {
                case "create-upload" -> {
                    exchange.getRequestBody().readAllBytes();
                    sendResponse(exchange, 200, "{\"uploadId\":\"upload-1\",\"bucketErn\":\"bucket-ern\",\"key\":\"data.bin\"}");
                }
                case "upload-part" -> {
                    exchange.getRequestBody().readAllBytes();
                    sendResponse(exchange, 200, "{}");
                }
                case "complete-upload" -> {
                    systemAttributesHeader.set(exchange.getRequestHeaders().getFirst("x-euclid-system-attributes"));
                    sendResponse(exchange, 200,
                        "{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\",\"key\":\"data.bin\","
                                + "\"size\":10,\"status\":\"AVAILABLE\",\"contentType\":\"application/octet-stream\",\"md5Sum\":\"abc\"}");
                }
                default -> sendResponse(exchange, 500, "{\"error\":\"unexpected action " + action + "\"}");
            }
        });

        // Part size 4, not 8 MB: a 10-byte file under the part size goes up whole, by a route
        // that has no complete-upload for this to read the header from.
        newClient().uploadFile("bucket-ern", "data.bin", file, 4, 1, null,
                Map.of("priority", new Variant("string", "LOW")));

        assertEquals("{\"priority\":{\"type\":\"string\",\"value\":\"LOW\"}}", systemAttributesHeader.get());
    }

    /** An upload with nothing to say sends no header at all, rather than an empty object. */
    @Test
    void uploadFileWithoutAttributesSendsNoAttributesHeader(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("data.bin");
        Files.writeString(file, "ABCDEFGHIJ", StandardCharsets.US_ASCII);

        AtomicReference<String> attributesHeader = new AtomicReference<>();

        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            switch (action) {
                case "create-upload" -> {
                    exchange.getRequestBody().readAllBytes();
                    sendResponse(exchange, 200, "{\"uploadId\":\"upload-1\",\"bucketErn\":\"bucket-ern\",\"key\":\"data.bin\"}");
                }
                case "upload-part" -> {
                    exchange.getRequestBody().readAllBytes();
                    sendResponse(exchange, 200, "{}");
                }
                case "complete-upload" -> {
                    attributesHeader.set(exchange.getRequestHeaders().getFirst("x-euclid-attributes"));
                    sendResponse(exchange, 200,
                        "{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\",\"key\":\"data.bin\","
                                + "\"size\":10,\"status\":\"AVAILABLE\",\"contentType\":\"application/octet-stream\",\"md5Sum\":\"abc\"}");
                }
                default -> sendResponse(exchange, 500, "{\"error\":\"unexpected action " + action + "\"}");
            }
        });

        newClient().uploadFile("bucket-ern", "data.bin", file, 4, 1);

        assertNull(attributesHeader.get());
    }

    @Test
    void uploadFileSplitsIntoPartsUploadsThemAndCompletes(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("data.bin");
        Files.writeString(file, "ABCDEFGHIJ", StandardCharsets.US_ASCII);

        ConcurrentHashMap<Long, byte[]> partsByNumber = new ConcurrentHashMap<>();
        AtomicReference<String> createUploadConcurrencyHeader = new AtomicReference<>();
        AtomicReference<SignableRequest> completeUploadRequest = new AtomicReference<>();

        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            switch (action) {
                case "create-upload" -> {
                    createUploadConcurrencyHeader.set(exchange.getRequestHeaders().getFirst("x-euclid-expected-concurrency"));
                    exchange.getRequestBody().readAllBytes();
                    sendResponse(exchange, 200, "{\"uploadId\":\"upload-1\",\"bucketErn\":\"bucket-ern\",\"key\":\"data.bin\"}");
                }
                case "upload-part" -> {
                    long partNumber = Long.parseLong(exchange.getRequestHeaders().getFirst("x-euclid-part-number"));
                    partsByNumber.put(partNumber, exchange.getRequestBody().readAllBytes());
                    sendResponse(exchange, 200, "{}");
                }
                case "complete-upload" -> {
                    completeUploadRequest.set(captureRequest(exchange));
                    sendResponse(exchange, 200, "{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\",\"key\":\"data.bin\","
                            + "\"size\":10,\"status\":\"AVAILABLE\",\"contentType\":\"application/octet-stream\",\"md5Sum\":\"abc\"}");
                }
                default -> sendResponse(exchange, 500, "{\"error\":\"unexpected action " + action + "\"}");
            }
        });

        CompleteUploadResponse response = newClient().uploadFile("bucket-ern", "data.bin", file, 4, 2);

        assertEquals("2", createUploadConcurrencyHeader.get());
        assertEquals(3, partsByNumber.size(), "10 bytes split into 4-byte parts should yield 3 parts");

        SortedMap<Long, byte[]> ordered = new TreeMap<>(partsByNumber);
        ByteArrayOutputStream reassembled = new ByteArrayOutputStream();
        for (byte[] part : ordered.values()) {
            reassembled.writeBytes(part);
        }
        assertArrayEquals("ABCDEFGHIJ".getBytes(StandardCharsets.US_ASCII), reassembled.toByteArray());
        assertArrayEquals("ABCD".getBytes(StandardCharsets.US_ASCII), ordered.get(1L));
        assertArrayEquals("IJ".getBytes(StandardCharsets.US_ASCII), ordered.get(3L));

        assertBodyContains(completeUploadRequest.get().body(), "\"uploadId\":\"upload-1\"");
        assertEquals("obj-ern", response.ern());
        assertEquals(10, response.size());
    }

    // create-upload and complete-upload bracket every part of an upload, so a transient 5xx on
    // either one discards the whole file - they retry on the same terms the parts between them do.
    @Test
    void uploadFileRetriesTransientServerErrorsOnCreateAndCompleteUpload(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("data.bin");
        Files.writeString(file, "ABCD", StandardCharsets.US_ASCII);

        AtomicInteger createUploadAttempts = new AtomicInteger();
        AtomicInteger completeUploadAttempts = new AtomicInteger();

        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            exchange.getRequestBody().readAllBytes();
            switch (action) {
                case "create-upload" -> {
                    if (createUploadAttempts.incrementAndGet() == 1) {
                        sendResponse(exchange, 500, "{\"error\":\"internal server error\"}");
                    } else {
                        sendResponse(exchange, 200, "{\"uploadId\":\"upload-1\",\"bucketErn\":\"bucket-ern\",\"key\":\"data.bin\"}");
                    }
                }
                case "upload-part" -> sendResponse(exchange, 200, "{}");
                case "complete-upload" -> {
                    if (completeUploadAttempts.incrementAndGet() == 1) {
                        sendResponse(exchange, 500, "{\"error\":\"internal server error\"}");
                    } else {
                        sendResponse(exchange, 200, "{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\",\"key\":\"data.bin\","
                                + "\"size\":4,\"status\":\"AVAILABLE\",\"contentType\":\"application/octet-stream\",\"md5Sum\":\"abc\"}");
                    }
                }
                default -> sendResponse(exchange, 500, "{\"error\":\"unexpected action " + action + "\"}");
            }
        });

        CompleteUploadResponse response = newClient().uploadFile("bucket-ern", "data.bin", file, 4, 1);

        assertEquals(2, createUploadAttempts.get(), "create-upload should have been retried once after the 500");
        assertEquals(2, completeUploadAttempts.get(), "complete-upload should have been retried once after the 500");
        assertEquals("obj-ern", response.ern());
    }

    // A 4xx says the request itself is wrong, so repeating it can only waste the caller's time.
    @Test
    void uploadFileDoesNotRetryClientErrorOnCreateUpload(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("data.bin");
        Files.writeString(file, "ABCD", StandardCharsets.US_ASCII);

        AtomicInteger createUploadAttempts = new AtomicInteger();
        server = startServer(exchange -> {
            createUploadAttempts.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 404, "{\"error\":\"Bucket not found, ern: bucket-ern\"}");
        });

        EuclidEsm esm = newClient();
        EuclidServiceException exception =
                assertThrows(EuclidServiceException.class, () -> esm.uploadFile("bucket-ern", "data.bin", file, 4, 1));

        assertEquals(1, createUploadAttempts.get(), "a 4xx should fail on the first attempt");
        assertEquals("esm", exception.service());
        assertEquals("create-upload", exception.action());
        assertEquals(404, exception.statusCode());
        assertTrue(exception.responseBody().contains("Bucket not found"));
    }

    /**
     * An empty file is below any part size, so it goes the same way every other small file does:
     * one put-object, with an empty body. It used to create an upload, send a single empty part
     * and complete it - three calls to store nothing - which the loop below could not produce on
     * its own, so there was a branch in uploadFile purely to manufacture that empty part. The
     * object that results is identical either way: zero bytes at the key.
     */
    @Test
    void uploadFileWithAnEmptyFileSendsOnePutObject(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("empty.bin");
        Files.createFile(file);

        List<String> actions = Collections.synchronizedList(new ArrayList<>());
        AtomicReference<byte[]> body = new AtomicReference<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            actions.add(action);
            if ("put-object".equals(action)) {
                body.set(exchange.getRequestBody().readAllBytes());
                sendResponse(exchange, 200, "{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\",\"key\":\"empty.bin\","
                        + "\"size\":0,\"status\":\"AVAILABLE\",\"contentType\":\"application/octet-stream\",\"md5Sum\":\"abc\"}");
                return;
            }
            sendResponse(exchange, 500, "{\"error\":\"unexpected action " + action + "\"}");
        });

        CompleteUploadResponse response = newClient().uploadFile("bucket-ern", "empty.bin", file);

        assertEquals(List.of("put-object"), actions);
        assertArrayEquals(new byte[0], body.get());
        assertEquals(0, response.size());
    }

    /**
     * One part is not a multipart upload.
     *
     * <p>Below the part size the file goes up whole. create-upload, upload-part and complete-upload
     * are three round trips, plus an upload directory, a part file, an assembly pass and a separate
     * MD5 on the server - none of which buys anything when there is only ever going to be one part.
     *
     * <p>Measured on a development installation before this existed: 43,616 create-upload against
     * 41,104 upload-part over twenty minutes, so 0.94 parts per upload - essentially every one was
     * single-part - and 793,614 objects written in an hour, every one of them under a kilobyte.
     */
    @Test
    void uploadFileBelowThePartSizeSendsOnePutObject(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("small.bin");
        Files.writeString(file, "ABCDEFGHIJ", StandardCharsets.US_ASCII);

        List<String> actions = Collections.synchronizedList(new ArrayList<>());
        AtomicReference<byte[]> body = new AtomicReference<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            actions.add(action);
            if ("put-object".equals(action)) {
                body.set(exchange.getRequestBody().readAllBytes());
                sendResponse(exchange, 200, "{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\",\"key\":\"small.bin\","
                        + "\"size\":10,\"status\":\"AVAILABLE\",\"contentType\":\"application/octet-stream\",\"md5Sum\":\"abc\"}");
                return;
            }
            sendResponse(exchange, 500, "{\"error\":\"unexpected action " + action + "\"}");
        });

        CompleteUploadResponse response = newClient().uploadFile("bucket-ern", "small.bin", file, 1024, 4);

        // One call, and the whole file in it. Not "no create-upload" - the list, so that a stray
        // extra request would fail here rather than pass unnoticed.
        assertEquals(List.of("put-object"), actions);
        assertArrayEquals("ABCDEFGHIJ".getBytes(StandardCharsets.US_ASCII), body.get());
        assertEquals("obj-ern", response.ern());
    }

    @Test
    void uploadFileAtExactlyThePartSizeStillUsesMultipart(@TempDir Path tempDir) throws Exception {

        // The boundary, stated rather than left to the reader: strictly below goes whole, equal
        // does not. A file exactly one part long has nothing to gain either way, so what matters
        // is that the rule is definite and the same at both ends of it.
        Path file = tempDir.resolve("exact.bin");
        Files.writeString(file, "ABCDEFGHIJ", StandardCharsets.US_ASCII);

        List<String> actions = Collections.synchronizedList(new ArrayList<>());
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            actions.add(action);
            exchange.getRequestBody().readAllBytes();
            switch (action) {
                case "create-upload" -> sendResponse(exchange, 200, "{\"uploadId\":\"upload-1\",\"bucketErn\":\"bucket-ern\",\"key\":\"exact.bin\"}");
                case "upload-part" -> sendResponse(exchange, 200, "{}");
                case "complete-upload" -> sendResponse(exchange, 200,
                        "{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\",\"key\":\"exact.bin\","
                                + "\"size\":10,\"status\":\"AVAILABLE\",\"contentType\":\"application/octet-stream\",\"md5Sum\":\"abc\"}");
                default -> sendResponse(exchange, 500, "{\"error\":\"unexpected action " + action + "\"}");
            }
        });

        newClient().uploadFile("bucket-ern", "exact.bin", file, 10, 1);

        assertTrue(actions.contains("create-upload"), "a file exactly one part long is still a multipart upload");
        assertFalse(actions.contains("put-object"));
    }

    @Test
    void aSmallUploadStillCarriesItsAttributes(@TempDir Path tempDir) throws Exception {

        // The risk in the shortcut: put-object takes attributes on a different header pair from
        // complete-upload, so a file that changed route could quietly lose the metadata whatever
        // put it there knows about it - which for the parser is which datenlieferant it came from
        // and how urgent it is.
        Path file = tempDir.resolve("small.bin");
        Files.writeString(file, "ABCDEFGHIJ", StandardCharsets.US_ASCII);

        AtomicReference<String> attributes = new AtomicReference<>();
        AtomicReference<String> systemAttributes = new AtomicReference<>();
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            attributes.set(exchange.getRequestHeaders().getFirst("x-euclid-attributes"));
            systemAttributes.set(exchange.getRequestHeaders().getFirst("x-euclid-system-attributes"));
            sendResponse(exchange, 200, "{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\",\"key\":\"small.bin\","
                    + "\"size\":10,\"status\":\"AVAILABLE\",\"contentType\":\"application/octet-stream\",\"md5Sum\":\"abc\"}");
        });

        newClient().uploadFile("bucket-ern", "small.bin", file, 1024, 1,
                Map.of("file_origin", new Variant("string", "FTP_UPLOAD")),
                Map.of("priority", new Variant("string", "HIGH")));

        assertEquals("{\"file_origin\":{\"type\":\"string\",\"value\":\"FTP_UPLOAD\"}}", attributes.get());
        assertEquals("{\"priority\":{\"type\":\"string\",\"value\":\"HIGH\"}}", systemAttributes.get());
    }

    @Test
    void uploadFileRetriesTransientPartFailureAndSucceeds(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("data.bin");
        Files.writeString(file, "hello world", StandardCharsets.US_ASCII);

        AtomicInteger uploadPartAttempts = new AtomicInteger();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            switch (action) {
                case "create-upload" -> {
                    exchange.getRequestBody().readAllBytes();
                    sendResponse(exchange, 200, "{\"uploadId\":\"upload-1\",\"bucketErn\":\"bucket-ern\",\"key\":\"data.bin\"}");
                }
                case "upload-part" -> {
                    exchange.getRequestBody().readAllBytes();
                    if (uploadPartAttempts.getAndIncrement() == 0) {
                        sendResponse(exchange, 503, "{\"error\":\"transient\"}");
                    } else {
                        sendResponse(exchange, 200, "{}");
                    }
                }
                case "complete-upload" -> {
                    exchange.getRequestBody().readAllBytes();
                    sendResponse(exchange, 200, "{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\",\"key\":\"data.bin\","
                            + "\"size\":11,\"status\":\"AVAILABLE\",\"contentType\":\"application/octet-stream\",\"md5Sum\":\"abc\"}");
                }
                default -> sendResponse(exchange, 500, "{\"error\":\"unexpected action " + action + "\"}");
            }
        });

        // Part size exactly the file's size: one part, and still a multipart upload, because the
        // put-object branch is strictly below the part size. That keeps the count here about the
        // retry rather than about how many pieces the file was cut into.
        CompleteUploadResponse response = newClient().uploadFile("bucket-ern", "data.bin", file, 11, 1);

        assertEquals(2, uploadPartAttempts.get(), "should retry once after the transient 503 and then succeed");
        assertEquals("obj-ern", response.ern());
    }

    @Test
    void uploadFileThrowsWhenPartUploadPermanentlyFails(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("data.bin");
        Files.writeString(file, "hello world", StandardCharsets.US_ASCII);

        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            if ("create-upload".equals(action)) {
                exchange.getRequestBody().readAllBytes();
                sendResponse(exchange, 200, "{\"uploadId\":\"upload-1\",\"bucketErn\":\"bucket-ern\",\"key\":\"data.bin\"}");
            } else if ("upload-part".equals(action)) {
                exchange.getRequestBody().readAllBytes();
                sendResponse(exchange, 400, "{\"error\":\"bad request\"}");
            } else {
                sendResponse(exchange, 500, "{\"error\":\"unexpected action " + action + "\"}");
            }
        });

        EuclidEsm esm = newClient();
        IOException exception = assertThrows(IOException.class,
                () -> esm.uploadFile("bucket-ern", "data.bin", file, 4, 1));
        assertTrue(exception.getMessage().contains("upload-file failed"));
    }

    @Test
    void uploadPartAlwaysUsesBearerTokenEvenWithAccessKeyConfigured(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("data.bin");
        Files.writeString(file, "hello world", StandardCharsets.US_ASCII);

        AtomicReference<String> createUploadAuth = new AtomicReference<>();
        AtomicReference<String> uploadPartAuth = new AtomicReference<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            switch (action) {
                case "create-upload" -> {
                    createUploadAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
                    exchange.getRequestBody().readAllBytes();
                    sendResponse(exchange, 200, "{\"uploadId\":\"upload-1\",\"bucketErn\":\"bucket-ern\",\"key\":\"data.bin\"}");
                }
                case "upload-part" -> {
                    uploadPartAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
                    exchange.getRequestBody().readAllBytes();
                    sendResponse(exchange, 200, "{}");
                }
                case "complete-upload" -> {
                    exchange.getRequestBody().readAllBytes();
                    sendResponse(exchange, 200, "{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\",\"key\":\"data.bin\","
                            + "\"size\":11,\"status\":\"AVAILABLE\",\"contentType\":\"application/octet-stream\",\"md5Sum\":\"abc\"}");
                }
                default -> sendResponse(exchange, 500, "{\"error\":\"unexpected action " + action + "\"}");
            }
        });

        EuclidEsm esm = new EuclidEsm(baseUrl(), "my-jwt-token", "eu-central-1", "863459426936", "alice",
                "AKIDEXAMPLE", "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY", null, null);
        esm.uploadFile("bucket-ern", "data.bin", file, 4, 1);

        assertTrue(createUploadAuth.get().startsWith("AWS4-HMAC-SHA256 "), "create-upload should be SigV4-signed");
        assertEquals("Bearer my-jwt-token", uploadPartAuth.get());
    }

    @Test
    void createBucketSendsNamespaceHeaderWhenConfigured() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"photos\",\"ern\":\"bucket-ern\"}");
        });

        new EuclidEsm(baseUrl(), "test-token", "eu-central-1", "863459426936", "alice", null, null, null, "prod")
                .createBucket("photos");

        assertEquals("prod", received.get().header("x-euclid-namespace"));
    }

    @Test
    void createBucketOmitsNamespaceHeaderWhenUnset() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"photos\",\"ern\":\"bucket-ern\"}");
        });

        newClient().createBucket("photos");

        assertEquals("", received.get().header("x-euclid-namespace"));
    }

    @Test
    void getObjectCountAsksForTheWholeBucket() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"count\":42}");
        });

        GetObjectCountResponse response = newClient().getObjectCount("bucket-ern");

        assertEquals("get-object-count", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"bucket-ern\"");
        assertEquals("bucket-ern", response.ern());
        assertEquals(42, response.count());
    }

    @Test
    void getObjectCountExactCountsTheBucket() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200,
                    "{\"ern\":\"bucket-ern\",\"prefix\":\"\",\"includeDirectories\":false,\"count\":9}");
        });

        GetObjectCountResponse response = newClient().getObjectCount("bucket-ern", true);

        assertEquals("count-objects", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"bucket-ern\"", "\"prefix\":\"\"",
                "\"includeDirectories\":false");
        assertEquals("bucket-ern", response.ern());
        assertEquals(9, response.count());
    }

    @Test
    void getObjectCountNotExactReadsTheStoredTotal() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"count\":42}");
        });

        GetObjectCountResponse response = newClient().getObjectCount("bucket-ern", false);

        assertEquals("get-object-count", received.get().header("x-euclid-action"));
        assertEquals(42, response.count());
    }

    @Test
    void getBucketCountAsksListBucketsForOnePageAndReturnsItsTotal() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"buckets\":[{\"name\":\"photos\"}],\"total\":12}");
        });

        GetBucketCountResponse response = newClient().getBucketCount("^ph", "regex", true);

        assertEquals("list-buckets", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"prefix\":\"^ph\"", "\"matchType\":\"regex\"",
                "\"pageSize\":1", "\"pageIndex\":0", "\"includeInternal\":true");
        assertEquals(12, response.count());
        assertEquals("^ph", response.prefix());
        assertEquals("regex", response.matchType());
        assertTrue(response.includeInternal());
    }

    @Test
    void getBucketCountWithoutFilterSendsNoMatchTypeAndEchoesNoFilter() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"buckets\":[],\"total\":4}");
        });

        GetBucketCountResponse response = newClient().getBucketCount();

        assertFalse(received.get().body().contains("matchType"),
                "an unset match type stays off the wire, as list-buckets leaves it off");
        assertFalse(received.get().body().contains("includeInternal"));
        assertEquals(4, response.count());
        assertNull(response.prefix());
        assertNull(response.matchType());
        assertFalse(response.includeInternal());
    }

    @Test
    void getBucketCountRefusesAnAnswerWithoutTotal() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 200, "{\"buckets\":[]}");
        });

        assertThrows(EuclidServiceException.class, () -> newClient().getBucketCount("ph"));
    }

    @Test
    void countObjectsSendsThePrefixAndTheDirectoryChoice() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200,
                    "{\"ern\":\"bucket-ern\",\"prefix\":\"photos/\",\"includeDirectories\":true,\"count\":42}");
        });

        CountObjectsResponse response = newClient().countObjects("bucket-ern", "photos/", true);

        // The action that actually honours a prefix - get-object-count took one until euclid
        // 1.0.73 and ignored it, answering the whole bucket's stored figure.
        assertEquals("count-objects", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"bucket-ern\"", "\"prefix\":\"photos/\"",
                "\"includeDirectories\":true");
        assertEquals("photos/", response.prefix());
        assertTrue(response.includeDirectories());
        assertEquals(42, response.count());
    }

    @Test
    void countObjectsDefaultsToTheWholeBucketWithoutDirectories() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200,
                    "{\"ern\":\"bucket-ern\",\"prefix\":\"\",\"includeDirectories\":false,\"count\":7}");
        });

        CountObjectsResponse response = newClient().countObjects("bucket-ern");

        // Both defaults go on the wire rather than being left out: the server reads an absent
        // field as false and an absent prefix as empty, which is the same thing, but a request
        // that says what it means is one a packet capture explains.
        assertBodyContains(received.get().body(), "\"prefix\":\"\"", "\"includeDirectories\":false");
        assertEquals(7, response.count());
    }

    @Test
    void bucketTagActionsSendTheKeyAndValue() throws Exception {
        Map<String, String> bodyByAction = new ConcurrentHashMap<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            bodyByAction.put(action, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            sendResponse(exchange, 200, "{}");
        });

        EuclidEsm esm = newClient();
        esm.addBucketTag("bucket-ern", "owner", "alice");
        esm.setBucketTag("bucket-ern", "owner", "bob");
        esm.deleteBucketTag("bucket-ern", "owner");

        assertBodyContains(bodyByAction.get("add-bucket-tag"), "\"ern\":\"bucket-ern\"", "\"key\":\"owner\"", "\"value\":\"alice\"");
        assertBodyContains(bodyByAction.get("set-bucket-tag"), "\"ern\":\"bucket-ern\"", "\"key\":\"owner\"", "\"value\":\"bob\"");
        assertBodyContains(bodyByAction.get("delete-bucket-tag"), "\"ern\":\"bucket-ern\"", "\"key\":\"owner\"");
    }

    @Test
    void objectAttributeActionsRoundTripTypedValues() throws Exception {
        Map<String, String> bodyByAction = new ConcurrentHashMap<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            bodyByAction.put(action, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            switch (action) {
                case "add-object-attribute", "set-object-attribute" -> sendResponse(exchange, 200,
                        "{\"ern\":\"obj-ern\",\"name\":\"revision\",\"value\":{\"type\":\"long\",\"value\":\"7\"}}");
                case "list-object-attributes" -> sendResponse(exchange, 200,
                        "{\"ern\":\"obj-ern\",\"total\":2,\"attributes\":{\"revision\":{\"type\":\"long\",\"value\":\"7\"},"
                                + "\"source\":{\"type\":\"string\",\"value\":\"pim\"}}}");
                default -> sendResponse(exchange, 200, "{}");
            }
        });

        EuclidEsm esm = newClient();
        ObjectAttributeResponse added = esm.addObjectAttribute("obj-ern", "revision", new Variant("long", 7L));
        esm.setObjectAttribute("obj-ern", "revision", new Variant("long", 8L));
        ListObjectAttributesResponse listed = esm.listObjectAttributes("obj-ern");
        esm.deleteObjectAttribute("obj-ern", "revision");

        assertBodyContains(bodyByAction.get("add-object-attribute"), "\"ern\":\"obj-ern\"", "\"name\":\"revision\"",
                "\"value\":{\"type\":\"long\",\"value\":7}");
        assertBodyContains(bodyByAction.get("set-object-attribute"), "\"value\":{\"type\":\"long\",\"value\":8}");
        assertBodyContains(bodyByAction.get("delete-object-attribute"), "\"ern\":\"obj-ern\"", "\"name\":\"revision\"");

        assertEquals("revision", added.name());
        assertEquals("long", added.value().type());
        assertEquals(2, listed.total());
        assertEquals("pim", listed.attributes().get("source").value());
        assertEquals("long", listed.attributes().get("revision").type());
    }

    @Test
    void subscriptionActionsRoundTrip() throws Exception {
        Map<String, String> bodyByAction = new ConcurrentHashMap<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            bodyByAction.put(action, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            switch (action) {
                case "subscribe" -> sendResponse(exchange, 200, "{\"ern\":\"sub-ern\",\"sourceErn\":\"bucket-ern\","
                        + "\"type\":\"queue\",\"targetErn\":\"queue-ern\"}");
                case "list-subscriptions" -> sendResponse(exchange, 200, "{\"total\":1,\"subscriptions\":[{"
                        + "\"ern\":\"sub-ern\",\"sourceErn\":\"bucket-ern\",\"type\":\"queue\",\"targetErn\":\"queue-ern\","
                        + "\"created\":\"2026-09-01T00:00:00Z\",\"modified\":\"2026-09-01T00:00:00Z\"}]}");
                default -> sendResponse(exchange, 200, "{}");
            }
        });

        EuclidEsm esm = newClient();
        SubscribeResponse subscribed = esm.subscribe("bucket-ern", "queue", "queue-ern");
        ListSubscriptionsResponse listed = esm.listSubscriptions("bucket-ern");
        esm.unsubscribe(subscribed.ern());

        assertBodyContains(bodyByAction.get("subscribe"), "\"sourceErn\":\"bucket-ern\"", "\"type\":\"queue\"",
                "\"targetErn\":\"queue-ern\"");
        assertBodyContains(bodyByAction.get("list-subscriptions"), "\"bucketErn\":\"bucket-ern\"");
        // unsubscribe takes the subscription's own ERN, not the bucket's or the target's.
        assertBodyContains(bodyByAction.get("unsubscribe"), "\"ern\":\"sub-ern\"");

        assertEquals("sub-ern", subscribed.ern());
        assertEquals(1, listed.total());
        assertEquals("queue-ern", listed.subscriptions().getFirst().targetErn());
    }

    @Test
    void putObjectSendsRawBytesWithBucketAndKeyHeaders() throws Exception {
        AtomicReference<byte[]> body = new AtomicReference<>();
        AtomicReference<Headers> headers = new AtomicReference<>();
        server = startServer(exchange -> {
            headers.set(exchange.getRequestHeaders());
            body.set(exchange.getRequestBody().readAllBytes());
            sendResponse(exchange, 200, "{}");
        });

        newClient().putObject("bucket-ern", "notes.txt", "hello".getBytes(StandardCharsets.US_ASCII));

        assertArrayEquals("hello".getBytes(StandardCharsets.US_ASCII), body.get());
        assertEquals("bucket-ern", headers.get().getFirst("x-euclid-bucket-ern"));
        assertEquals("notes.txt", headers.get().getFirst("x-euclid-key"));
        assertEquals("put-object", headers.get().getFirst("x-euclid-action"));
    }

    @Test
    void getObjectReturnsRawBytes() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendBinaryResponse(exchange, 200, "hello".getBytes(StandardCharsets.US_ASCII));
        });

        assertArrayEquals("hello".getBytes(StandardCharsets.US_ASCII),
                newClient().getObject("bucket-ern", "notes.txt", 1024));
    }

    @Test
    void downloadFileFetchesSmallObjectInOneRequest(@TempDir Path tempDir) throws Exception {
        AtomicInteger requests = new AtomicInteger();
        server = startServer(exchange -> {
            requests.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            sendBinaryResponse(exchange, 200, "ABCDEFGHIJ".getBytes(StandardCharsets.US_ASCII));
        });

        Path file = tempDir.resolve("nested/data.bin");
        long written = newClient().downloadFile("bucket-ern", "data.bin", file, 1024, 2);

        assertEquals(10, written);
        assertEquals(1, requests.get(), "an object that fits in one part should skip the multipart flow");
        assertArrayEquals("ABCDEFGHIJ".getBytes(StandardCharsets.US_ASCII), Files.readAllBytes(file));
    }

    @Test
    void uploadDirectoryKeysEachFileByPrefixAndRelativePath(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("a.txt"), "A");
        Files.createDirectories(tempDir.resolve("sub"));
        Files.writeString(tempDir.resolve("sub/b.txt"), "B");

        List<String> keys = Collections.synchronizedList(new ArrayList<>());
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            String key = exchange.getRequestHeaders().getFirst("x-euclid-key");
            keys.add(key);
            sendResponse(exchange, 200, "{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\",\"key\":\"" + key + "\",\"size\":1}");
        });

        List<CompleteUploadResponse> uploads = newClient().uploadDirectory("bucket-ern", tempDir, "in/", true);

        // Forward slashes whatever the platform, and the subdirectory's file included.
        assertEquals(List.of("in/a.txt", "in/sub/b.txt"), keys);
        assertEquals(2, uploads.size());
    }

    @Test
    void uploadDirectoryWithoutRecursionLeavesSubdirectoriesOut(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("a.txt"), "A");
        Files.createDirectories(tempDir.resolve("sub"));
        Files.writeString(tempDir.resolve("sub/b.txt"), "B");

        List<String> keys = Collections.synchronizedList(new ArrayList<>());
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            keys.add(exchange.getRequestHeaders().getFirst("x-euclid-key"));
            sendResponse(exchange, 200, "{\"ern\":\"obj-ern\",\"size\":1}");
        });

        newClient().uploadDirectory("bucket-ern", tempDir, null, false);

        assertEquals(List.of("a.txt"), keys);
    }

    /** Builds the list-objects answer the download tests serve, one object per key. */
    private static String objectListing(String... keys) {
        StringBuilder json = new StringBuilder("{\"objects\":[");
        for (int i = 0; i < keys.length; i++) {
            json.append(i == 0 ? "" : ",").append("{\"ern\":\"obj-").append(i).append("\",\"bucketErn\":\"bucket-ern\",\"key\":\"")
                    .append(keys[i]).append("\",\"size\":1,\"status\":\"AVAILABLE\"}");
        }
        return json.append("],\"total\":").append(keys.length).append("}").toString();
    }

    @Test
    void downloadBucketWritesDirectDescendantsWithThePrefixStripped(@TempDir Path tempDir) throws Exception {
        List<String> fetched = Collections.synchronizedList(new ArrayList<>());
        AtomicReference<String> listBody = new AtomicReference<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if ("list-objects".equals(action)) {
                listBody.set(body);
                sendResponse(exchange, 200, objectListing("in/a.txt", "in/sub/b.txt"));
                return;
            }
            String key = exchange.getRequestHeaders().getFirst("x-euclid-key");
            fetched.add(key);
            sendBinaryResponse(exchange, 200, key.getBytes(StandardCharsets.UTF_8));
        });

        List<Path> written = newClient().downloadBucket("bucket-ern", tempDir, "in/", false);

        assertBodyContains(listBody.get(), "\"prefix\":\"in/\"");
        assertEquals(List.of("in/a.txt"), fetched, "a nested key is left out without recursion");
        assertEquals(List.of(tempDir.toAbsolutePath().resolve("a.txt")), written);
        assertEquals("in/a.txt", Files.readString(tempDir.resolve("a.txt")));
    }

    @Test
    void downloadBucketRecursivelyRecreatesNestedKeys(@TempDir Path tempDir) throws Exception {
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            exchange.getRequestBody().readAllBytes();
            if ("list-objects".equals(action)) {
                sendResponse(exchange, 200, objectListing("in/a.txt", "in/sub/b.txt"));
                return;
            }
            sendBinaryResponse(exchange, 200, "x".getBytes(StandardCharsets.UTF_8));
        });

        List<Path> written = newClient().downloadBucket("bucket-ern", tempDir, "in/", true);

        assertEquals(2, written.size());
        assertTrue(Files.exists(tempDir.resolve("sub/b.txt")));
    }

    /**
     * A key is the server's data, not a trusted path: one that climbs out of the target directory
     * is refused before anything is written for it - the zip-slip guard.
     */
    @Test
    void downloadBucketRefusesAKeyThatWouldEscapeTheDirectory(@TempDir Path tempDir) throws Exception {
        Path target = tempDir.resolve("target");
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            exchange.getRequestBody().readAllBytes();
            if ("list-objects".equals(action)) {
                sendResponse(exchange, 200, objectListing("../evil.txt"));
                return;
            }
            sendBinaryResponse(exchange, 200, "x".getBytes(StandardCharsets.UTF_8));
        });

        EuclidEsm esm = newClient();
        // Recursive, since without it a key with a '/' in it is skipped as nested before the guard
        // is reached.
        assertThrows(IOException.class, () -> esm.downloadBucket("bucket-ern", target, "", true));
        assertFalse(Files.exists(tempDir.resolve("evil.txt")));
    }

    @Test
    void downloadFileOfAVersionNamesItOnGetObject(@TempDir Path tempDir) throws Exception {
        AtomicReference<String> versionHeader = new AtomicReference<>();
        server = startServer(exchange -> {
            versionHeader.set(exchange.getRequestHeaders().getFirst("x-euclid-version-id"));
            exchange.getRequestBody().readAllBytes();
            sendBinaryResponse(exchange, 200, "OLD".getBytes(StandardCharsets.US_ASCII));
        });

        Path file = tempDir.resolve("old.bin");
        newClient().downloadFile("bucket-ern", "data.bin", file, 1024, 1, "v1");

        assertEquals("v1", versionHeader.get());
        assertEquals("OLD", Files.readString(file));
    }

    @Test
    void downloadFileOfTheCurrentObjectSendsNoVersion(@TempDir Path tempDir) throws Exception {
        AtomicReference<Boolean> hadVersion = new AtomicReference<>();
        server = startServer(exchange -> {
            hadVersion.set(exchange.getRequestHeaders().containsKey("x-euclid-version-id"));
            exchange.getRequestBody().readAllBytes();
            sendBinaryResponse(exchange, 200, "NEW".getBytes(StandardCharsets.US_ASCII));
        });

        newClient().downloadFile("bucket-ern", "data.bin", tempDir.resolve("new.bin"));

        assertFalse(hadVersion.get());
    }

    /** Too large for one request, a version is downloaded in parts - and create-download carries it. */
    @Test
    void downloadFileOfALargeVersionNamesItOnCreateDownload(@TempDir Path tempDir) throws Exception {
        byte[] content = "ABCDEFGHIJ".getBytes(StandardCharsets.US_ASCII);
        AtomicReference<String> createBody = new AtomicReference<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            switch (action) {
                case "get-object" -> sendResponse(exchange, 413, "{\"error\":\"object too large\"}");
                case "create-download" -> {
                    createBody.set(body);
                    sendResponse(exchange, 200, "{\"downloadId\":\"download-1\",\"size\":10}");
                }
                case "download-part" -> {
                    int partNumber = Integer.parseInt(exchange.getRequestHeaders().getFirst("x-euclid-part-number"));
                    int partSize = Integer.parseInt(exchange.getRequestHeaders().getFirst("x-euclid-part-size"));
                    int from = (partNumber - 1) * partSize;
                    sendBinaryResponse(exchange, 200, Arrays.copyOfRange(content, from, Math.min(from + partSize, content.length)));
                }
                default -> sendResponse(exchange, 200, "{}");
            }
        });

        Path file = tempDir.resolve("v1.bin");
        newClient().downloadFile("bucket-ern", "data.bin", file, 4, 2, "v1");

        assertBodyContains(createBody.get(), "\"versionId\":\"v1\"");
        assertArrayEquals(content, Files.readAllBytes(file));
    }

    // A download's size isn't known until asked, so the single-request path is always tried first
    // and HTTP 413 is what tells the client the object needs create-download/download-part instead.
    @Test
    void downloadFileFallsBackToMultipartWhenObjectIsTooLarge(@TempDir Path tempDir) throws Exception {
        byte[] content = "ABCDEFGHIJ".getBytes(StandardCharsets.US_ASCII);
        AtomicInteger completeDownloads = new AtomicInteger();
        AtomicReference<String> createDownloadConcurrencyHeader = new AtomicReference<>();

        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            exchange.getRequestBody().readAllBytes();
            switch (action) {
                case "get-object" -> sendResponse(exchange, 413, "{\"error\":\"object too large\"}");
                case "create-download" -> {
                    createDownloadConcurrencyHeader.set(exchange.getRequestHeaders().getFirst("x-euclid-expected-concurrency"));
                    sendResponse(exchange, 200, "{\"downloadId\":\"download-1\",\"bucketErn\":\"bucket-ern\","
                            + "\"key\":\"data.bin\",\"ern\":\"obj-ern\",\"size\":10,\"contentType\":\"application/octet-stream\"}");
                }
                case "download-part" -> {
                    int partNumber = Integer.parseInt(exchange.getRequestHeaders().getFirst("x-euclid-part-number"));
                    int partSize = Integer.parseInt(exchange.getRequestHeaders().getFirst("x-euclid-part-size"));
                    int from = (partNumber - 1) * partSize;
                    int to = Math.min(from + partSize, content.length);
                    sendBinaryResponse(exchange, 200, Arrays.copyOfRange(content, from, to));
                }
                case "complete-download" -> {
                    completeDownloads.incrementAndGet();
                    sendResponse(exchange, 200, "{}");
                }
                default -> sendResponse(exchange, 500, "{\"error\":\"unexpected action " + action + "\"}");
            }
        });

        Path file = tempDir.resolve("data.bin");
        long written = newClient().downloadFile("bucket-ern", "data.bin", file, 4, 2);

        assertEquals(10, written);
        assertEquals("2", createDownloadConcurrencyHeader.get());
        assertEquals(1, completeDownloads.get());
        assertArrayEquals(content, Files.readAllBytes(file), "parts should be reassembled in order");
    }

    @Test
    void listRequestsCarrySortDirectionAndIncludeDirectories() throws Exception {
        Map<String, String> bodyByAction = new ConcurrentHashMap<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            bodyByAction.put(action, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            sendResponse(exchange, 200, "{\"total\":0,\"objects\":[],\"buckets\":[]}");
        });

        EuclidEsm esm = newClient();
        esm.listObjects("bucket-ern", "", 10, 0, "name", "desc", true);
        esm.listBuckets("", 10, 0, "name", "desc");

        assertBodyContains(bodyByAction.get("list-objects"), "\"sortDirection\":\"desc\"", "\"includeDirectories\":true");
        assertBodyContains(bodyByAction.get("list-buckets"), "\"sortDirection\":\"desc\"");
    }

    // Both defaults matter: the no-direction overloads have to keep sending something the server
    // accepts rather than dropping the field, and directories stay out of a listing unless asked for.
    @Test
    void listRequestsDefaultToAscendingWithoutDirectories() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"total\":0,\"objects\":[]}");
        });

        newClient().listObjects("bucket-ern");

        assertBodyContains(received.get().body(), "\"sortDirection\":\"asc\"", "\"includeDirectories\":false");
    }

    @Test
    void listResponsesCarryBucketTagsAndObjectAttributes() throws Exception {
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            exchange.getRequestBody().readAllBytes();
            if ("list-buckets".equals(action)) {
                sendResponse(exchange, 200, "{\"total\":1,\"buckets\":[{\"owner\":\"alice\",\"name\":\"photos\","
                        + "\"ern\":\"bucket-ern\",\"size\":10,\"objects\":1,\"tags\":{\"team\":\"platform\"},"
                        + "\"created\":\"2026-09-01T00:00:00Z\",\"modified\":\"2026-09-01T00:00:00Z\"}]}");
            } else {
                sendResponse(exchange, 200, "{\"total\":1,\"objects\":[{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\","
                        + "\"key\":\"a.bin\",\"size\":10,\"status\":\"COMPLETED\",\"contentType\":\"application/octet-stream\","
                        + "\"md5Sum\":\"abc\",\"attributes\":{\"source\":{\"type\":\"string\",\"value\":\"pim\"}},"
                        + "\"created\":\"2026-09-01T00:00:00Z\",\"modified\":\"2026-09-01T00:00:00Z\"}]}");
            }
        });

        EuclidEsm esm = newClient();
        List<Bucket> buckets = esm.listBuckets().buckets();
        ListObjectsResponse objects = esm.listObjects("bucket-ern");

        assertEquals("platform", buckets.getFirst().tags().get("team"));
        assertEquals("pim", objects.objects().getFirst().attributes().get("source").value());
    }

    @Test
    void copyAndMoveObjectSendBothEndsAndParseTheStoredObject() throws Exception {
        Map<String, String> bodyByAction = new ConcurrentHashMap<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            bodyByAction.put(action, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            sendResponse(exchange, 200, "{\"ern\":\"obj-ern\",\"bucketErn\":\"target-ern\",\"key\":\"b.bin\","
                    + "\"size\":10,\"status\":\"COMPLETED\",\"contentType\":\"application/octet-stream\","
                    + "\"md5Sum\":\"abc\",\"attributes\":{},\"created\":\"2026-01-01\",\"modified\":\"2026-01-02\"}");
        });

        EuclidEsm esm = newClient();
        EsmObject copied = esm.copyObject("source-ern", "a.bin", "target-ern", "b.bin");
        esm.moveObject("source-ern", "a.bin", "target-ern", "b.bin");

        for (String action : List.of("copy-object", "move-object")) {
            assertBodyContains(bodyByAction.get(action), "\"sourceBucketErn\":\"source-ern\"",
                    "\"sourceKey\":\"a.bin\"", "\"targetBucketErn\":\"target-ern\"", "\"targetKey\":\"b.bin\"");
        }

        assertEquals("obj-ern", copied.ern());
        assertEquals("target-ern", copied.bucketErn());
        assertEquals("b.bin", copied.key());
        assertEquals("abc", copied.md5Sum());
        assertEquals(10, copied.size());
    }

    // rename-object is a move that cannot leave the bucket, so it names one bucket and two keys
    // rather than two of each.
    @Test
    void renameObjectSendsOneBucketAndTwoKeys() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"obj-ern\",\"bucketErn\":\"bucket-ern\",\"key\":\"new.bin\","
                    + "\"size\":10,\"status\":\"COMPLETED\",\"attributes\":{}}");
        });

        EsmObject renamed = newClient().renameObject("bucket-ern", "old.bin", "new.bin");

        assertEquals("rename-object", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"bucketErn\":\"bucket-ern\"", "\"key\":\"old.bin\"",
                "\"newKey\":\"new.bin\"");
        assertEquals("new.bin", renamed.key());
    }

    // The server refuses to silently replace an object at the target rather than overwriting it.
    @Test
    void copyObjectSurfacesAConflictAtTheTarget() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 409, "{\"error\":\"Object already exists, bucket: target-ern, key: b.bin\"}");
        });

        EuclidEsm esm = newClient();
        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> esm.copyObject("source-ern", "a.bin", "target-ern", "b.bin"));

        assertEquals("esm", exception.service());
        assertEquals("copy-object", exception.action());
        assertEquals(409, exception.statusCode());
        assertTrue(exception.responseBody().contains("Object already exists"));
    }

    // A bucket subscription delivers its notification as the body of an ordinary queue or topic
    // message, so the consumer's job is to turn that body into something typed.
    @Test
    void parseBucketEventReadsANotificationDeliveredToAQueue() throws Exception {
        String messageBody = "{\"eventType\":\"esm:ObjectCreated:Put\","
                + "\"bucketErn\":\"ern:esm:eu-central-1:863459426936:bucket/invoices\","
                + "\"key\":\"invoices/2026/invoice-1.pdf\","
                + "\"ern\":\"ern:esm:eu-central-1:863459426936:object/invoice-1.pdf\","
                + "\"size\":1024,\"contentType\":\"application/pdf\",\"md5Sum\":\"abc\"}";

        BucketEvent event = EuclidEsm.parseBucketEvent(messageBody);

        assertEquals("esm:ObjectCreated:Put", event.eventType());
        assertEquals("ern:esm:eu-central-1:863459426936:bucket/invoices", event.bucketErn());
        assertEquals("invoices/2026/invoice-1.pdf", event.key());
        assertEquals("ern:esm:eu-central-1:863459426936:object/invoice-1.pdf", event.ern());
        assertEquals(1024, event.size());
        assertEquals("application/pdf", event.contentType());
        assertEquals("abc", event.md5Sum());
    }

    // A notification missing an optional field is still readable rather than throwing - a consumer
    // draining a queue should not stop on one sparse message.
    @Test
    void parseBucketEventToleratesMissingFields() throws Exception {
        BucketEvent event = EuclidEsm.parseBucketEvent(
                "{\"eventType\":\"esm:ObjectCreated:Put\",\"key\":\"a.bin\"}");

        assertEquals("esm:ObjectCreated:Put", event.eventType());
        assertEquals("a.bin", event.key());
        assertEquals(0, event.size());
        assertNull(event.contentType());
    }

    @Test
    void parseBucketEventRejectsABodyThatIsNotJson() {
        assertThrows(IOException.class, () -> EuclidEsm.parseBucketEvent("not json at all"));
    }

    @Test
    void renameBucketSendsErnAndNewNameAndParsesTheNewErn() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"archive\",\"ern\":\"ern:esm:archive\","
                    + "\"objects\":12,\"subscriptions\":2}");
        });

        RenameBucketResponse response = newClient().renameBucket("ern:esm:inbox", "archive");

        assertEquals("rename-bucket", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"ern:esm:inbox\"", "\"newName\":\"archive\"");
        assertEquals("archive", response.name());
        assertEquals("ern:esm:archive", response.ern());
        assertEquals(12, response.objects());
        assertEquals(2, response.subscriptions());
    }

    @Test
    void renameBucketSurfacesAConflictAsAServiceException() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 409, "{\"message\":\"Bucket already exists\"}"));

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().renameBucket("ern:esm:inbox", "archive"));

        assertEquals(409, exception.statusCode());
    }

    @Test
    void setBucketInternalSendsTheFlagItWasGiven() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"name\":\"artifacts\",\"internal\":true}");
        });

        SetBucketInternalResponse response = newClient().setBucketInternal("bucket-ern", true);

        assertEquals("set-bucket-internal", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"bucket-ern\"", "\"internal\":true");
        assertTrue(response.internal());
    }

    @Test
    void setBucketInternalCanClearTheFlagAgain() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"name\":\"artifacts\",\"internal\":false}");
        });

        SetBucketInternalResponse response = newClient().setBucketInternal("bucket-ern", false);

        assertBodyContains(received.get().body(), "\"internal\":false");
        assertFalse(response.internal());
    }

    @Test
    void deleteObjectsSendsTheKeysAndReportsWhatWentAgainstWhatWasAsked() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"asked\":3,\"objects\":2}");
        });

        DeleteObjectsResponse response = newClient().deleteObjects("bucket-ern", List.of("a.txt", "b.txt", "gone.txt"));

        assertEquals("delete-objects", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"bucket-ern\"",
                "\"keys\":[\"a.txt\",\"b.txt\",\"gone.txt\"]", "\"async\":false");
        assertEquals(3, response.asked());
        assertEquals(2, response.objects());
        assertFalse(response.async());
    }

    // The server answers 202 rather than 200 when it took the work on rather than finished it,
    // which is still a success - the client must not treat it as an error.
    @Test
    void deleteObjectsAsyncAcceptsTheAcceptedResponse() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 202, "{\"ern\":\"bucket-ern\",\"async\":true,\"objects\":40}");
        });

        DeleteObjectsResponse response = newClient().deleteObjects("bucket-ern", List.of("a.txt"), true);

        assertBodyContains(received.get().body(), "\"async\":true");
        assertTrue(response.async());
        assertEquals(40, response.objects());
    }

    @Test
    void touchObjectDefaultsToTheWholeBucketAndASynchronousRun() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"bucketName\":\"inbox\","
                    + "\"prefix\":\"\",\"objects\":5}");
        });

        TouchObjectResponse response = newClient().touchObject("bucket-ern");

        assertEquals("touch-object", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"bucket-ern\"", "\"prefix\":\"\"", "\"async\":false");
        assertEquals("inbox", response.bucketName());
        assertEquals(5, response.objects());
        assertFalse(response.async());
    }

    @Test
    void touchObjectCarriesThePrefixAndTheAsyncFlag() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 202, "{\"ern\":\"bucket-ern\",\"bucketName\":\"inbox\","
                    + "\"prefix\":\"2026/\",\"async\":true,\"objects\":900}");
        });

        TouchObjectResponse response = newClient().touchObject("bucket-ern", "2026/", true);

        assertBodyContains(received.get().body(), "\"prefix\":\"2026/\"", "\"async\":true");
        assertEquals("2026/", response.prefix());
        assertTrue(response.async());
        assertEquals(900, response.objects());
    }

    @Test
    void enableEncryptionWithoutAKeyIdAsksTheServerToMakeOne() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"name\":\"inbox\",\"keyErn\":\"ern:ekm:k1\","
                    + "\"keyId\":\"esm-inbox\",\"algorithm\":\"AES-256\",\"keyCreated\":true,\"existingObjects\":3}");
        });

        EnableEncryptionResponse response = newClient().enableEncryption("bucket-ern");

        assertEquals("enable-encryption", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"bucketErn\":\"bucket-ern\"", "\"keyId\":\"\"");
        assertEquals("ern:ekm:k1", response.keyErn());
        assertEquals("AES-256", response.algorithm());
        assertTrue(response.keyCreated());
        assertEquals(3, response.existingObjects());
    }

    @Test
    void enableEncryptionNamesAnExistingKeyWhenGivenOne() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"name\":\"inbox\",\"keyErn\":\"ern:ekm:k9\","
                    + "\"keyId\":\"shared\",\"algorithm\":\"AES-256\",\"keyCreated\":false,\"existingObjects\":0}");
        });

        EnableEncryptionResponse response = newClient().enableEncryption("bucket-ern", "shared");

        assertBodyContains(received.get().body(), "\"keyId\":\"shared\"");
        assertFalse(response.keyCreated());
    }

    // Disabling on a bucket that was never encrypting is the caller getting what they asked for,
    // and the empty previousKeyErn is how the answer says nothing changed.
    @Test
    void disableEncryptionReportsAnEmptyPreviousKeyWhenTheBucketWasNotEncrypting() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"name\":\"inbox\",\"previousKeyErn\":\"\","
                    + "\"previousKeyId\":\"\",\"encryptedObjects\":0}");
        });

        DisableEncryptionResponse response = newClient().disableEncryption("bucket-ern");

        assertEquals("disable-encryption", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"bucketErn\":\"bucket-ern\"");
        assertEquals("", response.previousKeyErn());
        assertEquals(0, response.encryptedObjects());
    }

    @Test
    void disableEncryptionReportsTheObjectsStillUnderTheOldKey() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 200,
                "{\"ern\":\"bucket-ern\",\"name\":\"inbox\",\"previousKeyErn\":\"ern:ekm:k1\","
                        + "\"previousKeyId\":\"esm-inbox\",\"encryptedObjects\":17}"));

        DisableEncryptionResponse response = newClient().disableEncryption("bucket-ern");

        assertEquals("ern:ekm:k1", response.previousKeyErn());
        assertEquals("esm-inbox", response.previousKeyId());
        assertEquals(17, response.encryptedObjects());
    }

    @Test
    void copyBucketSendsTheSourceTheNewNameAndQuietByDefault() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 202, "{\"name\":\"inbox-copy\",\"ern\":\"ern:esm:inbox-copy\","
                    + "\"jobId\":\"job-7\",\"sourceObjects\":1200,\"sourceSize\":4096}");
        });

        CopyBucketResponse response = newClient().copyBucket("ern:esm:inbox", "inbox-copy");

        assertEquals("copy-bucket", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"ern:esm:inbox\"", "\"newName\":\"inbox-copy\"",
                "\"notify\":false");
        assertEquals("inbox-copy", response.name());
        assertEquals("ern:esm:inbox-copy", response.ern());
        assertEquals("job-7", response.jobId());
        assertEquals(1200, response.sourceObjects());
        assertEquals(4096, response.sourceSize());
    }

    @Test
    void copyBucketSendsNotifyWhenAskedTo() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 202, "{\"name\":\"b\",\"ern\":\"ern:esm:b\",\"jobId\":\"job-8\"}");
        });

        newClient().copyBucket("inbox", "b", true);

        assertBodyContains(received.get().body(), "\"notify\":true");
    }

    @Test
    void copyBucketSurfacesAConflictAsAServiceException() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 409, "{\"message\":\"Bucket already exists\"}"));

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().copyBucket("ern:esm:inbox", "archive"));

        assertEquals(409, exception.statusCode());
    }

    @Test
    void getCopyJobSendsTheJobIdAndParsesTheProgress() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"jobId\":\"job-7\",\"sourceErn\":\"ern:esm:inbox\","
                    + "\"targetErn\":\"ern:esm:inbox-copy\",\"state\":\"FAILED\",\"copiedObjects\":600,"
                    + "\"copiedSize\":2048,\"linkedObjects\":590,\"skippedObjects\":3,\"lastKey\":\"m/z.xml\","
                    + "\"started\":\"2026-12-01T10:00:00Z\",\"modified\":\"2026-12-01T10:05:00Z\","
                    + "\"finished\":\"2026-12-01T10:05:00Z\",\"error\":\"target bucket deleted\"}");
        });

        CopyJobResponse job = newClient().getCopyJob("job-7");

        assertEquals("get-copy-job", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"jobId\":\"job-7\"");
        assertEquals("ern:esm:inbox", job.sourceErn());
        assertEquals("ern:esm:inbox-copy", job.targetErn());
        assertEquals("FAILED", job.state());
        assertFalse(job.isRunning());
        assertEquals(600, job.copiedObjects());
        assertEquals(2048, job.copiedSize());
        assertEquals(590, job.linkedObjects());
        assertEquals(3, job.skippedObjects());
        assertEquals("m/z.xml", job.lastKey());
        assertEquals("2026-12-01T10:05:00Z", job.finished());
        assertEquals("target bucket deleted", job.error());
    }

    @Test
    void getCopyJobLeavesFinishedAndErrorNullWhileRunning() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 200,
                "{\"jobId\":\"job-7\",\"state\":\"RUNNING\",\"copiedObjects\":10}"));

        CopyJobResponse job = newClient().getCopyJob("job-7");

        assertTrue(job.isRunning());
        assertNull(job.finished());
        assertNull(job.error());
    }

    @Test
    void existsObjectChecksTheBucketThenTheObject() throws Exception {
        List<String> actions = Collections.synchronizedList(new ArrayList<>());
        AtomicReference<String> sizeBody = new AtomicReference<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            actions.add(action);
            if ("get-bucket".equals(action)) {
                sendResponse(exchange, 200, "{\"bucket\":{\"name\":\"inbox\",\"ern\":\"ern:esm:inbox\"}}");
            } else {
                sizeBody.set(captureRequest(exchange).body());
                sendResponse(exchange, 200, "{\"ern\":\"ern:esm:inbox/a.xml\",\"bucketErn\":\"ern:esm:inbox\","
                        + "\"key\":\"a.xml\",\"size\":12}");
            }
        });

        assertTrue(newClient().existsObject("inbox", "a.xml"));
        assertEquals(List.of("get-bucket", "get-object-size"), actions);
        assertBodyContains(sizeBody.get(), "\"bucketErn\":\"inbox\"", "\"key\":\"a.xml\"");
    }

    @Test
    void existsObjectIsFalseForAMissingOrUnfinishedObject() throws Exception {
        AtomicInteger objectStatus = new AtomicInteger(404);
        server = startServer(exchange -> {
            if ("get-bucket".equals(exchange.getRequestHeaders().getFirst("x-euclid-action"))) {
                sendResponse(exchange, 200, "{\"bucket\":{\"name\":\"inbox\"}}");
            } else {
                sendResponse(exchange, objectStatus.get(), "{\"message\":\"nope\"}");
            }
        });

        assertFalse(newClient().existsObject("inbox", "missing.xml"));
        objectStatus.set(409);
        assertFalse(newClient().existsObject("inbox", "uploading.xml"));
    }

    @Test
    void existsObjectThrowsForAMissingBucketRatherThanAnsweringNo() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 404, "{\"message\":\"Bucket not found\"}"));

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().existsObject("inbox", "a.xml"));

        assertEquals(404, exception.statusCode());
        assertEquals("get-bucket", exception.action());
    }

    @Test
    void existsObjectThrowsWhenTheObjectLookupFails() throws Exception {
        server = startServer(exchange -> {
            if ("get-bucket".equals(exchange.getRequestHeaders().getFirst("x-euclid-action"))) {
                sendResponse(exchange, 200, "{\"bucket\":{\"name\":\"inbox\"}}");
            } else {
                sendResponse(exchange, 403, "{\"message\":\"denied\"}");
            }
        });

        EuclidServiceException exception = assertThrows(EuclidServiceException.class,
                () -> newClient().existsObject("inbox", "a.xml"));

        assertEquals(403, exception.statusCode());
    }

    @Test
    void countObjectsSendsARegexMatchTypeAndReadsTheSource() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"prefix\":\"^in/.*\\\\.xml$\","
                    + "\"includeDirectories\":false,\"count\":9,\"matchType\":\"regex\",\"source\":\"count\"}");
        });

        CountObjectsResponse response = newClient().countObjects("bucket-ern", "^in/.*\\.xml$", "regex", false);

        assertBodyContains(received.get().body(), "\"matchType\":\"regex\"", "\"prefix\":\"^in/.*\\\\.xml$\"");
        assertEquals(9, response.count());
        assertEquals("regex", response.matchType());
        assertEquals("count", response.source());
    }

    @Test
    void countObjectsLeavesOutAnUnsetMatchType() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"count\":7,\"source\":\"counter\"}");
        });

        CountObjectsResponse response = newClient().countObjects("bucket-ern", "", false);

        assertFalse(received.get().body().contains("matchType"));
        assertEquals("counter", response.source());
    }

    @Test
    void countObjectsRefusesARegexCountFromAServerThatDoesNotEchoIt() throws Exception {
        // An older ESM ignores matchType and counts the expression as a literal prefix - usually 0.
        server = startServer(exchange -> sendResponse(exchange, 200,
                "{\"ern\":\"bucket-ern\",\"prefix\":\"^in/\",\"includeDirectories\":false,\"count\":0}"));

        assertThrows(EuclidServiceException.class,
                () -> newClient().countObjects("bucket-ern", "^in/", "regex", false));
    }

    @Test
    void purgeBucketSendsNotifyFalseOnlyWhenAskedForSilence() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"count\":5}");
        });

        newClient().purgeBucket("bucket-ern", "tmp/", false, false);
        assertBodyContains(received.get().body(), "\"prefix\":\"tmp/\"", "\"notify\":false");

        newClient().purgeBucket("bucket-ern", "tmp/", false);
        assertFalse(received.get().body().contains("notify"),
                "an announcing purge sends what it always sent: the server reads an absent notify as true");
    }

    @Test
    void renameBucketReadsTheApplicationGrantAndRouteCounts() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 200, "{\"name\":\"archive\",\"ern\":\"ern:esm:archive\","
                + "\"objects\":12,\"subscriptions\":2,\"applications\":1,\"grants\":3,\"routes\":4}"));

        RenameBucketResponse response = newClient().renameBucket("ern:esm:inbox", "archive");

        assertEquals(1, response.applications());
        assertEquals(3, response.grants());
        assertEquals(4, response.routes());
    }

    private EuclidEsm newClient() {
        return new EuclidEsm(baseUrl(), "test-token", "eu-central-1", "863459426936", "alice", null, null, null, null);
    }

    @Test
    void setBucketPrioritySendsThePriority() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"name\":\"inbox\",\"priority\":\"HIGH\"}");
        });

        SetBucketPriorityResponse response = newClient().setBucketPriority("bucket-ern", "HIGH");

        assertEquals("set-bucket-priority", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"bucket-ern\"", "\"priority\":\"HIGH\"");
        assertEquals("HIGH", response.priority());
    }

    @Test
    void clearingABucketPriorityStillSendsTheField() throws Exception {
        // Empty is an instruction here, not an omission: it is the only way back to letting the target
        // queue's own default decide. Leaving the field out would ask the server to change nothing.
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"name\":\"inbox\",\"priority\":\"\"}");
        });

        newClient().setBucketPriority("bucket-ern", "");

        assertBodyContains(received.get().body(), "\"priority\":\"\"");
    }

    @Test
    void createBucketOnlyCarriesAPriorityWhenThereIsOne() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"inbox\",\"ern\":\"bucket-ern\"}");
        });

        newClient().createBucket("inbox");
        // Absent rather than empty, so an older installation is not handed a field it has no meaning for.
        assertFalse(received.get().body().contains("priority"));

        newClient().createBucket("inbox", "HIGH");
        assertBodyContains(received.get().body(), "\"priority\":\"HIGH\"");
    }

    // Absent unless asked for, like priority: an ordinary create says exactly what it always said.
    @Test
    void createBucketOnlyCarriesTheInternalFlagWhenItIsSet() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"name\":\"artifacts\",\"ern\":\"bucket-ern\"}");
        });

        newClient().createBucket("artifacts", "");
        assertFalse(received.get().body().contains("internal"));

        newClient().createBucket("artifacts", "", true);
        assertBodyContains(received.get().body(), "\"name\":\"artifacts\"", "\"internal\":true");
        assertFalse(received.get().body().contains("priority"));
    }

    @Test
    void deleteBucketIfEmptySendsTheFlagAndSurfacesTheConflict() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 409, "{\"error\":\"Bucket is not empty: 3 object(s) remain.\"}");
        });

        EuclidServiceException e = assertThrows(EuclidServiceException.class,
                () -> newClient().deleteBucket("bucket-ern", false, true));

        assertEquals(409, e.statusCode());
        assertBodyContains(received.get().body(), "\"ern\":\"bucket-ern\"", "\"ifEmpty\":true");
    }

    @Test
    void deleteBucketWithoutIfEmptySaysSo() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "");
        });

        newClient().deleteBucket("bucket-ern");

        assertBodyContains(received.get().body(), "\"ifEmpty\":false");
    }

    @Test
    void listBucketsSendsMatchTypeAndIncludeInternalOnlyWhenAskedFor() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"total\":0,\"buckets\":[]}");
        });

        newClient().listBuckets();
        assertFalse(received.get().body().contains("matchType"));
        assertFalse(received.get().body().contains("includeInternal"));

        newClient().listBuckets(ListBucketsRequest.builder().prefix(".xml").matchType("endsWith")
                .includeInternal(true).build());
        assertBodyContains(received.get().body(), "\"prefix\":\".xml\"", "\"matchType\":\"endsWith\"",
                "\"includeInternal\":true", "\"pageSize\":10", "\"sortDirection\":\"asc\"");
    }

    @Test
    void listObjectsByLevelSendsTheDelimiterAndParsesTheDirectoriesBelow() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"total\":1,\"objects\":[{\"ern\":\"obj-ern\",\"key\":\"in/a.xml\","
                    + "\"lastAccessed\":\"2026-11-20T08:00:00Z\"}],\"commonPrefixes\":[\"in/2026/\",\"in/2027/\"]}");
        });

        ListObjectsResponse response = newClient().listObjects(ListObjectsRequest.builder().bucketErn("bucket-ern")
                .prefix("in/").delimiter("/").build());

        assertEquals("list-objects", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"bucketErn\":\"bucket-ern\"", "\"prefix\":\"in/\"",
                "\"delimiter\":\"/\"");
        assertFalse(received.get().body().contains("matchType"));
        assertEquals(List.of("in/2026/", "in/2027/"), response.commonPrefixes());
        assertEquals("2026-11-20T08:00:00Z", response.objects().getFirst().lastAccessed());
    }

    @Test
    void listObjectsSendsTheMatchTypeAndLeavesTheDelimiterOut() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"total\":0,\"objects\":[]}");
        });

        ListObjectsResponse response = newClient().listObjects(ListObjectsRequest.builder().bucketErn("bucket-ern")
                .prefix("report").matchType("contains").build());

        assertBodyContains(received.get().body(), "\"matchType\":\"contains\"", "\"prefix\":\"report\"");
        assertFalse(received.get().body().contains("delimiter"));
        // A whole-subtree listing has no directories to report, and says so with an empty list
        // rather than a null a caller would have to guard against.
        assertTrue(response.commonPrefixes().isEmpty());
    }

    @Test
    void listObjectsSurfacesARefusedMatchType() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 400, "{\"error\":\"matchType must be prefix when a delimiter is given\"}");
        });

        EuclidServiceException e = assertThrows(EuclidServiceException.class, () -> newClient().listObjects(
                ListObjectsRequest.builder().bucketErn("bucket-ern").prefix("in/").matchType("regex").delimiter("/").build()));

        assertEquals(400, e.statusCode());
    }

    @Test
    void bucketsCarryTheirVersionLimit() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 200,
                "{\"bucket\":{\"name\":\"photos\",\"ern\":\"bucket-ern\",\"versioning\":true,\"maxVersions\":5}}"));

        Bucket bucket = newClient().getBucket("photos").bucket();

        assertTrue(bucket.versioning());
        assertEquals(5, bucket.maxVersions());
    }

    // Only the limit: the server leaves a setting the request does not name as it is, and sending
    // "enabled" here would switch versioning on or off as a side effect of capping it.
    @Test
    void setBucketMaxVersionsSendsOnlyTheLimit() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"name\":\"photos\",\"versioning\":false,\"maxVersions\":3}");
        });

        SetBucketVersioningResponse response = newClient().setBucketMaxVersions("photos", 3);

        assertEquals("set-bucket-versioning", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"photos\"", "\"maxVersions\":3");
        assertFalse(received.get().body().contains("enabled"));
        assertFalse(response.versioning());
        assertEquals(3, response.maxVersions());
    }

    @Test
    void setBucketVersioningLeavesTheLimitAloneUnlessGivenOne() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"name\":\"photos\",\"versioning\":true,\"maxVersions\":10}");
        });

        SetBucketVersioningResponse response = newClient().setBucketVersioning("photos", true);
        assertFalse(received.get().body().contains("maxVersions"));
        assertEquals(10, response.maxVersions());

        newClient().setBucketVersioning("photos", true, 0L);
        assertBodyContains(received.get().body(), "\"enabled\":true", "\"maxVersions\":0");
    }

    @Test
    void listObjectVersionsCarriesTheBucketsVersionLimit() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 200, "{\"bucketErn\":\"bucket-ern\",\"key\":\"a.xml\","
                + "\"ern\":\"obj-ern\",\"versioning\":true,\"maxVersions\":2,\"total\":0,\"versions\":[]}"));

        assertEquals(2, newClient().listObjectVersions("incoming", "a.xml").maxVersions());
    }

    @Test
    void deleteObjectsByPrefixSendsThePrefixAndOnlyASilenceThatWasAskedFor() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"prefix\":\"staging/\",\"objects\":7}");
        });

        DeleteObjectsResponse response = newClient().deleteObjectsByPrefix("bucket-ern", "staging/", false, true);
        assertEquals("delete-objects", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"bucket-ern\"", "\"prefix\":\"staging/\"", "\"async\":false");
        assertFalse(received.get().body().contains("notify"));
        assertEquals("staging/", response.prefix());
        assertEquals(7, response.objects());

        newClient().deleteObjectsByPrefix("bucket-ern", "staging/", false, false);
        assertBodyContains(received.get().body(), "\"notify\":false");
    }

    @Test
    void deleteObjectsByPrefixInTheBackgroundNamesTheJob() throws Exception {
        server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendResponse(exchange, 202, "{\"ern\":\"bucket-ern\",\"prefix\":\"\",\"async\":true,\"jobId\":\"job-1\",\"objects\":900}");
        });

        DeleteObjectsResponse response = newClient().deleteObjectsByPrefix("bucket-ern", "", true, true);

        assertTrue(response.async());
        assertEquals("job-1", response.jobId());
        assertEquals(900, response.objects());
    }

    // An empty key list reaches the server as "no keys", which with no prefix is the whole bucket.
    @Test
    void deleteObjectsWithNoKeysSendsNothing() throws Exception {
        AtomicInteger requests = new AtomicInteger();
        server = startServer(exchange -> {
            requests.incrementAndGet();
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"prefix\":\"\",\"objects\":100}");
        });

        DeleteObjectsResponse response = newClient().deleteObjects("bucket-ern", List.of());

        assertEquals(0, requests.get());
        assertEquals(0, response.objects());
        assertEquals(0, response.asked());
    }

    @Test
    void getObjectCountWithARegexCountsAndEchoesTheFilter() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"prefix\":\"\\\\.xml$\",\"includeDirectories\":true,"
                    + "\"count\":4,\"matchType\":\"regex\",\"source\":\"count\"}");
        });

        GetObjectCountResponse response = newClient().getObjectCount("bucket-ern", "\\.xml$", "regex", true);

        assertEquals("count-objects", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"ern\":\"bucket-ern\"", "\"prefix\":\"\\\\.xml$\"",
                "\"matchType\":\"regex\"", "\"includeDirectories\":true");
        assertEquals(4, response.count());
        assertEquals("\\.xml$", response.prefix());
        assertEquals("regex", response.matchType());
        assertEquals("count", response.source());
        assertTrue(response.includeDirectories());
    }

    @Test
    void getObjectCountUnderAPrefixLeavesOutTheMatchType() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"prefix\":\"in/\",\"includeDirectories\":false,"
                    + "\"count\":3,\"source\":\"count\"}");
        });

        GetObjectCountResponse response = newClient().getObjectCount("bucket-ern", "in/", null, false);

        assertFalse(received.get().body().contains("matchType"));
        assertEquals("in/", response.prefix());
        assertEquals(3, response.count());
    }

    @Test
    void getObjectCountRefusesARegexCountFromAServerThatDoesNotEchoIt() throws Exception {
        server = startServer(exchange -> sendResponse(exchange, 200,
                "{\"ern\":\"bucket-ern\",\"prefix\":\"^in/\",\"includeDirectories\":false,\"count\":0}"));

        assertThrows(EuclidServiceException.class,
                () -> newClient().getObjectCount("bucket-ern", "^in/", "regex", false));
    }

    @Test
    void purgeBucketByRegexSendsTheExpressionAsPrefixWithARegexMatchType() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"count\":2}");
        });

        PurgeBucketResponse response = newClient().purgeBucketByRegex("bucket-ern", "\\.tmp$", false);

        assertEquals("purge-bucket", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"prefix\":\"\\\\.tmp$\"", "\"matchType\":\"regex\"",
                "\"async\":false");
        assertFalse(received.get().body().contains("notify"));
        assertEquals(2, response.count());
    }

    @Test
    void purgeBucketByPrefixSendsNoMatchType() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"count\":2}");
        });

        newClient().purgeBucket("bucket-ern", "tmp/", "prefix", false, true);

        assertFalse(received.get().body().contains("matchType"),
                "a plain prefix sends what it always sent: the server reads an absent matchType as prefix");
    }

    /**
     * To the server an empty text means the whole bucket, so a pattern that arrived empty is refused
     * before anything is sent rather than turned into deleting or re-announcing everything.
     */
    @Test
    void bulkActionsRefuseAnEmptyPatternWithoutSendingAnything() throws Exception {
        AtomicInteger requests = new AtomicInteger();
        server = startServer(exchange -> {
            requests.incrementAndGet();
            sendResponse(exchange, 200, "{}");
        });
        EuclidEsm esm = newClient();

        assertThrows(IllegalArgumentException.class, () -> esm.purgeBucketByRegex("bucket-ern", "", false));
        assertThrows(IllegalArgumentException.class, () -> esm.purgeBucket("bucket-ern", "", "regex", false, true));
        assertThrows(IllegalArgumentException.class, () -> esm.deleteObjectsByRegex("bucket-ern", null, false, true));
        assertThrows(IllegalArgumentException.class,
                () -> esm.deleteObjectsByPrefix("bucket-ern", "", "regex", false, true));
        assertThrows(IllegalArgumentException.class, () -> esm.touchObjectByRegex("bucket-ern", "", false));
        assertThrows(IllegalArgumentException.class, () -> esm.touchObject("bucket-ern", null, "regex", false));
        assertThrows(IllegalArgumentException.class,
                () -> esm.downloadBucketByRegex("bucket-ern", Path.of("unused"), ""));
        assertEquals(0, requests.get());
    }

    @Test
    void deleteObjectsByRegexSendsAMatchTypeAndReadsItBack() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 202, "{\"ern\":\"bucket-ern\",\"prefix\":\"^USER123/.*_wk29_\","
                    + "\"matchType\":\"regex\",\"async\":true,\"jobId\":\"job-2\",\"objects\":12}");
        });

        DeleteObjectsResponse response = newClient().deleteObjectsByRegex("bucket-ern", "^USER123/.*_wk29_", true, false);

        assertEquals("delete-objects", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"prefix\":\"^USER123/.*_wk29_\"", "\"matchType\":\"regex\"",
                "\"async\":true", "\"notify\":false");
        assertFalse(received.get().body().contains("\"keys\":[\""), "a delete by pattern names no keys");
        assertEquals("regex", response.matchType());
        assertEquals("job-2", response.jobId());
        assertEquals(12, response.objects());
    }

    @Test
    void deleteObjectsByPrefixLeavesOutAnUnsetMatchType() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"prefix\":\"staging/\",\"matchType\":\"\",\"objects\":1}");
        });

        DeleteObjectsResponse response = newClient().deleteObjectsByPrefix("bucket-ern", "staging/", false, true);

        assertFalse(received.get().body().contains("matchType"));
        assertEquals("", response.matchType());
    }

    @Test
    void touchObjectByRegexSendsAMatchTypeAndReadsItBack() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"bucketName\":\"inbox\","
                    + "\"prefix\":\"\\\\.xml$\",\"matchType\":\"regex\",\"objects\":6}");
        });

        TouchObjectResponse response = newClient().touchObjectByRegex("bucket-ern", "\\.xml$", false);

        assertEquals("touch-object", received.get().header("x-euclid-action"));
        assertBodyContains(received.get().body(), "\"prefix\":\"\\\\.xml$\"", "\"matchType\":\"regex\"", "\"async\":false");
        assertEquals("regex", response.matchType());
        assertEquals(6, response.objects());
    }

    @Test
    void touchObjectByPrefixLeavesOutTheMatchType() throws Exception {
        AtomicReference<SignableRequest> received = new AtomicReference<>();
        server = startServer(exchange -> {
            received.set(captureRequest(exchange));
            sendResponse(exchange, 200, "{\"ern\":\"bucket-ern\",\"bucketName\":\"inbox\",\"prefix\":\"2026/\",\"objects\":1}");
        });

        TouchObjectResponse response = newClient().touchObject("bucket-ern", "2026/", false);

        assertFalse(received.get().body().contains("matchType"));
        assertNull(response.matchType());
    }

    @Test
    void downloadBucketByRegexListsWithARegexAndKeepsTheWholeKey(@TempDir Path tempDir) throws Exception {
        AtomicReference<String> listBody = new AtomicReference<>();
        server = startServer(exchange -> {
            String action = exchange.getRequestHeaders().getFirst("x-euclid-action");
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if ("list-objects".equals(action)) {
                listBody.set(body);
                sendResponse(exchange, 200, objectListing("a/x.xml", "b/deep/x.xml"));
                return;
            }
            String key = exchange.getRequestHeaders().getFirst("x-euclid-key");
            sendBinaryResponse(exchange, 200, key.getBytes(StandardCharsets.UTF_8));
        });

        List<Path> written = newClient().downloadBucketByRegex("bucket-ern", tempDir, "\\.xml$");

        assertBodyContains(listBody.get(), "\"prefix\":\"\\\\.xml$\"", "\"matchType\":\"regex\"");
        assertEquals(2, written.size(), "every match is downloaded, however deeply nested");
        assertEquals("a/x.xml", Files.readString(tempDir.resolve("a/x.xml")));
        assertEquals("b/deep/x.xml", Files.readString(tempDir.resolve("b/deep/x.xml")),
                "two matches in different directories keep their own paths");
    }

    @Test
    void downloadBucketByPrefixSendsNoMatchType(@TempDir Path tempDir) throws Exception {
        AtomicReference<String> listBody = new AtomicReference<>();
        server = startServer(exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            listBody.set(body);
            sendResponse(exchange, 200, objectListing());
        });

        newClient().downloadBucket("bucket-ern", tempDir, "in/", false);

        assertFalse(listBody.get().contains("matchType"));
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
