-- 图纸图元自定义图标：电能 / 热能图纸编辑模式下，为某个图元上传的图片
-- （base64 data URL），按「图纸 + 图元实例」唯一，只替换当前设备的图标。
CREATE TABLE IF NOT EXISTS topology_element_icon (
    id            BIGSERIAL PRIMARY KEY,
    topology_id   BIGINT       NOT NULL,
    element_id    VARCHAR(128) NOT NULL,
    element_kind  VARCHAR(100),
    image_base64  TEXT         NOT NULL,
    image_width   INTEGER,
    image_height  INTEGER,
    updated_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_topology_element_icon_element UNIQUE (topology_id, element_id)
);

CREATE INDEX IF NOT EXISTS idx_topology_element_icon_topology
    ON topology_element_icon (topology_id);
