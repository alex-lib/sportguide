package com.sport.service.bot.commands;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.telegram.telegrambots.meta.api.objects.PhotoSize;
import org.telegram.telegrambots.meta.bots.AbsSender;

import java.util.List;

class UtilMethodsTest {
    private final AbsSender sender = mock(AbsSender.class);

    @Test
    void downloadsLastAvailableSizeForSingleAndMultiplePhotos() {
        PhotoSize small = photo("small", 90);
        PhotoSize large = photo("large", 1280);
        for (List<PhotoSize> photos : List.of(List.of(large), List.of(small, large))) {
            byte[] expected = {1, 2, 3};
            try (var download = mockStatic(UtilMethods.class)) {
                download.when(() -> UtilMethods.downloadPhoto(sender, "large", "test-token"))
                        .thenReturn(expected);
                download.when(() -> UtilMethods.downloadPhoto(sender, photos, "test-token"))
                        .thenCallRealMethod();

                assertArrayEquals(
                        expected, UtilMethods.downloadPhoto(sender, photos, "test-token"));
                download.verify(() -> UtilMethods.downloadPhoto(sender, "large", "test-token"));
            }
        }
        verifyNoInteractions(sender);
    }

    @Test
    void rejectsMissingPhotosBeforeCallingTelegram() {
        assertThrows(
                IllegalArgumentException.class,
                () -> UtilMethods.downloadPhoto(sender, List.of(), "test-token"));
        assertThrows(
                IllegalArgumentException.class,
                () -> UtilMethods.downloadPhoto(sender, (List<PhotoSize>) null, "test-token"));
        verifyNoInteractions(sender);
    }

    @Test
    void propagatesDownloadFailureToCommand() {
        List<PhotoSize> photos = List.of(photo("large", 1280));
        RuntimeException failure = new RuntimeException("Download failed");
        try (var download = mockStatic(UtilMethods.class)) {
            download.when(() -> UtilMethods.downloadPhoto(sender, "large", "test-token"))
                    .thenThrow(failure);
            download.when(() -> UtilMethods.downloadPhoto(sender, photos, "test-token"))
                    .thenCallRealMethod();
            assertSame(
                    failure,
                    assertThrows(
                            RuntimeException.class,
                            () -> UtilMethods.downloadPhoto(sender, photos, "test-token")));
        }
    }

    private PhotoSize photo(String id, int size) {
        PhotoSize photo = new PhotoSize();
        photo.setFileId(id);
        photo.setWidth(size);
        photo.setHeight(size);
        return photo;
    }
}
