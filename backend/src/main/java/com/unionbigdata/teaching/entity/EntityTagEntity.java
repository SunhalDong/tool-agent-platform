package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Data
@Accessors(chain = true)
@TableName("entity_tag")
public class EntityTagEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String entityType;
    private Long entityId;
    private Long tagId;
    private LocalDateTime createdAt;
}
