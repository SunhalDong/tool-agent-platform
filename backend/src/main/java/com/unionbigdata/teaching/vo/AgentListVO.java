package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@Schema(description = "Agent 列表项")
public class AgentListVO {
    @Schema(description = "Agent ID")
    private Long id;
    @Schema(description = "名称")
    private String name;
    @Schema(description = "简介")
    private String description;
    @Schema(description = "头像地址")
    private String avatar;
    @Schema(description = "标签列表")
    private List<TagVO> tags = new ArrayList<>();
    @Schema(description = "状态：0草稿，1已发布，2已下线")
    private Integer status;
    @Schema(description = "编辑模式：SINGLE 等")
    private String editMode;
    @Schema(description = "Agent类型：CHAT")
    private String agentType;
    @Schema(description = "模型名称")
    private String modelName;
    @Schema(description = "拥有人ID")
    private Long ownerId;
    @Schema(description = "拥有人显示名")
    private String ownerName;
    @Schema(description = "最后更新人ID")
    private Long updatedBy;
    @Schema(description = "最后更新人显示名")
    private String updatedByName;
    @Schema(description = "创建时间")
    private LocalDateTime createdAt;
    @Schema(description = "最后更新时间")
    private LocalDateTime updatedAt;
    @Schema(description = "已发布版本号")
    private String publishedVersion;
    @Schema(description = "最近发布时间")
    private LocalDateTime publishedAt;
    @Schema(description = "是否已发布")
    private Boolean published;
    @Schema(description = "是否公开：0私密，1公开")
    private Integer isPublic;
}
