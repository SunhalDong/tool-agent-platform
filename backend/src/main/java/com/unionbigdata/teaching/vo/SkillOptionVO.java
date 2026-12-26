package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "可选 Skill")
public class SkillOptionVO {
    private Long id;
    private String name;
    private String description;
    private String version;
    private String sourceType;
    private Integer status;
}
