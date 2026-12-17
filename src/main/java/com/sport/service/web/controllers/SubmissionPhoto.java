package com.sport.service.web.controllers;

import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.MediaType;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

final class SubmissionPhoto {
    private SubmissionPhoto() {}

    static MediaType type(byte[] bytes) {
        if (bytes.length >= 8 && bytes[0] == (byte) 0x89 && bytes[1] == 'P') return MediaType.IMAGE_PNG;
        if (bytes.length >= 12 && bytes[0] == 'R' && bytes[8] == 'W' && bytes[11] == 'P') return MediaType.valueOf("image/webp");
        return MediaType.IMAGE_JPEG;
    }

    // The Mini App converts camera images to JPEG. Check dimensions before decoding.
    static byte[] read(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > 900_000) {
            throw new IllegalArgumentException("Выберите непустое фото до 900 КБ.");
        }
        try (var stream = new MemoryCacheImageInputStream(file.getInputStream())) {
            ImageReader reader = ImageIO.getImageReadersByFormatName("JPEG").next();
            try {
                reader.setInput(stream);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (Math.max(width, height) > 1920 || Math.max(width, height) > 20 * Math.min(width, height)) {
                    throw new IllegalArgumentException("Выберите другое фото с обычными пропорциями.");
                }
                var output = new ByteArrayOutputStream();
                if (!ImageIO.write(reader.read(0), "jpg", output)) throw new IOException();
                return output.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Не удалось прочитать фото. Выберите другое изображение.");
        }
    }
}
