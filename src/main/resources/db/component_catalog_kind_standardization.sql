-- =====================================================================
-- component_catalog.kind 标准化
--
-- 目标：把历史遗留的拼音缩写 / 易混淆 ID 统一为工程通用英文名（kebab-case），
-- 同时迁移已保存的图纸、历史版本和图标表里的旧 kind，并删除纯测试条目。
--
-- 说明：
--   * kind 与 version 组合唯一，改名时先写入 __kind_tmp__ 前缀，避免
--     `msd -> motor-simulator` 这类新旧 ID 互占的唯一索引冲突。
--   * 单次执行：用 kind_migration_guard 判断是否已迁移。`motor-simulator`
--     既是「电车负载模拟」的旧 ID，又是「电动机模拟装置」迁移后的新 ID，
--     重复执行会把新 ID 误改，因此已迁移后必须整体跳过。
--   * catalog_json.id 与 topology_documents(_his).diagram_json 里的
--     elements[].kind 一并更新。
-- =====================================================================
BEGIN;

CREATE TEMP TABLE kind_map (old_kind text PRIMARY KEY, new_kind text NOT NULL) ON COMMIT DROP;
-- 旧数据里存在 msd 才说明本迁移尚未执行；执行后 msd 不再存在。
CREATE TEMP TABLE kind_migration_guard ON COMMIT DROP AS
SELECT EXISTS (SELECT 1 FROM component_catalog WHERE kind = 'msd') AS needed;
INSERT INTO kind_map (old_kind, new_kind) VALUES
  ('break-contact',              'normally-closed-contact'),
  ('make-contact',               'normally-open-contact'),
  ('async-motor',                'induction-motor'),
  ('sync-motor',                 'synchronous-motor'),
  ('converter-bidir',            'bidirectional-converter'),
  ('ac-resistive-simulated-load','resistive-load-bank'),
  ('ac-rl-simulated-load',       'resistive-inductive-load-bank'),
  ('ac-simulated-load',          'ac-load-simulator'),
  ('dc-simulated-load',          'dc-load-simulator'),
  ('dc-combiner',                'dc-combiner-box'),
  ('dsd',                        'defect-simulator'),
  ('efd',                        'energy-feedback-device'),
  ('es-dcdc',                    'energy-storage-dc-dc-converter'),
  ('fcc',                        'fault-cabinet'),
  ('fid',                        'flexible-interconnection-device'),
  ('lfp',                        'lfp-battery'),
  ('lls',                        'line-simulator'),
  ('ms',                         'busbar-switchgear'),
  ('msd',                        'motor-simulator'),
  ('motor-simulator',            'traction-load-simulator'),
  ('ngs',                        'neutral-grounding-simulator'),
  ('sgsd',                       'synchronous-generator-simulator'),
  ('terminal',                   'automation-test-terminal'),
  ('tpv',                        'three-phase-voltage-regulator'),
  ('pv-dcdc',                    'pv-dc-dc-converter'),
  ('pvinv',                      'pv-inverter'),
  ('fcps',                       'pole-mounted-circuit-breaker'),
  ('achp',                       'air-cooled-heat-pump'),
  ('bdv',                        'bidirectional-valve'),
  ('cpmu',                       'pressure-maintenance-unit'),
  ('cv',                         'check-valve'),
  ('cwst',                       'chilled-water-storage-tank'),
  ('hwst',                       'hot-water-storage-tank'),
  ('electrical-component',       'micro-gas-turbine'),
  ('fcu',                        'fan-coil-unit'),
  ('heat-exchanger',             'flue-gas-heat-exchanger'),
  ('hpc',                        'natural-gas-source'),
  ('libr',                       'hot-water-lithium-bromide-chiller'),
  ('mgt',                        'gas-turbine'),
  ('phe',                        'plate-heat-exchanger'),
  ('transformer-2w',             'two-winding-transformer'),
  ('transformer-3w',             'three-winding-transformer'),
  ('element-image-template',     'image-template');

-- 纯测试条目（图纸中没有任何引用）直接删除。
DELETE FROM component_catalog
WHERE kind IN ('test', 'zz-test-terminal')
  AND (SELECT needed FROM kind_migration_guard);

-- 第一阶段：改名行先落到临时 kind，避免与尚未改名的旧 kind 撞唯一索引。
UPDATE component_catalog c
SET kind = '__kind_tmp__' || m.new_kind,
    catalog_json = jsonb_set(c.catalog_json::jsonb, '{id}', to_jsonb(m.new_kind))::text
FROM kind_map m
WHERE c.kind = m.old_kind
  AND (SELECT needed FROM kind_migration_guard);

-- 第二阶段：落成最终 kind。
UPDATE component_catalog c
SET kind = m.new_kind
FROM kind_map m
WHERE c.kind = '__kind_tmp__' || m.new_kind
  AND (SELECT needed FROM kind_migration_guard);

-- 图标表里冗余记录的 element_kind 同步。
UPDATE topology_element_icon i
SET element_kind = m.new_kind
FROM kind_map m
WHERE i.element_kind = m.old_kind
  AND (SELECT needed FROM kind_migration_guard);

-- 当前图纸：elements[].kind 批量替换。
WITH mapped AS (
  SELECT d.id,
         jsonb_set(
           d.diagram_json::jsonb,
           '{elements}',
           COALESCE((
             SELECT jsonb_agg(
                      CASE WHEN m.new_kind IS NOT NULL
                           THEN jsonb_set(e, '{kind}', to_jsonb(m.new_kind))
                           ELSE e END
                      ORDER BY t.ord)
             FROM jsonb_array_elements(d.diagram_json::jsonb -> 'elements')
                  WITH ORDINALITY AS t(e, ord)
             LEFT JOIN kind_map m ON m.old_kind = e ->> 'kind'
           ), '[]'::jsonb)
         ) AS j
  FROM topology_documents d
  WHERE (SELECT needed FROM kind_migration_guard)
    AND d.diagram_json IS NOT NULL
    AND d.diagram_json::jsonb ? 'elements'
    AND jsonb_typeof(d.diagram_json::jsonb -> 'elements') = 'array'
)
UPDATE topology_documents d
SET diagram_json = mapped.j::text
FROM mapped
WHERE d.id = mapped.id;

-- 历史版本：同上，保证恢复旧版本时也能找到新 kind 的元件定义。
WITH mapped AS (
  SELECT d.id,
         jsonb_set(
           d.diagram_json::jsonb,
           '{elements}',
           COALESCE((
             SELECT jsonb_agg(
                      CASE WHEN m.new_kind IS NOT NULL
                           THEN jsonb_set(e, '{kind}', to_jsonb(m.new_kind))
                           ELSE e END
                      ORDER BY t.ord)
             FROM jsonb_array_elements(d.diagram_json::jsonb -> 'elements')
                  WITH ORDINALITY AS t(e, ord)
             LEFT JOIN kind_map m ON m.old_kind = e ->> 'kind'
           ), '[]'::jsonb)
         ) AS j
  FROM topology_documents_his d
  WHERE (SELECT needed FROM kind_migration_guard)
    AND d.diagram_json IS NOT NULL
    AND d.diagram_json::jsonb ? 'elements'
    AND jsonb_typeof(d.diagram_json::jsonb -> 'elements') = 'array'
)
UPDATE topology_documents_his d
SET diagram_json = mapped.j::text
FROM mapped
WHERE d.id = mapped.id;

COMMIT;
