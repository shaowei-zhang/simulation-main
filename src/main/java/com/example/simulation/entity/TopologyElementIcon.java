package com.example.simulation.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 图纸图元自定义图标（base64 data URL）。
 *
 * <p>按「图纸 + 单个图元」保存：只替换当前图纸中指定 element.id 的图标，
 * 同类型其他图元与其他图纸均不受影响。图标只覆盖视觉，端子坐标仍取
 * component_catalog 的基础库定义。</p>
 *
 * @TableName topology_element_icon
 */
@TableName(value = "topology_element_icon")
@Data
public class TopologyElementIcon implements Serializable {
    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 图纸 ID（topology_documents.id） */
    private Long topologyId;

    /** 图元实例 ID（diagram.elements[].id），覆盖按单个设备生效 */
    private String elementId;

    /** 元件类型编码（component_catalog.kind），仅作参考，不参与唯一性判断 */
    private String elementKind;

    /** 图片内容，data URL（data:image/webp;base64,...） */
    private String imageBase64;

    /** 原图宽度（px），用于渲染时计算宽高比 */
    private Integer imageWidth;

    /** 原图高度（px） */
    private Integer imageHeight;

    /** 最近更新时间 */
    private LocalDateTime updatedAt;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}
