package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** tag 表：Agent / MCP 服务 / Skill 共用的标签。 */
@Data
@TableName("tag")
public class TagEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String name;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createdAt;

}
