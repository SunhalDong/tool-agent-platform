package com.unionbigdata.teaching.vo;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 返回列表卡片 + 编辑详情共用VO
 */
@Data
public class SkillListVO {
    /** Skill 的id**/
    private Long id;

    /** 用户id**/
    @JsonProperty("user_id")
    private Long user_id;

    /** 拥有者展示名称（sys_user.nickname/username）**/
    private String ownerName;

    /** 技能名称**/
    private String name;

    /** 技能描述**/
    private String description;

    /** 技能内容（编辑回填用）**/
    private String content;

    /** 来源：INTERNAL内部创建，EXTERNAL外部导入 **/
    @JsonProperty("source_type")
    private String source_type;

    /** 外部导入包存储路径（编辑回填用）**/
    @JsonProperty("package_path")
    private String package_path;

    /** 技能版本**/
    private String version;

    /** 已发布版本号**/
    @JsonProperty("published_version")
    private String published_version;

    /** 最近发布时间**/
    @JsonProperty("published_at")
    private LocalDateTime published_at;

    private Integer status;

    @JsonProperty("created_at")
    private LocalDateTime created_at;

    @JsonProperty("updated_at")
    private LocalDateTime updated_at;

    /** 环境要求*/
    private String compatibility;

    /** 自定义元数据*/
    private String metadata;

    /** 示例*/
    private String example;

    /** skill是否公开*/
    @JsonProperty("isPublic")
    private Boolean isPublic;

    @JsonProperty("is_public")
    private Boolean is_public;
    private List<String> tags;
}