package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName(value = "skill", autoResultMap = true)
public class SkillEntity {
    @TableId(value = "id", type = IdType.AUTO)
    /** 技能id **/
    private Long id;

    /** 用户id **/
    @TableField("user_id")
    private Long userId;

    /** 技能名称 **/
    private String name;

    /** 技能描述 **/
    private String description;

    /** 技能内容，compatibility/metadata/example全部放这里markdown **/
    private String content;

    /** 来源：INTERNAL内部创建，EXTERNAL外部导入 **/
    @TableField("source_type")
    private String sourceType;

    /** 外部导入包存储路径（文件树在该目录下） **/
    @TableField("package_path")
    private String packagePath;

    /** 技能版本 **/
    private String version;

    /** 已发布版本号 **/
    @TableField("published_version")
    private String publishedVersion;

    /** 最新更新时间 **/
    @TableField("published_at")
    private LocalDateTime publishedAt;

    /** 状态：0禁用，1启用 **/
    private Integer status;

    /** 最新更新人id **/
    @TableField("updated_by")
    private Long updatedBy;

    /** 创建时间 **/
    @TableField("created_at")
    private LocalDateTime createdAt;

    /** 更新时间 **/
    @TableField("updated_at")
    private LocalDateTime updatedAt;

    /** 环境要求 */
    private String compatibility;

    /** 自定义元数据 */
    private String metadata;

    /**
     * 示例
     * 复制或通过 选择工具名称，告诉Agent这个工具该如何使用
     */
    private String example;

    /** skill是否公开 */
    @TableField("is_public")
    private Boolean isPublic;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getSourceType() {
        return sourceType;
    }

    public void setSourceType(String sourceType) {
        this.sourceType = sourceType;
    }

    public String getPackagePath() {
        return packagePath;
    }

    public void setPackagePath(String packagePath) {
        this.packagePath = packagePath;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public String getPublishedVersion() {
        return publishedVersion;
    }

    public void setPublishedVersion(String publishedVersion) {
        this.publishedVersion = publishedVersion;
    }

    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(LocalDateTime publishedAt) {
        this.publishedAt = publishedAt;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Long getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(Long updatedBy) {
        this.updatedBy = updatedBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getCompatibility() {
        return compatibility;
    }

    public void setCompatibility(String compatibility) {
        this.compatibility = compatibility;
    }

    public String getMetadata() {
        return metadata;
    }

    public void setMetadata(String metadata) {
        this.metadata = metadata;
    }

    public String getExample() {
        return example;
    }

    public void setExample(String example) {
        this.example = example;
    }

    public Boolean getIsPublic() {
        return isPublic;
    }

    public void setIsPublic(Boolean isPublic) {
        this.isPublic = isPublic;
    }

}
