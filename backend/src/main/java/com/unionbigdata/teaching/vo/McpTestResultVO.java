package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/** 测试连接结果。即使失败也返回 code=200，用 content.ok 区分。 */
@Data
@Schema(description = "MCP 测试连接结果")
public class McpTestResultVO {

    @Schema(description = "是否连接成功")
    private Boolean ok;

    @Schema(description = "结果说明，失败时为失败原因")
    private String message;

    @Schema(description = "成功时返回发现到的工具数量")
    private Integer toolCount;

    @Schema(description = "耗时（毫秒）")
    private Long latencyMs;

    @Schema(description = "本次检查时间")
    private LocalDateTime checkedAt;

}
