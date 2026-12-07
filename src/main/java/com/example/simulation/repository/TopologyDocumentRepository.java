package com.example.simulation.repository;

import com.example.simulation.entity.TopologyDocument;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import java.util.List;
import java.util.Optional;

public interface TopologyDocumentRepository extends BaseMapper<TopologyDocument> {
    default Optional<TopologyDocument> findByName(String name) {
        return Optional.ofNullable(selectOne(new QueryWrapper<TopologyDocument>()
                .eq("name", name)));
    }


    default List<TopologyDocument> findAllByOrderByNameAsc() {
        return selectList(new QueryWrapper<TopologyDocument>()
                .orderByAsc("name"));
    }

    default List<TopologyDocument> findAllByOrderByUpdatedAtDesc() {
        return selectList(new QueryWrapper<TopologyDocument>()
                .orderByDesc("updated_at"));
    }

    default List<TopologyDocument> findAllByCampusOrderByNameAsc(String campus) {
        return selectList(new QueryWrapper<TopologyDocument>()
                .eq("campus", campus)
                .orderByAsc("name"));
    }

    default List<TopologyDocument> findAllByCampusOrderByUpdatedAtDesc(String campus) {
        return selectList(new QueryWrapper<TopologyDocument>()
                .eq("campus", campus)
                .orderByDesc("updated_at"));
    }
}
