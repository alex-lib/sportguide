package com.sport.service.configurations;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import io.minio.MinioClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

class MinioPhotoTransactionTest {
    private final Map<String, byte[]> objects = new ConcurrentHashMap<>();
    private HttpServer server;
    private MinioService storage;

    @BeforeEach
    void startLocalS3Stub() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/sportguide/", exchange -> {
            try (exchange) {
                String key = exchange.getRequestURI().getPath().substring("/sportguide/".length());
                switch (exchange.getRequestMethod()) {
                    case "PUT" -> {
                        objects.put(key, exchange.getRequestBody().readAllBytes());
                        exchange.getResponseHeaders().set("ETag", "\"example\"");
                        exchange.sendResponseHeaders(200, -1);
                    }
                    case "DELETE" -> {
                        objects.remove(key);
                        exchange.sendResponseHeaders(204, -1);
                    }
                    case "GET" -> {
                        byte[] data = objects.get(key);
                        if (data == null) exchange.sendResponseHeaders(404, -1);
                        else {
                            exchange.sendResponseHeaders(200, data.length);
                            exchange.getResponseBody().write(data);
                        }
                    }
                    default -> exchange.sendResponseHeaders(405, -1);
                }
            }
        });
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        storage = new MinioService(MinioClient.builder().endpoint(url).region("us-east-1")
                .credentials("local-test", "local-test").build());
        ReflectionTestUtils.setField(storage, "bucket", "sportguide");
        ReflectionTestUtils.setField(storage, "minioUrl", url);
        objects.put("coaches/old.jpg", new byte[]{1, 2});
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void stop() {
        TransactionSynchronizationManager.clearSynchronization();
        server.stop(0);
    }

    @Test
    void commitRemovesOnlyPreviousPhotoAndSupportsBothPublicUrlAndKey() {
        String newKey = storage.uploadFileBytes("coaches/new.jpg", new byte[]{3, 4}, "image/jpeg");
        String oldUrl = "http://" + storage.getFileUrl("coaches/old.jpg");
        storage.deleteFile(oldUrl);
        assertThat(storage.getFile(oldUrl)).containsExactly(1, 2);
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
        assertThat(objects).containsOnlyKeys(newKey);
        assertThat(storage.getFile(newKey)).containsExactly(3, 4);
    }

    @Test
    void rollbackKeepsTheOriginalAndRemovesTheReplacement() {
        storage.uploadFileBytes("coaches/new.jpg", new byte[]{3, 4}, "image/jpeg");
        storage.deleteFile(storage.getFileUrl("coaches/old.jpg"));
        assertThat(objects).hasSize(2);
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        assertThat(objects).containsOnlyKeys("coaches/old.jpg");
    }
}
