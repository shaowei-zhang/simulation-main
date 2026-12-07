package com.example.simulation.repository;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.simulation.entity.TopologyElementIcon;

import java.util.List;
import java.util.Optional;

public interface TopologyElementIconRepository extends BaseMapper<TopologyElementIcon> {

    default List<TopologyElementIcon> findByTopologyId(Long topologyId) {
        return selectList(new QueryWrapper<TopologyElementIcon>()
                .eq("topology_id", topologyId)
                .orderByAsc("element_id"));
    }

    default Optional<TopologyElementIcon> findByTopologyIdAndElementId(Long topologyId, String elementId) {
        return Optional.ofNullable(selectOne(new QueryWrapper<TopologyElementIcon>()
                .eq("topology_id", topologyId)
                .eq("element_id", elementId)));
    }

    default int deleteByTopologyIdAndElementId(Long topologyId, String elementId) {
        return delete(new QueryWrapper<TopologyElementIcon>()
                .eq("topology_id", topologyId)
                .eq("element_id", elementId));
    }
}
