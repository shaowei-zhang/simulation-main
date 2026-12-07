package com.example.simulation.repository;

import com.example.simulation.entity.PackagedTopology;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import java.util.List;
import java.util.Optional;

public interface PackagedTopologyRepository extends BaseMapper<PackagedTopology> {
    default Optional<PackagedTopology> findByName(String name) {
        return Optional.ofNullable(selectOne(new QueryWrapper<PackagedTopology>()
                .eq("name", name)));
    }

    default List<PackagedTopology> findAllByOrderByNameAsc() {
        return selectList(new QueryWrapper<PackagedTopology>()
                .orderByAsc("name"));
    }
}
