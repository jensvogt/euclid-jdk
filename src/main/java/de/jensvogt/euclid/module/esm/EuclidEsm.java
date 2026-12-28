package de.jensvogt.euclid.module.esm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.jensvogt.euclid.auth.CredentialsFileTokens;
import de.jensvogt.euclid.auth.SignableRequest;
import de.jensvogt.euclid.auth.SigningScheme;
import de.jensvogt.euclid.auth.SigningSchemeSelectable;
import de.jensvogt.euclid.auth.TokenRefreshable;
import de.jensvogt.euclid.dto.com.Variant;
import de.jensvogt.euclid.dto.esm.AddBucketTagRequest;
import de.jensvogt.euclid.dto.esm.BucketLifecycleResponse;
import de.jensvogt.euclid.dto.esm.BucketStoppedResponse;
import de.jensvogt.euclid.dto.esm.CompleteDownloadRequest;
import de.jensvogt.euclid.dto.esm.AbortUploadRequest;
import de.jensvogt.euclid.dto.esm.AbortUploadResponse;
import de.jensvogt.euclid.dto.esm.CompleteUploadRequest;
import de.jensvogt.euclid.dto.esm.CopyBucketResponse;
import de.jensvogt.euclid.dto.esm.CopyJobResponse;
import de.jensvogt.euclid.dto.esm.CopyObjectRequest;
import de.jensvogt.euclid.dto.esm.CompleteUploadResponse;
import de.jensvogt.euclid.dto.esm.CreateBucketRequest;
import de.jensvogt.euclid.dto.esm.CreateBucketResponse;
import de.jensvogt.euclid.dto.esm.CreateDownloadRequest;
import de.jensvogt.euclid.dto.esm.CreateDownloadResponse;
import de.jensvogt.euclid.dto.esm.CreateUploadRequest;
import de.jensvogt.euclid.dto.esm.CreateUploadResponse;
import de.jensvogt.euclid.dto.esm.DeleteBucketRequest;
import de.jensvogt.euclid.dto.esm.DeleteBucketResponse;
import de.jensvogt.euclid.dto.esm.DeleteBucketTagRequest;
import de.jensvogt.euclid.dto.esm.DeleteObjectAttributeRequest;
import de.jensvogt.euclid.dto.esm.DeleteObjectRequest;
import de.jensvogt.euclid.dto.esm.DeleteObjectVersionResponse;
import de.jensvogt.euclid.dto.esm.DeleteObjectsRequest;
import de.jensvogt.euclid.dto.esm.DeleteObjectsResponse;
import de.jensvogt.euclid.dto.esm.DisableEncryptionRequest;
import de.jensvogt.euclid.dto.esm.DisableEncryptionResponse;
import de.jensvogt.euclid.dto.esm.EnableEncryptionRequest;
import de.jensvogt.euclid.dto.esm.EnableEncryptionResponse;
import de.jensvogt.euclid.dto.esm.GetBucketRequest;
import de.jensvogt.euclid.dto.esm.GetBucketResponse;
import de.jensvogt.euclid.dto.esm.GetBucketCountResponse;
import de.jensvogt.euclid.dto.esm.GetBucketErnRequest;
import de.jensvogt.euclid.dto.esm.GetBucketErnResponse;
import de.jensvogt.euclid.dto.esm.GetBucketSizeRequest;
import de.jensvogt.euclid.dto.esm.GetBucketSizeResponse;
import de.jensvogt.euclid.dto.esm.CountObjectsResponse;
import de.jensvogt.euclid.dto.esm.GetObjectCountRequest;
import de.jensvogt.euclid.dto.esm.GetObjectCountResponse;
import de.jensvogt.euclid.dto.esm.GetObjectSizeResponse;
import de.jensvogt.euclid.dto.esm.ListBucketsRequest;
import de.jensvogt.euclid.dto.esm.ListBucketsResponse;
import de.jensvogt.euclid.dto.esm.ListObjectAttributesRequest;
import de.jensvogt.euclid.dto.esm.ListObjectAttributesResponse;
import de.jensvogt.euclid.dto.esm.ListObjectsRequest;
import de.jensvogt.euclid.dto.esm.ListObjectVersionsResponse;
import de.jensvogt.euclid.dto.esm.ListObjectsResponse;
import de.jensvogt.euclid.dto.esm.ObjectLifecycleResponse;
import de.jensvogt.euclid.dto.esm.ListSubscriptionsRequest;
import de.jensvogt.euclid.dto.esm.ListSubscriptionsResponse;
import de.jensvogt.euclid.dto.esm.ObjectAttributeRequest;
import de.jensvogt.euclid.dto.esm.ObjectAttributeResponse;
import de.jensvogt.euclid.dto.esm.PurgeBucketRequest;
import de.jensvogt.euclid.dto.esm.RenameBucketRequest;
import de.jensvogt.euclid.dto.esm.RenameBucketResponse;
import de.jensvogt.euclid.dto.esm.RenameObjectRequest;
import de.jensvogt.euclid.dto.esm.PurgeBucketResponse;
import de.jensvogt.euclid.dto.esm.SetBucketInternalRequest;
import de.jensvogt.euclid.dto.esm.SetBucketPriorityRequest;
import de.jensvogt.euclid.dto.esm.SetBucketInternalResponse;
import de.jensvogt.euclid.dto.esm.SetBucketPriorityResponse;
import de.jensvogt.euclid.dto.esm.SetBucketVersioningResponse;
import de.jensvogt.euclid.dto.esm.SetBucketTagRequest;
import de.jensvogt.euclid.dto.esm.SubscribeRequest;
import de.jensvogt.euclid.dto.esm.SubscribeResponse;
import de.jensvogt.euclid.dto.esm.TouchObjectRequest;
import de.jensvogt.euclid.dto.esm.TouchObjectResponse;
import de.jensvogt.euclid.dto.esm.UnsubscribeRequest;
import de.jensvogt.euclid.dto.esm.VerifyObjectsResponse;
import de.jensvogt.euclid.dto.esm.model.Bucket;
import de.jensvogt.euclid.dto.esm.model.BucketEvent;
import de.jensvogt.euclid.dto.esm.model.EsmObject;
import de.jensvogt.euclid.dto.esm.model.LifecycleRule;
import de.jensvogt.euclid.dto.esm.model.ObjectProblem;
import de.jensvogt.euclid.dto.esm.model.ObjectVersion;
import de.jensvogt.euclid.dto.esm.model.Subscription;
import de.jensvogt.euclid.exception.EuclidServiceException;
import de.jensvogt.euclid.http.EuclidHttpClient;

import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.URI;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.stream.Stream;
import java.util.function.Supplier;

/**
 * ESM (storage) operations for an authenticated {@link de.jensvogt.euclid.module.eam.EuclidSession}.
 * Mirrors euclid-cli's {@code EsmCli}.
 */
public final class EuclidEsm implements TokenRefreshable, SigningSchemeSelectable {

    /**
     * A singleton instance of {@code ObjectMapper} from the Jackson library used for
     * serializing Java objects to JSON and deserializing JSON to Java objects.
     * <p>
     * This instance is thread-safe and can be reused throughout the application
     * to avoid the overhead of creating multiple instances.
     */
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /**
     * A constant string representing the target identifier.
     * This value is set to "esm" and remains unchanged throughout the program's execution.
     * It is typically used to denote a specific configuration, mode, or target environment
     * within the application.
     */
    private static final String TARGET = "esm";

    /**
     * The default size, in bytes, for each part in a multipart upload.
     * This value is used to determine the chunk size when splitting large files
     * into smaller parts for upload. The default size is set to 5 MiB (5 * 1024 * 1024 bytes).
     * Larger values may improve performance for large files, but require more memory.
     */
    private static final int DEFAULT_UPLOAD_PART_SIZE = 5 * 1024 * 1024;

    /**
     * Represents the default level of concurrency for processing tasks.
     * This value is typically used to define the number of parallel threads
     * or tasks that can be executed concurrently, depending on the application's
     * design and requirements.
     * <p>
     * The default value of 4 is chosen as a reasonable balance for environments with
     * multiple processor cores, allowing efficient multitasking without overwhelming
     * system resources.
     */
    private static final int DEFAULT_CONCURRENCY = 4;

    /**
     * How many objects {@link #downloadBucket} asks for per listing page.
     */
    private static final long LIST_ALL_PAGE_SIZE = 1000;

    /**
     * The match type that reads the prefix field as a regular expression over the key.
     */
    private static final String MATCH_TYPE_REGEX = "regex";

    /**
     * The maximum number of attempts allowed for a single step of the create-upload/upload-part/
     * complete-upload sequence. This value determines how many times the system will retry in the
     * case of a transient failure before aborting.
     * <p>
     * Designed to enhance the robustness of the upload process for large files, where
     * thousands of part uploads may occur. Allows a few quick retries to handle transient
     * issues, minimizing the risk of completely aborting the entire upload process. The calls
     * bracketing the parts - on the download side too - retry on the same terms: they run once per
     * transfer rather than once per part, but giving up on a transient failure there discards the
     * whole file.
     */
    private static final int MAX_PART_ATTEMPTS = 4;

    /**
     * Represents the base delay in milliseconds before retrying a failed operation
     * associated with a part or component. This value is used as the initial delay
     * in retry mechanisms and may be modified or increased based on subsequent
     * retry attempts or exponential backoff strategies.
     */
    private static final long PART_RETRY_BASE_DELAY_MS = 500;

    /**
     * The HTTP status a get-object answers with when the object is at or above the caller's
     * declared part size. Not an error in the download path: it is the server saying the object
     * needs the multipart flow rather than a single response, which is how
     * {@link #downloadFile(String, String, Path, int, int)} decides between the two.
     */
    private static final int PAYLOAD_TOO_LARGE = 413;

    /**
     * Represents the base URL used for making network requests or as a foundational
     * endpoint in the application. This URL typically serves as the starting point
     * for constructing specific API endpoints or resource paths.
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
     * Represents the geographical region or area associated with this instance.
     * This value is immutable and must be initialized at the time of object creation.
     */
    private final String region;

    /**
     * Represents the unique identifier for an account.
     * This identifier is immutable and is used to distinguish
     * individual accounts within the system.
     */
    private final String accountId;

    /**
     * Represents the unique identifier assigned to a user.
     * This value is immutable and serves as a key for associating
     * user-specific data within the system.
     */
    private final String userId;

    /**
     * Represents the access key identifier used for authentication purposes.
     * This key is typically provided by a cloud or API service
     * to grant authorized access to resources.
     */
    private final String accessKeyId;

    /**
     * A private and immutable string variable that stores the secret access key
     * used for authenticating and authorizing access to secure resources or services.
     * This key should be handled with care to prevent unauthorized access.
     * Ensure that it is kept confidential and not exposed in logs, error messages,
     * or other publicly accessible outputs.
     */
    private final String secretAccessKey;

    /**
     * An immutable instance of EuclidHttpClient used for executing HTTP requests.
     * This client is designed to handle communication with external APIs or services,
     * providing methods to send and receive HTTP data.
     * It is initialized once and intended to be reused wherever necessary,
     * ensuring efficient resource management and consistent configuration across requests.
     */
    private final EuclidHttpClient httpClient;

    /**
     * The session's active namespace, or {@code null}/empty if unscoped. Sent as the
     * {@code x-euclid-namespace} header on every request, exactly as {@link
     * de.jensvogt.euclid.module.eam.EuclidSession} does for its own EAM calls - without it, every
     * bucket this client creates or looks up lands in the unnamed/default namespace regardless of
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
     * Constructs an instance of the EuclidEsm class with the specified parameters.
     *
     * @param baseUrl the base URL for the Euclid API
     * @param token the authentication token for accessing the Euclid service
     * @param region the region identifier for the Euclid service
     * @param accountId the account ID associated with the Euclid service
     * @param userId the user ID associated with the Euclid account
     * @param accessKeyId the access key ID for authentication
     * @param secretAccessKey the secret access key for authentication
     * @param caCertPath the file path to the CA certificate used for secure connections
     * @param nameSpace the session's active namespace, or {@code null}/empty if unscoped
     */
    public EuclidEsm(String baseUrl, String token, String region, String accountId, String userId,
                      String accessKeyId, String secretAccessKey, String caCertPath, String nameSpace) {
        this.baseUrl = baseUrl;
        this.token = CredentialsFileTokens.forClient(token, userId);
        this.region = region;
        this.accountId = accountId;
        this.userId = userId;
        this.accessKeyId = accessKeyId;
        this.secretAccessKey = secretAccessKey;
        this.nameSpace = nameSpace;
        // The header factories are what let a request whose token or signature expired in flight be
        // built again and sent once more - see EuclidHttpClient#headerFactory. Two of them, because
        // the object reads and writes authenticate with a bearer token rather than a signature and
        // so rebuild their headers differently; without the second one, an expired token would fail
        // exactly the requests carrying the objects while every JSON action recovered.
        this.httpClient = new EuclidHttpClient(caCertPath)
                .headerFactory(this::requestHeaders)
                .binaryHeaderFactory(this::binaryRequestHeaders);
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
     * Creates a new bucket with the specified name.
     *
     * @param name the name of the bucket to be created
     * @return a {@link CreateBucketResponse} object containing the details of the newly created bucket
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted
     */
    public CreateBucketResponse createBucket(String name) throws IOException, InterruptedException {
        return createBucket(name, "");
    }

    /**
     * Creates a bucket, and sets the priority the notifications it sends are given.
     *
     * <p>The priority is for the notifications a subscription of this bucket produces, not for the
     * bucket - see {@link #setBucketPriority}. An empty one is not sent at all, so a create says
     * exactly what it always said and an older installation is not handed a field it has no meaning
     * for.
     *
     * @param name     the name of the bucket
     * @param priority {@code "LOW"}, {@code "MEDIUM"} or {@code "HIGH"}, or empty for none
     * @return the created bucket
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public CreateBucketResponse createBucket(String name, String priority) throws IOException, InterruptedException {
        return createBucket(name, priority, false);
    }

    /**
     * Creates a bucket, optionally as one of euclid's own internal ones.
     *
     * <p>An internal bucket is plumbing - application artifacts, infrastructure declarations - and
     * is left out of ordinary listings. Creating it that way rather than calling
     * {@link #setBucketInternal} afterwards means there is no moment in which it shows up in
     * everybody's bucket list. Internal buckets cannot have lifecycle rules, and their objects
     * cannot be archived: the modules that use them read the files straight off the disk. A false
     * flag is not sent, so an ordinary create says exactly what it always said.
     *
     * @param name     the name of the bucket
     * @param priority {@code "LOW"}, {@code "MEDIUM"} or {@code "HIGH"}, or empty for none - see
     *                 {@link #createBucket(String, String)}
     * @param internal whether the bucket is hidden from ordinary listings from the start
     * @return the created bucket
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 400 for a priority that is not one of the three
     */
    public CreateBucketResponse createBucket(String name, String priority, boolean internal)
            throws IOException, InterruptedException {
        CreateBucketRequest.Builder request = CreateBucketRequest.builder().name(name).internal(internal);
        if (priority != null && !priority.isEmpty()) {
            request.priority(priority);
        }
        String body = OBJECT_MAPPER.writeValueAsString(request.build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "create-bucket",
                requestHeaders("create-bucket", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "create-bucket", response.statusCode(), response.body());
        }

        return extractCreateBucketResponse(response.body());
    }

    /**
     * Deletes a bucket identified by the given ERN (Extended Resource Name).
     * <p>
     * Its objects go with it. Nothing else ever would: an object is only ever reached through its
     * bucket, so a row left behind would be unreachable for good and the file it names would be
     * disk nothing accounts for. {@link #purgeBucket(String)} is the one that empties a bucket and
     * keeps it.
     *
     * @param ern The Extended Resource Name (ERN) of the bucket to be deleted.
     * @throws IOException If an I/O error occurs while making the HTTP request.
     * @throws InterruptedException If the operation is interrupted during the process.
     */
    public void deleteBucket(String ern) throws IOException, InterruptedException {
        deleteBucket(ern, false);
    }

    /**
     * Deletes a bucket and its objects, optionally leaving the server to it.
     * <p>
     * Asked to run in the background, the server answers HTTP 202 as soon as it has written down
     * what it is about to do rather than when the bucket is gone, and the response's {@code count}
     * is how many objects it held. Which is what a bucket of any size wants: emptying one can take
     * minutes, and holding a request open for all of it is a request that times out while the
     * removal carries on invisibly behind it.
     * <p>
     * The bucket goes when the emptying finishes, so until then it stays listed - and still
     * deletable. A caller watching for it to disappear is watching the right thing;
     * {@link DeleteBucketResponse#jobId()} names the job, which outlives the instance that took it
     * on.
     * <p>
     * Deleting inline answers with nothing, since the bucket is simply gone by then. The returned
     * response is only worth reading when {@code async} is true.
     *
     * @param ern   The Extended Resource Name (ERN) of the bucket to be deleted.
     * @param async whether the server answers before the bucket and its objects are gone
     * @return the objects taken on and the job doing it, empty when {@code async} is false
     * @throws IOException If an I/O error occurs while making the HTTP request.
     * @throws InterruptedException If the operation is interrupted during the process.
     */
    public DeleteBucketResponse deleteBucket(String ern, boolean async) throws IOException, InterruptedException {
        return deleteBucket(ern, async, false);
    }

    /**
     * Deletes a bucket, optionally only if nothing is in it.
     * <p>
     * {@code ifEmpty} is what an automated caller means when it tidies up after itself, as opposed
     * to an operator who has decided the contents go too: a provisioning run that drops a line
     * from a manifest must not be one mistake away from destroying a bucket full of deliveries.
     * With it, a bucket that still holds anything - directory markers included, since a transfer
     * client can see those - is refused with HTTP 409 naming how many objects remain, and nothing
     * is deleted. The count is taken from the objects themselves rather than from the bucket's
     * counter, because a drift in that counter is not a thing to decide this on.
     * <p>
     * An object that lands while the bucket is being deleted puts the bucket back and is answered
     * with 409 as well: that is the race the check is for, and no check made beforehand could see
     * it. {@code ifEmpty} wins over {@code async} - there is nothing to empty in the background -
     * so the delete then runs inline and the response is empty.
     *
     * @param ern     the bucket's ERN
     * @param async   whether the server answers before the bucket and its objects are gone - see
     *                {@link #deleteBucket(String, boolean)}
     * @param ifEmpty whether a bucket with anything in it is refused rather than emptied
     * @return the objects taken on and the job doing it, empty unless the delete ran in the
     * background
     * @throws IOException If an I/O error occurs while making the HTTP request.
     * @throws InterruptedException If the operation is interrupted during the process.
     * @throws EuclidServiceException with status 409 when {@code ifEmpty} is set and the bucket is
     * not empty; 404 when {@code ifEmpty} is set and there is no such bucket
     */
    public DeleteBucketResponse deleteBucket(String ern, boolean async, boolean ifEmpty)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                DeleteBucketRequest.builder().ern(ern).async(async).ifEmpty(ifEmpty).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "delete-bucket",
                requestHeaders("delete-bucket", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "delete-bucket", response.statusCode(), response.body());
        }

