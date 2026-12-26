package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "发布结果")
public class AgentPublishVO {
    @Schema(description = "新版本号")
    private String publishedVersion;
    @Schema(description = "发布时间")
    private LocalDateTime publishedAt;
    @Schema(description = "状态（1已发布）")
    private Integer status;
}
