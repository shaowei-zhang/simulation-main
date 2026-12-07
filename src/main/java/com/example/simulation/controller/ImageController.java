package com.example.simulation.controller;

import com.example.simulation.common.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 元件图片上传：图片文件落盘到 app.image-dir，数据库只保存文件名与访问地址。
 */
@CrossOrigin
@RestController
@RequestMapping("/api/images")
@Slf4j
public class ImageController {

    private static final long MAX_IMAGE_BYTES = 12L * 1024 * 1024;

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "png", "jpg", "jpeg", "webp", "gif", "bmp");

    private static final Map<String, String> MIME_BY_EXTENSION = Map.of(
            "png", "image/png",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "webp", "image/webp",
            "gif", "image/gif",
            "bmp", "image/bmp");

    private static final String URL_PREFIX = "/api/images/";

    @Value("${app.image-dir}")
    private String imageDir;

    /**
     * 上传元件图片，返回落盘后的文件名与可访问地址。
     */
    @PostMapping("/upload")
    public ApiResponse<?> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) Integer width,
            @RequestParam(required = false) Integer height) {
        if (file == null || file.isEmpty()) {
            return ApiResponse.error(400, "file 不能为空");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            return ApiResponse.error(400, "单张图片不能超过 12 MB");
        }

        String extension = extensionOf(file.getOriginalFilename());
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            return ApiResponse.error(400, "仅支持 PNG、JPEG、WebP、GIF 或 BMP 图片");
        }

        Path directory = Paths.get(imageDir).toAbsolutePath().normalize();
        String name = buildFileName(kind, extension);
        Path target = directory.resolve(name).normalize();
        if (!target.startsWith(directory)) {
            return ApiResponse.error(400, "文件名不合法");
        }

        try {
            Files.createDirectories(directory);
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            log.error("图片落盘失败：{}", target, e);
            return ApiResponse.error(500, "图片保存失败：" + e.getMessage());
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("name", name);
        data.put("url", URL_PREFIX + name);
        data.put("mime", MIME_BY_EXTENSION.get(extension));
        data.put("width", width);
        data.put("height", height);
        return ApiResponse.success("图片上传成功", data);
    }

    private static String extensionOf(String originalName) {
        if (!StringUtils.hasText(originalName)) {
            return "";
        }
        int dot = originalName.lastIndexOf('.');
        if (dot < 0 || dot == originalName.length() - 1) {
            return "";
        }
        return originalName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String buildFileName(String kind, String extension) {
        String base = kind == null ? "" : kind.trim().toLowerCase(Locale.ROOT);
        base = base.replaceAll("[^a-z0-9_-]", "");
        if (base.isEmpty()) {
            base = "icon";
        }
        if (base.length() > 60) {
            base = base.substring(0, 60);
        }
        String random = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return base + "-" + random + "." + extension;
    }
}
