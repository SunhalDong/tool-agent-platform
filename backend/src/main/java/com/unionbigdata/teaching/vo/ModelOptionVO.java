package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "厂商下的可选模型")
public class ModelOptionVO {
    @Schema(description = "实际调用 API 时传给 model 字段的模型 ID")
    private String id;

    @Schema(description = "页面展示名称")
    private String name;
}
