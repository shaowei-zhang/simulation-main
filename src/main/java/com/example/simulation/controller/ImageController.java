package com.example.simulation.controller;

import com.example.simulation.common.ApiResponse;
import com.example.simulation.entity.ComponentImage;
import com.example.simulation.repository.ComponentImageRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 元件图片上传：图片正文写入 component_image 表，不再落盘。
 *
 * <p>改动原因见 {@code db/component_image.sql} 文件头。要点是图片地址在库里
 * 存在三份副本（{@code image_url}、{@code catalog_json.imageUrl}、
 * {@code catalog_json.icon.src}），把 base64 内联进地址会让目录接口体积翻三倍，
 * 所以正文单独成表，地址只保留一个短 URL。
 *
 * <p>同一张图重复上传会按 sha256 命中已有记录并复用，不会产生第二份。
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

    private final ComponentImageRepository componentImageRepository;

    public ImageController(ComponentImageRepository componentImageRepository) {
        this.componentImageRepository = componentImageRepository;
    }

    /**
     * 上传元件图片，返回入库后的主键与可访问地址。
     *
     * <p>{@code kind} / {@code version} 只作溯源记录，不参与唯一约束——
     * 内容哈希相同的图片无论来自哪个元件都复用同一条记录。
     */
    @PostMapping("/upload")
    public ApiResponse<?> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String version,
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

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            log.error("读取上传流失败：{}", file.getOriginalFilename(), e);
            return ApiResponse.error(500, "图片读取失败：" + e.getMessage());
        }
        if (bytes.length == 0) {
            return ApiResponse.error(400, "图片内容为空");
        }

        String sha256 = sha256Hex(bytes);
        ComponentImage existing = componentImageRepository.findBySha256(sha256);
        if (existing != null) {
            log.info("图片内容已存在（sha256={}），复用记录 id={}", sha256, existing.getId());
            return ApiResponse.success("图片已存在，复用已有记录", describe(existing));
        }

        ComponentImage entity = new ComponentImage();
        entity.setKind(trimToNull(kind));
        entity.setVersion(trimToNull(version));
        entity.setImageName(buildFileName(kind, extension));
        entity.setMime(MIME_BY_EXTENSION.get(extension));
        entity.setWidth(width);
        entity.setHeight(height);
        entity.setByteSize(bytes.length);
        entity.setSha256(sha256);
        entity.setImageData(bytes);
        entity.setCreatedAt(LocalDateTime.now());
        entity.setUpdatedAt(LocalDateTime.now());

        try {
            componentImageRepository.insert(entity);
        } catch (RuntimeException e) {
            // 并发上传同一张图时唯一索引会拦下后到的一次，重查即得已有记录。
            ComponentImage concurrent = componentImageRepository.findBySha256(sha256);
            if (concurrent != null) {
                return ApiResponse.success("图片已存在，复用已有记录", describe(concurrent));
            }
            log.error("图片入库失败：sha256={}", sha256, e);
            return ApiResponse.error(500, "图片保存失败：" + e.getMessage());
        }

        return ApiResponse.success("图片上传成功", describe(entity));
    }

    /** 返回给前端的结构与落盘时代保持一致，额外附带 id 便于溯源。 */
    private static Map<String, Object> describe(ComponentImage entity) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", entity.getId());
        data.put("name", entity.getImageName());
        data.put("url", ComponentImageRepository.buildUrl(entity.getId(), entity.getSha256()));
        data.put("mime", entity.getMime());
        data.put("width", entity.getWidth());
        data.put("height", entity.getHeight());
        data.put("byteSize", entity.getByteSize());
        return data;
    }

    private static String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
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

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 是 JRE 必备算法，走到这里说明运行环境异常
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
