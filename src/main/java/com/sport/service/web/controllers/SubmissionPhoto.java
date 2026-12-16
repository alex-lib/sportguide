package com.sport.service.web.controllers;

import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

final class SubmissionPhoto {
    private SubmissionPhoto() {}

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
