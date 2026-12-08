package com.sport.service.bot.commands;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.methods.GetFile;
import org.telegram.telegrambots.meta.api.objects.File;
import org.telegram.telegrambots.meta.api.objects.PhotoSize;
import org.telegram.telegrambots.meta.bots.AbsSender;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.URL;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

class UtilMethodsTest {
    private static final String TOKEN = "test-secret-token";
    private static final String FILE_URL =
            "https://api.telegram.org/file/bot" + TOKEN + "/photos/large.jpg";
    private final AbsSender sender = mock(AbsSender.class);
    private final Logger logger = (Logger) LoggerFactory.getLogger(UtilMethods.class);

    @Test
    void downloadsLastAvailableSizeAndClosesStreamForSingleAndMultiplePhotos() throws Exception {
        prepareFile();
        PhotoSize small = photo("small", 90);
        PhotoSize large = photo("large", 1280);
        byte[] expected = new byte[20_000];
        for (int i = 0; i < expected.length; i++) expected[i] = (byte) i;
        for (List<PhotoSize> photos : List.of(List.of(large), List.of(small, large))) {
            clearInvocations(sender);
            InputStream stream = spy(new ByteArrayInputStream(expected));
            AtomicReference<String> requestedUrl = new AtomicReference<>();
            byte[] actual;
            try (var urls =
                    mockConstruction(
                            URL.class,
                            (url, context) -> {
                                requestedUrl.set((String) context.arguments().getFirst());
                                when(url.openStream()).thenReturn(stream);
                            })) {
                actual = UtilMethods.downloadPhoto(sender, photos, TOKEN);
            }
            assertArrayEquals(expected, actual);
            assertEquals(FILE_URL, requestedUrl.get());
            verify(stream).close();
            ArgumentCaptor<GetFile> request = ArgumentCaptor.forClass(GetFile.class);
            verify(sender).execute(request.capture());
            assertEquals("large", request.getValue().getFileId());
        }
    }

    @Test
    void rejectsMissingPhotosBeforeCallingTelegram() {
        assertThrows(
                IllegalArgumentException.class,
                () -> UtilMethods.downloadPhoto(sender, List.of(), TOKEN));
        assertThrows(
                IllegalArgumentException.class,
                () -> UtilMethods.downloadPhoto(sender, null, TOKEN));
        verifyNoInteractions(sender);
    }

    @Test
    void reportsTelegramFailureWithoutLeakingToken() throws Exception {
        when(sender.execute(any(GetFile.class))).thenThrow(new TelegramApiException(FILE_URL));
        assertSafeFailure(
                () -> UtilMethods.downloadPhoto(sender, List.of(photo("large", 1280)), TOKEN),
                "TelegramApiException");
    }

    @Test
    void reportsConnectionFailureWithoutLeakingToken() throws Exception {
        prepareFile();
        try (var urls =
                mockConstruction(
                        URL.class,
                        (url, context) ->
                                when(url.openStream()).thenThrow(new IOException(FILE_URL)))) {
            assertSafeFailure(
                    () -> UtilMethods.downloadPhoto(sender, List.of(photo("large", 1280)), TOKEN),
                    "IOException");
        }
    }

    @Test
    void closesStreamOnReadFailureWithoutLeakingToken() throws Exception {
        prepareFile();
        InputStream stream = mock(InputStream.class);
        when(stream.readAllBytes()).thenThrow(new IOException(FILE_URL));
        try (var urls =
                mockConstruction(
                        URL.class, (url, context) -> when(url.openStream()).thenReturn(stream))) {
            assertSafeFailure(
                    () -> UtilMethods.downloadPhoto(sender, List.of(photo("large", 1280)), TOKEN),
                    "IOException");
            verify(stream).close();
        }
    }

    private void assertSafeFailure(Executable download, String failureType) {
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            RuntimeException failure = assertThrows(RuntimeException.class, download);
            assertEquals("Failed to download photo: " + failureType, failure.getMessage());
            StringWriter trace = new StringWriter();
            failure.printStackTrace(new PrintWriter(trace));
            assertFalse(trace.toString().contains(TOKEN));
            assertTrue(
                    appender.list.stream()
                            .anyMatch(
                                    event ->
                                            event.getFormattedMessage()
                                                    .equals(
                                                            "Failed to download photo: "
                                                                    + failureType)));
            for (ILoggingEvent event : appender.list) {
                assertFalse(event.getFormattedMessage().contains(TOKEN));
                assertNull(event.getThrowableProxy());
            }
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    private void prepareFile() throws Exception {
        File file = new File();
        file.setFilePath("photos/large.jpg");
        when(sender.execute(any(GetFile.class))).thenReturn(file);
    }

    private PhotoSize photo(String id, int size) {
        PhotoSize photo = new PhotoSize();
        photo.setFileId(id);
        photo.setWidth(size);
        photo.setHeight(size);
        return photo;
    }
}
