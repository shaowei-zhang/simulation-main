package com.example.simulation.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 
 * @TableName component_catalog
 */
@TableName(value ="component_catalog")
@Data
public class ComponentCatalog implements Serializable {
    /**
     * 
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 
     */
    private String catalogJson;

    /**
     * 
     */
    private String category;

    /**
     * 
     */
    private String description;

    /**
     * 
     */
    private String kind;

    /**
     * 
     */
    private String name;

    /**
     * 元件版本，如「版本1」「版本2」；同一 kind 的不同版本可保存各自的图标与端子坐标。
     */
    private String version;

    /**
     * 图标载体：svg（默认）| image。
     */
    private String iconType;

    /**
     * 图片地址（相对路径 /component-icons/... 或 data URL），iconType=image 时使用。
     * 保存时会整体覆盖：改回 svg 图标时必须把该列清空，因此强制写入 null。
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String imageUrl;

    /**
     * 图片文件名（不含目录），文件存于 app.image-dir。
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String imageName;

    /**
     * 图片 MIME 类型。
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String imageMime;

    /**
     * 图片像素宽，用于计算渲染宽高比。
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer imageWidth;

    /**
     * 图片像素高，用于计算渲染宽高比。
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer imageHeight;

    /**
     * 
     */
    private LocalDateTime updatedAt;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}