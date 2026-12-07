package com.example.simulation.repository;

import com.example.simulation.entity.ComponentCatalog;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public interface ComponentCatalogRepository extends BaseMapper<ComponentCatalog> {
    /** 默认版本：历史数据与未显式指定版本的新增数据都归入该版本。 */
    String DEFAULT_VERSION = "版本1";

    default Optional<ComponentCatalog> findByKindAndVersion(String kind, String version) {
        return Optional.ofNullable(selectOne(new QueryWrapper<ComponentCatalog>()
                .apply("LOWER(kind) = LOWER({0})", kind)
                .eq("version", version)));
    }

    default List<ComponentCatalog> findAllByKindIgnoreCase(String kind) {
        return selectList(new QueryWrapper<ComponentCatalog>()
                .apply("LOWER(kind) = LOWER({0})", kind));
    }

    default List<ComponentCatalog> findAllByOrderByKindAsc() {
        return selectList(new QueryWrapper<ComponentCatalog>()
                .orderByAsc("kind")
                .orderByAsc("version"));
    }

    default List<ComponentCatalog> findAllByVersionOrderByKindAsc(String version) {
        return selectList(new QueryWrapper<ComponentCatalog>()
                .eq("version", version)
                .orderByAsc("kind"));
    }

    default List<String> findDistinctVersions() {
        List<Object> values = selectObjs(new QueryWrapper<ComponentCatalog>()
                .select("DISTINCT version"));
        List<String> versions = new ArrayList<>();
        for (Object value : values) {
            if (value != null && !value.toString().isBlank()) {
                versions.add(value.toString());
            }
        }
        return versions;
    }
}
