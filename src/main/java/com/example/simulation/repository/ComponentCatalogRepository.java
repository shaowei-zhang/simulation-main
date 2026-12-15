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

    /**
     * 统计仍引用该图片的记录数。
     * 删除或替换图标前用它判断图片是否还有别的元件 / 版本在共用，
     * 避免删掉其它记录仍在使用的图标。
     *
     * <p>地址形如 {@code /api/component-images/{id}?v=xxxxxxxx}，这里同时兼容
     * 不带指纹的裸地址。不能用 {@code LIKE '/api/component-images/1%'} 模糊匹配，
     * 那样会把 id=12、id=13 一并算进来。
     */
    default long countByImageId(Long imageId) {
        if (imageId == null) {
            return 0L;
        }
        String base = ComponentImageRepository.URL_PREFIX + imageId;
        Long count = selectCount(new QueryWrapper<ComponentCatalog>()
                .and(w -> w.eq("image_url", base)
                        .or()
                        .likeRight("image_url", base + "?")));
        return count == null ? 0L : count;
    }
}
