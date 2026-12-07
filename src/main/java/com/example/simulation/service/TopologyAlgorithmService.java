package com.example.simulation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.simulation.entity.*;
import com.example.simulation.repository.*;
import com.example.simulation.vo.AlgorithmCapabilityVO;
import com.example.simulation.vo.AlgorithmVO;
import com.example.simulation.vo.FunctionModuleVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TopologyAlgorithmService {

    private final TopologyDocumentRepository topologyDocumentRepository;
    private final EnergyTypeRepository energyTypeRepository;
    private final EnergyAlgorithmRepository energyAlgorithmRepository;
    private final EnergyFunctionModuleRepository energyFunctionModuleRepository;
    private final EnergyAlgorithmCapabilityRepository energyAlgorithmCapabilityRepository;

    public Map<String, Object> getAlgorithmsForTopology(Long topologyId) {
        TopologyDocument topology = topologyDocumentRepository.selectById(topologyId);
        if (topology == null) {
            return Map.of("status", "error", "code", "TOPOLOGY_NOT_FOUND", "message", "Topology not found");
        }

        return buildCatalog(topology);
    }

    public Map<String, Object> getAlgorithmsForTopology(String topologyName) {
        TopologyDocument topology = topologyDocumentRepository.selectOne(
                new LambdaQueryWrapper<TopologyDocument>()
                        .eq(TopologyDocument::getName, topologyName)
        );
        if (topology == null) {
            return Map.of("status", "error", "code", "TOPOLOGY_NOT_FOUND", "message", "Topology not found");
        }
        return buildCatalog(topology);
    }

    private Map<String, Object> buildCatalog(TopologyDocument topology) {

        EnergyType energyType = findEnergyType(topology.getType());
        if (energyType == null) {
            return Map.of("status", "error", "code", "ENERGY_TYPE_NOT_FOUND", "message", "未找到当前拓扑的能源类型");
        }

        List<EnergyAlgorithm> algorithms = energyAlgorithmRepository.selectList(
                new LambdaQueryWrapper<EnergyAlgorithm>()
                        .eq(EnergyAlgorithm::getEnergyTypeId, energyType.getId())
                        .eq(EnergyAlgorithm::getEnabled, true)
                        .orderByAsc(EnergyAlgorithm::getSortOrder)
                        .orderByAsc(EnergyAlgorithm::getId)
        );
        Set<Long> moduleIds = algorithms.stream()
                .map(EnergyAlgorithm::getFunctionModuleId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        List<EnergyFunctionModule> modules = moduleIds.isEmpty()
                ? List.of()
                : energyFunctionModuleRepository.selectList(
                new LambdaQueryWrapper<EnergyFunctionModule>()
                        .in(EnergyFunctionModule::getId, moduleIds)
                        .eq(EnergyFunctionModule::getEnabled, true)
        );
        Set<Long> algorithmIds = algorithms.stream().map(EnergyAlgorithm::getId).collect(Collectors.toSet());
        Map<Long, List<EnergyAlgorithmCapability>> capabilitiesByAlgorithm = algorithmIds.isEmpty()
                ? Map.of()
                : energyAlgorithmCapabilityRepository.selectList(
                        new LambdaQueryWrapper<EnergyAlgorithmCapability>()
                                .in(EnergyAlgorithmCapability::getAlgorithmId, algorithmIds)
                                .eq(EnergyAlgorithmCapability::getEnabled, true)
                                .orderByAsc(EnergyAlgorithmCapability::getSortOrder)
                                .orderByAsc(EnergyAlgorithmCapability::getId)
                ).stream()
                .collect(Collectors.groupingBy(EnergyAlgorithmCapability::getAlgorithmId));

        Map<Long, List<EnergyAlgorithm>> algorithmsByModule = algorithms.stream()
                .filter(item -> modules.stream().anyMatch(module -> module.getId().equals(item.getFunctionModuleId())))
                .collect(Collectors.groupingBy(EnergyAlgorithm::getFunctionModuleId));

        List<FunctionModuleVO> functionModules = modules.stream()
                .sorted(Comparator.comparing(EnergyFunctionModule::getSortOrder,
                        Comparator.nullsLast(Integer::compareTo)))
                .map(module -> {
                    FunctionModuleVO moduleData = new FunctionModuleVO();
                    moduleData.setId(module.getId());
                    moduleData.setModuleCode(module.getModuleCode());
                    moduleData.setModuleNameZh(module.getModuleNameZh());
                    moduleData.setModuleNameEn(module.getModuleNameEn());
                    moduleData.setIcon(module.getIcon());
                    moduleData.setAlgorithms(algorithmsByModule.getOrDefault(module.getId(), List.of())
                            .stream().map(algorithm -> toAlgorithmData(algorithm,
                                    capabilitiesByAlgorithm.getOrDefault(algorithm.getId(), List.of())))
                            .toList());
                    return moduleData;
                }).toList();

        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("topologyId", topology.getId());
        result.put("topologyName", topology.getName());
        result.put("energyType", topology.getType());
        result.put("energyTypeCode", energyType.getTypeCode());
        result.put("functionModules", functionModules);
        return result;
    }

    private EnergyType findEnergyType(String topologyType) {
        if (topologyType == null || topologyType.isBlank()) {
            return null;
        }
        String normalized = topologyType.trim();
        return energyTypeRepository.selectList(null).stream()
                .filter(item -> Boolean.TRUE.equals(item.getEnabled()))
                .filter(item -> normalized.equalsIgnoreCase(item.getTypeCode())
                        || normalized.equalsIgnoreCase(item.getTypeNameZh())
                        || normalized.equalsIgnoreCase(item.getTypeNameEn()))
                .findFirst()
                .orElse(null);
    }

    private AlgorithmVO toAlgorithmData(EnergyAlgorithm algorithm,
                                        List<EnergyAlgorithmCapability> capabilities) {
        AlgorithmVO data = new AlgorithmVO();
        data.setId(algorithm.getId());
        data.setAlgorithmCode(algorithm.getAlgorithmCode());
        data.setAlgorithmNameZh(algorithm.getAlgorithmNameZh());
        data.setAlgorithmNameEn(algorithm.getAlgorithmNameEn());
        data.setAlgorithmType(algorithm.getAlgorithmType());
        data.setDescription(algorithm.getDescription());
        data.setAlgorithmMethod(algorithm.getAlgorithmMethod());
        data.setOpenSourceProject(algorithm.getOpenSourceProject());
        data.setGithubUrl(algorithm.getGithubUrl());
        data.setLanguage(algorithm.getLanguage());
        data.setTopologyRequired(algorithm.getTopologyRequired());
        data.setTopologyCalculation(algorithm.getTopologyCalculation());
        data.setCapabilities(capabilities.stream().map(this::toCapabilityData).toList());
        return data;
    }

    private AlgorithmCapabilityVO toCapabilityData(EnergyAlgorithmCapability capability) {
        AlgorithmCapabilityVO data = new AlgorithmCapabilityVO();
        data.setId(capability.getId());
        data.setCapabilityCode(capability.getCapabilityCode());
        data.setCapabilityNameZh(capability.getCapabilityNameZh());
        data.setCapabilityNameEn(capability.getCapabilityNameEn());
        data.setCapabilityType(capability.getCapabilityType());
        data.setDescription(capability.getDescription());
        data.setCalculationMethod(capability.getCalculationMethod());
        data.setTopologyRequired(capability.getTopologyRequired());
        data.setTopologyCalculation(capability.getTopologyCalculation());
        data.setSortOrder(capability.getSortOrder());
        return data;
    }
}