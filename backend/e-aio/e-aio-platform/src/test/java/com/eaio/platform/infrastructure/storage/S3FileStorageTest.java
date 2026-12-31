package com.eaio.platform.infrastructure.storage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

import com.eaio.common.exception.SystemException;
import com.eaio.platform.domain.file.FileMetaFile;
import io.minio.GetObjectArgs;
import io.minio.GetObjectResponse;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.errors.ErrorResponseException;
import io.minio.http.Method;
import io.minio.messages.ErrorResponse;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okhttp3.Request;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class S3FileStorageTest {

    private static final String BUCKET = "eaio-files";
    private static final String KEY = "files/2026/12/31/42.txt";

    @Mock
    private MinioClient client;

    private S3FileStorage storage;

    @BeforeEach
    void setUp() {
        storage = new S3FileStorage(client,
                new FileStorageConfig.S3Properties("http://localhost:9000", BUCKET, "ak", "sk", null, null));
    }

    @Test
    void typeIsS3() {
        assertEquals("S3", storage.type());
    }

    @Test
    void storeStreamsToUtcDatedKeyAndOmitsBlankExtension() throws Exception {
        byte[] bytes = "hello s3".getBytes(StandardCharsets.UTF_8);
        ArgumentCaptor<PutObjectArgs> captor = ArgumentCaptor.forClass(PutObjectArgs.class);
        when(client.putObject(captor.capture())).thenReturn(null);

        storage.store(new ByteArrayInputStream(bytes),
                new StoredFileMeta(42L, "txt", "text/plain", Instant.parse("2026-12-31T23:30:00Z"),
                        bytes.length));

        PutObjectArgs args = captor.getValue();
        assertEquals(BUCKET, args.bucket());
        assertEquals(KEY, args.object());
        assertEquals("text/plain", args.contentType());
        assertArrayEquals(bytes, args.stream().readAllBytes());

        storage.store(new ByteArrayInputStream(bytes),
                new StoredFileMeta(43L, "  ", null, Instant.parse("2026-12-31T23:30:00Z"),
                        bytes.length));
        assertEquals("files/2026/12/31/43", captor.getValue().object());
    }

    @Test
    void openDeleteAndExistsUseSdk() throws Exception {
        byte[] bytes = "payload".getBytes(StandardCharsets.UTF_8);
        when(client.getObject(any(GetObjectArgs.class))).thenReturn(
                new GetObjectResponse(okhttp3.Headers.of(), BUCKET, "us-east-1", KEY, new ByteArrayInputStream(bytes)));
        try (InputStream opened = storage.open(KEY)) {
            assertArrayEquals(bytes, opened.readAllBytes());
        }
        ArgumentCaptor<GetObjectArgs> getCaptor = ArgumentCaptor.forClass(GetObjectArgs.class);
        verify(client).getObject(getCaptor.capture());
        assertEquals(BUCKET, getCaptor.getValue().bucket());
        assertEquals(KEY, getCaptor.getValue().object());

        when(client.statObject(any(StatObjectArgs.class))).thenReturn(null);
        assertTrue(storage.exists(KEY));

        storage.delete(KEY);
        ArgumentCaptor<RemoveObjectArgs> removeCaptor = ArgumentCaptor.forClass(RemoveObjectArgs.class);
        verify(client).removeObject(removeCaptor.capture());
        assertEquals(BUCKET, removeCaptor.getValue().bucket());
        assertEquals(KEY, removeCaptor.getValue().object());
    }

    @Test
    void existsReturnsFalseOnlyOn404AndHidesSdkDetailsOnOtherErrors() throws Exception {
        when(client.statObject(any(StatObjectArgs.class)))
                .thenThrow(errorResponse(404))
                .thenThrow(errorResponse(500));
        assertFalse(storage.exists(KEY));
        SystemException error = assertThrows(SystemException.class, () -> storage.exists(KEY));
        assertFalse(error.getMessage().contains("minio"));
    }

    @Test
    void presignGetUsesGetObjectMethodAndNormalizedTtl() throws Exception {
        AtomicReference<GetPresignedObjectUrlArgs> argsRef = new AtomicReference<>();
        when(client.getPresignedObjectUrl(any(GetPresignedObjectUrlArgs.class))).thenAnswer(invocation -> {
            argsRef.set(invocation.getArgument(0));
            return "http://localhost:9000/" + BUCKET + "/" + KEY + "?X-Amz-Signature=abc";
        });
        FileMetaFile row = new FileMetaFile();
        row.setId(42L);
        row.setStorageType("S3");
        row.setStoragePath(KEY);

        assertEquals("http://localhost:9000/" + BUCKET + "/" + KEY + "?X-Amz-Signature=abc",
                storage.presignGet(row, 0).url());
        assertEquals(Method.GET, argsRef.get().method());
        assertEquals(BUCKET, argsRef.get().bucket());
        assertEquals(KEY, argsRef.get().object());
        assertEquals(FilePresignTokenService.DEFAULT_EXPIRE_SECONDS, argsRef.get().expiry());
    }

    @Test
    void sdkFailuresBecomeGenericSystemException() throws Exception {
        when(client.getObject(any(GetObjectArgs.class))).thenThrow(errorResponse(500));
        SystemException error = assertThrows(SystemException.class, () -> storage.open(KEY));
        assertFalse(error.getMessage().toLowerCase().contains("minio"));
        assertFalse(error.getMessage().contains("500"));
    }

    private static ErrorResponseException errorResponse(int status) throws IOException {
        Response response = new Response.Builder()
                .request(new Request.Builder().url("http://localhost:9000/" + BUCKET + "/" + KEY).build())
                .protocol(okhttp3.Protocol.HTTP_1_1)
                .code(status)
                .message("error")
                .body(ResponseBody.create("", okhttp3.MediaType.parse("application/xml")))
                .build();
        return new ErrorResponseException(new ErrorResponse(), response, "us-east-1");
    }
}
