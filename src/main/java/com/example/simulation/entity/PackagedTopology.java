package com.example.simulation.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 
 * @TableName packaged_topologies
 */
@TableName(value ="packaged_topologies")
@Data
public class PackagedTopology implements Serializable {
    /**
     * 
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 
     */
    private String description;

    /**
     * 
     */
    private String entryJson;

    /**
     * 
     */
    private String name;

    /**
     * 
     */
    private LocalDateTime updatedAt;

    /**
     * 来源拓扑文档 ID（topology_documents.id）
     */
    private Long topologyDocumentId;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}