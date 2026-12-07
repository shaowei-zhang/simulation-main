-- topology_element_icon 从「按图纸 + 元件类型」升级为「按图纸 + 单个图元」覆盖。
-- 旧数据会按图纸 JSON 中同 kind 的每个元件展开成多条记录，升级后互不影响。
-- 可重复执行（幂等）。

ALTER TABLE topology_element_icon ADD COLUMN IF NOT EXISTS element_id varchar(128);
ALTER TABLE topology_element_icon ADD COLUMN IF NOT EXISTS image_width integer;
ALTER TABLE topology_element_icon ADD COLUMN IF NOT EXISTS image_height integer;

-- 旧唯一键 (topology_id, element_kind) 会阻止同一 kind 展开成多行，先移除。
ALTER TABLE topology_element_icon DROP CONSTRAINT IF EXISTS uk_topology_element_icon;

-- 历史数据可能带显式 ID 导入过，先对齐自增序列，避免展开时主键冲突。
SELECT setval(
    pg_get_serial_sequence('topology_element_icon', 'id'),
    COALESCE((SELECT MAX(id) FROM topology_element_icon), 0) + 1,
    false
);

-- 旧记录展开：同一 kind 在图中有几个实例，就复制几份，各自绑定 element_id。
INSERT INTO topology_element_icon (topology_id, element_id, element_kind, image_base64, updated_at)
SELECT
    i.topology_id,
    el ->> 'id',
    i.element_kind,
    i.image_base64,
    i.updated_at
FROM topology_element_icon i
JOIN topology_documents d ON d.id = i.topology_id
CROSS JOIN LATERAL jsonb_array_elements(
    COALESCE(COALESCE(d.diagram_json, '{}')::jsonb -> 'elements', '[]'::jsonb)
) el
WHERE i.element_id IS NULL
  AND btrim(COALESCE(el ->> 'kind', '')) = btrim(i.element_kind);

-- 无法匹配到元件的旧记录直接清理（没有 element_id 已无法参与新渲染）。
DELETE FROM topology_element_icon WHERE element_id IS NULL;

ALTER TABLE topology_element_icon ALTER COLUMN element_id SET NOT NULL;
ALTER TABLE topology_element_icon ALTER COLUMN element_kind DROP NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_topology_element_icon_element
    ON topology_element_icon (topology_id, element_id);
