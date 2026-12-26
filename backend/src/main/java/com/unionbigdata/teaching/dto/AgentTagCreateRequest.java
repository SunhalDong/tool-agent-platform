package com.unionbigdata.teaching.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "新建标签请求")
public class AgentTagCreateRequest {
    @NotBlank(message = "标签名称不能为空")
    @Size(max = 50, message = "标签名称不能超过50个字符")
    @Schema(description = "标签名称；已存在时返回已有标签", requiredMode = Schema.RequiredMode.REQUIRED)
    private String name;
}
