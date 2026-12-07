package com.example.simulation.controller;

import com.example.simulation.common.ApiResponse;
import com.example.simulation.service.TopologyService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 元件 SVG 上传与元件图标库接口。
 *
 * <p>前端流程：用户在 HTML 工具中上传 SVG 文件，工具为其补充属性与端点信息后，
 * 通过本控制器把加工结果写入 component_catalog 表；展示页面再通过分组接口获取图标列表。</p>
 */
@CrossOrigin
@RestController
@RequestMapping("/api/component-catalog")
@RequiredArgsConstructor
public class UploadSvgController {

    /**
     * kind 规则：小写字母开头，可包含小写字母、数字、-、_，最长 100。
     */
    private static final Pattern KIND_PATTERN = Pattern.compile("^[a-z][a-z0-9_-]{0,99}$");

    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_CATEGORY_LENGTH = 100;
    private static final int MAX_DESCRIPTION_LENGTH = 255;

    private final TopologyService topologyService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 上传（新增或更新）一个元件到 component_catalog。
     *
     * <p>请求方式：POST，Content-Type: multipart/form-data</p>
     *
     * <p>表单参数：</p>
     * <ul>
     *   <li>kind        必填，元件唯一编码，例如 boiler（小写字母开头，可含数字、-、_）</li>
     *   <li>name        必填，元件显示名称，例如 锅炉</li>
     *   <li>category    必填，分类编码：thermal / electric / power-line / pipeline</li>
     *   <li>description 可选，元件描述，最长 255</li>
     *   <li>catalog     可选，HTML 工具加工后的 JSON 字符串，结构见下方示例</li>
     *   <li>endpoints   可选，端点 JSON 数组字符串，存在时覆盖 catalog.endpoints</li>
     *   <li>attributes  可选，属性 JSON 对象字符串，存在时合并进 catalog.attributes</li>
     *   <li>file        可选，HTML 工具导出的 .svg 或 .json 文件；catalog 为空时读取该文件</li>
     *   <li>overwrite   可选，默认 true；传 false 且 kind 已存在时返回 409</li>
     * </ul>
     *
     * <p>catalog JSON 示例：</p>
     * <pre>
     * {
     *   "id": "boiler",
     *   "name": "锅炉",
     *   "category": "thermal",
     *   "viewBox": "0 0 64 64",
     *   "svg": "&lt;svg viewBox=\"0 0 64 64\"&gt;...&lt;/svg&gt;",
     *   "attributes": { "type": "device", "primaryColor": "#FF6B35" },
     *   "endpoints": [
     *     { "id": "in", "label": "进水口", "type": "inlet", "x": 32, "y": 60, "direction": "down" }
     *   ]
     * }
     * </pre>
     *
     * <p>说明：endpoints 的坐标与 viewBox 使用同一坐标系（默认 0 0 64 64）；
     * catalog 与 file 至少提供一个，同时存在时以 catalog 为准。</p>
     */
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<?> uploadComponent(
            @RequestParam String kind,
            @RequestParam String name,
            @RequestParam String category,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String catalog,
            @RequestParam(required = false) String endpoints,
            @RequestParam(required = false) String attributes,
            @RequestParam(required = false) String version,
            @RequestParam(required = false) MultipartFile file,
            @RequestParam(defaultValue = "true") boolean overwrite) {

        String resolvedKind = trim(kind);
        String resolvedName = trim(name);
        String resolvedCategory = trim(category);
        String resolvedDescription = trim(description);
        String resolvedVersion = trim(version);

        if (!StringUtils.hasText(resolvedKind) || !KIND_PATTERN.matcher(resolvedKind).matches()) {
            return ApiResponse.error(400, "kind 必填，且需以小写字母开头，只能包含小写字母、数字、- 或 _");
        }
        if (!StringUtils.hasText(resolvedName)) {
            return ApiResponse.error(400, "name 不能为空");
        }
        if (resolvedName.length() > MAX_NAME_LENGTH) {
            return ApiResponse.error(400, "name 长度不能超过 " + MAX_NAME_LENGTH);
        }
        if (!StringUtils.hasText(resolvedCategory)) {
            return ApiResponse.error(400, "category 不能为空");
        }
        if (resolvedCategory.length() > MAX_CATEGORY_LENGTH) {
            return ApiResponse.error(400, "category 长度不能超过 " + MAX_CATEGORY_LENGTH);
        }
        if (resolvedDescription != null && resolvedDescription.length() > MAX_DESCRIPTION_LENGTH) {
            return ApiResponse.error(400, "description 长度不能超过 " + MAX_DESCRIPTION_LENGTH);
        }
        if (!overwrite && topologyService.componentExists(
                resolvedKind,
                StringUtils.hasText(resolvedVersion) ? resolvedVersion : "版本1")) {
            return ApiResponse.error(409, "元件 " + resolvedKind + " 已存在");
        }

        Map<String, Object> catalogData;
        if (StringUtils.hasText(catalog)) {
            Map<String, Object> parsed = parseObject(catalog);
            if (parsed == null) {
                return ApiResponse.error(400, "catalog 必须是合法的 JSON 对象");
            }
            Object nested = parsed.get("catalogJson");
            catalogData = nested instanceof Map
                    ? new LinkedHashMap<>(castObjectMap(nested))
                    : new LinkedHashMap<>(parsed);
        } else if (file != null && !file.isEmpty()) {
            try {
                catalogData = readUploadedFile(file);
            } catch (IllegalArgumentException e) {
                return ApiResponse.error(400, e.getMessage());
            }
        } else {
            return ApiResponse.error(400, "catalog 与 file 至少提供一个");
        }

        if (StringUtils.hasText(endpoints)) {
            List<?> parsed = parseArray(endpoints);
            if (parsed == null) {
                return ApiResponse.error(400, "endpoints 必须是合法的 JSON 数组");
            }
            catalogData.put("endpoints", parsed);
        }

        if (StringUtils.hasText(attributes)) {
            Map<String, Object> parsed = parseObject(attributes);
            if (parsed == null) {
                return ApiResponse.error(400, "attributes 必须是合法的 JSON 对象");
            }
            Map<String, Object> merged = new LinkedHashMap<>();
            Object existing = catalogData.get("attributes");
            if (existing instanceof Map) {
                merged.putAll(castObjectMap(existing));
            }
            merged.putAll(parsed);
            catalogData.put("attributes", merged);
        }

        catalogData.putIfAbsent("viewBox", "0 0 64 64");
        catalogData.putIfAbsent("attributes", new LinkedHashMap<String, Object>());
        catalogData.putIfAbsent("endpoints", new ArrayList<>());
        catalogData.put("id", resolvedKind);
        catalogData.put("name", resolvedName);
        catalogData.put("category", resolvedCategory);
        if (StringUtils.hasText(resolvedDescription)) {
            catalogData.put("description", resolvedDescription);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("catalogJson", catalogData);
        payload.put("name", resolvedName);
        payload.put("category", resolvedCategory);
        if (StringUtils.hasText(resolvedVersion)) {
            payload.put("version", resolvedVersion);
        }
        if (StringUtils.hasText(resolvedDescription)) {
            payload.put("description", resolvedDescription);
        }

        Map<String, Object> result = topologyService.saveComponentCatalog(resolvedKind, payload);
        if ("error".equals(result.get("status"))) {
            int statusCode = "DUPLICATE_NAME".equals(result.get("code")) ? 409 : 500;
            return ApiResponse.error(statusCode, String.valueOf(result.getOrDefault("message", "元件保存失败")));
        }

        String savedKind = String.valueOf(result.getOrDefault("kind", resolvedKind));
        catalogData.put("id", savedKind);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("kind", savedKind);
        data.put("name", resolvedName);
        data.put("category", resolvedCategory);
        data.put("catalog", catalogData);
        return ApiResponse.success("元件保存成功", data);
    }

    /**
     * 元件图标库列表，按 category 字段分组，供前端展示。
     *
     * <p>请求方式：GET /api/component-catalog/grouped</p>
     *
     * <p>返回 data 结构：</p>
     * <pre>
     * [
     *   {
     *     "category": "thermal",
     *     "categoryName": "热能设备",
     *     "count": 1,
     *     "components": [
     *       {
     *         "kind": "boiler",
     *         "name": "锅炉",
     *         "category": "thermal",
     *         "description": "立式圆柱形锅炉",
     *         "updatedAt": "2026-11-11T10:00:00",
     *         "catalog": { "svg": "&lt;svg ...&gt;...&lt;/svg&gt;", "attributes": {}, "endpoints": [] },
     *         "catalogJson": { "svg": "&lt;svg ...&gt;...&lt;/svg&gt;", "attributes": {}, "endpoints": [] },
     *         "svg": "&lt;svg ...&gt;...&lt;/svg&gt;"
     *       }
     *     ]
     *   }
     * ]
     * </pre>
     *
     * <p>前端渲染图标：直接使用 component.svg，或 component.catalog.svg；
     * catalogJson 与 catalog 内容一致，保留用于兼容旧前端。</p>
     */
    @GetMapping("/grouped")
    public ApiResponse<?> getGroupedCatalog(@RequestParam(required = false) String version) {
        return ApiResponse.success(topologyService.getComponentCatalogGrouped(version));
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private Map<String, Object> parseObject(String json) {
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    private List<?> parseArray(String json) {
        try {
            return objectMapper.readValue(json, List.class);
        } catch (JsonProcessingException e) {
            return null;
        }

    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castObjectMap(Object value) {
        return (Map<String, Object>) value;
    }

    private Map<String, Object> readUploadedFile(MultipartFile file) {
        String originalName = file.getOriginalFilename() == null
                ? ""
                : file.getOriginalFilename().toLowerCase(Locale.ROOT);

        String content;
        try {
            content = new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalArgumentException("读取上传文件失败");
        }

        if (!content.isEmpty() && content.charAt(0) == '\uFEFF') {
            content = content.substring(1);
        }
        content = content.trim();
        if (content.isEmpty()) {
            throw new IllegalArgumentException("上传文件内容为空");
        }

        Map<String, Object> result = new LinkedHashMap<>();
        if (originalName.endsWith(".json")) {
            Map<String, Object> parsed = parseObject(content);
            if (parsed == null) {
                throw new IllegalArgumentException("上传的 JSON 文件内容不合法");
            }
            result.putAll(parsed);
            return result;
        }

        if (!content.contains("<svg")) {
            throw new IllegalArgumentException("上传的 SVG 文件内容不合法");
        }
        result.put("viewBox", "0 0 64 64");
        result.put("svg", content);
        return result;
    }
}
