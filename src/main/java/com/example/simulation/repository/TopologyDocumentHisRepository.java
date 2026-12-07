package com.example.simulation.repository;

import com.example.simulation.entity.TopologyDocumentHis;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import java.util.List;

public interface TopologyDocumentHisRepository extends BaseMapper<TopologyDocumentHis> {
    default List<TopologyDocumentHis> findAllByNameOrderBySavedAtDesc(String name) {
        return selectList(new QueryWrapper<TopologyDocumentHis>()
                .eq("name", name)
                .orderByDesc("saved_at"));
    }

    default List<TopologyDocumentHis> findAllByCampusOrderBySavedAtDesc(String campus) {
        return selectList(new QueryWrapper<TopologyDocumentHis>()
                .eq("campus", campus)
                .orderByDesc("saved_at"));
    }

    default List<TopologyDocumentHis> findAllByOrderBySavedAtDesc() {
        return selectList(new QueryWrapper<TopologyDocumentHis>()
                .orderByDesc("saved_at"));
    }
}
