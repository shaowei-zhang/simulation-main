-- component_catalog 增加版本字段：同一元件 kind 可保存多套图标与端子坐标。
-- 默认版本为「版本1」，历史数据自动归入该版本。
-- 可重复执行（幂等）。

ALTER TABLE component_catalog ADD COLUMN IF NOT EXISTS version varchar(32);

UPDATE component_catalog
SET version = '版本1'
WHERE version IS NULL OR btrim(version) = '';

ALTER TABLE component_catalog ALTER COLUMN version SET DEFAULT '版本1';
ALTER TABLE component_catalog ALTER COLUMN version SET NOT NULL;

-- 旧约束只允许一个 kind 一行，改为 (kind, version) 联合唯一。
ALTER TABLE component_catalog DROP CONSTRAINT IF EXISTS uk_component_kind;
CREATE UNIQUE INDEX IF NOT EXISTS uk_component_kind_version
    ON component_catalog (kind, version);
