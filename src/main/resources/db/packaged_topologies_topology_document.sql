-- 封装模块（packaged_topologies）与拓扑图纸（topology_documents）建立关联：
-- 记录该模块是从哪张图纸封装出来的，前端点击模块卡片即可跳回原始拓扑。
-- 图纸被删除时模块保留，来源置空（ON DELETE SET NULL）。
-- PostgreSQL 语法，可重复执行。

ALTER TABLE packaged_topologies
    ADD COLUMN IF NOT EXISTS topology_document_id BIGINT;

COMMENT ON COLUMN packaged_topologies.topology_document_id IS '来源拓扑文档 ID（topology_documents.id）';

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_packaged_topologies_document'
    ) THEN
        ALTER TABLE packaged_topologies
            ADD CONSTRAINT fk_packaged_topologies_document
            FOREIGN KEY (topology_document_id)
            REFERENCES topology_documents (id)
            ON DELETE SET NULL;
    END IF;
END
$$;

CREATE INDEX IF NOT EXISTS idx_packaged_topologies_document
    ON packaged_topologies (topology_document_id);
