package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 测试连接成功时的结果。
 * 失败时不返回该对象：按接口规范抛业务码 1006（MCP Server 连接失败）或 400（配置错误），同时数据库 health_status 记为 fail。
 */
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
