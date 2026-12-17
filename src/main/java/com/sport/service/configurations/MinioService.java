package com.sport.service.configurations;

import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class MinioService {
    private final MinioClient minioClient;

    @Value("${app.minio.bucket}")
    private String bucket;

    @Value("${app.minio.url}")
    private String minioUrl;

    public String uploadFile(String objectName, MultipartFile file) {
        try (InputStream inputStream = file.getInputStream()) {
            minioClient.putObject(
                    PutObjectArgs.builder().bucket(bucket).object(objectName).stream(
                                    inputStream, file.getSize(), -1)
                            .contentType(file.getContentType())
                            .build());
            cleanupOnRollback(objectName);
            return objectName;
        } catch (Exception e) {
            log.error("Failed to upload file to MinIO: {}", e.getMessage());
            throw new RuntimeException("Failed to upload file to storage", e);
        }
    }

    private String objectKey(String value) {
        String withoutScheme = value.replaceFirst("^https?://", "");
        String prefix = getFileUrl("");
        return withoutScheme.startsWith(prefix) ? withoutScheme.substring(prefix.length()) : value;
    }

    public byte[] getFile(String objectName) {
        try (InputStream stream =
                minioClient.getObject(
                        GetObjectArgs.builder()
                                .bucket(bucket)
                                .object(objectKey(objectName))
                                .build())) {
            return stream.readAllBytes();
        } catch (Exception e) {
            log.error("Failed to get file from MinIO: {}", e.getMessage());
            throw new RuntimeException("Failed to get file", e);
        }
    }

    public String uploadFileBytes(String objectName, byte[] data, String contentType) {
        try (InputStream inputStream = new ByteArrayInputStream(data)) {
            minioClient.putObject(
                    PutObjectArgs.builder().bucket(bucket).object(objectName).stream(
                                    inputStream, data.length, -1)
                            .contentType(contentType)
                            .build());
            cleanupOnRollback(objectName);
            return objectName;
        } catch (Exception e) {
            log.error("Failed to upload file to MinIO: {}", e.getMessage());
            throw new RuntimeException("Failed to upload file to storage", e);
        }
    }

    public String getFileUrl(String objectName) {
        return String.format(
                "%s/%s/%s",
                minioUrl.replaceFirst("http://", "").replaceFirst("https://", ""),
                bucket,
                objectName);
    }

    // New objects have unique keys. Keep the previous photo readable until the database commit succeeds.
    private void cleanupOnRollback(String key) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) remove(key);
            }
        });
    }

    public void deleteFile(String objectName) {
        if (objectName == null || objectName.isBlank()) return;
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            remove(objectName);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                remove(objectName);
            }
        });
    }

    private void remove(String objectName) {
        try {
            minioClient.removeObject(
                    RemoveObjectArgs.builder()
                            .bucket(bucket)
                            .object(objectKey(objectName))
                            .build());
        } catch (Exception e) {
            log.error("Failed to delete file from MinIO: {}", e.getMessage());
        }
    }

    public String getPresignedObjectUrl(String objectName) {
        try {
            return minioClient.getPresignedObjectUrl(
                    io.minio.GetPresignedObjectUrlArgs.builder()
                            .method(io.minio.http.Method.GET)
                            .bucket(bucket)
                            .object(objectName)
                            .expiry(24, TimeUnit.HOURS)
                            .build());
        } catch (Exception e) {
            log.error("Failed to get presigned URL for {}: {}", objectName, e.getMessage());
            return null;
        }
    }
}
