-- 电网算法：把 pandapower 的「最优潮流」条目改为「短路计算」。
--
-- 背景：算法菜单按 `energy_algorithm_capability` 渲染，原先 pandapower 下配的是
-- POWER_FLOW（潮流计算）+ OPTIMAL_POWER_FLOW（最优潮流），而最优潮流只有占位
-- 实现、菜单里一直是置灰不可点。短路计算接入后（`POST /shortcircuit`）直接把
-- 这一条改成短路能力，菜单结构与后端配置保持一致。
--
-- 幂等：只有在「仍有 OPTIMAL_POWER_FLOW 且尚无 SHORT_CIRCUIT」时才改，
-- 重复执行不会影响已经改过的库。

UPDATE energy_algorithm_capability c
SET capability_code = 'SHORT_CIRCUIT',
    capability_name_zh = '短路计算',
    capability_name_en = 'Short Circuit',
    capability_type = 'short_circuit',
    description = '在线路故障点处计算交流单相接地短路电流、三相对地电压与正/负/零序等值阻抗。',
    calculation_method = 'POST /shortcircuit',
    sort_order = 20,
    updated_at = now()
FROM energy_algorithm a
WHERE c.algorithm_id = a.id
  AND a.algorithm_code = 'PANDAPOWER'
  AND c.capability_code = 'OPTIMAL_POWER_FLOW'
  AND NOT EXISTS (
      SELECT 1 FROM energy_algorithm_capability x
      WHERE x.algorithm_id = a.id AND x.capability_code = 'SHORT_CIRCUIT'
  );
