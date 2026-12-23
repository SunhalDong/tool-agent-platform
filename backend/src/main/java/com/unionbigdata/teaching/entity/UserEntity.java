package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * user 表。字段名用驼峰，MyBatis-Plus 自动映射到下划线列名（如 userName -> user_name）。
 */
@Data
@TableName("user")
public class UserEntity {

    /** 主键，数据库自增 */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String name;

    private Integer age;

    /** 性别：0-女 1-男 */
    private Integer gender;

}
