package com.unionbigdata.teaching.vo;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 新建，修改入参
 * 前端表单
 */
@Data
public class SkillSaveReq {
    @NotBlank(message = "技能名称不能为空")
    private String name;

    private String description;

    private String content;

    @NotBlank(message = "来源类型不能为空")
    private String source_type;

    private String package_path;

    @NotBlank(message = "版本号不能为空")
    private String version;

    /**环境要求*/
    private String compatibility;

    private String metadata;

    private String example;

    private Boolean is_public;
}
