package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * entity_tag 表：实体与标签的关联。
 * entity_type 取值 AGENT / MCP_SERVER / SKILL，entity_id 为对应实体主键（无物理外键）。
 */
@Data
@TableName("entity_tag")
public class EntityTagEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String entityType;

    private Long entityId;

    private Long tagId;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createdAt;

}
