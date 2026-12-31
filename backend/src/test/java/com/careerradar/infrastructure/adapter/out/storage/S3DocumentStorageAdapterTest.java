package com.careerradar.infrastructure.adapter.out.storage;

import com.careerradar.infrastructure.config.S3StorageProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class S3DocumentStorageAdapterTest {

    @Mock
    private S3Client s3Client;

    private S3DocumentStorageAdapter adapter;

    @BeforeEach
    void setUp() {
        S3StorageProperties properties = new S3StorageProperties(
                "http://localhost:9000",
                "us-east-1",
                "career-radar",
                "minio",
                "minio_pass",
                true
        );
        adapter = new S3DocumentStorageAdapter(s3Client, properties);
    }

    @Test
    void shouldStoreSnapshotJsonInConfiguredBucket() {
        String key = "snapshots/national_br/2026-03-16/abcdef.json";
        byte[] payload = "{\"title\":\"Java Dev\"}".getBytes(StandardCharsets.UTF_8);

        String storedKey = adapter.store(key, payload, "application/json");

        assertThat(storedKey).isEqualTo(key);
        ArgumentCaptor<PutObjectRequest> requestCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(requestCaptor.capture(), any(RequestBody.class));
        assertThat(requestCaptor.getValue().bucket()).isEqualTo("career-radar");
        assertThat(requestCaptor.getValue().key()).isEqualTo(key);
        assertThat(requestCaptor.getValue().contentType()).isEqualTo("application/json");
    }

    @Test
    void shouldRetrieveObjectBytesWhenPresent() {
        String key = "snapshots/international/2026-03-16/123456.json";
        byte[] payload = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
        when(s3Client.getObjectAsBytes(any(GetObjectRequest.class)))
                .thenReturn(ResponseBytes.fromByteArray(GetObjectResponse.builder().build(), payload));

        Optional<byte[]> retrieved = adapter.retrieve(key);

        assertThat(retrieved).isPresent();
        assertThat(new String(retrieved.get(), StandardCharsets.UTF_8)).isEqualTo("{\"ok\":true}");
    }

    @Test
    void shouldReturnEmptyOptionalWhenKeyDoesNotExist() {
        when(s3Client.getObjectAsBytes(any(GetObjectRequest.class)))
                .thenThrow(NoSuchKeyException.builder().message("Not found").build());

        assertThat(adapter.retrieve("snapshots/missing.json")).isEmpty();
    }
}
