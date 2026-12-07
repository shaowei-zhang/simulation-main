-- component_catalog 支持图片图标：version=版本2 起可整库使用图片，
-- 打点位置仍保存在 catalog_json.terminals，图片按 viewBox 等比绘制。
-- 可重复执行（幂等）。

ALTER TABLE component_catalog ADD COLUMN IF NOT EXISTS icon_type varchar(16) NOT NULL DEFAULT 'svg';
ALTER TABLE component_catalog ADD COLUMN IF NOT EXISTS image_url text;
ALTER TABLE component_catalog ADD COLUMN IF NOT EXISTS image_name varchar(255);
ALTER TABLE component_catalog ADD COLUMN IF NOT EXISTS image_mime varchar(64);
ALTER TABLE component_catalog ADD COLUMN IF NOT EXISTS image_width integer;
ALTER TABLE component_catalog ADD COLUMN IF NOT EXISTS image_height integer;

COMMENT ON COLUMN component_catalog.icon_type IS '图标载体：svg | image';
COMMENT ON COLUMN component_catalog.image_url IS '图片访问地址（如 /api/images/xxx.png）';
COMMENT ON COLUMN component_catalog.image_name IS '图片文件名（不含目录），文件存于 app.image-dir';
COMMENT ON COLUMN component_catalog.image_width IS '图片像素宽，用于计算宽高比';
COMMENT ON COLUMN component_catalog.image_height IS '图片像素高，用于计算宽高比';
