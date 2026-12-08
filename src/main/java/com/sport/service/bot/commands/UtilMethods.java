package com.sport.service.bot.commands;

import lombok.extern.slf4j.Slf4j;

import org.telegram.telegrambots.meta.api.methods.GetFile;
import org.telegram.telegrambots.meta.api.objects.File;
import org.telegram.telegrambots.meta.api.objects.PhotoSize;
import org.telegram.telegrambots.meta.bots.AbsSender;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.List;

@Slf4j
public class UtilMethods {

    public static byte[] downloadPhoto(AbsSender absSender, List<PhotoSize> photos, String botToken) {
        if (photos == null || photos.isEmpty()) {
            throw new IllegalArgumentException("Photo sizes must not be empty");
        }
        PhotoSize bestPhoto = photos.getLast();
        log.info(
                "Processing photo: {} sizes available, selected size: {}x{}, file size: {} bytes",
                photos.size(),
                bestPhoto.getWidth(),
                bestPhoto.getHeight(),
                bestPhoto.getFileSize());
        return downloadPhotoByFileId(absSender, bestPhoto.getFileId(), botToken);
    }

    private static byte[] downloadPhotoByFileId(AbsSender absSender, String fileId, String botToken) {
        GetFile getFileMethod = new GetFile();
        getFileMethod.setFileId(fileId);
        try {
            File file = absSender.execute(getFileMethod);
            String fileUrl = "https://api.telegram.org/file/bot" + botToken + "/" + file.getFilePath();
            try (InputStream inputStream = new URL(fileUrl).openStream()) {
                byte[] result = inputStream.readAllBytes();
                log.info("Successfully downloaded photo: {} bytes", result.length);
                return result;
            }
        } catch (TelegramApiException | IOException e) {
            String failureType = e.getClass().getSimpleName();
            log.error("Failed to download photo: {}", failureType);
            throw new RuntimeException("Failed to download photo: " + failureType);
        }
    }
}
