package com.example.simulation.service;

import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.example.simulation.entity.*;
import com.example.simulation.repository.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class TopologyService {

    private static final List<String> COMPONENT_CATEGORY_ORDER = List.of(
            "source", "renewable", "storage", "transformer", "busbar", "switching",
            "protection", "measurement", "control", "motor-control", "compensation",
            "grounding", "passive", "load", "instrument-transformer", "fault",
            "thermal", "thermal-equipment", "electric", "power-line", "pipeline",
            "simulation-device", "uncategorized"
    );

    private static final Map<String, String> COMPONENT_CATEGORY_NAMES;

    static {
        Map<String, String> names = new LinkedHashMap<>();
        names.put("source", "电源");
        names.put("renewable", "新能源");
        names.put("storage", "储能");
        names.put("transformer", "变压器");
        names.put("busbar", "母线");
        names.put("switching", "开关设备");
        names.put("protection", "保护装置");
        names.put("measurement", "测量仪表");
        names.put("control", "控制设备");
        names.put("motor-control", "电机控制");
        names.put("compensation", "补偿装置");
        names.put("grounding", "接地装置");
        names.put("passive", "无源元件");
        names.put("load", "负荷");
        names.put("instrument-transformer", "仪用互感器");
        names.put("fault", "故障设备");
        names.put("thermal", "热能设备");
        names.put("thermal-equipment", "热能设备");
        names.put("electric", "电能设备");
        names.put("power-line", "电力线路");
        names.put("pipeline", "管道");
        names.put("simulation-device", "仿真设备");
        names.put("uncategorized", "未分类");
        COMPONENT_CATEGORY_NAMES = names;
    }

    private final TopologyDocumentRepository topologyDocumentRepository;
    private final TopologyDocumentHisRepository topologyDocumentHisRepository;
    private final ComponentCatalogRepository componentCatalogRepository;
    private final ComponentImageRepository componentImageRepository;
    private final PackagedTopologyRepository packagedTopologyRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public Map<String, Object> getRealtimeSnapshot(String campus) {
        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, Object> diagram = getCurrentDiagram(campus);
        TopologyDocument current = findCurrentTopology(campus);
        result.put("id", current.getId());
        result.put("type", current.getType());
        result.put("diagram", diagram);
        result.put("topologyName", current == null ? "" : current.getName());
        result.put("generatedAt", LocalDateTime.now());
        return result;
    }

    public List<Map<String, Object>> getTopologyCatalog(String campus) {
        List<TopologyDocument> entities;
        if (campus == null || campus.trim().isEmpty()) {
            entities = topologyDocumentRepository.findAllByOrderByNameAsc();
        } else {
            entities = topologyDocumentRepository.findAllByCampusOrderByNameAsc(campus.trim());
        }
        return entities.stream()
                .map(this::toTopologySummary)
                .toList();
    }

    public List<Map<String, Object>> getComponentCatalog() {
        return getComponentCatalog(ComponentCatalogRepository.DEFAULT_VERSION);
    }

    /**
     * 按版本返回元件目录：优先取选中版本，缺失的元件回退到默认版本，
     * 保证切换版本后画布上不会出现空白元件。
     */
    public List<Map<String, Object>> getComponentCatalog(String version) {
        String resolvedVersion = normalizeComponentVersion(version);
        Map<String, ComponentCatalog> byKind = new LinkedHashMap<>();
        for (ComponentCatalog entity : componentCatalogRepository.findAllByVersionOrderByKindAsc(resolvedVersion)) {
            byKind.put(componentKindKey(entity), entity);
        }
        List<ComponentCatalog> merged = new ArrayList<>(byKind.values());
        merged.sort(Comparator.comparing(entity -> entity.getKind() == null ? "" : entity.getKind()));
        // 不再打印整份目录：这里的 toString 会带着全部 SVG 走一遍序列化，
        // 目录越大越慢，且每次请求都往 stdout 刷一遍全量数据。
        return merged.stream().map(this::toComponentCatalogMap).toList();
    }

    /** 元件目录中已存在的全部版本，默认版本排在最前。 */
    public List<String> getComponentVersions() {
        List<String> versions = new ArrayList<>(componentCatalogRepository.findDistinctVersions());
        if (versions.isEmpty()) {
            versions.add(ComponentCatalogRepository.DEFAULT_VERSION);
        }
        versions.sort(Comparator.comparingInt(this::componentVersionRank)
                .thenComparing(Comparator.naturalOrder()));
        return versions;
    }

    public List<Map<String, Object>> getPackagedTopologyCatalog() {
        return packagedTopologyRepository.findAllByOrderByNameAsc().stream()
                .map(this::toPackagedTopologyMap)
                .toList();
    }

    public Map<String, Object> savePackagedTopology(Map<String, Object> payload) {
        String name = sanitizeNameFromPayload(payload == null ? null : payload.get("name"));
        if (name.isBlank()) {
            return Map.of("status", "error", "message", "name is required");
        }

        Object entry = payload == null ? null : payload.get("entry");
        if (entry == null) {
            return Map.of("status", "error", "message", "entry is required");
        }

        String entryJson;
        try {
            entryJson = objectMapper.writeValueAsString(entry);
        } catch (JsonProcessingException e) {
            return Map.of("status", "error", "message", "invalid entry json");
        }

        PackagedTopology entity = packagedTopologyRepository.findByName(name)
                .orElseGet(() -> {
                    PackagedTopology item = new PackagedTopology();
                    item.setName(name);
                    return item;
                });

        entity.setName(name);
        entity.setDescription(firstNonBlank(stringValue(payload.get("description")), entity.getDescription(), "Saved packaged topology"));
        entity.setEntryJson(entryJson);
        Object documentId = payload.get("topologyDocumentId") != null
                ? payload.get("topologyDocumentId")
                : payload.get("documentId");
        if (documentId != null) {
            entity.setTopologyDocumentId(longValue(documentId));
        }
        entity.setUpdatedAt(LocalDateTime.now());
        if (entity.getId() == null) {
            packagedTopologyRepository.insert(entity);
        } else {
            packagedTopologyRepository.updateById(entity);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "ok");
        result.put("name", entity.getName());
        result.put("updatedAt", entity.getUpdatedAt());
        return result;
    }

    public Map<String, Object> deletePackagedTopology(String name) {
        String resolvedName = sanitizeNameValue(name);
        if (resolvedName.isBlank()) {
            return Map.of("status", "error", "message", "Name is required");
        }

        PackagedTopology entity = packagedTopologyRepository.findByName(resolvedName).orElse(null);
        if (entity == null) {
            return Map.of("status", "error", "message", "Packaged topology not found");
        }

        packagedTopologyRepository.deleteById(entity.getId());
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("status", "ok");
        response.put("deleted", true);
        response.put("name", resolvedName);
        return response;
    }

    public Map<String, Object> getComponentByKind(String kind) {
        return getComponentByKind(kind, null);
    }

    public Map<String, Object> getComponentByKind(String kind, String version) {
        String resolved = normalizeKind(kind);
        if (resolved.isEmpty()) {
            return Map.of("status", "error", "message", "kind is required");
        }

        String resolvedVersion = normalizeComponentVersion(version);
        Optional<ComponentCatalog> found =
                componentCatalogRepository.findByKindAndVersion(resolved, resolvedVersion);
        if (found.isEmpty() && !ComponentCatalogRepository.DEFAULT_VERSION.equals(resolvedVersion)) {
            found = componentCatalogRepository.findByKindAndVersion(
                    resolved, ComponentCatalogRepository.DEFAULT_VERSION);
        }

        return found.map(this::toComponentCatalogMap)
                .orElse(Map.of("status", "not_found", "kind", resolved, "version", resolvedVersion));
    }

    /**
     * 新增或修改元件定义（在线维护入口）。
     * payload 可直接是元件目录 JSON，也可用 catalogJson 包裹；kind 以路径参数为准。
     */
    public Map<String, Object> saveComponentCatalog(String kind, Map<String, Object> payload) {
        String resolved = normalizeKind(kind);
        if (resolved.isEmpty()) {
            return Map.of("status", "error", "message", "kind is required");
        }

        Map<String, Object> meta = payload == null ? Map.of() : payload;
        Object raw = meta.get("catalogJson");
        if (raw == null) {
            raw = payload;
        }
        if (!(raw instanceof Map)) {
            return Map.of("status", "error", "message", "catalogJson must be an object");
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> catalogJson = new LinkedHashMap<>((Map<String, Object>) raw);
        catalogJson.put("id", resolved);

        // 版本从 payload 或 catalogJson 读取；未指定时写入默认版本。
        String version = normalizeComponentVersion(firstNonBlank(
                stringValue(meta.get("version")),
                stringValue(catalogJson.get("version"))));
        catalogJson.put("version", version);

        // 行级列是权威值：先定稿，再回写进 catalogJson，最后统一序列化。
        // 旧实现只回写 id / version，漏掉了 name / category / description，
        // 于是同一元件的两份数据从第一次保存起就分叉：表列改了、JSON 不变，
        // 而前端读 JSON 的那条路径永远看到旧名字。
        String name = firstNonBlank(
                stringValue(meta.get("name")),
                stringValue(catalogJson.get("name")),
                resolved);
        String category = firstNonBlank(
                stringValue(meta.get("category")),
                stringValue(catalogJson.get("category")),
                "custom");
        String description = firstNonBlank(
                stringValue(meta.get("description")),
                stringValue(catalogJson.get("description")),
                "");
        catalogJson.put("name", name);
        catalogJson.put("category", category);
        if (description != null) {
            catalogJson.put("description", description);
        }

        String json;
        try {
            json = objectMapper.writeValueAsString(catalogJson);
        } catch (JsonProcessingException e) {
            return Map.of("status", "error", "message", "catalogJson is not serializable");
        }

        Object iconRaw = catalogJson.get("icon");
        Map<?, ?> iconMeta = iconRaw instanceof Map<?, ?> iconMap ? iconMap : Map.of();
        String iconType = firstNonBlank(
                stringValue(meta.get("iconType")),
                stringValue(catalogJson.get("iconType")),
                stringValue(iconMeta.get("type")));
        String imageUrl = firstNonBlank(
                stringValue(meta.get("imageUrl")),
                stringValue(catalogJson.get("imageUrl")),
                stringValue(iconMeta.get("src")));
        iconType = imageUrl != null ? "image" : (iconType == null ? "svg" : iconType.toLowerCase(Locale.ROOT));
        String imageName = imageUrl == null ? null : firstNonBlank(
                stringValue(meta.get("imageName")),
                stringValue(catalogJson.get("imageName")),
                stringValue(iconMeta.get("name")));
        String imageMime = imageUrl == null ? null : firstNonBlank(
                stringValue(meta.get("imageMime")),
                stringValue(catalogJson.get("imageMime")),
                stringValue(iconMeta.get("mime")));
        Long imageWidth = imageUrl == null ? null : longValue(meta.get("imageWidth"));
        if (imageWidth == null && imageUrl != null) imageWidth = longValue(iconMeta.get("width"));
        Long imageHeight = imageUrl == null ? null : longValue(meta.get("imageHeight"));
        if (imageHeight == null && imageUrl != null) imageHeight = longValue(iconMeta.get("height"));

        ComponentCatalog entity = componentCatalogRepository.findByKindAndVersion(resolved, version)
                .orElseGet(ComponentCatalog::new);
        // 换图前先记住旧地址：setImageUrl 之后就取不到了，
        // 而旧图要等确认没有其它记录共用才能删。改回 SVG 图标时同样靠它清理。
        String previousImageUrl = entity.getImageUrl();
        entity.setKind(resolved);
        entity.setName(name);
        entity.setCategory(category);
        entity.setDescription(description);
        entity.setVersion(version);
        entity.setIconType(iconType);
        entity.setImageUrl(imageUrl);
        entity.setImageName(imageName);
        entity.setImageMime(imageMime);
        entity.setImageWidth(imageWidth == null ? null : imageWidth.intValue());
        entity.setImageHeight(imageHeight == null ? null : imageHeight.intValue());
        entity.setCatalogJson(json);
        entity.setUpdatedAt(LocalDateTime.now());

        if (entity.getId() == null) {
            componentCatalogRepository.insert(entity);
        } else {
            componentCatalogRepository.updateById(entity);
        }

        // 图标被替换（或改回 SVG）后，旧图若没有别的记录引用就删掉，
        // 否则 component_image 会随每次换图单调增长。
        if (!Objects.equals(previousImageUrl, entity.getImageUrl())) {
            releaseIconImage(previousImageUrl);
        }

        return Map.of("status", "ok", "kind", resolved, "version", version);
    }

    public Map<String, Object> deleteComponentCatalog(String kind) {
        return deleteComponentCatalog(kind, null);
    }

    /**
     * 删除元件定义：指定版本时只删该版本，未指定时删除该 kind 的全部版本。
     */
    public Map<String, Object> deleteComponentCatalog(String kind, String version) {
        String resolved = normalizeKind(kind);
        if (resolved.isEmpty()) {
            return Map.of("status", "error", "message", "kind is required");
        }

        if (version != null && !version.trim().isEmpty()) {
            String resolvedVersion = normalizeComponentVersion(version);
            return componentCatalogRepository.findByKindAndVersion(resolved, resolvedVersion)
                    .map(entity -> {
                        String imageUrl = entity.getImageUrl();
                        componentCatalogRepository.deleteById(entity.getId());
                        releaseIconImage(imageUrl);
                        return Map.<String, Object>of(
                                "status", "ok", "kind", resolved, "version", resolvedVersion);
                    })
                    .orElse(Map.of("status", "not_found", "kind", resolved, "version", resolvedVersion));
        }

        List<ComponentCatalog> entities = componentCatalogRepository.findAllByKindIgnoreCase(resolved);
        if (entities.isEmpty()) {
            return Map.of("status", "not_found", "kind", resolved);
        }
        List<String> imageUrls = new ArrayList<>();
        for (ComponentCatalog entity : entities) {
            imageUrls.add(entity.getImageUrl());
            componentCatalogRepository.deleteById(entity.getId());
        }
        // 全部删完再清理图片：此时引用计数才是准确的
        for (String imageUrl : imageUrls) {
            releaseIconImage(imageUrl);
        }
        return Map.of("status", "ok", "kind", resolved);
    }

    /**
     * 释放一张图标：只有在没有任何 component_catalog 记录再引用它时才真正删除。
     * 同一张图可能被多个元件 / 多个图标版本共用（预置图标就有这种情况），不能见到就删。
     *
     * <p>旧版 {@code /api/images/xxx} 地址解析不出主键，会被直接跳过——
     * 那批文件在迁移时已入库，此处不必也不应回删磁盘。
     */
    private void releaseIconImage(String imageUrl) {
        Long imageId = ComponentImageRepository.parseId(imageUrl);
        if (imageId == null) {
            return;
        }
        if (componentCatalogRepository.countByImageId(imageId) > 0) {
            return;
        }
        componentImageRepository.deleteById(imageId);
    }

    public boolean componentExists(String kind) {
        String resolved = normalizeKind(kind);
        return !resolved.isEmpty()
                && !componentCatalogRepository.findAllByKindIgnoreCase(resolved).isEmpty();
    }

    public boolean componentExists(String kind, String version) {
        String resolved = normalizeKind(kind);
        return !resolved.isEmpty()
                && componentCatalogRepository.findByKindAndVersion(
                        resolved, normalizeComponentVersion(version)).isPresent();
    }

    /**
     * 元件图标库：按 category 分组返回，供前端按分类渲染图标。
     * 仅返回有数据的分类，顺序遵循 COMPONENT_CATEGORY_ORDER，未知分类排在最后。
     */
    public List<Map<String, Object>> getComponentCatalogGrouped() {
        return getComponentCatalogGrouped(null);
    }

    public List<Map<String, Object>> getComponentCatalogGrouped(String version) {
        Map<String, List<Map<String, Object>>> groups = new LinkedHashMap<>();

        for (Map<String, Object> item : getComponentCatalog(version)) {
            String category = stringValue(item.get("category"));
            String key = (category == null || category.isBlank()) ? "uncategorized" : category.trim();
            groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(item);
        }

        List<String> orderedCategories = new ArrayList<>(groups.keySet());
        orderedCategories.sort(Comparator
                .comparingInt(this::categoryRank)
                .thenComparing(Comparator.naturalOrder()));

        List<Map<String, Object>> result = new ArrayList<>();
        for (String category : orderedCategories) {
            List<Map<String, Object>> components = groups.get(category);
            Map<String, Object> group = new LinkedHashMap<>();
            group.put("category", category);
            group.put("categoryName", COMPONENT_CATEGORY_NAMES.getOrDefault(category, category));
            group.put("count", components.size());
            group.put("components", components);
            result.add(group);
        }
        return result;
    }

    private int categoryRank(String category) {
        int index = COMPONENT_CATEGORY_ORDER.indexOf(category);
        return index < 0 ? COMPONENT_CATEGORY_ORDER.size() : index;
    }

    private String normalizeComponentVersion(String version) {
        String value = version == null ? "" : version.trim();
        return value.isEmpty() ? ComponentCatalogRepository.DEFAULT_VERSION : value;
    }

    /** 元件 kind 统一为去首尾空白后的原值：目录里已全部是英文全称，不再做别名映射。 */
    private String normalizeKind(String kind) {
        return kind == null ? "" : kind.trim();
    }

    private String componentKindKey(ComponentCatalog entity) {
        String kind = entity.getKind() == null ? "" : entity.getKind().trim();
        return kind.toLowerCase(Locale.ROOT);
    }

    /** 版本排序权重：默认版本最前，其次按版本号中的数字升序，其余排最后。 */
    private int componentVersionRank(String version) {
        if (version == null) return Integer.MAX_VALUE;
        if (ComponentCatalogRepository.DEFAULT_VERSION.equals(version)) return 0;
        int start = -1;
        int end = -1;
        for (int i = 0; i < version.length(); i++) {
            char ch = version.charAt(i);
            if (Character.isDigit(ch)) {
                if (start < 0) start = i;
                end = i + 1;
            } else if (start >= 0) {
                break;
            }
        }
        if (start < 0) return Integer.MAX_VALUE;
        try {
            return Integer.parseInt(version.substring(start, end));
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    public Map<String, Object> getDiagramByName(Long id) {
        if (id==null) {
            return emptyDiagram();
        }

        TopologyDocument entity = topologyDocumentRepository.selectById(id);

        if (entity == null || entity.getDiagramJson() == null || entity.getDiagramJson().isBlank()) {
            return emptyDiagram();
        }

        try {
            return objectMapper.readValue(entity.getDiagramJson(), Map.class);
        } catch (JsonProcessingException e) {
            return emptyDiagram();
        }
    }


    @Transactional
    public TopologyDocument getTopoDetail(Long id) {
        return topologyDocumentRepository.selectById(id);
    }


    @Transactional
    public Map<String, Object> saveTopologyDocument(
            Map<String, Object> payload) {

        Map<String, Object> diagramPayload =
                payload == null ? Map.of() : payload;

        // =========================================================
        // 1. 获取 id
        //
        // id 为空  -> 新增
        // id 存在  -> 更新
        // =========================================================

        String id = sanitizeNameFromPayload(
                diagramPayload.get("id")
        );

        // =========================================================
        // 2. 获取 name
        // =========================================================

        String name = sanitizeNameFromPayload(
                diagramPayload.get("name")
        );

        if (name.isBlank()) {
            name = "default";
        }

        final String resolvedName = name;

        // =========================================================
        // 3. 获取 diagram
        // =========================================================

        Object rawDiagram =
                diagramPayload.getOrDefault(
                        "diagram",
                        diagramPayload
                );

        String diagramJson;

        try {

            diagramJson =
                    objectMapper.writeValueAsString(rawDiagram);

        } catch (JsonProcessingException e) {

            throw new IllegalArgumentException(
                    "Invalid diagram JSON payload",
                    e
            );
        }

        // =========================================================
        // 4. 获取 type
        // =========================================================

        String type = sanitizeNameFromPayload(
                diagramPayload.get("type")
        );

        if (type.isBlank()) {
            type = "default";
        }

        // =========================================================
        // 5. 获取 campus
        // =========================================================

        String campusValue =
                stringValue(
                        diagramPayload.get("campus")
                );

        // =========================================================
        // 6. 获取 description
        // =========================================================

        String description =
                firstNonBlank(
                        stringValue(
                                diagramPayload.get("description")
                        ),
                        stringValue(
                                diagramPayload.get("title")
                        ),
                        "Saved editor topology"
                );

        // =========================================================
        // 7. 新增 / 更新
        // =========================================================

        TopologyDocument entity;

        boolean created;

        // =========================================================
        //                    新增
        // =========================================================

        if (StringUtils.isEmpty(id)) {

            boolean nameExists =
                    topologyDocumentRepository
                            .findByName(resolvedName)
                            .isPresent();

            if (nameExists) {

                Map<String, Object> response =
                        new LinkedHashMap<>();

                response.put(
                        "status",
                        "error"
                );

                response.put(
                        "code",
                        "101"
                );

                response.put(
                        "message",
                        "拓扑名称已存在，请使用其他名称"
                );

                response.put(
                        "name",
                        resolvedName
                );

                return response;
            }


            // -----------------------------------------------------
            // 创建新实体
            // -----------------------------------------------------

            entity =
                    new TopologyDocument();

            entity.setName(resolvedName);

            entity.setDescription(
                    description
            );

            created = true;
        }

        // =========================================================
        //                    更新
        // =========================================================

        else {

            Long documentId;

            // -----------------------------------------------------
            // 解析 ID
            // -----------------------------------------------------

            try {

                documentId =
                        Long.valueOf(id);

            } catch (NumberFormatException e) {

                Map<String, Object> response =
                        new LinkedHashMap<>();

                response.put(
                        "status",
                        "error"
                );

                response.put(
                        "code",
                        "INVALID_ID"
                );

                response.put(
                        "message",
                        "无效的拓扑 ID：" + id
                );

                return response;
            }

            // -----------------------------------------------------
            // 根据 ID 查询
            // -----------------------------------------------------

            entity =
                    topologyDocumentRepository
                            .selectById(documentId);

            //增加更具name查询，查询数据库中是否已经存在name相同的


            if (entity == null) {

                Map<String, Object> response =
                        new LinkedHashMap<>();

                response.put(
                        "status",
                        "error"
                );

                response.put(
                        "code",
                        "TOPOLOGY_NOT_FOUND"
                );

                response.put(
                        "message",
                        "未找到对应的拓扑，ID：" + documentId
                );

                return response;
            }

            Optional<TopologyDocument> sameNameEntity =
                    topologyDocumentRepository.findByName(resolvedName);

            if (sameNameEntity.isPresent()
                    && !Objects.equals(sameNameEntity.get().getId(), documentId)) {

                Map<String, Object> response =
                        new LinkedHashMap<>();

                response.put(
                        "status",
                        "error"
                );

                response.put(
                        "code",
                        "101"
                );

                response.put(
                        "message",
                        "拓扑名称已存在，请使用其他名称"
                );

                response.put(
                        "name",
                        resolvedName
                );

                return response;
            }

            created = false;
        }

        // =========================================================
        // 8. 更新实体字段
        // =========================================================

        entity.setName(
                resolvedName
        );

        entity.setDiagramJson(
                diagramJson
        );

        entity.setDescription(
                description
        );

        // ---------------------------------------------------------
        // campus
        //
        // 如果请求里面有 campus，则更新
        // 如果没有，则保留原来的 campus
        // ---------------------------------------------------------

        if (campusValue != null
                && !campusValue.trim().isEmpty()) {

            entity.setCampus(
                    campusValue.trim()
            );
        }

        // ---------------------------------------------------------
        // type
        // ---------------------------------------------------------

        entity.setType(
                type
        );

        // ---------------------------------------------------------
        // 更新时间
        // ---------------------------------------------------------

        entity.setUpdatedAt(
                LocalDateTime.now()
        );

        // =========================================================
        // 9. 保存主表
        // =========================================================

        if (created) {
            topologyDocumentRepository.insert(entity);
        } else {
            topologyDocumentRepository.updateById(entity);
        }

        // =========================================================
        // 10. 保存历史表
        // =========================================================

        TopologyDocumentHis history =
                new TopologyDocumentHis();

        history.setName(
                entity.getName()
        );

        history.setDiagramJson(
                entity.getDiagramJson()
        );

        history.setDescription(
                entity.getDescription()
        );

        history.setCampus(
                entity.getCampus()
        );

        // 历史表保存 type
        history.setType(
                entity.getType()
        );

        history.setSavedAt(
                entity.getUpdatedAt()
        );

        topologyDocumentHisRepository.insert(history);

        // =========================================================
        // 11. 返回结果
        // =========================================================

        Map<String, Object> response =
                new LinkedHashMap<>();

        response.put(
                "status",
                "ok"
        );

        // true  = 新增
        // false = 更新
        response.put(
                "created",
                created
        );

        // 数据库 ID
        response.put(
                "id",
                entity.getId()
        );

        response.put(
                "name",
                entity.getName()
        );

        response.put(
                "type",
                entity.getType()
        );

        response.put(
                "campus",
                entity.getCampus()
        );

        response.put(
                "updatedAt",
                entity.getUpdatedAt()
        );

        return response;
    }


// =============================================================
// 工具方法
// =============================================================


    private String sanitizeNameFromPayload(Object value) {
        return sanitizeNameValue(
                value == null ? "" : value.toString()
        );
    }

    private String sanitizeNameValue(String value) {

        if (value == null) {
            return "";
        }

        String trimmed = value.trim();

        if (trimmed.isEmpty()) {
            return "";
        }

        return trimmed.replaceAll(
                "[\\s\\p{Cntrl}]+",
                "-"
        );
    }


    public List<Map<String, Object>> getTopologyHistory(String name, String campus) {
        List<TopologyDocumentHis> histories;
        if (name != null && !name.trim().isEmpty()) {
            histories = topologyDocumentHisRepository.findAllByNameOrderBySavedAtDesc(name.trim());
        } else if (campus != null && !campus.trim().isEmpty()) {
            histories = topologyDocumentHisRepository.findAllByCampusOrderBySavedAtDesc(campus.trim());
        } else {
            histories = topologyDocumentHisRepository.findAllByOrderBySavedAtDesc();
        }
        return histories.stream().map(this::toTopologyHistoryMap).toList();
    }

    private Map<String, Object> toTopologyHistoryMap(TopologyDocumentHis entity) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", entity.getId());
        result.put("name", entity.getName());
        result.put("description", entity.getDescription());
        result.put("campus", entity.getCampus());
        result.put("savedAt", entity.getSavedAt());
        try {
            result.put("diagram", objectMapper.readValue(entity.getDiagramJson(), Map.class));
        } catch (JsonProcessingException e) {
            result.put("diagram", Map.of());
        }
        return result;
    }

    @Transactional
    public Map<String, Object> renameTopologyDocument(String oldName, String newName) {
        String resolvedFrom = sanitizeNameValue(oldName);
        String resolvedTo = sanitizeNameValue(newName);
        if (resolvedFrom.isBlank() || resolvedTo.isBlank()) {
            return Map.of("status", "error", "message", "Name is required");
        }

        TopologyDocument entity = topologyDocumentRepository.findByName(resolvedFrom).orElse(null);
        if (entity == null) {
            return Map.of("status", "error", "message", "Topology not found");
        }

        final Long entityId = entity.getId();
        if (topologyDocumentRepository.findByName(resolvedTo)
                .filter(existing -> !Objects.equals(existing.getId(), entityId))
                .isPresent()) {
            return Map.of("status", "error", "message", "Name already exists");
        }

        entity.setName(resolvedTo);
        entity.setUpdatedAt(LocalDateTime.now());
        topologyDocumentRepository.updateById(entity);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("status", "ok");
        response.put("name", entity.getName());
        response.put("updatedAt", entity.getUpdatedAt());
        return response;
    }

    @Transactional
    public Map<String, Object> deleteTopologyDocument(String name) {
        String resolvedName = sanitizeNameValue(name);
        if (resolvedName.isBlank()) {
            return Map.of("status", "error", "message", "Name is required");
        }

        TopologyDocument entity = topologyDocumentRepository.findByName(resolvedName).orElse(null);
        if (entity == null) {
            return Map.of("status", "error", "message", "Topology not found");
        }

        topologyDocumentRepository.deleteById(entity.getId());
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("status", "ok");
        response.put("deleted", true);
        response.put("name", resolvedName);
        return response;
    }

    public Map<String, Object> getCurrentDiagram(String campus) {
        TopologyDocument entity = findCurrentTopology(campus);

        if (entity == null || entity.getDiagramJson() == null || entity.getDiagramJson().isBlank()) {
            return emptyDiagram();
        }

        try {
            return objectMapper.readValue(entity.getDiagramJson(), Map.class);
        } catch (JsonProcessingException e) {
            return emptyDiagram();
        }
    }

    private TopologyDocument findCurrentTopology(String campus) {
        TopologyDocument entity = null;
        if (campus != null && !campus.trim().isEmpty()) {
            entity = topologyDocumentRepository.findAllByCampusOrderByUpdatedAtDesc(campus.trim())
                    .stream().findFirst().orElse(null);
        }
        if (entity == null) {
            entity = topologyDocumentRepository.findByName("default").orElse(null);
        }
        if (entity == null) {
            entity = topologyDocumentRepository.findAllByOrderByUpdatedAtDesc().stream().findFirst().orElse(null);
        }
        return entity;
    }

    private Map<String, Object> toTopologySummary(TopologyDocument entity) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", entity.getId());
        map.put("name", entity.getName());
        map.put("title", entity.getName());
        map.put("description", entity.getDescription());
        map.put("campus", entity.getCampus());
        map.put("type", entity.getType());
        map.put("updatedAt", entity.getUpdatedAt());
        return map;
    }

    private Map<String, Object> toPackagedTopologyMap(PackagedTopology entity) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", entity.getId());
        map.put("name", entity.getName());
        map.put("description", entity.getDescription());
        map.put("updatedAt", entity.getUpdatedAt());
        map.put("topologyDocumentId", entity.getTopologyDocumentId());
        try {
            Map<String, Object> entry = objectMapper.readValue(entity.getEntryJson(), Map.class);
            map.put("entry", entry);
        } catch (JsonProcessingException e) {
            map.put("entry", Map.of());
        }
        return map;
    }

    private Map<String, Object> toComponentCatalogMap(ComponentCatalog entity) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("kind", entity.getKind());
        map.put("name", entity.getName());
        map.put("category", entity.getCategory());
        map.put("description", entity.getDescription());
        map.put("version", entity.getVersion());
        map.put("iconType", componentIconType(entity));
        if (entity.getImageUrl() != null && !entity.getImageUrl().isBlank()) {
            map.put("imageUrl", entity.getImageUrl());
            map.put("imageName", entity.getImageName());
            map.put("imageMime", entity.getImageMime());
            map.put("imageWidth", entity.getImageWidth());
            map.put("imageHeight", entity.getImageHeight());
        }
        map.put("updatedAt", entity.getUpdatedAt());

        Map<String, Object> catalogJson;
        try {
            catalogJson = objectMapper.readValue(entity.getCatalogJson(), Map.class);
        } catch (JsonProcessingException | IllegalArgumentException e) {
            catalogJson = Map.of();
        }
        // 只返回 catalog：catalogJson 与 catalog 内容完全一致，同时返回会让目录接口
        // 体积翻倍（实测 2.09MB 中约 739KB 是这份重复）。旧前端读 catalogJson 的
        // 地方已统一改为 catalog 优先、catalogJson 兜底。
        // 顶层 svg 同样不再返回：它是 catalog.svg 的副本，前端取值链
        // （catalog.svg → catalogJson.svg → 顶层 svg）永远命中第一个，这份副本只会
        // 让每行字符串再翻一倍体积。
        map.put("catalog", catalogJson);

        return map;
    }


    private String componentIconType(ComponentCatalog entity) {
        String type = entity.getIconType() == null ? "" : entity.getIconType().trim().toLowerCase(Locale.ROOT);
        if (!type.isEmpty()) {
            return type;
        }
        return entity.getImageUrl() != null && !entity.getImageUrl().isBlank() ? "image" : "svg";
    }

    private String stringValue(Object value) {
        if (value == null) return null;
        return value.toString();
    }

    private Long longValue(Object value) {
        if (value == null) return null;
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(value.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                return value.trim();
            }
        }
        return null;
    }

    private Map<String, Object> emptyDiagram() {
        Map<String, Object> empty = new LinkedHashMap<>();
        empty.put("version", "1");
        empty.put("elements", new ArrayList<>());
        empty.put("wires", new ArrayList<>());
        return empty;
    }
}
