-- 电热混合（HYBRID）能源类型及其算法配置。
--
-- 背景：拓扑 `type` 直接写中文（如「电热混合」），后端
-- `TopologyAlgorithmService.findEnergyType` 按 type_code / type_name_zh /
-- type_name_en 匹配 `energy_type`。原先只配了电能 / 热能 / 气能 / 综合能源，
-- 打开电热混合图纸时 `/api/topology/algorithms/{id}` 返回
-- 「未找到当前拓扑的能源类型」，算法菜单整块不可用。
--
-- 幂等：按 type_code / algorithm_code 判重，可重复执行。

INSERT INTO energy_type (type_code, type_name_zh, type_name_en, icon, sort_order, enabled)
SELECT 'HYBRID', '电热混合', 'Electric-Thermal Hybrid', 'combine', 50, true
WHERE NOT EXISTS (SELECT 1 FROM energy_type WHERE type_code = 'HYBRID');

-- 电热混合潮流：一张图拆成电气 / 热力两个子网，分别求解后汇总，
-- 燃机电能输出作为 PQ 注入接到电网的电能接入点。
INSERT INTO energy_algorithm (
    algorithm_code, algorithm_name_zh, algorithm_name_en, function_module_id,
    energy_type_id, algorithm_type, description, algorithm_method,
    topology_required, topology_calculation, sort_order, enabled
)
SELECT 'HYBRID_POWERFLOW', '电热混合潮流计算', 'Hybrid Power Flow',
       m.id, t.id, 'hybrid',
       '按耦合点把图纸拆成电气子网与热力子网，热网先算并把燃机电能输出注入电网接入点，再求电网潮流。',
       'Hydraulic-Thermal Steady State + Newton-Raphson',
       true, true, 10, true
FROM energy_type t
JOIN energy_function_module m ON m.module_code = 'CALCULATION'
WHERE t.type_code = 'HYBRID'
  AND NOT EXISTS (SELECT 1 FROM energy_algorithm WHERE algorithm_code = 'HYBRID_POWERFLOW');

INSERT INTO energy_algorithm_capability (
    algorithm_id, capability_code, capability_name_zh, capability_name_en,
    capability_type, description, calculation_method,
    topology_required, topology_calculation, sort_order, enabled
)
SELECT a.id, 'HYBRID_POWER_FLOW', '电热混合潮流计算', 'Hybrid Power Flow',
       'hybrid_power_flow',
       '同时给出电网节点电压、线路潮流与热网节点压力温度、管道流量。',
       'POST /hybrid/powerflow',
       true, true, 10, true
FROM energy_algorithm a
WHERE a.algorithm_code = 'HYBRID_POWERFLOW'
  AND NOT EXISTS (
      SELECT 1 FROM energy_algorithm_capability c
      WHERE c.algorithm_id = a.id AND c.capability_code = 'HYBRID_POWER_FLOW'
  );