        return extractDeleteBucketResponse(response.body());
    }

    /**
     * Retrieves a list of storage buckets.
     * <p>
     * This method fetches a list of buckets with default parameters: an
     * empty filter, a maximum of 10 results, an offset of 0, and ordering
     * by name.
     *
     * @return a {@code ListBucketsResponse} carrying the buckets and how many exist in total.
     * @throws IOException if an I/O error occurs during the operation.
     * @throws InterruptedException if the operation is interrupted.
     */
    public ListBucketsResponse listBuckets() throws IOException, InterruptedException {
        return listBuckets("", 10, 0, "name");
    }

    /**
     * Retrieves a list of buckets based on the provided parameters.
     *
     * @param prefix     A string used to filter buckets by their name. Only buckets with names
     *                   starting with this prefix will be included.
     * @param pageSize   The number of buckets to return per page.
     * @param pageIndex  The zero-based index of the page to retrieve.
     * @param sortColumn The column by which to sort the results.
     * @return A {@code ListBucketsResponse} carrying the matching buckets and their total.
     * @throws IOException            If an input or output exception occurs during the operation.
     * @throws InterruptedException   If the calling thread is interrupted.
     */
    public ListBucketsResponse listBuckets(String prefix, long pageSize, long pageIndex, String sortColumn)
            throws IOException, InterruptedException {
        return listBuckets(prefix, pageSize, pageIndex, sortColumn, "asc");
    }

    /**
     * Retrieves a list of buckets based on the provided parameters, in a chosen sort direction.
     *
     * @param prefix        A string used to filter buckets by their name. Only buckets with names
     *                      starting with this prefix will be included.
     * @param pageSize      The number of buckets to return per page.
     * @param pageIndex     The zero-based index of the page to retrieve.
     * @param sortColumn    The column by which to sort the results.
     * @param sortDirection The direction to sort in, {@code "asc"} or {@code "desc"}.
     * @return A {@code ListBucketsResponse} carrying the matching buckets and their total.
     * @throws IOException            If an input or output exception occurs during the operation.
     * @throws InterruptedException   If the calling thread is interrupted.
     */
    public ListBucketsResponse listBuckets(String prefix, long pageSize, long pageIndex, String sortColumn,
                                           String sortDirection) throws IOException, InterruptedException {
        return listBuckets(ListBucketsRequest.builder().prefix(prefix).pageSize(pageSize).pageIndex(pageIndex)
                .sortColumn(sortColumn).sortDirection(sortDirection).build());
    }

    /**
     * Retrieves a list of buckets described by a full request - the form that reaches the options
     * the positional overloads leave out: matching the name other than by prefix, and listing
     * euclid's internal buckets.
     * <p>
     * {@link ListBucketsRequest#matchType()} picks how {@link ListBucketsRequest#prefix()} is
     * matched - {@code "prefix"}, {@code "endsWith"}, {@code "contains"} or {@code "regex"}. All but
     * the last take the text literally, so a name with a dot in it matches only itself; a regex is
     * compiled by the server first and refused with HTTP 400 if it does not compile, rather than
     * reaching the database as a 500. {@link ListBucketsRequest#includeInternal()} is honoured for
     * EAM administrators only, and quietly ignored for anybody else.
     *
     * @param request the listing to ask for
     * @return the matching buckets and how many there are in total
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 400 for an unknown match type or a regex that does
     * not compile
     */
    public ListBucketsResponse listBuckets(ListBucketsRequest request) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "list-buckets",
                requestHeaders("list-buckets", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "list-buckets", response.statusCode(), response.body());
        }

        return extractListBucketsResponse(response.body());
    }

    /**
     * Counts the buckets of this client's account and namespace, without euclid's own.
     *
     * @return the number of buckets
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @see #getBucketCount(String, String, boolean)
     */
    public GetBucketCountResponse getBucketCount() throws IOException, InterruptedException {
        return getBucketCount("", null, false);
    }

    /**
     * Counts the buckets whose name starts with {@code prefix}, without euclid's own.
     *
     * @param prefix the text bucket names must start with; empty counts every bucket
     * @return the number of matching buckets, with the prefix echoed back
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @see #getBucketCount(String, String, boolean)
     */
    public GetBucketCountResponse getBucketCount(String prefix) throws IOException, InterruptedException {
        return getBucketCount(prefix, null, false);
    }

    /**
     * Counts the buckets whose name matches {@code prefix} the way {@code matchType} says - the
     * counterpart of {@code euclid-cli esm get-bucket-count}.
     * <p>
     * There is no count operation of its own: this is the total {@code list-buckets} already
     * answers with, which the server counts under the filter independently of the page. One bucket
     * per page is asked for rather than none, since a page size of zero means "no paging" and would
     * send every bucket back. An answer without a total is refused rather than read as zero.
     * <p>
     * Euclid's own buckets are left out unless {@code includeInternal} is set, and that is
     * honoured for EAM administrators only - the same rule {@link #listBuckets(ListBucketsRequest)}
     * follows.
     *
     * @param prefix          the text bucket names are matched against; empty counts every bucket
     * @param matchType       {@code "prefix"}, {@code "endsWith"}, {@code "contains"} or
     *                        {@code "regex"}; empty or null means {@code "prefix"}, and the field is
     *                        then not sent
     * @param includeInternal whether euclid's own buckets are counted as well
     * @return the number of matching buckets, with the filter echoed back
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException if the server refused the request (HTTP 400 for an unknown
     * match type or a regex that does not compile), or answered without a total
     */
    public GetBucketCountResponse getBucketCount(String prefix, String matchType, boolean includeInternal)
            throws IOException, InterruptedException {
        String filter = prefix == null ? "" : prefix;
        String match = matchType == null || matchType.isEmpty() ? null : matchType;
        String body = OBJECT_MAPPER.writeValueAsString(ListBucketsRequest.builder().prefix(filter).matchType(match)
                .pageSize(1).pageIndex(0).includeInternal(includeInternal).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "list-buckets",
                requestHeaders("list-buckets", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "list-buckets", response.statusCode(), response.body());
        }

        JsonNode total = OBJECT_MAPPER.readTree(response.body()).path("total");
        if (!total.isNumber()) {
            throw new EuclidServiceException("esm", "list-buckets", response.statusCode(),
                    "get-bucket-count: the server's answer carries no total: " + response.body());
        }
        return filter.isEmpty()
                ? new GetBucketCountResponse(null, null, includeInternal, total.asLong())
                : new GetBucketCountResponse(filter, match == null ? "prefix" : match, includeInternal,
                total.asLong());
    }

    /**
     * Retrieves the bucket ERN (Entity Resource Name) for the given bucket name.
     * <p>
     * The name is resolved in this client's own account and namespace - the same pair
     * {@link #createBucket} built the ERN from. A bare name means "my bucket of that name" and
     * cannot reach into another account's or another namespace's bucket of the same name, so two
     * namespaces may each have an {@code "inbox"} and each will get its own back. A name that
     * exists only in some other namespace is HTTP 404 here.
     *
     * @param name The name of the bucket for which the ERN is being requested.
     * @return An instance of {@code GetBucketErnResponse} containing the ERN of the specified bucket.
     * @throws IOException If an I/O error occurs during the HTTP request.
     * @throws InterruptedException If the operation is interrupted while waiting for a response.
     */
    public GetBucketErnResponse getBucketErn(String name) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(GetBucketErnRequest.builder().name(name).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "get-bucket-ern",
                requestHeaders("get-bucket-ern", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "get-bucket-ern", response.statusCode(), response.body());
        }

        return extractGetBucketErnResponse(response.body());
    }

    /**
     * Whether a bucket exists.
     *
     * <p>Three answers, not two. {@code true} and {@code false} are the ones a caller expects;
     * the third is a {@link EuclidServiceException}, and it is the one that matters. An expired
     * session, an unreachable gateway or a refused permission is not the same as "not there", and a
     * method that returned {@code false} for them would have callers deleting and recreating
     * things over an outage. Only HTTP 404 - the answer that actually says it is absent - becomes
     * {@code false}; everything else is thrown.
     *
     * <p>Asks about the bucket, not about anything in it: an empty bucket exists.
     *
     * @param name name of the bucket to look for, resolved in this client's own account and namespace
     * @return {@code true} if it exists, {@code false} if the server said 404
     * @throws EuclidServiceException if the question could not be answered
     * @throws IOException if an I/O error occurs during the request
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    public boolean existsBucket(String name) throws IOException, InterruptedException {
        try {
            getBucketErn(name);
            return true;
        } catch (EuclidServiceException e) {
            if (e.statusCode() == 404) {
                return false;
            }
            throw e;
        }
    }

    /**
     * Whether an object exists, by bucket and key.
     *
     * <p>Three answers, not two, for the reason {@link #existsBucket} gives: {@code true},
     * {@code false}, or an {@link EuclidServiceException} when the question could not be answered.
     * A bucket that is not there is the third, not {@code false} - "no" about a mistyped bucket
     * name is the wrong answer, and a caller would go on to upload, or to report a file missing, on
     * the strength of it. So the bucket is looked up first, and a 404 for it is thrown.
     *
     * <p>The object is then looked up by its record, without its bytes, so the cost is the same
     * whatever its size. The key is matched exactly. An object still being uploaded (HTTP 409)
     * counts as not there: it has no bytes to read yet.
     *
     * @param bucket the bucket's name or ERN
     * @param key    the object's key within the bucket
     * @return {@code true} if the object exists, {@code false} if the bucket exists but the object
     * does not, or has not finished uploading
     * @throws EuclidServiceException if the question could not be answered, including when there
     *                                is no such bucket
     * @throws IOException if an I/O error occurs during the request
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    public boolean existsObject(String bucket, String key) throws IOException, InterruptedException {
        getBucket(bucket);
        try {
            getObjectSize(bucket, key);
            return true;
        } catch (EuclidServiceException e) {
            if (e.statusCode() == 404 || e.statusCode() == 409) {
                return false;
            }
            throw e;
        }
    }

    /**
     * Retrieves one bucket, by name or by ERN.
     * <p>
     * The bucket comes back exactly as a listing describes each of its own - ERN, account,
     * namespace, size, object count, encryption, tags and timestamps - so this is the single-bucket
     * form of {@link #listBuckets} rather than a different view of one.
     * <p>
     * A value starting with {@code "ern:"} is taken as an ERN and names one bucket in the
     * installation; anything else is a name and is resolved in this client's own account and
     * namespace, the same way {@link #getBucketErn} resolves one. A bucket that exists only in
     * another namespace is HTTP 404 when asked for by name.
     *
     * @param nameOrErn the bucket's name, or its ERN
     * @return the bucket
     * @throws IOException If an I/O error occurs during the HTTP request.
     * @throws InterruptedException If the operation is interrupted while waiting for a response.
     */
    public GetBucketResponse getBucket(String nameOrErn) throws IOException, InterruptedException {
        GetBucketRequest.Builder request = GetBucketRequest.builder();
        if (nameOrErn != null && nameOrErn.startsWith("ern:")) {
            request.ern(nameOrErn);
        } else {
            request.name(nameOrErn);
        }

        String body = OBJECT_MAPPER.writeValueAsString(request.build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "get-bucket",
                requestHeaders("get-bucket", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "get-bucket", response.statusCode(), response.body());
        }

        return extractGetBucketResponse(response.body());
    }

    /**
     * Retrieves the size of the bucket associated with the specified ERN (External Resource Name).
     *
     * @param ern The ERN (External Resource Name) identifying the bucket for which the size is to be retrieved.
     * @return A {@code GetBucketSizeResponse} object containing the size and related details of the bucket.
     * @throws IOException If an input or output exception occurs during the HTTP request.
     * @throws InterruptedException If the thread executing the request is interrupted.
     */
    public GetBucketSizeResponse getBucketSize(String ern) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(GetBucketSizeRequest.builder().ern(ern).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "get-bucket-size",
                requestHeaders("get-bucket-size", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "get-bucket-size", response.statusCode(), response.body());
        }

        return extractGetBucketSizeResponse(response.body());
    }

    /**
     * Renames a bucket, and with it every object and subscription that named the old one.
     * <p>
     * A rename changes the bucket's ERN as well as its name, so the ERN in the response is the one
     * later calls have to use - nothing answers to the old one afterwards. Refused rather than
     * merged when a bucket of the new name already exists, and refused while a transfer server is
     * serving the bucket, since its clients are mid-session and would be left uploading to an ERN
     * that no longer exists.
     *
     * @param ern     the ERN of the bucket to rename
     * @param newName the name the bucket is to have
     * @return the bucket's new name and ERN, and how many objects and subscriptions were repointed
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public RenameBucketResponse renameBucket(String ern, String newName) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                RenameBucketRequest.builder().ern(ern).newName(newName).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "rename-bucket",
                requestHeaders("rename-bucket", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "rename-bucket", response.statusCode(), response.body());
        }

        return extractRenameBucketResponse(response.body());
    }

    /**
     * Creates a bucket configured like an existing one and copies every object into it, without
     * announcing the copied objects to the new bucket's subscribers.
     *
     * @param ern     the name or ERN of the bucket to copy
     * @param newName the name of the new bucket, created beside the source in its namespace
     * @return the new bucket, and the id of the job copying the objects into it
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @see #copyBucket(String, String, boolean)
     */
    public CopyBucketResponse copyBucket(String ern, String newName) throws IOException, InterruptedException {
        return copyBucket(ern, newName, false);
    }

    /**
     * Creates a bucket configured like an existing one - its encryption key, versioning, lifecycle
     * rules, priority, tags and internal flag - and copies every object into it.
     * <p>
     * The bucket exists as soon as this returns; the objects follow in the background, and the
     * answer carries a job id for {@link #getCopyJob(String)}. The copy survives an ESM restart:
     * another instance carries on where it stopped.
     * <p>
     * Objects share their file with the original through a hard link where both are on one disk,
     * which takes no time and no space. Only current objects are copied: not their earlier
     * versions, and not objects the lifecycle rules have archived (restore those first). An object
     * already in the new bucket is never overwritten. Refused with HTTP 409 when a bucket of the new
     * name already exists, or when the source's encryption key cannot be used.
     *
     * @param ern     the name or ERN of the bucket to copy
     * @param newName the name of the new bucket, created beside the source in its namespace
     * @param notify  whether each copied object is announced to the new bucket's subscribers. Off
     *                unless asked for: a copy of a million objects is a million events
     * @return the new bucket, and the id of the job copying the objects into it
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public CopyBucketResponse copyBucket(String ern, String newName, boolean notify)
            throws IOException, InterruptedException {
        JsonNode node = postJson("copy-bucket", Map.of("ern", ern, "newName", newName, "notify", notify));
        return OBJECT_MAPPER.treeToValue(node, CopyBucketResponse.class);
    }

    /**
     * Retrieves how a bucket copy started by {@link #copyBucket} is getting on, or how it went: its
     * state, how many objects and bytes have been copied, how many share their file through a hard
     * link, how many were skipped, and why it stopped if it failed. A finished copy can be asked
     * after for a week.
     *
     * @param jobId the job id {@link CopyBucketResponse#jobId()} answered with
     * @return the copy job
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 404 if there is no such job, or the caller may not
     * see the bucket it copies into
     */
    public CopyJobResponse getCopyJob(String jobId) throws IOException, InterruptedException {
        return OBJECT_MAPPER.treeToValue(postJson("get-copy-job", Map.of("jobId", jobId)), CopyJobResponse.class);
    }

    /**
     * Marks a bucket as euclid's own plumbing, or stops doing so.
     * <p>
     * An internal bucket is left out of an ordinary listing, so a listing shows what a person would
     * recognise rather than the artifact bucket applications are deployed from. Separate from
     * bucket creation because the bucket this exists for usually predates anybody thinking about
     * it, and reversible for the same reason: a flag that can only be set is one nobody dares set.
     *
     * @param ern      the ERN of the bucket
     * @param internal true to hide the bucket from ordinary listings, false to show it again
     * @return the bucket and the flag it now carries
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public SetBucketInternalResponse setBucketInternal(String ern, boolean internal)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                SetBucketInternalRequest.builder().ern(ern).internal(internal).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "set-bucket-internal",
                requestHeaders("set-bucket-internal", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "set-bucket-internal", response.statusCode(), response.body());
        }

        return extractSetBucketInternalResponse(response.body());
    }

    /**
     * Stops a bucket's events.
     * <p>
     * Objects are put, read, moved and deleted exactly as before, and every event about them is
     * still made and stored for every subscriber it would have reached - but held: no queue
     * subscribed to the bucket is sent one, no receive-events returns one, and none of them expires.
     * Deliveries that were still waiting when the bucket was stopped are held too.
     * <p>
     * For when a consumer downstream is broken or being redeployed, and what arrives in the meantime
     * should wait for it rather than be lost or pile up as failures. {@link #startBucket} lets them
     * all go, oldest first. A subscriber that is only pushed events live, and stores none, misses
     * those made while the bucket was stopped. Stopping a stopped bucket changes nothing.
     *
     * @param ern the bucket's ERN, or its name
     * @return the bucket, and how many deliveries are held for it now
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public BucketStoppedResponse stopBucket(String ern) throws IOException, InterruptedException {
        return toBucketStoppedResponse(postJson("stop-bucket", Map.of("ern", ern)));
    }

    /**
     * Starts a bucket stopped with {@link #stopBucket}: every event held for it becomes deliverable
     * again, with a fresh retention period, and new events are delivered as they are made. Safe on a
     * bucket that is not stopped, which releases nothing.
     *
     * @param ern the bucket's ERN, or its name
     * @return the bucket, and how many held events were released
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public BucketStoppedResponse startBucket(String ern) throws IOException, InterruptedException {
        return toBucketStoppedResponse(postJson("start-bucket", Map.of("ern", ern)));
    }

    /**
     * Turns versioning on or off for a bucket.
     * <p>
     * With versioning on, an upload to a key that already holds an object is compared with it by
     * MD5. Different bytes become the current object, and the one they replace is kept as a
     * non-current version, file and all. The same bytes are ignored: nothing is stored, no event is
     * published, and the upload answers with {@link CompleteUploadResponse#unchanged()} true - which
     * makes re-sending a file that may already be there cheap and quiet.
     * <p>
     * {@link #listObjectVersions} shows a key's versions,
     * {@link #downloadFile(String, String, Path, int, int, String)} reads one and
     * {@link #deleteObjectVersion} removes one. Turning versioning off makes uploads replace objects
     * again; the versions already kept stay until they are deleted. The bucket's size and object
     * counters describe its current objects only.
     *
     * @param ern     the bucket's ERN, or its name
     * @param enabled true to keep replaced objects as versions, false to replace them as before
     * @return the bucket and the setting it has now
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 404 if there is no such bucket; with status 403 if
     * it belongs to another account or the caller is not granted it
     */
    public SetBucketVersioningResponse setBucketVersioning(String ern, boolean enabled)
            throws IOException, InterruptedException {
        return setBucketVersioning(ern, enabled, null);
    }

    /**
     * Limits how many non-current versions each key of a bucket keeps, leaving versioning itself
     * on or off as it is.
     * <p>
     * Once an upload adds a version beyond the limit, the oldest are deleted, file and all - so a
     * key is never over it for longer than that upload takes. Lowering the limit therefore takes
     * effect key by key, the next time each one is uploaded, not all at once. The current object is
     * never counted, so a limit of 1 is "the object and the one before it".
     *
     * @param ern         the bucket's ERN, or its name
     * @param maxVersions the most non-current versions one key keeps; 0 keeps every one
     * @return the bucket and both of its versioning settings now
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 400 for a negative limit; 404 if there is no such
     * bucket
     */
    public SetBucketVersioningResponse setBucketMaxVersions(String ern, long maxVersions)
            throws IOException, InterruptedException {
        return setBucketVersioning(ern, null, maxVersions);
    }

    /**
     * Sets either or both of a bucket's versioning settings in one call.
     * <p>
     * A setting left null is not sent, and the server leaves it as it is: turning versioning on or
     * off is a change somebody may not have meant, and the two cost very different amounts of
     * disk, so nothing is assumed for the one a caller did not name. Naming neither is refused.
     *
     * @param ern         the bucket's ERN, or its name
     * @param enabled     true to keep replaced objects as versions, false to replace them, null to
     *                    leave it - see {@link #setBucketVersioning(String, boolean)}
     * @param maxVersions the most non-current versions one key keeps, 0 for every one, null to
     *                    leave it - see {@link #setBucketMaxVersions(String, long)}
     * @return the bucket and both of its versioning settings now
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 400 when both are null or the limit is negative;
     * 404 if there is no such bucket
     */
    public SetBucketVersioningResponse setBucketVersioning(String ern, Boolean enabled, Long maxVersions)
            throws IOException, InterruptedException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ern", ern);
        if (enabled != null) {
            body.put("enabled", enabled);
        }
        if (maxVersions != null) {
            body.put("maxVersions", maxVersions);
        }
        JsonNode node = postJson("set-bucket-versioning", body);
        return new SetBucketVersioningResponse(textOrNull(node, "ern"), textOrNull(node, "name"),
                node.path("versioning").asBoolean(false), node.path("maxVersions").asLong(0));
    }

    /**
     * Lists every version of one object: the current one first, marked
     * {@link ObjectVersion#latest()}, then the non-current versions a bucket with versioning kept,
     * newest first.
     * <p>
     * An object stored before versioning was turned on has an empty version ID until it is
     * replaced. A key whose current object was deleted down to its versions is still listed, with
     * no current entry.
     *
     * @param bucketErn the object's bucket; its ERN, or its name
     * @param key       the object's key within the bucket
     * @return the key's versions
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 404 if there is no such bucket, or the key has
     * neither a current object nor any version
     */
    public ListObjectVersionsResponse listObjectVersions(String bucketErn, String key)
            throws IOException, InterruptedException {
        JsonNode node = postJson("list-object-versions", Map.of("bucketErn", bucketErn, "key", key));
        List<ObjectVersion> versions = new ArrayList<>();
        for (JsonNode entry : node.path("versions")) {
            versions.add(new ObjectVersion(textOrNull(entry, "versionId"), entry.path("latest").asBoolean(false),
                    entry.path("size").asLong(0), textOrNull(entry, "md5Sum"), textOrNull(entry, "contentType"),
                    textOrNull(entry, "status"), textOrNull(entry, "lifecycleState"), textOrNull(entry, "owner"),
                    textOrNull(entry, "modified")));
        }
        return new ListObjectVersionsResponse(textOrNull(node, "bucketErn"), textOrNull(node, "key"),
                textOrNull(node, "ern"), node.path("versioning").asBoolean(false),
                node.path("maxVersions").asLong(0), versions,
                node.path("total").asLong(versions.size()));
    }

    /**
     * Replaces a bucket's lifecycle rules with the ones given.
     * <p>
     * A rule archives every object under its prefix that has not been used for its
     * {@link LifecycleRule#archiveAfterDays()}. An archived object keeps its key, attributes and
     * listing entry, but its bytes move into an archive, and it has to be restored with
     * {@link #restoreObject(String, Long)} before it can be read. The rules are applied by a sweep
     * in the background, not by this call. They are validated as a whole, so a bucket never ends up
     * with half of a set.
     *
     * @param ern   the bucket's ERN
     * @param rules the rules the bucket is to have; each ID once
     * @return the bucket's rules now
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 400 if a rule is invalid or an ID is given twice;
     * 404 if there is no such bucket; 409 for one of euclid's internal buckets, which cannot have
     * rules
     */
    public BucketLifecycleResponse setBucketLifecycle(String ern, List<LifecycleRule> rules)
            throws IOException, InterruptedException {
        List<Map<String, Object>> entries = new ArrayList<>();
        for (LifecycleRule rule : rules) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", rule.id());
            entry.put("prefix", rule.prefix() == null ? "" : rule.prefix());
            entry.put("archiveAfterDays", rule.archiveAfterDays());
            entry.put("restoreDays", rule.restoreDays());
            entry.put("enabled", rule.enabled());
            entries.add(entry);
        }
        return toBucketLifecycleResponse(postJson("set-bucket-lifecycle", Map.of("ern", ern, "rules", entries)));
    }

    /**
     * Reads a bucket's lifecycle rules.
     *
     * @param ern the bucket's ERN
     * @return the bucket's rules; empty when it has none
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 404 if there is no such bucket
     */
    public BucketLifecycleResponse getBucketLifecycle(String ern) throws IOException, InterruptedException {
        return toBucketLifecycleResponse(postJson("get-bucket-lifecycle", Map.of("ern", ern)));
    }

    /**
     * Removes a bucket's lifecycle rules, so nothing more in it is archived. Objects already
     * archived stay archived: rules decide what to archive, not what to bring back.
     *
     * @param ern the bucket's ERN
     * @return the bucket, with no rules
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 404 if there is no such bucket
     */
    public BucketLifecycleResponse deleteBucketLifecycle(String ern) throws IOException, InterruptedException {
        return toBucketLifecycleResponse(postJson("delete-bucket-lifecycle", Map.of("ern", ern)));
    }

    /**
     * Archives one object now, whatever the bucket's rules say - what an operator does to something
     * they know is not wanted online. Archiving an archived object changes nothing.
     *
     * @param bucketErn the object's bucket; its ERN, or its name
     * @param key       the object's key within the bucket
     * @return where the object stands now
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 404 if there is no such object; with status 409 if
     * it is not complete yet, or belongs to an internal bucket
     */
    public ObjectLifecycleResponse archiveObject(String bucketErn, String key) throws IOException, InterruptedException {
        return toObjectLifecycleResponse(postJson("archive-object", Map.of("bucketErn", bucketErn, "key", key)));
    }

    /**
     * Archives one object now, naming it by its ERN.
     *
     * @param objectErn the object's ERN
     * @return where the object stands now
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 404 if there is no such object; with status 409 if
     * it is not complete yet, or belongs to an internal bucket
     */
    public ObjectLifecycleResponse archiveObject(String objectErn) throws IOException, InterruptedException {
        return toObjectLifecycleResponse(postJson("archive-object", Map.of("ern", objectErn)));
    }

    /**
     * Brings an archived object back online. It stays online for {@code days}, or for the restore
     * days of the rule covering it, and is then archived again. Restoring an object that is online
     * changes nothing.
     *
     * @param bucketErn the object's bucket; its ERN, or its name
     * @param key       the object's key within the bucket
     * @param days      days to keep it online, 1 to 36500, or {@code null} for the covering rule's
     * @return where the object stands now, with {@link ObjectLifecycleResponse#restoredUntil()}
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 400 for days out of range; 404 if there is no such
     * object; 409 if it cannot be restored
     */
    public ObjectLifecycleResponse restoreObject(String bucketErn, String key, Long days)
            throws IOException, InterruptedException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("bucketErn", bucketErn);
        body.put("key", key);
        if (days != null) {
            body.put("days", days);
        }
        return toObjectLifecycleResponse(postJson("restore-object", body));
    }

    /**
     * Brings an archived object back online, naming it by its ERN.
     *
     * @param objectErn the object's ERN
     * @param days      days to keep it online, 1 to 36500, or {@code null} for the covering rule's
     * @return where the object stands now, with {@link ObjectLifecycleResponse#restoredUntil()}
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 400 for days out of range; 404 if there is no such
     * object; 409 if it cannot be restored
     */
    public ObjectLifecycleResponse restoreObject(String objectErn, Long days) throws IOException, InterruptedException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ern", objectErn);
        if (days != null) {
            body.put("days", days);
        }
        return toObjectLifecycleResponse(postJson("restore-object", body));
    }

    /**
     * Checks one page of a bucket for objects whose file on disk is not the one their record
     * describes: missing, empty, cut short, too long, or unreadable.
     * <p>
     * One page per call, in key order after {@code afterKey}, and the answer says where the next
     * page starts - a bucket of millions cannot be checked in one request, and a page that carries
     * its own cursor can be continued from anywhere, by anyone. {@code limit} is how many objects a
     * page looks at, not how many problems it reports: every problem found is reported. Each object
     * costs a stat, and a header read for an encrypted one, never its bytes. Objects still being
     * uploaded, archived ones and directory markers are counted as skipped.
     * <p>
     * To check a whole bucket, call again with {@link VerifyObjectsResponse#nextKey()} until it
     * comes back empty.
     *
     * @param bucketErn the bucket's ERN, or its name
     * @param afterKey  the key to start after; {@code null} or empty from the start
     * @param limit     how many objects to look at, 1 to 100000
     * @return the page's counts and problems, and where the next page starts
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 400 for a limit out of range; 404 if there is no
     * such bucket
     */
    public VerifyObjectsResponse verifyObjects(String bucketErn, String afterKey, long limit)
            throws IOException, InterruptedException {
        JsonNode node = postJson("verify-objects", Map.of("bucketErn", bucketErn,
                "afterKey", afterKey == null ? "" : afterKey, "limit", limit));
        List<ObjectProblem> problems = new ArrayList<>();
        for (JsonNode entry : node.path("problems")) {
            problems.add(new ObjectProblem(textOrNull(entry, "key"), textOrNull(entry, "ern"),
                    textOrNull(entry, "problem"), entry.path("recordedSize").asLong(0),
                    entry.path("fileSize").asLong(0), entry.path("expectedFileSize").asLong(0),
                    textOrNull(entry, "internalName"), textOrNull(entry, "internalDir"),
                    textOrNull(entry, "created"), textOrNull(entry, "detail")));
        }
        return new VerifyObjectsResponse(textOrNull(node, "bucketErn"), textOrNull(node, "afterKey"),
                node.path("scanned").asLong(0), node.path("checked").asLong(0), node.path("skipped").asLong(0),
                problems, textOrNull(node, "nextKey"));
    }

    /**
     * Sets the priority the notifications this bucket sends are given.
     *
     * <p>The bucket does nothing with it. A bucket is not consumed from and has no queue of its own,
     * so there is nothing here for a priority to mean - it exists to be handed on, to the messages a
     * subscription of this bucket turns an object event into. "Everything that lands in this bucket
     * is urgent" is the statement it makes, and the queue on the other side of the subscription is
     * where that statement finally has an effect.
     *
     * <p><b>Which priority wins.</b> Four statements can be in play about one message, least specific
     * first: the target queue's own default, this, the priority in the object's own system
     * attributes, and a priority a message already had when a topic passed it on. The object's beats
     * the bucket's because it is the narrower claim - which is what lets a bucket set a floor without
     * taking away the ability to say more about a particular object.
     *
     * <p><b>Empty is not MEDIUM.</b> An empty priority clears it, and is the only way back to letting
     * the queue decide. A bucket that says nothing leaves a queue created with {@code LOW} delivering
     * at {@code LOW}, where a bucket saying {@code MEDIUM} would override it. Sent even when empty,
     * unlike {@link #createBucket(String, String)}, because here it is an instruction rather than an
     * omission.
     *
     * @param ern      the bucket, by name or by ERN
     * @param priority {@code "LOW"}, {@code "MEDIUM"} or {@code "HIGH"}, or empty to clear it. Case is
     *                 not significant; anything else is refused rather than ignored
     * @return the bucket and the priority it now carries
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public SetBucketPriorityResponse setBucketPriority(String ern, String priority)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                SetBucketPriorityRequest.builder().ern(ern).priority(priority == null ? "" : priority).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "set-bucket-priority",
                requestHeaders("set-bucket-priority", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "set-bucket-priority", response.statusCode(), response.body());
        }

        return extractSetBucketPriorityResponse(response.body());
    }

    /**
     * Turns on encryption at rest for a bucket, under a key EKM creates for it.
     *
     * @param bucketErn the ERN of the bucket to encrypt
     * @return the key the bucket now encrypts under, and how many objects predate the change
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public EnableEncryptionResponse enableEncryption(String bucketErn) throws IOException, InterruptedException {
        return enableEncryption(bucketErn, "");
    }

    /**
     * Turns on encryption at rest for a bucket: from here on, every object written to it is
     * encrypted under an EKM key before it reaches the disk, and read back through the same key.
     * <p>
     * What this does not do is touch the objects already in the bucket. Their bytes are on disk as
     * they were stored and they stay that way - each object records the key it is under - so an
     * encrypted bucket goes on serving what it held before, and the response says how many such
     * objects there are. Re-encrypting them is a decision for whoever owns the data: copy them
     * through a new bucket, or re-upload them.
     * <p>
     * A named key has to exist, belong to the caller's account and be usable for encryption. An
     * unnamed one is created here as AES-256 and belongs to EKM from that moment on, with the same
     * lifecycle as any other key - which means deleting it there is what makes this bucket's
     * objects unrecoverable.
     *
     * @param bucketErn the ERN of the bucket to encrypt
     * @param keyId     the name of an existing EKM key to encrypt under, or {@code null}/empty to
     *                  have one created
     * @return the key the bucket now encrypts under, and how many objects predate the change
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public EnableEncryptionResponse enableEncryption(String bucketErn, String keyId)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                EnableEncryptionRequest.builder().bucketErn(bucketErn).keyId(keyId).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "enable-encryption",
                requestHeaders("enable-encryption", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "enable-encryption", response.statusCode(), response.body());
        }

        return extractEnableEncryptionResponse(response.body());
    }

    /**
     * Stops encrypting new objects written to a bucket.
     * <p>
     * The mirror image of {@link #enableEncryption(String, String)} in exactly one respect and no
     * other. It is the same kind of setting - it says what happens to the next upload, and nothing
     * else - but it is not an undo. Nothing already in the bucket is decrypted, or rewritten, or
     * touched at all: every object still names the key it was written under and is still read back
     * through it, and the response says how many such objects there are.
     * <p>
     * Which is why the key is left strictly alone rather than revoked: those objects are under it,
     * and EKM is where a key's life is decided.
     *
     * @param bucketErn the ERN of the bucket to stop encrypting
     * @return the key the bucket was encrypting under, and how many objects are still under it
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public DisableEncryptionResponse disableEncryption(String bucketErn) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                DisableEncryptionRequest.builder().bucketErn(bucketErn).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "disable-encryption",
                requestHeaders("disable-encryption", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "disable-encryption", response.statusCode(), response.body());
        }

        return extractDisableEncryptionResponse(response.body());
    }

    /**
     * Lists the objects within the specified bucket.
     *
     * @param bucketErn the ARN of the bucket for which to fetch the object list
     * @return a {@code ListObjectsResponse} containing the list of objects in the specified bucket
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     */
    public ListObjectsResponse listObjects(String bucketErn) throws IOException, InterruptedException {
        return listObjects(bucketErn, "", 10, 0, "name");
    }

    /**
     * Lists the objects in a specified bucket with optional filtering and pagination.
     *
     * @param bucketErn    The ARN (Amazon Resource Name) of the bucket from which to list objects.
     * @param prefix       The prefix to filter the objects by (e.g., to list objects with names starting with this prefix).
     * @param pageSize     The maximum number of objects to include in each paginated response.
     * @param pageIndex    The zero-based index of the page to retrieve.
     * @param sortColumn   The column by which to sort the objects in the listing.
     * @return A {@code ListObjectsResponse} object containing the details of the listed objects, including metadata and pagination information.
     * @throws IOException If there is a communication issue during the HTTP request.
     * @throws InterruptedException If the current thread is interrupted while waiting for a response.
     */
    public ListObjectsResponse listObjects(String bucketErn, String prefix, long pageSize, long pageIndex, String sortColumn)
            throws IOException, InterruptedException {
        return listObjects(bucketErn, prefix, pageSize, pageIndex, sortColumn, "asc", false);
    }

    /**
     * Lists the objects in a specified bucket with optional filtering and pagination, in a chosen
     * sort direction and optionally including directory keys.
     *
     * @param bucketErn          The ARN (Amazon Resource Name) of the bucket from which to list objects.
     * @param prefix             The prefix to filter the objects by (e.g., to list objects with names starting with this prefix).
     * @param pageSize           The maximum number of objects to include in each paginated response.
     * @param pageIndex          The zero-based index of the page to retrieve.
     * @param sortColumn         The column by which to sort the objects in the listing.
     * @param sortDirection      The direction to sort in, {@code "asc"} or {@code "desc"}.
     * @param includeDirectories Whether directory keys are listed alongside real objects. Object keys
     *                           are opaque strings, so a bucket only has "directories" in the sense
     *                           that keys share a prefix - left out by default.
     * @return A {@code ListObjectsResponse} object containing the details of the listed objects, including metadata and pagination information.
     * @throws IOException If there is a communication issue during the HTTP request.
     * @throws InterruptedException If the current thread is interrupted while waiting for a response.
     */
    public ListObjectsResponse listObjects(String bucketErn, String prefix, long pageSize, long pageIndex,
                                           String sortColumn, String sortDirection, boolean includeDirectories)
            throws IOException, InterruptedException {
        return listObjects(ListObjectsRequest.builder().bucketErn(bucketErn).prefix(prefix).pageSize(pageSize)
                .pageIndex(pageIndex).sortColumn(sortColumn).sortDirection(sortDirection)
                .includeDirectories(includeDirectories).build());
    }

    /**
     * Lists objects as described by a full request - the form that reaches the options the
     * positional overloads leave out: matching keys other than by prefix, and listing one level of
     * the bucket rather than a whole subtree.
     * <p>
     * <b>Matching.</b> {@link ListObjectsRequest#matchType()} picks how the prefix is matched -
     * {@code "prefix"}, {@code "endsWith"}, {@code "contains"} or {@code "regex"}. All but the last
     * take the text literally, since keys are full of dots and an unescaped one would quietly match
     * more than was asked for. A regex is compiled by the server first and refused with HTTP 400 if
     * it does not compile.
     * <p>
     * <b>One level.</b> With {@link ListObjectsRequest#delimiter()} set to {@code "/"} the prefix
     * names a level - it has to end in {@code "/"}, or be empty for the top - and the answer is the
     * objects directly in it, with the directories one step below in
     * {@link ListObjectsResponse#commonPrefixes()}. This is how a bucket of hundreds of thousands
     * of objects is browsed like a file system without paging through all of them. A level is a
     * path rather than a search, so only the plain prefix match goes with it.
     *
     * @param request the listing to ask for
     * @return the objects, their total, and for a one-level listing the directories below it
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 400 for an unknown match type, a regex that does
     * not compile, a delimiter other than {@code "/"}, a level that does not end in {@code "/"}, or
     * a delimiter with any match type but {@code "prefix"}; 404 if there is no such bucket
     */
    public ListObjectsResponse listObjects(ListObjectsRequest request) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "list-objects",
                requestHeaders("list-objects", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "list-objects", response.statusCode(), response.body());
        }

        return extractListObjectsResponse(response.body());
    }

    /**
     * Throws away a multipart upload that will not be finished.
     *
     * <p>Discards the parts staged under {@code uploadId} and - for a first upload - the object row
     * that was seeded for bytes which never arrived. A <em>re-upload</em>'s object row is left
     * exactly as it is: that row is the previous version of the object, still published and still
     * readable, and not this upload's to delete. {@link AbortUploadResponse#objectRemoved()} says
     * which happened.
     *
     * <p>{@link #uploadFile} does not need this - it completes or it fails within one call. What
     * needs it is an upload nothing is driving any more: one whose client was killed, or one the
     * API gateway abandoned. The id comes from a log or from whatever started the upload, which is
     * why this takes one rather than being folded into the multipart helpers.
     *
     * <p>An upload that has already completed answers HTTP 404, because there is no longer any such
     * upload.
     *
     * @param uploadId the upload to discard, as create-upload returned it
     * @return what was discarded, and whether the object row went with it
     * @throws IOException If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    public AbortUploadResponse abortUpload(String uploadId) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(AbortUploadRequest.builder().uploadId(uploadId).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "abort-upload",
                requestHeaders("abort-upload", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "abort-upload", response.statusCode(), response.body());
        }

        return OBJECT_MAPPER.readValue(response.body(), AbortUploadResponse.class);
    }

    /**
     * Deletes an object identified by the given ERN (Entity Reference Number).
     *
     * @param ern The ERN of the object to be deleted.
     * @throws IOException If an I/O error occurs during the operation.
     * @throws InterruptedException If the operation is interrupted.
     */
    public void deleteObject(String ern) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(DeleteObjectRequest.builder().ern(ern).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "delete-object",
                requestHeaders("delete-object", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "delete-object", response.statusCode(), response.body());
        }
    }

    /**
     * Deletes one version of an object, kept by a bucket with versioning on.
     * <p>
     * A non-current version is simply removed - its record and its file - and the key reads as it
     * did. Deleting the current version makes the newest remaining one the current object, so the
     * key goes on answering with the last thing stored in it before the version that was deleted.
     * {@link #deleteObject(String)} instead deletes the object and every version of it.
     *
     * @param ern       the object's ERN, which every version of the key shares
     * @param versionId the version to delete, from {@link #listObjectVersions}
     * @return the version deleted, and the version the key holds now
     * @throws IOException if an I/O error occurs during the operation
     * @throws InterruptedException if the operation is interrupted
     * @throws EuclidServiceException with status 404 if the object has no such version
     */
    public DeleteObjectVersionResponse deleteObjectVersion(String ern, String versionId)
            throws IOException, InterruptedException {
        Objects.requireNonNull(versionId, "versionId must not be null - deleteObject(ern) deletes every version");
        String body = OBJECT_MAPPER.writeValueAsString(DeleteObjectRequest.builder().ern(ern).versionId(versionId).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "delete-object",
                requestHeaders("delete-object", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "delete-object", response.statusCode(), response.body());
        }

        JsonNode node = OBJECT_MAPPER.readTree(response.body());
        return new DeleteObjectVersionResponse(textOrNull(node, "ern"), textOrNull(node, "versionId"),
                textOrNull(node, "currentVersionId"));
    }

    /**
     * Sends a request to purge the contents of a bucket identified by its ERN (Euclid Resource Name).
     * This operation removes all objects within the specified bucket.
     *
     * @param ern the Euclid Resource Name (ERN) of the bucket to be purged
     * @return a {@code PurgeBucketResponse} containing details of the purged bucket, including the ERN and the count of removed objects
     * @throws IOException if a network or serialization error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    public PurgeBucketResponse purgeBucket(String ern) throws IOException, InterruptedException {
        return purgeBucket(ern, "");
    }

    /**
     * Purges the objects of a bucket whose key starts with the given prefix, leaving the bucket
     * itself in place.
     *
     * @param ern the Euclid Resource Name (ERN) of the bucket to be purged
     * @param prefix only objects whose key starts with this prefix are deleted; empty purges them all
     * @return a {@code PurgeBucketResponse} containing the bucket's ERN and the number of objects left
     * @throws IOException if a network or serialization error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    public PurgeBucketResponse purgeBucket(String ern, String prefix) throws IOException, InterruptedException {
        return purgeBucket(ern, prefix, false);
    }

    /**
     * Purges the objects of a bucket, optionally leaving the server to it.
     * <p>
     * Asked to run in the background, the server answers HTTP 202 as soon as it has written down
     * what it is about to do rather than when it has finished, and the response's {@code count} is
     * how many objects the bucket held rather than how many have gone. Which is what a bucket of
     * any size wants: emptying one can take minutes, and holding a request open for all of it is a
     * request that times out while the removal carries on invisibly behind it.
     * <p>
     * The work is written down as a job before it starts, so it is not lost with the instance that
     * took it on - the autoscaler stopping that instance, or a crash, leaves a job another instance
     * picks up and carries on. {@link PurgeBucketResponse#jobId()} names it.
     *
     * @param ern    the Euclid Resource Name (ERN) of the bucket to be purged
     * @param prefix only objects whose key starts with this prefix are deleted; empty purges them all
     * @param async  whether the server answers before it has finished removing the objects
     * @return the bucket's ERN, the objects removed or taken on, and the job doing the work
     * @throws IOException if a network or serialization error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    public PurgeBucketResponse purgeBucket(String ern, String prefix, boolean async)
            throws IOException, InterruptedException {
        return purgeBucket(ern, prefix, async, true);
    }

    /**
     * Purges the objects of a bucket, optionally in the background and optionally without telling
     * anybody.
     * <p>
     * A purge announces every object it deletes to the bucket's subscribers, as deleting each one
     * by hand would. {@code notify} false deletes them without a deletion event for any of them -
     * for an operator who knows what is listening, and a clean-up a downstream consumer would
     * otherwise act on object by object. The field is only sent when it is false: the server reads
     * an absent one as true, so a purge that announces sends exactly what it always sent.
     *
     * @param ern    the Euclid Resource Name (ERN) of the bucket to be purged
     * @param prefix only objects whose key starts with this prefix are deleted; empty purges them all
     * @param async  whether the server answers before it has finished removing the objects
     * @param notify whether each deletion is announced to the bucket's subscribers
     * @return the bucket's ERN, the objects removed or taken on, and the job doing the work
     * @throws IOException if a network or serialization error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    public PurgeBucketResponse purgeBucket(String ern, String prefix, boolean async, boolean notify)
            throws IOException, InterruptedException {
        return purgeBucket(ern, prefix, null, async, notify);
    }

    /**
     * Purges the objects of a bucket whose key matches a regular expression - the counterpart of
     * {@code euclid-cli esm purge-bucket --regex}.
     * <p>
     * The expression is matched by MongoDB (PCRE) and finds keys that contain a match anywhere -
     * {@code "\.tmp$"} for every .tmp file, {@code "^USER123/.*_wk29_"} for the wk29 files under
     * USER123/. One that starts with {@code ^} and a literal can be narrowed with the key index; any
     * other has every key of the bucket looked at. {@link #getObjectCount(String, String, String, boolean)}
     * with {@code "regex"} counts the same objects, which is how to check what a pattern selects
     * before deleting it.
     *
     * @param ern   the Euclid Resource Name (ERN) of the bucket to be purged
     * @param regex the expression keys are matched against; must not be empty
     * @param async whether the server answers before it has finished removing the objects
     * @return the bucket's ERN, the objects removed or taken on, and the job doing the work
     * @throws IllegalArgumentException if {@code regex} is null or empty: to the server an empty
     * text means the whole bucket, and a pattern that went missing must not turn into that
     * @throws IOException if a network or serialization error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     * @throws EuclidServiceException with status 400 if the expression does not compile
     */
    public PurgeBucketResponse purgeBucketByRegex(String ern, String regex, boolean async)
            throws IOException, InterruptedException {
        return purgeBucket(ern, requireRegex(regex), MATCH_TYPE_REGEX, async, true);
    }

    /**
     * Purges the objects of a bucket whose key matches {@code prefix} the way {@code matchType}
     * says, optionally in the background and optionally without telling anybody.
     *
     * @param ern       the Euclid Resource Name (ERN) of the bucket to be purged
     * @param prefix    the text keys are matched against; empty purges them all, but only without a
     *                  match type
     * @param matchType how {@code prefix} is matched: null, empty or {@code "prefix"} for a key prefix,
     *                  {@code "regex"} for a regular expression over the key; the field is only sent
     *                  for a match type other than the plain prefix
     * @param async     whether the server answers before it has finished removing the objects
     * @param notify    whether each deletion is announced to the bucket's subscribers
     * @return the bucket's ERN, the objects removed or taken on, and the job doing the work
     * @throws IllegalArgumentException if a match type other than the plain prefix is given with an
     * empty {@code prefix} - the server refuses that too, this says so sooner
     * @throws IOException if a network or serialization error occurs during the operation
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     * @throws EuclidServiceException with status 400 for an unknown match type or a regex that does
     * not compile
     */
    public PurgeBucketResponse purgeBucket(String ern, String prefix, String matchType, boolean async, boolean notify)
            throws IOException, InterruptedException {
        String match = bulkMatchType(prefix, matchType);
        String body = OBJECT_MAPPER.writeValueAsString(PurgeBucketRequest.builder().ern(ern).prefix(prefix)
                .matchType(match).async(async).notifySubscribers(notify ? null : Boolean.FALSE).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "purge-bucket",
                requestHeaders("purge-bucket", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "purge-bucket", response.statusCode(), response.body());
        }

        return extractPurgeBucketResponse(response.body());
    }

    /**
     * Deletes several named objects from a bucket in one call.
     * <p>
     * A key that names no object is not an error - it simply is not there to delete - so the
     * response reports both how many keys were asked for and how many objects went, and a caller
     * that cares compares the two.
     * <p>
     * Deleting everything under a key prefix is {@link #deleteObjectsByPrefix} or
     * {@link #purgeBucket(String, String)} rather than a variant of this: the server refuses keys
     * and a prefix in the same request, since naming both asks two different questions and
     * answering both would delete more than either.
     * <p>
     * An empty key list deletes nothing and is answered here, without a request: to the server,
     * a delete that names neither keys nor a prefix means the whole bucket.
     *
     * @param bucketErn the ERN of the bucket the objects are in
     * @param keys      the keys of the objects to delete
     * @return the number of keys asked for and the number of objects deleted
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public DeleteObjectsResponse deleteObjects(String bucketErn, List<String> keys)
            throws IOException, InterruptedException {
        return deleteObjects(bucketErn, keys, false);
    }

    /**
     * Deletes several named objects from a bucket, optionally leaving the server to it.
     * <p>
     * Asked to run in the background, the server answers HTTP 202 as soon as it has taken the work
     * on rather than when it has finished, and the response's {@code objects} is how many it took
     * on rather than how many it has removed.
     *
     * @param bucketErn the ERN of the bucket the objects are in
     * @param keys      the keys of the objects to delete
     * @param async     whether the server answers before it has finished deleting
     * @return the number of keys asked for and the number of objects deleted or taken on
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public DeleteObjectsResponse deleteObjects(String bucketErn, List<String> keys, boolean async)
            throws IOException, InterruptedException {
        // Not sent: an empty list reaches the server as "no keys", and with no prefix either that
        // is the request for everything in the bucket - the opposite of what an empty list means.
        if (keys == null || keys.isEmpty()) {
            return DeleteObjectsResponse.builder().ern(bucketErn).async(async).build();
        }
        return deleteObjects(DeleteObjectsRequest.builder().ern(bucketErn).keys(keys).async(async).build());
    }

    /**
     * Deletes everything under a key prefix, optionally without announcing it.
     * <p>
     * The same removal {@link #purgeBucket(String, String, boolean)} does, with one thing it cannot
     * say: {@code notify} false deletes the objects without a deletion event for any of them. That
     * is for an operator who knows what is listening - clearing out a staging area a downstream
     * consumer would otherwise act on object by object. Otherwise every deletion is announced, as
     * a delete always is.
     * <p>
     * An empty prefix is the whole bucket. In the background the server answers HTTP 202 with how
     * many objects it took on and {@link DeleteObjectsResponse#jobId()} naming the job doing it.
     *
     * @param bucketErn the ERN of the bucket the objects are in
     * @param prefix    the key prefix everything beneath which is deleted; empty for the whole bucket
     * @param async     whether the server answers before it has finished deleting
     * @param notify    whether each deletion is announced to the bucket's subscribers
     * @return the prefix, how many objects were deleted or taken on, and the job when there is one
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 404 if there is no such bucket
     */
    public DeleteObjectsResponse deleteObjectsByPrefix(String bucketErn, String prefix, boolean async, boolean notify)
            throws IOException, InterruptedException {
        return deleteObjectsByPrefix(bucketErn, prefix, null, async, notify);
    }

    /**
     * Deletes everything whose key matches a regular expression - the counterpart of
     * {@code euclid-cli esm delete-objects --regex}.
     * <p>
     * Each object's file, its row and one delete event go, exactly as a single-object delete would
     * do it. The expression is matched by MongoDB (PCRE) and finds keys that contain a match
     * anywhere; one that starts with {@code ^} and a literal can be narrowed with the key index, any
     * other has every key of the bucket looked at. Check what a pattern selects first with
     * {@link #getObjectCount(String, String, String, boolean)} - it counts the same objects.
     *
     * @param bucketErn the ERN of the bucket the objects are in
     * @param regex     the expression keys are matched against; must not be empty
     * @param async     whether the server answers before it has finished deleting
     * @param notify    whether each deletion is announced to the bucket's subscribers
     * @return the expression, how many objects were deleted or taken on, and the job when there is one
     * @throws IllegalArgumentException if {@code regex} is null or empty: to the server an empty
     * text means the whole bucket, and a pattern that went missing must not turn into that
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 400 if the expression does not compile; 404 if there
     * is no such bucket
     */
    public DeleteObjectsResponse deleteObjectsByRegex(String bucketErn, String regex, boolean async, boolean notify)
            throws IOException, InterruptedException {
        return deleteObjectsByPrefix(bucketErn, requireRegex(regex), MATCH_TYPE_REGEX, async, notify);
    }

    /**
     * Deletes everything whose key matches {@code prefix} the way {@code matchType} says,
     * optionally in the background and optionally without announcing it.
     *
     * @param bucketErn the ERN of the bucket the objects are in
     * @param prefix    the text keys are matched against; empty for the whole bucket, but only
     *                  without a match type
     * @param matchType how {@code prefix} is matched: null, empty or {@code "prefix"} for a key prefix,
     *                  {@code "regex"} for a regular expression over the key; the field is only sent
     *                  for a match type other than the plain prefix
     * @param async     whether the server answers before it has finished deleting
     * @param notify    whether each deletion is announced to the bucket's subscribers
     * @return the prefix, how many objects were deleted or taken on, and the job when there is one
     * @throws IllegalArgumentException if a match type other than the plain prefix is given with an
     * empty {@code prefix} - the server refuses that too, this says so sooner
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 400 for an unknown match type or a regex that does
     * not compile; 404 if there is no such bucket
     */
    public DeleteObjectsResponse deleteObjectsByPrefix(String bucketErn, String prefix, String matchType, boolean async,
                                                       boolean notify) throws IOException, InterruptedException {
        String text = prefix == null ? "" : prefix;
        String match = bulkMatchType(text, matchType);
        return deleteObjects(DeleteObjectsRequest.builder().ern(bucketErn).prefix(text).matchType(match)
                .async(async).notifySubscribers(notify ? null : Boolean.FALSE).build());
    }

    /**
     * Sends one delete-objects request as given.
     *
     * @param request the keys or the prefix to delete, and how
     * @return the server's answer
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    private DeleteObjectsResponse deleteObjects(DeleteObjectsRequest request) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "delete-objects",
                requestHeaders("delete-objects", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "delete-objects", response.statusCode(), response.body());
        }

        return extractDeleteObjectsResponse(response.body());
    }

    /**
     * Re-announces every object already in a bucket, so a listener that missed their creation
     * events hears about them now.
     * <p>
     * Nothing about the objects changes - not a byte, not their modified time. "Touch" here means
     * what it does to listeners, not what it does to storage: a timestamp is something consumers
     * compare against, and moving it would make this destructive in exactly the way it is trying
     * not to be.
     *
     * @param bucketErn the ERN of the bucket whose objects are re-announced
     * @return the bucket and how many objects were announced
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public TouchObjectResponse touchObject(String bucketErn) throws IOException, InterruptedException {
        return touchObject(bucketErn, "", false);
    }

    /**
     * Re-announces the objects of a bucket whose key starts with the given prefix.
     *
     * @param bucketErn the ERN of the bucket whose objects are re-announced
     * @param prefix    only objects whose key starts with this are announced; empty announces them all
     * @return the bucket and how many objects were announced
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public TouchObjectResponse touchObject(String bucketErn, String prefix) throws IOException, InterruptedException {
        return touchObject(bucketErn, prefix, false);
    }

    /**
     * Re-announces the objects of a bucket, optionally leaving the server to it.
     * <p>
     * Asked to run in the background, the server answers HTTP 202 as soon as it has counted what it
     * is about to do rather than when it has finished, and the response's {@code objects} is that
     * count rather than a total announced. Which is what a bucket of any size wants: the
     * announcement is per object, and holding a request open for all of them is a request that
     * times out.
     *
     * @param bucketErn the ERN of the bucket whose objects are re-announced
     * @param prefix    only objects whose key starts with this are announced; empty announces them all
     * @param async     whether the server answers before it has finished announcing
     * @return the bucket and how many objects were announced or taken on
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public TouchObjectResponse touchObject(String bucketErn, String prefix, boolean async)
            throws IOException, InterruptedException {
        return touchObject(bucketErn, prefix, null, async);
    }

    /**
     * Re-announces the objects of a bucket whose key matches a regular expression - the
     * counterpart of {@code euclid-cli esm touch-object --regex}.
     * <p>
     * An expression narrows further than a prefix can - one supplier's week, one file type - which
     * matters because every consumer of the announcement does its work again. The expression is
     * matched by MongoDB (PCRE) and finds keys that contain a match anywhere; check what it selects
     * first with {@link #getObjectCount(String, String, String, boolean)}.
     *
     * @param bucketErn the ERN of the bucket whose objects are re-announced
     * @param regex     the expression keys are matched against; must not be empty
     * @param async     whether the server answers before it has finished announcing
     * @return the bucket and how many objects were announced or taken on
     * @throws IllegalArgumentException if {@code regex} is null or empty: to the server an empty
     * text means the whole bucket, and a pattern that went missing must not turn into that
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 400 if the expression does not compile
     */
    public TouchObjectResponse touchObjectByRegex(String bucketErn, String regex, boolean async)
            throws IOException, InterruptedException {
        return touchObject(bucketErn, requireRegex(regex), MATCH_TYPE_REGEX, async);
    }

    /**
     * Re-announces the objects of a bucket whose key matches {@code prefix} the way
     * {@code matchType} says, optionally leaving the server to it.
     *
     * @param bucketErn the ERN of the bucket whose objects are re-announced
     * @param prefix    the text keys are matched against; empty announces them all, but only without
     *                  a match type
     * @param matchType how {@code prefix} is matched: null, empty or {@code "prefix"} for a key prefix,
     *                  {@code "regex"} for a regular expression over the key; the field is only sent
     *                  for a match type other than the plain prefix
     * @param async     whether the server answers before it has finished announcing
     * @return the bucket and how many objects were announced or taken on
     * @throws IllegalArgumentException if a match type other than the plain prefix is given with an
     * empty {@code prefix} - the server refuses that too, this says so sooner
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 400 for an unknown match type or a regex that does
     * not compile
     */
    public TouchObjectResponse touchObject(String bucketErn, String prefix, String matchType, boolean async)
            throws IOException, InterruptedException {
        String text = prefix == null ? "" : prefix;
        String match = bulkMatchType(text, matchType);
        String body = OBJECT_MAPPER.writeValueAsString(
                TouchObjectRequest.builder().ern(bucketErn).prefix(text).matchType(match).async(async).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "touch-object",
                requestHeaders("touch-object", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "touch-object", response.statusCode(), response.body());
        }

        return extractTouchObjectResponse(response.body());
    }

    /**
     * Copies an object, leaving the source in place. The copy gets its own bytes on disk and its
     * own ERN, so the two are independent from here on.
     * <p>
     * Both ends are permission-checked: reading out of one bucket and writing into another are
     * separate rights and this does both. An existing object at the target is refused with HTTP 409
     * rather than silently replaced - overwriting means deleting the target first and saying so.
     *
     * @param sourceBucketErn the ERN of the bucket the object is read from
     * @param sourceKey the key of the object to copy
     * @param targetBucketErn the ERN of the bucket the object is written to
     * @param targetKey the key the copy is written under
     * @return the newly stored object
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public EsmObject copyObject(String sourceBucketErn, String sourceKey, String targetBucketErn, String targetKey)
            throws IOException, InterruptedException {
        return transferObject("copy-object", sourceBucketErn, sourceKey, targetBucketErn, targetKey);
    }

    /**
     * Moves an object to another bucket or key, removing the source. The bytes on disk are not
     * copied - the same file simply answers to a different key from now on - so this is cheap
     * regardless of object size.
     * <p>
     * Refuses an existing object at the target with HTTP 409, exactly as {@link #copyObject} does.
     *
     * @param sourceBucketErn the ERN of the bucket the object is moved out of
     * @param sourceKey the key of the object to move
     * @param targetBucketErn the ERN of the bucket the object is moved into
     * @param targetKey the key the object is written under
     * @return the object at its new location
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public EsmObject moveObject(String sourceBucketErn, String sourceKey, String targetBucketErn, String targetKey)
            throws IOException, InterruptedException {
        return transferObject("move-object", sourceBucketErn, sourceKey, targetBucketErn, targetKey);
    }

    /**
     * Renames an object within its bucket - a {@link #moveObject} that cannot leave the bucket,
     * which is the whole difference between the two.
     *
     * @param bucketErn the ERN of the bucket holding the object
     * @param key the object's current key
     * @param newKey the key to rename it to
     * @return the object under its new key
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public EsmObject renameObject(String bucketErn, String key, String newKey)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                RenameObjectRequest.builder().bucketErn(bucketErn).key(key).newKey(newKey).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "rename-object",
                requestHeaders("rename-object", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "rename-object", response.statusCode(), response.body());
        }

        return toEsmObject(OBJECT_MAPPER.readTree(response.body()));
    }

    /**
     * Sends a copy-object or move-object action, which take the same request and differ only in
     * whether the source survives.
     *
     * @param action the action to send, {@code "copy-object"} or {@code "move-object"}
     * @param sourceBucketErn the ERN of the bucket the object is read from
     * @param sourceKey the key of the object to transfer
     * @param targetBucketErn the ERN of the bucket the object is written to
     * @param targetKey the key the object is written under
     * @return the stored object at its target location
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    private EsmObject transferObject(String action, String sourceBucketErn, String sourceKey, String targetBucketErn,
                                     String targetKey) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(CopyObjectRequest.builder()
                .sourceBucketErn(sourceBucketErn).sourceKey(sourceKey)
                .targetBucketErn(targetBucketErn).targetKey(targetKey).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", action,
                requestHeaders(action, body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", action, response.statusCode(), response.body());
        }

        return toEsmObject(OBJECT_MAPPER.readTree(response.body()));
    }

    /**
     * Returns the bucket's stored object count, without counting.
     *
     * <p>That figure is a running total, moved as objects are written and removed rather than
     * counted on demand, so this costs one document read whatever the bucket holds. It is always
     * the whole bucket, and only as current as the last time euclid's monitoring module recomputed
     * it. Use {@link #getObjectCount(String, boolean)} or
     * {@link #getObjectCount(String, String, String, boolean)} when the answer has to be exact, or
     * has to be about part of a bucket.
     *
     * <p>This took a {@code prefix} overload until euclid 1.0.73 and the server ignored it,
     * answering the whole bucket's figure regardless. The overload is gone rather than fixed,
     * because the stored total is a property of the bucket and there is no per-prefix one to read.
     *
     * @param bucketErn the Euclid Resource Name (ERN) of the bucket
     * @return a {@code GetObjectCountResponse} carrying the bucket ERN and the stored count
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public GetObjectCountResponse getObjectCount(String bucketErn) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(GetObjectCountRequest.builder().ern(bucketErn).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "get-object-count",
                requestHeaders("get-object-count", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "get-object-count", response.statusCode(), response.body());
        }

        JsonNode root = OBJECT_MAPPER.readTree(response.body());
        return GetObjectCountResponse.builder().ern(textOrNull(root, "ern")).count(root.path("count").asLong(0)).build();
    }

    /**
     * Returns a bucket's object count, either the stored total or counted now - the counterpart
     * of {@code euclid-cli esm get-object-count [--exact]}.
     *
     * <p>Without {@code exact} this is {@link #getObjectCount(String)}: the stored running total,
     * cheap and only as current as the last recount. With it the objects are counted - exact at
     * the moment of asking, directory markers left out, and costing what counting a large bucket
     * costs. To count under a prefix or an expression, or with the directory markers, use
     * {@link #getObjectCount(String, String, String, boolean)}.
     *
     * @param bucketErn the Euclid Resource Name (ERN) of the bucket
     * @param exact     whether to count for real rather than read the stored total
     * @return the bucket ERN and its object count
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public GetObjectCountResponse getObjectCount(String bucketErn, boolean exact)
            throws IOException, InterruptedException {
        if (!exact) {
            return getObjectCount(bucketErn);
        }
        return getObjectCount(bucketErn, "", null, false);
    }

    /**
     * Counts a bucket's objects, narrowed to those whose key matches {@code prefix} the way
     * {@code matchType} says - the counterpart of
     * {@code euclid-cli esm get-object-count --prefix|--regex [--include-directories]}, which
     * replaced the former {@code count-objects} command.
     *
     * <p>This always counts: it runs a query, so the figure is exact at the moment of asking and
     * costs what counting a bucket's objects costs - on a bucket of a million, not nothing.
     * {@link #getObjectCount(String)} reads the bucket's stored running total instead. Ask this one
     * when the answer has to be right or has to be about part of a bucket, and that one when it has
     * to be cheap or is being polled.
     *
     * <p>The expression of a {@code "regex"} count is matched by MongoDB (PCRE) and finds keys that
     * contain a match anywhere - {@code "\.xml$"} for keys ending in .xml, {@code "^USER123/.*wk29"}
     * for wk29 files in USER123/. One that starts with {@code ^} and a literal can be narrowed with
     * the key index; any other has every key of the bucket looked at, so it is slow on a large one.
     * It counts exactly the objects {@link #deleteObjectsByRegex}, {@link #purgeBucketByRegex} and
     * {@link #touchObjectByRegex} would act on.
     *
     * <p>An ESM from before {@code matchType} ignores it and counts the expression as a literal
     * prefix - a wrong number, usually 0, with nothing to say so. A server that knows the field
     * echoes it back, so a {@code "regex"} count whose answer does not echo it is refused with an
     * {@link EuclidServiceException} rather than believed.
     *
     * @param bucketErn          the Euclid Resource Name (ERN) of the bucket whose objects are counted
     * @param prefix             the text keys are matched against; null or empty counts the whole bucket
     * @param matchType          how {@code prefix} is matched: {@code "prefix"}, {@code "endsWith"},
     *                           {@code "contains"} or {@code "regex"}, the same as list-objects;
     *                           null for {@code "prefix"}, in which case the field is not sent
     * @param includeDirectories whether to count the zero-byte markers that stand for directories.
     *                           False matches what a listing shows and what the bucket's own stored
     *                           figure counts, since a directory is not something a client stored
     * @return the count, the filter it was taken under, and where it came from
     * @throws EuclidServiceException if the server refused the request (HTTP 400 for an unknown match
     *                                type or a regex that does not compile), or did not honour a
     *                                {@code "regex"} match type
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public GetObjectCountResponse getObjectCount(String bucketErn, String prefix, String matchType,
                                                 boolean includeDirectories) throws IOException, InterruptedException {
        CountObjectsResponse counted = countObjectsRequest(bucketErn, prefix == null ? "" : prefix, matchType,
                includeDirectories);
        return GetObjectCountResponse.builder()
                .ern(counted.ern() != null ? counted.ern() : bucketErn)
                .count(counted.count())
                .prefix(counted.prefix())
                .includeDirectories(counted.includeDirectories())
                .matchType(counted.matchType())
                .source(counted.source())
                .build();
    }

    /**
     * Returns an object's size in bytes, without downloading it.
     *
     * @param bucketErn the object's bucket; its ERN, or its name
     * @param key       the object's key within the bucket
     * @return the object and its size
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 404 if there is no such object; with status 409 if
     * its upload has not finished, so it has no final size yet
     */
    public GetObjectSizeResponse getObjectSize(String bucketErn, String key) throws IOException, InterruptedException {
        return toGetObjectSizeResponse(postJson("get-object-size", Map.of("bucketErn", bucketErn, "key", key)));
    }

    /**
     * Returns an object's size in bytes, without downloading it, naming the object by its ERN.
     *
     * @param objectErn the object's ERN
     * @return the object and its size
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 404 if there is no such object; with status 409 if
     * its upload has not finished, so it has no final size yet
     */
    public GetObjectSizeResponse getObjectSize(String objectErn) throws IOException, InterruptedException {
        return toGetObjectSizeResponse(postJson("get-object-size", Map.of("ern", objectErn)));
    }

    /**
     * Counts the objects in a bucket, exactly.
     *
     * @param bucketErn the Euclid Resource Name (ERN) of the bucket whose objects are counted
     * @return the count, for the whole bucket, without the markers that stand for directories
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @deprecated the {@code count-objects} command became {@code get-object-count --exact}; use
     * {@link #getObjectCount(String, boolean)} with {@code exact} true
     */
    @Deprecated
    public CountObjectsResponse countObjects(String bucketErn) throws IOException, InterruptedException {
        return countObjectsRequest(bucketErn, "", null, false);
    }

    /**
     * Counts the objects in a bucket whose key starts with the given prefix.
     *
     * <p>This runs a query, so the figure is exact at the moment of asking and costs what counting
     * a bucket's objects costs - on a bucket of a million, not nothing. {@link
     * #getObjectCount(String)} reads the bucket's stored running total instead: one document read
     * whatever the bucket holds, always the whole bucket, and only as current as the last recount.
     * Ask this one when the answer has to be right or has to be about part of a bucket, and that
     * one when it has to be cheap or is being polled.
     *
     * @param bucketErn          the Euclid Resource Name (ERN) of the bucket whose objects are counted
     * @param prefix             only objects whose key starts with this are counted; empty counts
     *                           the whole bucket. Matched literally, not as a glob
     * @param includeDirectories whether to count the zero-byte markers that stand for directories.
     *                           False matches what a listing shows and what the bucket's own stored
     *                           figure counts, since a directory is not something a client stored
     * @return the count, the prefix it was taken under, and whether directories were included
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @deprecated the {@code count-objects} command became {@code get-object-count --prefix}; use
     * {@link #getObjectCount(String, String, String, boolean)}
     */
    @Deprecated
    public CountObjectsResponse countObjects(String bucketErn, String prefix, boolean includeDirectories)
            throws IOException, InterruptedException {
        return countObjectsRequest(bucketErn, prefix, null, includeDirectories);
    }

    /**
     * Counts the objects in a bucket whose key matches the given text in the given way.
     *
     * <p>The whole bucket is answered from its running totals; a prefix or an expression cannot
     * be, so the matching objects are counted. An expression that starts with {@code ^} and a
     * literal can be narrowed with the key index; any other looks at every key in the bucket and
     * is slow on a large one. {@link CountObjectsResponse#source()} says which it was.
     *
     * <p>An ESM from before {@code matchType} ignores it and counts the expression as a literal
     * prefix - a wrong number, usually 0, with nothing to say so. A server that knows the field
     * echoes it back, so a {@code "regex"} count whose answer does not echo it is refused with an
     * {@link EuclidServiceException} rather than believed.
     *
     * @param bucketErn          the Euclid Resource Name (ERN) of the bucket whose objects are counted
     * @param prefix             the text keys are matched against; empty counts the whole bucket
     * @param matchType          how {@code prefix} is matched: {@code "prefix"}, {@code "endsWith"},
     *                           {@code "contains"} or {@code "regex"}, the same as list-objects;
     *                           null for {@code "prefix"}, in which case the field is not sent
     * @param includeDirectories whether to count the zero-byte markers that stand for directories
     * @return the count, what it was taken under, and where it came from
     * @throws EuclidServiceException if the server refused the request, or did not honour a
     *                                {@code "regex"} match type
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @deprecated the {@code count-objects} command became {@code get-object-count --prefix|--regex};
     * use {@link #getObjectCount(String, String, String, boolean)}
     */
    @Deprecated
    public CountObjectsResponse countObjects(String bucketErn, String prefix, String matchType,
                                             boolean includeDirectories) throws IOException, InterruptedException {
        return countObjectsRequest(bucketErn, prefix, matchType, includeDirectories);
    }

    /**
     * Sends one count-objects request - the server action behind an exact
     * {@code get-object-count} - and refuses a {@code "regex"} answer that does not echo it.
     *
     * @param bucketErn          the ERN of the bucket whose objects are counted
     * @param prefix             the text keys are matched against; empty counts the whole bucket
     * @param matchType          how {@code prefix} is matched; null to leave the field out
     * @param includeDirectories whether to count the markers that stand for directories
     * @return the server's answer
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    private CountObjectsResponse countObjectsRequest(String bucketErn, String prefix, String matchType,
                                                     boolean includeDirectories) throws IOException, InterruptedException {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("ern", bucketErn);
        request.put("prefix", prefix);
        request.put("includeDirectories", includeDirectories);
        if (matchType != null) {
            request.put("matchType", matchType);
        }
        String body = OBJECT_MAPPER.writeValueAsString(request);
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "count-objects",
                requestHeaders("count-objects", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "count-objects", response.statusCode(), response.body());
        }

        CountObjectsResponse result = OBJECT_MAPPER.readValue(response.body(), CountObjectsResponse.class);
        if ("regex".equals(matchType) && !"regex".equals(result.matchType())) {
            throw new EuclidServiceException("esm", "count-objects", response.statusCode(),
                    "this ESM does not support a regex match type for count-objects (it would count the "
                            + "expression as a literal prefix); it needs updating");
        }
        return result;
    }

    /**
     * Adds a tag to a bucket. A key that is already tagged keeps the value it has - use
     * {@link #setBucketTag} to overwrite.
     *
     * @param bucketErn the Euclid Resource Name (ERN) of the bucket to tag
     * @param key the tag key
     * @param value the tag value
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public void addBucketTag(String bucketErn, String key, String value) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                AddBucketTagRequest.builder().ern(bucketErn).key(key).value(value).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "add-bucket-tag",
                requestHeaders("add-bucket-tag", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "add-bucket-tag", response.statusCode(), response.body());
        }
    }

    /**
     * Sets a tag on a bucket, overwriting any value the key already had.
     *
     * @param bucketErn the Euclid Resource Name (ERN) of the bucket to tag
     * @param key the tag key
     * @param value the tag value
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public void setBucketTag(String bucketErn, String key, String value) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                SetBucketTagRequest.builder().ern(bucketErn).key(key).value(value).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "set-bucket-tag",
                requestHeaders("set-bucket-tag", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "set-bucket-tag", response.statusCode(), response.body());
        }
    }

    /**
     * Deletes a tag from a bucket.
     *
     * @param bucketErn the Euclid Resource Name (ERN) of the bucket the tag belongs to
     * @param key the tag key to delete
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public void deleteBucketTag(String bucketErn, String key) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                DeleteBucketTagRequest.builder().ern(bucketErn).key(key).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "delete-bucket-tag",
                requestHeaders("delete-bucket-tag", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "delete-bucket-tag", response.statusCode(), response.body());
        }
    }

    /**
     * Adds a user-defined attribute to an object. An attribute of that name already on the object
     * keeps the value it has - use {@link #setObjectAttribute} to overwrite.
     *
     * @param ern the Euclid Resource Name (ERN) of the object carrying the attribute
     * @param name the attribute name
     * @param value the typed attribute value
     * @return an {@code ObjectAttributeResponse} carrying the attribute as the server stored it
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ObjectAttributeResponse addObjectAttribute(String ern, String name, Variant value)
            throws IOException, InterruptedException {
        return objectAttribute("add-object-attribute", ern, name, value);
    }

    /**
     * Sets a user-defined attribute on an object, overwriting any value an attribute of that name
     * already had.
     *
     * @param ern the Euclid Resource Name (ERN) of the object carrying the attribute
     * @param name the attribute name
     * @param value the typed attribute value
     * @return an {@code ObjectAttributeResponse} carrying the attribute as the server stored it
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ObjectAttributeResponse setObjectAttribute(String ern, String name, Variant value)
            throws IOException, InterruptedException {
        return objectAttribute("set-object-attribute", ern, name, value);
    }

    /**
     * Lists every user-defined attribute of an object.
     *
     * @param ern the Euclid Resource Name (ERN) of the object whose attributes are listed
     * @return a {@code ListObjectAttributesResponse} carrying the attributes keyed by name
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ListObjectAttributesResponse listObjectAttributes(String ern) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(ListObjectAttributesRequest.builder().ern(ern).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "list-object-attributes",
                requestHeaders("list-object-attributes", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "list-object-attributes", response.statusCode(), response.body());
        }

        JsonNode root = OBJECT_MAPPER.readTree(response.body());
        return ListObjectAttributesResponse.builder().ern(textOrNull(root, "ern"))
                .attributes(toVariantMap(root.get("attributes"))).total(root.path("total").asLong(0)).build();
    }

    /**
     * Deletes a user-defined attribute from an object.
     *
     * @param ern the Euclid Resource Name (ERN) of the object carrying the attribute
     * @param name the name of the attribute to delete
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public void deleteObjectAttribute(String ern, String name) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                DeleteObjectAttributeRequest.builder().ern(ern).name(name).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "delete-object-attribute",
                requestHeaders("delete-object-attribute", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "delete-object-attribute", response.statusCode(), response.body());
        }
    }

    /**
     * Turns the body of a message delivered by a bucket subscription into a {@link BucketEvent}.
     * <p>
     * A subscription puts its notification into a queue or topic as an ordinary message, so the
     * body arrives as JSON text through {@code EuclidEqs.receiveMessages} or an ENS topic read:
     * <pre>{@code
     * for (Message message : eqs.receiveMessages(queueErn).messages()) {
     *     BucketEvent event = EuclidEsm.parseBucketEvent(message.body());
     *     ...
     *     eqs.deleteMessage(message.receiptHandle());
     * }
     * }</pre>
     * Nothing about the message itself is special - it is received, acknowledged and deleted like
     * any other.
     *
     * @param messageBody the message body a bucket subscription delivered
     * @return the notification it carries
     * @throws IOException if the body is not a bucket notification this client can read
     */
    public static BucketEvent parseBucketEvent(String messageBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(messageBody);
        return new BucketEvent(
                textOrNull(root, "eventType"),
                textOrNull(root, "bucketErn"),
                textOrNull(root, "key"),
                textOrNull(root, "ern"),
                root.path("size").asLong(0),
                textOrNull(root, "contentType"),
                textOrNull(root, "md5Sum"));
    }

    /**
     * Subscribes a queue or a topic to a bucket's object events, so an object created in that
     * bucket is announced to the target from then on.
     * <p>
     * What lands in the target is a {@link BucketEvent}, carried as the body of an ordinary
     * message - see {@link #parseBucketEvent}. For richer, server-side-filterable events, subscribe
     * to {@code esm.object.created} and friends through
     * {@link de.jensvogt.euclid.module.ees.EuclidEes} instead.
     *
     * @param bucketErn the Euclid Resource Name (ERN) of the bucket whose events are subscribed to
     * @param type the target resource type, {@code "queue"} or {@code "topic"}
     * @param targetErn the ERN of the queue or topic the events are delivered to
     * @return a {@code SubscribeResponse} carrying the new subscription's own ERN
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public SubscribeResponse subscribe(String bucketErn, String type, String targetErn)
            throws IOException, InterruptedException {
        return subscribe(bucketErn, type, targetErn, List.of(), "", false);
    }

    /**
     * Subscribes a queue or a topic to the object events of a bucket that match the given filters,
     * which the server applies as it publishes - so a subscription only ever delivers what it
     * asked for, rather than the target receiving everything and discarding most of it.
     * <p>
     * Subscribing is not idempotent: a second call registers a second subscription, and the target
     * then receives every matching event twice. A caller that may run this more than once checks
     * {@link #listSubscriptions} first, or {@link #unsubscribe}s the previous one.
     *
     * @param bucketErn the Euclid Resource Name (ERN) of the bucket whose events are subscribed to
     * @param type the target resource type, {@code "SQS"} for a queue or {@code "SNS"} for a topic
     * @param targetErn the ERN of the queue or topic the events are delivered to
     * @param eventTypes the object events to deliver - {@code "esm.object.created"},
     *                   {@code "esm.object.updated"} and {@code "esm.object.deleted"} - or empty
     *                   for all of them
     * @param prefix only deliver objects whose key starts with this, or empty for the whole bucket
     * @param directories whether directory markers - the zero-byte objects whose key ends in
     *                    {@code "/"} - are delivered too
     * @return a {@code SubscribeResponse} carrying the new subscription's own ERN
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public SubscribeResponse subscribe(String bucketErn, String type, String targetErn, List<String> eventTypes,
                                        String prefix, boolean directories)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                SubscribeRequest.builder().sourceErn(bucketErn).type(type).targetErn(targetErn)
                        .eventTypes(eventTypes).prefix(prefix).directories(directories).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "subscribe",
                requestHeaders("subscribe", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "subscribe", response.statusCode(), response.body());
        }

        JsonNode root = OBJECT_MAPPER.readTree(response.body());
        return SubscribeResponse.builder().ern(textOrNull(root, "ern")).sourceErn(textOrNull(root, "sourceErn"))
                .type(textOrNull(root, "type")).targetErn(textOrNull(root, "targetErn")).build();
    }

    /**
     * Removes a subscription, identified by the ERN {@link #subscribe} returned - not the ERN of
     * the bucket or of the target it connects.
     *
     * @param ern the Euclid Resource Name (ERN) of the subscription to remove
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public void unsubscribe(String ern) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(UnsubscribeRequest.builder().ern(ern).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "unsubscribe",
                requestHeaders("unsubscribe", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "unsubscribe", response.statusCode(), response.body());
        }
    }

    /**
     * Lists every subscription currently registered on a bucket.
     *
     * @param bucketErn the Euclid Resource Name (ERN) of the bucket whose subscriptions are listed
     * @return a {@code ListSubscriptionsResponse} carrying the subscriptions and their total
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public ListSubscriptionsResponse listSubscriptions(String bucketErn) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(ListSubscriptionsRequest.builder().bucketErn(bucketErn).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", "list-subscriptions",
                requestHeaders("list-subscriptions", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "list-subscriptions", response.statusCode(), response.body());
        }

        JsonNode root = OBJECT_MAPPER.readTree(response.body());
        return ListSubscriptionsResponse.builder().subscriptions(toSubscriptionList(root.get("subscriptions")))
                .total(root.path("total").asLong(0)).build();
    }

    /**
     * Uploads an object's bytes in a single request, skipping the create-upload/upload-part/
     * complete-upload sequence entirely. The counterpart of {@link #getObject} on the write side,
     * and what {@link #uploadFile} would be for a file small enough not to need splitting.
     * <p>
     * Like upload-part, the bytes go over the wire as a raw {@code application/octet-stream} body
     * with the bucket and key riding as headers, rather than base64 in a JSON field.
     *
     * @param bucketErn the Euclid Resource Name (ERN) of the target bucket
     * @param key the key (path) within the bucket to store the object under
     * @param data the object's bytes
     * @return the stored object, described the same way {@link #uploadFile} describes it
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public CompleteUploadResponse putObject(String bucketErn, String key, byte[] data) throws IOException, InterruptedException {
        return putObject(bucketErn, key, data, null, null);
    }

    /**
     * Uploads an object in a single request, with attributes.
     *
     * <p>Two maps, and they are not the same one. {@code attributes} are the caller's own, listed
     * back by {@code list-object-attributes} and meaningless to euclid. {@code systemAttributes}
     * are euclid's envelope: they travel with the object across every hop, are never mixed into
     * the caller's, and are not returned by the attribute listings.
     *
     * <p>The one euclid acts on is {@code priority}. An object written with
     * {@code Map.of("priority", new Variant("LOW"))} produces a bucket notification carrying it,
     * and the message that lands in the subscribed queue is LOW rather than the queue's default.
     * That is how a producer's decision survives a hop through a bucket, which has no notion of
     * priority of its own - a service that received a message at some priority passes
     * {@code message.priority()} straight through here.
     *
     * @param bucketErn the Euclid Resource Name (ERN) of the target bucket
     * @param key the key (path) within the bucket to store the object under
     * @param data the object's bytes
     * @param attributes the caller's own attributes, or {@code null} for none
     * @param systemAttributes euclid's envelope, or {@code null} for none
     * @return the stored object, described the same way {@link #uploadFile} describes it - the
     * server answers put-object with the same payload it answers complete-upload with, so a caller
     * that needs the object's ERN does not have to choose the multipart path to get one
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public CompleteUploadResponse putObject(String bucketErn, String key, byte[] data, Map<String, Variant> attributes,
                                            Map<String, Variant> systemAttributes) throws IOException, InterruptedException {
        Map<String, String> headers = binaryRequestHeaders();
        headers.put("x-euclid-bucket-ern", bucketErn);
        headers.put("x-euclid-key", key);
        if (attributes != null && !attributes.isEmpty()) {
            headers.put("x-euclid-attributes", OBJECT_MAPPER.writeValueAsString(attributes));
        }
        if (systemAttributes != null && !systemAttributes.isEmpty()) {
            headers.put("x-euclid-system-attributes", OBJECT_MAPPER.writeValueAsString(systemAttributes));
        }
        HttpResponse<String> response = httpClient.postBinary(baseUrl + "/", data, "esm", "put-object", headers);

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "put-object", response.statusCode(), response.body());
        }

        return extractCompleteUploadResponse(response.body());
    }

    /**
     * Downloads an object's bytes in a single request, skipping the create-download/download-part/
     * complete-download sequence entirely.
     * <p>
     * The size limit is enforced by the server, not here: a download's size isn't known until asked
     * (unlike an upload, where the caller has already stat'd the local file), so the caller declares
     * how large a response it is willing to take and an object at or above that size comes back as
     * HTTP 413 rather than being streamed. {@link #downloadFile} uses exactly that to decide whether
     * an object needs the multipart path.
     *
     * @param bucketErn the Euclid Resource Name (ERN) of the bucket holding the object
     * @param key the key of the object to download
     * @param maxInlineSize the largest object, in bytes, to accept in one response
     * @return the object's bytes
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public byte[] getObject(String bucketErn, String key, long maxInlineSize) throws IOException, InterruptedException {
        return getObject(bucketErn, key, maxInlineSize, null);
    }

    /**
     * Downloads one version of an object in a single request - in a bucket with versioning, an
     * earlier version kept when the object was replaced. Bounded by {@code maxInlineSize} exactly
     * as {@link #getObject(String, String, long)} is.
     *
     * @param bucketErn the Euclid Resource Name (ERN) of the bucket holding the object
     * @param key the key of the object to download
     * @param maxInlineSize the largest object, in bytes, to accept in one response
     * @param versionId the version to fetch, from {@link #listObjectVersions}, or {@code null} for
     *                  the current object
     * @return the version's bytes
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     * @throws EuclidServiceException with status 404 if the object has no such version; with status
     * 413 if it is at or above {@code maxInlineSize}
     */
    public byte[] getObject(String bucketErn, String key, long maxInlineSize, String versionId)
            throws IOException, InterruptedException {
        HttpResponse<byte[]> response = getObjectResponse(bucketErn, key, maxInlineSize, versionId);

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "get-object", response.statusCode(),
                    new String(response.body(), StandardCharsets.UTF_8));
        }

        return response.body();
    }

    /**
     * Uploads a local file to a specified bucket using its Euclid Resource Name (ERN) and key.
     * This method handles splitting the file into parts and performing the multipart upload process.
     *
     * @param bucketErn the Euclid Resource Name (ERN) of the target bucket
     * @param key the key (path) within the bucket where the file will be stored
     * @param file the path to the local file to be uploaded
     * @return a {@code CompleteUploadResponse} containing details about the completed upload,
     *         such as the upload ID and the location of the uploaded object
     * @throws IOException if an I/O error occurs during the file upload process
     * @throws InterruptedException if the operation is interrupted during execution
     */
    public CompleteUploadResponse uploadFile(String bucketErn, String key, Path file)
            throws IOException, InterruptedException {
        return uploadFile(bucketErn, key, file, DEFAULT_UPLOAD_PART_SIZE, DEFAULT_CONCURRENCY);
    }

    /**
     * Uploads a local file and gives the object the attributes it is to carry, in one operation.
     * <p>
     * Attributes belong <em>on</em> the upload rather than added afterwards. Completing an upload
     * is finished off in the background on the server, and the object row it writes at the end
     * carries the attributes this call supplied - so an attribute added between this method
     * returning and that pass finishing is overwritten and silently lost. Passing them here is
     * what makes them arrive with the object instead of racing it.
     *
     * @param bucketErn  the Euclid Resource Name (ERN) of the target bucket
     * @param key        the key (path) within the bucket to store the object under
     * @param file       the path to the local file to be uploaded
     * @param attributes the user-defined attributes the stored object is to carry, keyed by name
     * @return a {@code CompleteUploadResponse} describing the completed upload
     * @throws IOException          if an I/O error occurs during the upload process
     * @throws InterruptedException if the operation is interrupted during execution
     */
    public CompleteUploadResponse uploadFile(String bucketErn, String key, Path file, Map<String, Variant> attributes)
            throws IOException, InterruptedException {
        return uploadFile(bucketErn, key, file, DEFAULT_UPLOAD_PART_SIZE, DEFAULT_CONCURRENCY, attributes);
    }

    /**
     * Uploads a file to a specified bucket in a multipart upload process. This method splits the file
     * into parts of a specified size and uploads them concurrently.
     *
     * @param bucketErn   The unique identifier of the bucket where the file will be uploaded.
     * @param key         The key (path/identifier) for the file within the bucket.
     * @param file        The path to the file to be uploaded.
     * @param partSize    The size (in bytes) of each part to be uploaded.
     * @param concurrency The maximum number of parts that can be uploaded concurrently. 
     *                    This value will be bounded to a minimum of 1.
     * @return A {@code CompleteUploadResponse} object containing information about the completed upload.
     * @throws IOException           If an I/O error occurs during the upload process.
     * @throws InterruptedException  If the thread executing this method is interrupted while waiting.
     */
    public CompleteUploadResponse uploadFile(String bucketErn, String key, Path file, int partSize, int concurrency)
            throws IOException, InterruptedException {
        return uploadFile(bucketErn, key, file, partSize, concurrency, Map.of());
    }

    /**
     * Uploads a file in parts, giving the stored object {@code attributes} as part of completing
     * it - see {@link #uploadFile(String, String, Path, Map)} for why they belong here rather than
     * in a call of their own.
     *
     * @param bucketErn   The unique identifier of the bucket where the file will be uploaded.
     * @param key         The key (path/identifier) for the file within the bucket.
     * @param file        The path to the file to be uploaded.
     * @param partSize    The size (in bytes) of each part to be uploaded.
     * @param concurrency The maximum number of parts uploaded concurrently, bounded to at least 1.
     * @param attributes  The user-defined attributes the stored object is to carry, keyed by name.
     * @return A {@code CompleteUploadResponse} object containing information about the completed upload.
     * @throws IOException           If an I/O error occurs during the upload process.
     * @throws InterruptedException  If the thread executing this method is interrupted while waiting.
     */
    public CompleteUploadResponse uploadFile(String bucketErn, String key, Path file, int partSize, int concurrency,
                                             Map<String, Variant> attributes)
            throws IOException, InterruptedException {
        return uploadFile(bucketErn, key, file, partSize, concurrency, attributes, null);
    }

    /**
     * Uploads a file as a multipart upload, with attributes and euclid's own envelope.
     *
     * <p>See {@link #putObject(String, String, byte[], Map, Map)} for what separates the two maps,
     * and why {@code priority} in {@code systemAttributes} is what carries a producer's decision
     * across a hop through a bucket.
     *
     * @param bucketErn the Euclid Resource Name (ERN) of the target bucket
     * @param key the key (path) within the bucket to store the object under
     * @param file the file to upload
     * @param partSize the size of each part, in bytes
     * @param concurrency how many parts to upload at once
     * @param attributes the caller's own attributes, or {@code null} for none
     * @param systemAttributes euclid's envelope, or {@code null} for none
     * @return the completed upload
     * @throws IOException if an I/O error occurs during the HTTP request
     * @throws InterruptedException if the operation is interrupted while waiting for a response
     */
    public CompleteUploadResponse uploadFile(String bucketErn, String key, Path file, int partSize, int concurrency,
                                             Map<String, Variant> attributes,
                                             Map<String, Variant> systemAttributes)
            throws IOException, InterruptedException {
        int boundedConcurrency = Math.max(1, concurrency);

        // One part is not a multipart upload.
        //
        // Below the part size the file goes up whole, in a single put-object, because the three
        // calls and the thread pool below buy nothing when there is only ever going to be one
        // part. The threshold is the part size rather than a figure of its own: a part size is
        // already the caller saying how much they are willing to send in one request.
        //
        // Measured on a development installation before this existed: 43,616 create-upload against
        // 41,104 upload-part over twenty minutes - 0.94 parts per upload, so essentially every one
        // was single-part - and 793,614 objects written in an hour, every one of them under a
        // kilobyte. Each cost three round trips instead of one, and server-side an upload
        // directory, a part file, an assembly pass and a separate MD5. It was also a third of what
        // overflowed the audit writer's queue.
        //
        // Files.size() rather than reading first: a file too large for this branch must not be
        // pulled into memory to find that out.
        if (Files.size(file) < partSize) {
            return putObject(bucketErn, key, Files.readAllBytes(file), attributes, systemAttributes);
        }

        String uploadId = createUpload(bucketErn, key, boundedConcurrency).uploadId();

        ExecutorService executor = Executors.newFixedThreadPool(boundedConcurrency);
        Semaphore slots = new Semaphore(boundedConcurrency);
        List<Future<Boolean>> inFlight = new ArrayList<>();
        try {
            try (InputStream in = Files.newInputStream(file)) {
                byte[] buffer = new byte[partSize];
                long partNumber = 1;
                boolean any = false;
                int read;
                while ((read = readFully(in, buffer)) > 0) {
                    any = true;
                    byte[] data = Arrays.copyOf(buffer, read);
                    long thisPart = partNumber++;
                    slots.acquire();
                    inFlight.add(executor.submit(() -> {
                        try {
                            return uploadPart(uploadId, thisPart, data);
                        } finally {
                            slots.release();
                        }
                    }));
                }
                if (!any) {
                    inFlight.add(executor.submit(() -> uploadPart(uploadId, 1L, new byte[0])));
                }
            }

            boolean ok = true;
            for (Future<Boolean> future : inFlight) {
                if (!future.get()) {
                    ok = false;
                }
            }
            if (!ok) {
                throw new IOException("upload-file failed: one or more parts could not be uploaded");
            }
        } catch (ExecutionException e) {
            throw new IOException("upload-file failed", e.getCause());
        } finally {
            executor.shutdown();
        }

        return completeUpload(uploadId, attributes, systemAttributes);
    }

    /**
     * Downloads an object from a bucket to a local file, using default part size and concurrency.
     *
     * @param bucketErn the Euclid Resource Name (ERN) of the bucket holding the object
     * @param key the key of the object to download
     * @param file the local path to write the object to; parent directories are created as needed
     * @return the number of bytes written to {@code file}
     * @throws IOException if an I/O error occurs during the download
     * @throws InterruptedException if the operation is interrupted during execution
     */
    public long downloadFile(String bucketErn, String key, Path file) throws IOException, InterruptedException {
        return downloadFile(bucketErn, key, file, DEFAULT_UPLOAD_PART_SIZE, DEFAULT_CONCURRENCY);
    }

    /**
     * Uploads every file in a local directory to a bucket, one object per file.
     * <p>
     * Each object's key is {@code prefix} followed by the file's path relative to {@code directory},
     * with forward slashes whatever the platform. Without {@code recursive} only the files directly
     * inside the directory are uploaded. Each file goes up the way {@link #uploadFile} sends it, in
     * one request or in parts depending on its size.
     *
     * @param bucketErn the target bucket's ERN
     * @param directory the local directory to upload
     * @param prefix    prepended to each object's key; {@code null} or empty for none
     * @param recursive whether files in subdirectories are uploaded too
     * @return the completed uploads, in the order the files were uploaded
     * @throws IOException if the directory cannot be read or an upload fails; files uploaded before
     * the failure stay uploaded
     * @throws InterruptedException if the operation is interrupted
     */
    public List<CompleteUploadResponse> uploadDirectory(String bucketErn, Path directory, String prefix, boolean recursive)
            throws IOException, InterruptedException {
        return uploadDirectory(bucketErn, directory, prefix, recursive, DEFAULT_UPLOAD_PART_SIZE, DEFAULT_CONCURRENCY);
    }

    /**
     * Uploads every file in a local directory to a bucket, choosing the part size and how many parts
     * of each file go up at once.
     *
     * @param bucketErn   the target bucket's ERN
     * @param directory   the local directory to upload
     * @param prefix      prepended to each object's key; {@code null} or empty for none
     * @param recursive   whether files in subdirectories are uploaded too
     * @param partSize    the size of each part, in bytes
     * @param concurrency how many parts of one file to upload at once
     * @return the completed uploads, in the order the files were uploaded
     * @throws IOException if the directory cannot be read or an upload fails; files uploaded before
     * the failure stay uploaded
     * @throws InterruptedException if the operation is interrupted
     */
    public List<CompleteUploadResponse> uploadDirectory(String bucketErn, Path directory, String prefix, boolean recursive,
                                                        int partSize, int concurrency) throws IOException, InterruptedException {
        if (!Files.isDirectory(directory)) {
            throw new IOException("not a directory: " + directory);
        }
        String keyPrefix = prefix == null ? "" : prefix;
        List<Path> files;
        try (Stream<Path> walk = recursive ? Files.walk(directory) : Files.list(directory)) {
            files = walk.filter(Files::isRegularFile).sorted().toList();
        }
        List<CompleteUploadResponse> uploads = new ArrayList<>();
        for (Path file : files) {
            String relative = directory.relativize(file).toString().replace(file.getFileSystem().getSeparator(), "/");
            uploads.add(uploadFile(bucketErn, keyPrefix + relative, file, partSize, concurrency));
        }
        return uploads;
    }

    /**
     * Downloads objects from a bucket to a local directory, one file per object.
     * <p>
     * Without {@code recursive} only the prefix's direct descendants are downloaded - keys matching
     * {@code prefix} with no further {@code /} after it - the way an S3-style listing shows one
     * directory. With it, every key matching the prefix is, however deeply nested. Each file's path
     * is {@code directory} followed by the object's key with {@code prefix} stripped off the front.
     * <p>
     * A key is server-held data rather than a trusted path, so one that would land outside
     * {@code directory} - through a {@code ..} component - is refused. A key starting with {@code /}
     * is taken as relative.
     *
     * @param bucketErn the source bucket's ERN
     * @param directory the local directory to download into, created if missing
     * @param prefix    only keys starting with this are downloaded; {@code null} or empty for all
     * @param recursive whether nested keys are downloaded too
     * @return the files written, in key order
     * @throws IOException if a key would escape the directory or a download fails; files downloaded
     * before the failure stay where they are
     * @throws InterruptedException if the operation is interrupted
     */
    public List<Path> downloadBucket(String bucketErn, Path directory, String prefix, boolean recursive)
            throws IOException, InterruptedException {
        return downloadBucket(bucketErn, directory, prefix, recursive, DEFAULT_UPLOAD_PART_SIZE, DEFAULT_CONCURRENCY);
    }

    /**
     * Downloads objects from a bucket to a local directory, choosing the part size and how many parts
     * of each object are fetched at once.
     *
     * @param bucketErn   the source bucket's ERN
     * @param directory   the local directory to download into, created if missing
     * @param prefix      only keys starting with this are downloaded; {@code null} or empty for all
     * @param recursive   whether nested keys are downloaded too
     * @param partSize    the size of each part to request, in bytes
     * @param concurrency how many parts of one object to download at once
     * @return the files written, in key order
     * @throws IOException if a key would escape the directory or a download fails; files downloaded
     * before the failure stay where they are
     * @throws InterruptedException if the operation is interrupted
     */
    public List<Path> downloadBucket(String bucketErn, Path directory, String prefix, boolean recursive,
                                     int partSize, int concurrency) throws IOException, InterruptedException {
        String keyPrefix = prefix == null ? "" : prefix;
        return downloadObjects(bucketErn, directory, listAllObjects(bucketErn, keyPrefix, null), keyPrefix, recursive,
                partSize, concurrency);
    }

    /**
     * Downloads every object whose key matches a regular expression to a local directory - the
     * counterpart of {@code euclid-cli esm download-bucket --regex}.
     * <p>
     * Every match is downloaded, however deeply nested, and each file's path is {@code directory}
     * followed by the whole key: there is no prefix to strip, and two matches in different
     * directories must not land on the same file. The expression is matched by MongoDB (PCRE) and
     * finds keys that contain a match anywhere - {@code "\.xml$"} for every .xml file,
     * {@code "^USER123/.*_wk29_"} for the wk29 files under USER123/.
     *
     * @param bucketErn the source bucket's ERN
     * @param directory the local directory to download into, created if missing
     * @param regex     the expression keys are matched against; must not be empty
     * @return the files written, in key order
     * @throws IllegalArgumentException if {@code regex} is null or empty
     * @throws IOException if a key would escape the directory or a download fails; files downloaded
     * before the failure stay where they are
     * @throws InterruptedException if the operation is interrupted
     */
    public List<Path> downloadBucketByRegex(String bucketErn, Path directory, String regex)
            throws IOException, InterruptedException {
        return downloadBucketByRegex(bucketErn, directory, regex, DEFAULT_UPLOAD_PART_SIZE, DEFAULT_CONCURRENCY);
    }

    /**
     * Downloads every object whose key matches a regular expression, choosing the part size and how
     * many parts of each object are fetched at once.
     *
     * @param bucketErn   the source bucket's ERN
     * @param directory   the local directory to download into, created if missing
     * @param regex       the expression keys are matched against; must not be empty
     * @param partSize    the size of each part to request, in bytes
     * @param concurrency how many parts of one object to download at once
     * @return the files written, in key order
     * @throws IllegalArgumentException if {@code regex} is null or empty
     * @throws IOException if a key would escape the directory or a download fails; files downloaded
     * before the failure stay where they are
     * @throws InterruptedException if the operation is interrupted
     * @see #downloadBucketByRegex(String, Path, String)
     */
    public List<Path> downloadBucketByRegex(String bucketErn, Path directory, String regex, int partSize,
                                            int concurrency) throws IOException, InterruptedException {
        List<EsmObject> objects = listAllObjects(bucketErn, requireRegex(regex), MATCH_TYPE_REGEX);
        return downloadObjects(bucketErn, directory, objects, "", true, partSize, concurrency);
    }

    /**
     * Downloads listed objects below a local directory, each to its key with {@code keyPrefix}
     * stripped off the front.
     *
     * @param bucketErn   the source bucket's ERN
     * @param directory   the local directory to download into, created if missing
     * @param objects     the objects to download, in the order to download them
     * @param keyPrefix   the prefix stripped off each key; empty to keep the whole key
     * @param recursive   whether keys with a further {@code /} below the prefix are downloaded too
     * @param partSize    the size of each part to request, in bytes
     * @param concurrency how many parts of one object to download at once
     * @return the files written, in order
     * @throws IOException if a key would escape the directory or a download fails
     * @throws InterruptedException if the operation is interrupted
     */
    private List<Path> downloadObjects(String bucketErn, Path directory, List<EsmObject> objects, String keyPrefix,
                                       boolean recursive, int partSize, int concurrency)
            throws IOException, InterruptedException {
        Path root = directory.toAbsolutePath().normalize();
        Files.createDirectories(root);

        List<Path> written = new ArrayList<>();
        for (EsmObject object : objects) {
            String key = object.key();
            String remainder = key.startsWith(keyPrefix) ? key.substring(keyPrefix.length()) : key;
            if (!recursive && remainder.contains("/")) {
                continue;
            }
            Path file = safeJoin(root, remainder);
            if (file == null) {
                throw new IOException("refusing key '" + key + "': its path would escape " + root);
            }
            downloadFile(bucketErn, key, file, partSize, concurrency);
            written.add(file);
        }
        return written;
    }

    /**
     * Every object under a prefix - or matching it the way {@code matchType} says - read page by
     * page, in key order.
     *
     * @param bucketErn the bucket's ERN
     * @param prefix    the key prefix to list, or the text keys are matched against
     * @param matchType how {@code prefix} is matched; null for a key prefix
     * @return the objects
     * @throws IOException if a listing fails
     * @throws InterruptedException if the operation is interrupted
     */
    private List<EsmObject> listAllObjects(String bucketErn, String prefix, String matchType)
            throws IOException, InterruptedException {
        List<EsmObject> objects = new ArrayList<>();
        for (long page = 0; ; page++) {
            ListObjectsResponse listed = listObjects(ListObjectsRequest.builder().bucketErn(bucketErn).prefix(prefix)
                    .matchType(matchType).pageSize(LIST_ALL_PAGE_SIZE).pageIndex(page).sortColumn("key")
                    .sortDirection("asc").includeDirectories(false).build());
            objects.addAll(listed.objects());
            if (listed.objects().size() < LIST_ALL_PAGE_SIZE) {
                return objects;
            }
        }
    }

    /**
     * Joins a download root with the part of an object's key below the prefix, or answers
     * {@code null} if the result would lie outside the root - the zip-slip guard, since a key is
     * server-held data rather than local input.
     *
     * @param root      the normalized download root
     * @param remainder the key with the prefix stripped off
     * @return the local file, or {@code null} to refuse it
     */
    private static Path safeJoin(Path root, String remainder) {
        String relative = remainder;
        while (relative.startsWith("/")) {
            relative = relative.substring(1);
        }
        for (String part : relative.split("/")) {
            if (part.equals("..")) {
                return null;
            }
        }
        Path file = root.resolve(relative).normalize();
        return file.startsWith(root) && !file.equals(root) ? file : null;
    }

    /**
     * Downloads an object from a bucket to a local file, fetching its parts concurrently.
     * <p>
     * An object that fits in a single part skips multipart entirely: get-object fetches it in one
     * round trip rather than paying for create-download plus one download-part plus
     * complete-download. Unlike {@link #uploadFile} - which stats the local file up front and so
     * knows before making any request whether it is small - a download's size isn't known until
     * asked, so the single-shot path is tried first and HTTP 413 is what says the object turned out
     * to be too large for it.
     *
     * @param bucketErn the Euclid Resource Name (ERN) of the bucket holding the object
     * @param key the key of the object to download
     * @param file the local path to write the object to; parent directories are created as needed
     * @param partSize the size (in bytes) of each part to request
     * @param concurrency the maximum number of parts to download concurrently, bounded to a minimum of 1
     * @return the number of bytes written to {@code file}
     * @throws IOException if an I/O error occurs during the download
     * @throws InterruptedException if the operation is interrupted during execution
     */
    public long downloadFile(String bucketErn, String key, Path file, int partSize, int concurrency)
            throws IOException, InterruptedException {
        return downloadFile(bucketErn, key, file, partSize, concurrency, null);
    }

    /**
     * Downloads one version of an object to a local file - in a bucket with versioning, an earlier
     * version kept when the object was replaced, named by its ID from {@link #listObjectVersions}.
     * Fetched the way {@link #downloadFile(String, String, Path, int, int)} fetches the current one.
     *
     * @param bucketErn   the Euclid Resource Name (ERN) of the bucket holding the object
     * @param key         the key of the object to download
     * @param file        the local path to write the object to; parent directories are created as needed
     * @param partSize    the size (in bytes) of each part to request
     * @param concurrency the maximum number of parts to download concurrently, bounded to a minimum of 1
     * @param versionId   the version to download, or {@code null} for the current object
     * @return the number of bytes written to {@code file}
     * @throws IOException if an I/O error occurs during the download
     * @throws InterruptedException if the operation is interrupted during execution
     * @throws EuclidServiceException with status 404 if the object has no such version
     */
    public long downloadFile(String bucketErn, String key, Path file, int partSize, int concurrency, String versionId)
            throws IOException, InterruptedException {
        int boundedConcurrency = Math.max(1, concurrency);
        if (file.getParent() != null) {
            Files.createDirectories(file.getParent());
        }

        HttpResponse<byte[]> inline = getObjectResponse(bucketErn, key, partSize, versionId);
        if (inline.statusCode() != PAYLOAD_TOO_LARGE) {
            if (inline.statusCode() / 100 != 2) {
                throw new EuclidServiceException("esm", "get-object", inline.statusCode(),
                        new String(inline.body(), StandardCharsets.UTF_8));
            }
            Files.write(file, inline.body());
            return inline.body().length;
        }

        CreateDownloadResponse created = createDownload(bucketErn, key, boundedConcurrency, versionId);
        long totalSize = created.size();

        // Pre-sizes the destination so the workers below can each write their own byte range at the
        // right offset whatever order they finish in - the download's answer to uploadFile() reading
        // its source sequentially while letting the parts themselves complete out of order.
        try (RandomAccessFile preallocate = new RandomAccessFile(file.toFile(), "rw")) {
            preallocate.setLength(totalSize);
        }

        ExecutorService executor = Executors.newFixedThreadPool(boundedConcurrency);
        Semaphore slots = new Semaphore(boundedConcurrency);
        List<Future<Boolean>> inFlight = new ArrayList<>();
        try {
            long partNumber = 1;
            for (long offset = 0; offset < totalSize; offset += partSize, partNumber++) {
                long thisPart = partNumber;
                slots.acquire();
                inFlight.add(executor.submit(() -> {
                    try {
                        return downloadPart(created.downloadId(), thisPart, partSize, file);
                    } finally {
                        slots.release();
                    }
                }));
            }

            boolean ok = true;
            for (Future<Boolean> future : inFlight) {
                if (!future.get()) {
                    ok = false;
                }
            }
            if (!ok) {
                throw new IOException("download-file failed: one or more parts could not be downloaded");
            }
        } catch (ExecutionException e) {
            throw new IOException("download-file failed", e.getCause());
        } finally {
            executor.shutdown();
        }

        completeDownload(created.downloadId());
        return totalSize;
    }

    /**
     * Reads data from the given input stream into the provided buffer until the buffer is full
     * or the end of the stream is reached. This method ensures that as much of the buffer as 
     * possible is filled, as some stream implementations may return fewer bytes than requested 
     * in a single read operation.
     *
     * @param in the input stream to read data from
     * @param buffer the byte array to fill with the read data
     * @return the total number of bytes read into the buffer, or -1 if the end of the stream 
     *         is reached before any bytes are read
     * @throws IOException if an I/O error occurs while reading from the input stream
     */
    private static int readFully(InputStream in, byte[] buffer) throws IOException {
        int total = 0;
        while (total < buffer.length) {
            int read = in.read(buffer, total, buffer.length - total);
            if (read < 0) {
                break;
            }
            total += read;
        }
        return total;
    }

    /**
     * Starts a multipart upload to initialize an upload process.
     *
     * @param bucketErn The ARN (Amazon Resource Name) of the bucket where the upload will be stored.
     * @param key The unique identifier for the object to be uploaded.
     * @param concurrency The number of concurrent upload parts expected for the upload process.
     * @return A {@code CreateUploadResponse} object containing details of the initiated upload.
     * @throws IOException If an I/O error occurs during the request.
     * @throws InterruptedException If the operation is interrupted while waiting for the response.
     */
    private CreateUploadResponse createUpload(String bucketErn, String key, int concurrency)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(CreateUploadRequest.builder().bucketErn(bucketErn).key(key).build());
        // Declares the concurrency the upload is about to use so the gateway's autoscaler can ramp
        // storage instances toward it directly - see EsmCli::createUpload()'s doc comment.
        Map<String, String> headers = requestHeaders("create-upload", body);
        headers.put("x-euclid-expected-concurrency", Integer.toString(concurrency));
        // Retried on 5xx: safe to repeat, since the object row the server seeds is upserted on
        // bucketErn+key, so a second attempt updates the same row rather than adding another one -
        // the only cost is the scratch directory the abandoned upload ID left behind.
        HttpResponse<String> response = postWithRetry("create-upload", body, headers);

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "create-upload", response.statusCode(), response.body());
        }

        return extractCreateUploadResponse(response.body());
    }

    /**
     * Uploads a single part of a multipart upload. This method is used internally by 
     * the uploadFile functionality and is not intended to be used as a standalone action.
     * Data is sent as raw bytes directly over the wire without including a JSON body.
     * The authentication for this method uses the bearer token instead of SigV4 signing.
     * <p>
     * Uploads one part of a multipart upload (internal helper used by uploadFile; not a
     * standalone action). Unlike every other action here, this does NOT send a JSON body -
     * uploadId/partNumber ride as headers and data goes straight over the wire as raw bytes.
     * <p>
     * One deliberate deviation worth flagging: this always authenticates with the bearer token,
     * never SigV4, even when access keys are configured (unlike the rest of the SDK). Reason:
     * SigV4.sign() hashes the body as a UTF-8 String, which is lossy for arbitrary binary bytes;
     * and the reference EsmCli.cpp itself never SigV4-signs anything, only ever using the bearer
     * token - so bearer-only for this one action matches the CLI it's syncing against rather than
     * inventing new behavior.
     * 
     * @param uploadId The unique identifier for the multipart upload session.
     * @param partNumber The sequence number of the part being uploaded within the multipart upload.
     * @param data The raw binary data of the part being uploaded.
     * @return Returns {@code true} if the part upload is successful, otherwise {@code false}.
     * @throws InterruptedException If the thread is interrupted while waiting between retries.
     */
    private boolean uploadPart(String uploadId, long partNumber, byte[] data) throws InterruptedException {
        Map<String, String> headers = binaryRequestHeaders();
        headers.put("Content-Type", "application/octet-stream");
        headers.put("x-euclid-upload-id", uploadId);
        headers.put("x-euclid-part-number", Long.toString(partNumber));

        for (int attempt = 1; attempt <= MAX_PART_ATTEMPTS; attempt++) {
            boolean lastAttempt = attempt == MAX_PART_ATTEMPTS;
            try {
                HttpResponse<String> response = httpClient.postBinary(baseUrl + "/", data, "esm", "upload-part", headers);
                if (response.statusCode() / 100 == 2) {
                    return true;
                }
                // A 4xx means the request itself is wrong - retrying won't change that. 5xx is the
                // transient kind retries are for.
                boolean retryable = response.statusCode() >= 500;
                if (!retryable || lastAttempt) {
                    return false;
                }
            } catch (IOException e) {
                if (lastAttempt) {
                    return false;
                }
            }
            Thread.sleep(PART_RETRY_BASE_DELAY_MS * attempt);
        }
        return false;
    }

    /**
     * Completes a multipart upload by assembling its parts into the final object.
     * This is an internal helper method used by uploadFile and is not meant to be 
     * invoked as a standalone action.
     *
     * @param uploadId The unique identifier for the multipart upload to be completed.
     * @return A CompleteUploadResponse object containing details of the completed upload.
     * @throws IOException If an input or output exception occurs during the HTTP request.
     * @throws InterruptedException If the HTTP request is interrupted.
     */
    private CompleteUploadResponse completeUpload(String uploadId, Map<String, Variant> attributes,
                                                 Map<String, Variant> systemAttributes)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(CompleteUploadRequest.builder().uploadId(uploadId).build());
        Map<String, String> headers = requestHeaders("complete-upload", body);
        // Carried on this request specifically: EsmServer::handleCompleteUpload is what reads the
        // header, and the object row its background pass writes at the end is built from what this
        // call was given. An attribute added after this returns is written to a row that pass then
        // replaces, which is how it gets silently lost.
        if (attributes != null && !attributes.isEmpty()) {
            headers.put("x-euclid-attributes", OBJECT_MAPPER.writeValueAsString(attributes));
        }
        // The same reasoning, and the same header the single-request path sends: a file big enough
        // to be split into parts is exactly the one whose priority somebody bothered to decide, so
        // losing it here would make the priority depend on the file's size.
        if (systemAttributes != null && !systemAttributes.isEmpty()) {
            headers.put("x-euclid-system-attributes", OBJECT_MAPPER.writeValueAsString(systemAttributes));
        }
        // Retried on 5xx like create-upload, and for the same reason: failing here discards every
        // part already uploaded. Safe to repeat as long as the request is rejected before the server
        // takes ownership of the staged parts - it validates and hands assembly to a background
        // pass, so a 5xx from that validation means nothing was consumed. An upload the server did
        // accept fails a retry with 404 (upload not found), which is not retried.
        HttpResponse<String> response = postWithRetry("complete-upload", body, headers);

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "complete-upload", response.statusCode(), response.body());
        }

        return extractCompleteUploadResponse(response.body());
    }

    /**
     * Posts one of the JSON actions bracketing a multipart transfer - create/complete-upload and
     * create/complete-download - retrying a 5xx or a failed request up to {@link #MAX_PART_ATTEMPTS}
     * times with a growing delay between attempts, the same treatment {@link #uploadPart} and
     * {@link #downloadPart} give the parts in between. A 4xx means the request itself is wrong, so
     * it is returned to the caller on the first attempt rather than retried.
     *
     * @param action  the ESM action to post, e.g. {@code "create-upload"}
     * @param body    the JSON request body
     * @param headers the request headers, already signed for {@code action}
     * @return the last HTTP response received, which the caller checks for success as usual
     * @throws IOException          if every attempt failed to reach the server, rethrowing the last failure
     * @throws InterruptedException if the thread is interrupted while waiting between attempts
     */
    private HttpResponse<String> postWithRetry(String action, String body, Map<String, String> headers)
            throws IOException, InterruptedException {
        for (int attempt = 1; ; attempt++) {
            boolean lastAttempt = attempt == MAX_PART_ATTEMPTS;
            try {
                HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", action, headers);
                if (response.statusCode() < 500 || lastAttempt) {
                    return response;
                }
            } catch (IOException e) {
                if (lastAttempt) {
                    throw e;
                }
            }
            Thread.sleep(PART_RETRY_BASE_DELAY_MS * attempt);
        }
    }

    /**
     * Starts a multipart download, which stages the object server-side and reports how large it is
     * so the caller knows how many parts to ask for.
     *
     * @param bucketErn the ERN of the bucket holding the object
     * @param key the key of the object to download
     * @param concurrency the number of concurrent part downloads the caller is about to use
     * @param versionId a non-current version to download instead, or {@code null} for the current object
     * @return a {@code CreateDownloadResponse} describing the download session and the object
     * @throws IOException if an I/O error occurs during the request
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    private CreateDownloadResponse createDownload(String bucketErn, String key, int concurrency, String versionId)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                CreateDownloadRequest.builder().bucketErn(bucketErn).key(key).versionId(emptyToNull(versionId)).build());
        // Declares the concurrency the download is about to use so the gateway's autoscaler can ramp
        // storage instances toward it directly - see EsmCli::createDownload()'s doc comment.
        Map<String, String> headers = requestHeaders("create-download", body);
        headers.put("x-euclid-expected-concurrency", Integer.toString(concurrency));
        // Retried on 5xx like create-upload: safe to repeat, since the download session it opens is
        // server-side scratch state keyed by a fresh download ID, so a retried attempt starts a new
        // one and the abandoned session is simply never used.
        HttpResponse<String> response = postWithRetry("create-download", body, headers);

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "create-download", response.statusCode(), response.body());
        }

        JsonNode root = OBJECT_MAPPER.readTree(response.body());
        return CreateDownloadResponse.builder().downloadId(textOrNull(root, "downloadId"))
                .bucketErn(textOrNull(root, "bucketErn")).key(textOrNull(root, "key")).ern(textOrNull(root, "ern"))
                .size(root.path("size").asLong(0)).contentType(textOrNull(root, "contentType")).build();
    }

    /**
     * Downloads a single part of a multipart download and writes it at its own offset in the
     * destination file. The mirror image of {@link #uploadPart}, down to the retry policy: 5xx and
     * failed requests are retried, a 4xx is not.
     * <p>
     * Each call opens its own file handle rather than sharing one: parts land here concurrently and
     * each only ever writes its own non-overlapping byte range, so independent handles avoid
     * contending on a single shared file position for no benefit.
     *
     * @param downloadId the ID of the download session the part belongs to
     * @param partNumber the one-based sequence number of the part being fetched
     * @param partSize the part size the download was started with, which fixes each part's offset
     * @param file the destination file, already sized to hold the whole object
     * @return {@code true} if the part was fetched and written, otherwise {@code false}
     * @throws InterruptedException if the thread is interrupted while waiting between retries
     */
    private boolean downloadPart(String downloadId, long partNumber, int partSize, Path file)
            throws InterruptedException {
        Map<String, String> headers = binaryRequestHeaders();
        headers.put("x-euclid-download-id", downloadId);
        headers.put("x-euclid-part-number", Long.toString(partNumber));
        headers.put("x-euclid-part-size", Integer.toString(partSize));

        for (int attempt = 1; attempt <= MAX_PART_ATTEMPTS; attempt++) {
            boolean lastAttempt = attempt == MAX_PART_ATTEMPTS;
            try {
                HttpResponse<byte[]> response = httpClient.postForBinary(baseUrl + "/", "esm", "download-part", headers);
                if (response.statusCode() / 100 == 2) {
                    try (RandomAccessFile out = new RandomAccessFile(file.toFile(), "rw")) {
                        out.seek((partNumber - 1) * partSize);
                        out.write(response.body());
                    }
                    return true;
                }
                // A 4xx means the request itself is wrong - retrying won't change that. 5xx is the
                // transient kind retries are for.
                boolean retryable = response.statusCode() >= 500;
                if (!retryable || lastAttempt) {
                    return false;
                }
            } catch (IOException e) {
                if (lastAttempt) {
                    return false;
                }
            }
            Thread.sleep(PART_RETRY_BASE_DELAY_MS * attempt);
        }
        return false;
    }

    /**
     * Finishes a multipart download, releasing the session's server-side scratch state.
     *
     * @param downloadId the ID of the download to complete
     * @throws IOException if an I/O error occurs during the request
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    private void completeDownload(String downloadId) throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                CompleteDownloadRequest.builder().downloadId(downloadId).build());
        // Retried on 5xx like complete-upload, and for the same reason: failing here throws away
        // every part already downloaded. Safe to repeat - it only releases the session's server-side
        // scratch state, and a session already released fails a retry with 404, which is not retried.
        HttpResponse<String> response = postWithRetry("complete-download", body,
                requestHeaders("complete-download", body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", "complete-download", response.statusCode(), response.body());
        }
    }

    /**
     * Fetches an object in a single request, handing the raw response back so callers can tell an
     * object that was too large (HTTP 413) from one that genuinely failed.
     *
     * @param bucketErn the ERN of the bucket holding the object
     * @param key the key of the object to fetch
     * @param maxInlineSize the largest object, in bytes, to accept in one response
     * @param versionId a non-current version to fetch instead, or {@code null} for the current object
     * @return the HTTP response, with the object's bytes - or a JSON error body - as its body
     * @throws IOException if an I/O error occurs during the request
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    private HttpResponse<byte[]> getObjectResponse(String bucketErn, String key, long maxInlineSize, String versionId)
            throws IOException, InterruptedException {
        Map<String, String> headers = binaryRequestHeaders();
        headers.put("x-euclid-bucket-ern", bucketErn);
        headers.put("x-euclid-key", key);
        headers.put("x-euclid-part-size", Long.toString(maxInlineSize));
        if (versionId != null && !versionId.isEmpty()) {
            headers.put("x-euclid-version-id", versionId);
        }
        return httpClient.postForBinary(baseUrl + "/", "esm", "get-object", headers);
    }

    /**
     * Sends an add-object-attribute or set-object-attribute action, which differ only in whether an
     * attribute of that name already on the object is overwritten.
     *
     * @param action the action to send, {@code "add-object-attribute"} or {@code "set-object-attribute"}
     * @param ern the ERN of the object carrying the attribute
     * @param name the attribute name
     * @param value the typed attribute value
     * @return an {@code ObjectAttributeResponse} carrying the attribute as the server stored it
     * @throws IOException if an I/O error occurs during the request
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    private ObjectAttributeResponse objectAttribute(String action, String ern, String name, Variant value)
            throws IOException, InterruptedException {
        String body = OBJECT_MAPPER.writeValueAsString(
                ObjectAttributeRequest.builder().ern(ern).name(name).value(value).build());
        HttpResponse<String> response = httpClient.post(baseUrl + "/", body, "esm", action,
                requestHeaders(action, body));

        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", action, response.statusCode(), response.body());
        }

        JsonNode root = OBJECT_MAPPER.readTree(response.body());
        JsonNode valueNode = root.get("value");
        return ObjectAttributeResponse.builder().ern(textOrNull(root, "ern")).name(textOrNull(root, "name"))
                .value(valueNode == null ? null : new Variant(textOrNull(valueNode, "type"), textOrNull(valueNode, "value")))
                .build();
    }

    /**
     * Builds the headers for the actions that send or receive raw bytes rather than JSON -
     * upload-part, put-object, get-object and download-part - where the request is described by
     * headers instead of a request body.
     * <p>
     * One deliberate deviation worth flagging: these always authenticate with the bearer token,
     * never SigV4, even when access keys are configured (unlike the rest of the SDK). Reason:
     * SigV4.sign() hashes the body as a UTF-8 String, which is lossy for arbitrary binary bytes;
     * and the reference EsmCli.cpp itself never SigV4-signs anything, only ever using the bearer
     * token - so bearer-only for these actions matches the CLI it's syncing against rather than
     * inventing new behavior.
     *
     * @return a mutable header map the caller adds its action-specific headers to
     */
    private Map<String, String> binaryRequestHeaders() {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + token.get());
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
        return headers;
    }

    /**
     * Converts a JsonNode holding an array of subscriptions into a list of Subscription instances.
     *
     * @param subscriptionsNode the JsonNode representing the array of subscriptions
     * @return a list of Subscription instances, or an empty list if the node is null or not an array
     */
    private static List<Subscription> toSubscriptionList(JsonNode subscriptionsNode) {
        List<Subscription> subscriptions = new ArrayList<>();
        if (subscriptionsNode != null && subscriptionsNode.isArray()) {
            for (JsonNode subscriptionNode : subscriptionsNode) {
                subscriptions.add(new Subscription(
                        textOrNull(subscriptionNode, "ern"),
                        textOrNull(subscriptionNode, "sourceErn"),
                        textOrNull(subscriptionNode, "type"),
                        textOrNull(subscriptionNode, "targetErn"),
                        textOrNull(subscriptionNode, "created"),
                        textOrNull(subscriptionNode, "modified")));
            }
        }
        return subscriptions;
    }

    /**
     * Converts a given JsonNode into a map where keys are strings and values are Variant objects.
     *
     * @param node the JsonNode to convert, expected to be a JSON object of typed values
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
     * Converts a JsonNode holding a JSON object of strings into a string-to-string map.
     *
     * @param node the JsonNode to convert
     * @return a map of the node's fields, or an empty map if the node is null or not an object
     */
    private static Map<String, String> toStringMap(JsonNode node) {
        Map<String, String> map = new LinkedHashMap<>();
        if (node != null && node.isObject()) {
            node.properties().forEach(entry -> map.put(entry.getKey(), entry.getValue().asText()));
        }
        return map;
    }

    /**
     * Extracts and constructs a {@link CreateBucketResponse} object from the given JSON response body.
     *
     * @param responseBody the JSON response body as a string from which the bucket details are extracted.
     * @return a {@link CreateBucketResponse} object containing the extracted bucket details.
     * @throws IOException if there is an error processing the JSON response body.
     */
    private static CreateBucketResponse extractCreateBucketResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return CreateBucketResponse.builder().name(textOrNull(root, "name")).ern(textOrNull(root, "ern")).build();
    }

    /**
     * Extracts a GetBucketErnResponse object from the provided JSON response body.
     *
     * @param responseBody the JSON response body as a string
     * @return a GetBucketErnResponse object containing the extracted data
     * @throws IOException if there is an error parsing the response body
     */
    private static GetBucketErnResponse extractGetBucketErnResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return GetBucketErnResponse.builder().ern(textOrNull(root, "ern")).build();
    }

    /**
     * Extracts and constructs a {@code GetBucketSizeResponse} object from the provided JSON response body.
     *
     * @param responseBody the JSON response body as a string from which the bucket size response will be extracted.
     * @return an instance of {@code GetBucketSizeResponse} containing the extracted data.
     * @throws IOException if an error occurs while reading or parsing the JSON response body.
     */
    private static GetBucketSizeResponse extractGetBucketSizeResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return GetBucketSizeResponse.builder().ern(textOrNull(root, "ern")).size(root.path("size").asLong(0)).build();
    }

    /**
     * Extracts a {@code DeleteBucketResponse} from the given JSON response body.
     *
     * @param responseBody the JSON body, which is empty for a deletion that ran inline
     * @return the response, all-defaults when the body carried nothing
     * @throws IOException if the body is not the JSON it should be
     */
    private static DeleteBucketResponse extractDeleteBucketResponse(String responseBody) throws IOException {
        // An inline delete answers 200 with no body at all, so there is nothing to read and
        // nothing wrong with that - only the background form has anything to say.
        if (responseBody == null || responseBody.isBlank()) return DeleteBucketResponse.builder().build();

        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return DeleteBucketResponse.builder().ern(textOrNull(root, "ern"))
                .count(root.path("objects").asLong(0)).jobId(root.path("jobId").asText(""))
                .async(root.path("async").asBoolean(false)).build();
    }

    /**
     * Extracts and constructs a PurgeBucketResponse object from the provided JSON response body.
     *
     * @param responseBody the JSON response body as a string
     * @return a PurgeBucketResponse object containing the extracted data
     * @throws IOException if an error occurs during parsing of the JSON response body
     */
    private static PurgeBucketResponse extractPurgeBucketResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        // "count" when the purge ran inline, "objects" when it was taken on: the two answers come
        // from different points in the same work, and a caller reading count() should get the
        // figure either way rather than a zero that means "wrong field name".
        long count = root.path("count").asLong(root.path("objects").asLong(0));
        return PurgeBucketResponse.builder().ern(textOrNull(root, "ern")).count(count)
                .jobId(root.path("jobId").asText("")).async(root.path("async").asBoolean(false)).build();
    }

    /**
     * Extracts a {@code DeleteObjectsResponse} object from the given JSON response body.
     *
     * @param responseBody the JSON response body as a string
     * @return a {@code DeleteObjectsResponse} object constructed from the extracted data
     * @throws IOException if an error occurs while processing the JSON response
     */
    private static DeleteObjectsResponse extractDeleteObjectsResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return DeleteObjectsResponse.builder().ern(textOrNull(root, "ern")).asked(root.path("asked").asLong(0))
                .objects(root.path("objects").asLong(0)).async(root.path("async").asBoolean(false))
                .prefix(textOrNull(root, "prefix")).jobId(root.path("jobId").asText(""))
                .matchType(textOrNull(root, "matchType")).build();
    }

    /**
     * Extracts a {@code TouchObjectResponse} object from the given JSON response body.
     *
     * @param responseBody the JSON response body as a string
     * @return a {@code TouchObjectResponse} object constructed from the extracted data
     * @throws IOException if an error occurs while processing the JSON response
     */
    private static TouchObjectResponse extractTouchObjectResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return TouchObjectResponse.builder().ern(textOrNull(root, "ern")).bucketName(textOrNull(root, "bucketName"))
                .prefix(textOrNull(root, "prefix")).objects(root.path("objects").asLong(0))
                .async(root.path("async").asBoolean(false)).matchType(textOrNull(root, "matchType")).build();
    }

    /**
     * Extracts a {@code RenameBucketResponse} object from the given JSON response body.
     *
     * @param responseBody the JSON response body as a string
     * @return a {@code RenameBucketResponse} object constructed from the extracted data
     * @throws IOException if an error occurs while processing the JSON response
     */
    private static RenameBucketResponse extractRenameBucketResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return RenameBucketResponse.builder().name(textOrNull(root, "name")).ern(textOrNull(root, "ern"))
                .objects(root.path("objects").asLong(0)).subscriptions(root.path("subscriptions").asLong(0))
                .applications(root.path("applications").asLong(0)).grants(root.path("grants").asLong(0))
                .routes(root.path("routes").asLong(0)).build();
    }

    /**
     * Extracts a {@code SetBucketInternalResponse} object from the given JSON response body.
     *
     * @param responseBody the JSON response body as a string
     * @return a {@code SetBucketInternalResponse} object constructed from the extracted data
     * @throws IOException if an error occurs while processing the JSON response
     */
    private static SetBucketInternalResponse extractSetBucketInternalResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return SetBucketInternalResponse.builder().ern(textOrNull(root, "ern")).name(textOrNull(root, "name"))
                .internal(root.path("internal").asBoolean(false)).build();
    }

    /**
     * Extracts a {@code SetBucketPriorityResponse} object from the given JSON response body.
     *
     * @param responseBody the JSON response body
     * @return the parsed response
     * @throws IOException if the body cannot be read
     */
    private static SetBucketPriorityResponse extractSetBucketPriorityResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return SetBucketPriorityResponse.builder().ern(textOrNull(root, "ern")).name(textOrNull(root, "name"))
                .priority(textOrNull(root, "priority")).build();
    }

    /**
     * Extracts an {@code EnableEncryptionResponse} object from the given JSON response body.
     *
     * @param responseBody the JSON response body as a string
     * @return an {@code EnableEncryptionResponse} object constructed from the extracted data
     * @throws IOException if an error occurs while processing the JSON response
     */
    private static EnableEncryptionResponse extractEnableEncryptionResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return EnableEncryptionResponse.builder().ern(textOrNull(root, "ern")).name(textOrNull(root, "name"))
                .keyErn(textOrNull(root, "keyErn")).keyId(textOrNull(root, "keyId"))
                .algorithm(textOrNull(root, "algorithm")).keyCreated(root.path("keyCreated").asBoolean(false))
                .existingObjects(root.path("existingObjects").asLong(0)).build();
    }

    /**
     * Extracts a {@code DisableEncryptionResponse} object from the given JSON response body.
     *
     * @param responseBody the JSON response body as a string
     * @return a {@code DisableEncryptionResponse} object constructed from the extracted data
     * @throws IOException if an error occurs while processing the JSON response
     */
    private static DisableEncryptionResponse extractDisableEncryptionResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return DisableEncryptionResponse.builder().ern(textOrNull(root, "ern")).name(textOrNull(root, "name"))
                .previousKeyErn(textOrNull(root, "previousKeyErn")).previousKeyId(textOrNull(root, "previousKeyId"))
                .encryptedObjects(root.path("encryptedObjects").asLong(0)).build();
    }

    /**
     * Extracts a {@code CreateUploadResponse} object from the given JSON response body.
     *
     * @param responseBody the JSON response body as a string
     * @return a {@code CreateUploadResponse} object constructed from the extracted data
     * @throws IOException if an error occurs while processing the JSON response
     */
    private static CreateUploadResponse extractCreateUploadResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return CreateUploadResponse.builder().uploadId(textOrNull(root, "uploadId")).bucketErn(textOrNull(root, "bucketErn"))
                .key(textOrNull(root, "key")).build();
    }

    /**
     * Extracts and constructs a {@link CompleteUploadResponse} object from the given response body.
     *
     * @param responseBody the JSON response body as a string
     * @return a {@link CompleteUploadResponse} object populated with the data extracted from the response body
     * @throws IOException if an error occurs while parsing the JSON response
     */
    private static CompleteUploadResponse extractCompleteUploadResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return CompleteUploadResponse.builder().ern(textOrNull(root, "ern")).bucketErn(textOrNull(root, "bucketErn"))
                .key(textOrNull(root, "key")).size(root.path("size").asLong(0)).status(textOrNull(root, "status"))
                .contentType(textOrNull(root, "contentType")).md5Sum(textOrNull(root, "md5Sum"))
                .versionId(textOrNull(root, "versionId")).unchanged(root.path("unchanged").asBoolean(false)).build();
    }

    /**
     * Parses the given JSON response body and extracts the ListObjectsResponse.
     *
     * @param responseBody The JSON response body as a string.
     * @return A ListObjectsResponse object containing the parsed data.
     * @throws IOException If an error occurs while parsing the JSON response.
     */
    private static ListObjectsResponse extractListObjectsResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        List<String> commonPrefixes = new ArrayList<>();
        for (JsonNode entry : root.path("commonPrefixes")) {
            commonPrefixes.add(entry.asText());
        }
        return ListObjectsResponse.builder().objects(toObjectList(root.get("objects")))
                .total(root.path("total").asLong(0)).commonPrefixes(commonPrefixes).build();
    }

    /**
     * Converts a JsonNode containing an array of objects into a list of EsmObject instances.
     *
     * @param objectsNode the JsonNode representing the array of objects; expected to be non-null and in array format.
     * @return a list of EsmObject instances constructed from the JsonNode, or an empty list if objectsNode is null or not an array.
     */
    private static List<EsmObject> toObjectList(JsonNode objectsNode) {
        List<EsmObject> objects = new ArrayList<>();
        if (objectsNode != null && objectsNode.isArray()) {
            for (JsonNode objectNode : objectsNode) {
                objects.add(toEsmObject(objectNode));
            }
        }
        return objects;
    }

    /**
     * Builds an {@link EsmObject} from one object's JSON, as it appears both inside a list-objects
     * array and on its own as the answer to copy/move/rename-object.
     *
     * @param objectNode the JSON object describing the stored object
     * @return the parsed object
     */
    private static EsmObject toEsmObject(JsonNode objectNode) {
        return new EsmObject(
                textOrNull(objectNode, "ern"),
                textOrNull(objectNode, "bucketErn"),
                textOrNull(objectNode, "key"),
                objectNode.path("size").asLong(0),
                textOrNull(objectNode, "status"),
                textOrNull(objectNode, "contentType"),
                textOrNull(objectNode, "md5Sum"),
                textOrNull(objectNode, "versionId"),
                objectNode.path("encrypted").asBoolean(false),
                toVariantMap(objectNode.get("attributes")),
                textOrNull(objectNode, "lifecycleState"),
                emptyToNull(textOrNull(objectNode, "restoredUntil")),
                textOrNull(objectNode, "created"),
                textOrNull(objectNode, "modified"),
                textOrNull(objectNode, "lastAccessed"));
    }

    /**
     * Extracts a list of bucket information from the provided JSON response body.
     *
     * @param responseBody the JSON response as a string containing the bucket information
     * @return a {@code ListBucketsResponse} extracted from the response body
     * @throws IOException if an error occurs while parsing the JSON response
     */
    private static ListBucketsResponse extractListBucketsResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        JsonNode bucketsNode = root.get("buckets");
        List<Bucket> buckets = new ArrayList<>();
        if (bucketsNode != null && bucketsNode.isArray()) {
            for (JsonNode bucketNode : bucketsNode) {
                buckets.add(toBucket(bucketNode));
            }
        }
        return ListBucketsResponse.builder().buckets(buckets).total(root.path("total").asLong(0)).build();
    }

    /**
     * Builds a {@link Bucket} from the JSON the server describes one with.
     * <p>
     * One reader for the one representation: a listing and {@link #getBucket} are answered with the
     * same bucket, so a field added to it is picked up by both or by neither.
     *
     * @param bucketNode the bucket's JSON
     * @return the bucket
     */
    private static Bucket toBucket(JsonNode bucketNode) {
        return new Bucket(
                textOrNull(bucketNode, "owner"),
                textOrNull(bucketNode, "name"),
                textOrNull(bucketNode, "ern"),
                bucketNode.path("size").asLong(0),
                bucketNode.path("objects").asLong(0),
                bucketNode.path("directories").asLong(0),
                toStringMap(bucketNode.get("tags")),
                bucketNode.path("encrypted").asBoolean(false),
                textOrNull(bucketNode, "encryptionKeyErn"),
                bucketNode.path("internal").asBoolean(false),
                textOrNull(bucketNode, "priority"),
                bucketNode.path("stopped").asBoolean(false),
                bucketNode.path("versioning").asBoolean(false),
                bucketNode.path("maxVersions").asLong(0),
                textOrNull(bucketNode, "created"),
                textOrNull(bucketNode, "modified"));
    }

    private static GetBucketResponse extractGetBucketResponse(String responseBody) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        return GetBucketResponse.builder().bucket(toBucket(root.path("bucket"))).build();
    }

    /**
     * Generates a map of request headers for a specified action and request body.
     * The headers include content type, region, account ID, user ID, and
     * authentication information. If AWS credentials are available, the headers
     * are signed with the client's configured {@link SigningScheme} - SigV4 unless
     * {@link #signingScheme(SigningScheme)} says otherwise; without an access key, a Bearer token is
     * used and nothing is signed.
     *
     * @param action the action being performed by the request.
     * @param body the body of the request to be included for signing.
     * @return a map containing all request headers required for the operation.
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

    /**
     * Generates the value of the "Host" HTTP header based on the URI's authority.
     * The generated value matches the format used by java.net.http to ensure
     * consistency between the signed value and the value sent to the server.
     *
     * @return The "Host" header value, consisting of the hostname optionally followed by a colon and port number.
     */
    private String hostHeader() {
        URI uri = URI.create(baseUrl);
        int port = uri.getPort();
        return port == -1 ? uri.getHost() : uri.getHost() + ":" + port;
    }

    /**
     * Posts one of ESM's actions with a small JSON body and parses the answer.
     *
     * @param action the ESM action to post
     * @param body   the request fields
     * @return the parsed response body
     * @throws IOException if an I/O error occurs during the request
     * @throws InterruptedException if the operation is interrupted while waiting for the response
     */
    private JsonNode postJson(String action, Map<String, ?> body) throws IOException, InterruptedException {
        String json = OBJECT_MAPPER.writeValueAsString(body);
        HttpResponse<String> response = httpClient.post(baseUrl + "/", json, "esm", action, requestHeaders(action, json));
        if (response.statusCode() / 100 != 2) {
            throw new EuclidServiceException("esm", action, response.statusCode(), response.body());
        }
        return OBJECT_MAPPER.readTree(response.body());
    }

    private static BucketStoppedResponse toBucketStoppedResponse(JsonNode node) {
        return new BucketStoppedResponse(textOrNull(node, "ern"), textOrNull(node, "name"),
                node.path("stopped").asBoolean(false), node.path("held").asLong(0), node.path("released").asLong(0));
    }

    private static BucketLifecycleResponse toBucketLifecycleResponse(JsonNode node) {
        List<LifecycleRule> rules = new ArrayList<>();
        for (JsonNode entry : node.path("rules")) {
            rules.add(new LifecycleRule(textOrNull(entry, "id"), textOrNull(entry, "prefix"),
                    entry.path("archiveAfterDays").asLong(0), entry.path("restoreDays").asLong(0),
                    entry.path("enabled").asBoolean(true)));
        }
        return new BucketLifecycleResponse(textOrNull(node, "ern"), textOrNull(node, "name"), rules);
    }

    private static ObjectLifecycleResponse toObjectLifecycleResponse(JsonNode node) {
        return new ObjectLifecycleResponse(textOrNull(node, "ern"), textOrNull(node, "bucketErn"),
                textOrNull(node, "key"), textOrNull(node, "lifecycleState"), textOrNull(node, "archivedAt"),
                textOrNull(node, "restoredAt"), textOrNull(node, "restoredUntil"), textOrNull(node, "archiveFile"));
    }

    /**
     * Maps an empty string to {@code null}, for the fields the server reports as "" rather than
     * omitting.
     *
     * @param value the value to map
     * @return the value, or {@code null} if it was null or empty
     */
    private static String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }

    private static GetObjectSizeResponse toGetObjectSizeResponse(JsonNode node) {
        return new GetObjectSizeResponse(textOrNull(node, "ern"), textOrNull(node, "bucketErn"),
                textOrNull(node, "key"), node.path("size").asLong(0));
    }

    /**
     * The expression for a regex overload, refused when it is null or empty.
     *
     * @param regex the expression keys are matched against
     * @return {@code regex}, unchanged
     * @throws IllegalArgumentException if {@code regex} is null or empty
     */
    private static String requireRegex(String regex) {
        // To the server an empty text means the whole bucket; a pattern that arrived empty - an
        // unset variable - must not turn into deleting or re-announcing everything.
        if (regex == null || regex.isEmpty()) {
            throw new IllegalArgumentException("regex is empty; use the prefix overload with an empty prefix to mean the whole bucket");
        }
        return regex;
    }

    /**
     * The match type to send for a bulk action - delete-objects, purge-bucket, touch-object - or
     * null to leave the field out, which the server reads as a key prefix.
     * <p>
     * A match type other than the plain prefix with no text is a pattern that went missing on the
     * way, and answering it with the whole bucket would act on what nobody named. The server refuses
     * it; this refuses it before the request is sent.
     *
     * @param text      the text keys are matched against
     * @param matchType the requested match type; null, empty or {@code "prefix"} for a key prefix
     * @return the match type to send, or null to send none
     * @throws IllegalArgumentException if a pattern match type comes with an empty text
     */
    private static String bulkMatchType(String text, String matchType) {
        if (matchType == null || matchType.isEmpty() || "prefix".equals(matchType)) {
            return null;
        }
        if (text == null || text.isEmpty()) {
            throw new IllegalArgumentException("matchType '" + matchType
                    + "' needs a non-empty prefix to match; leave matchType out to mean the whole bucket");
        }
        return matchType;
    }

    /**
     * Retrieves the text value of a specified field from a JsonNode, or returns null if the field is missing or its value is null.
     *
     * @param node the JsonNode to extract the field value from
     * @param field the name of the field to retrieve
     * @return the text value of the specified field, or null if the field is missing or its value is null
     */
    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
