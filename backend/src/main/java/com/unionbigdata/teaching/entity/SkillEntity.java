package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName(value = "skill", autoResultMap = true)
public class SkillEntity {
    @TableId(value = "id", type = IdType.AUTO)
    /** 技能id **/
    private Long id;

    /** 用户id **/
    @TableField("user_id")
    private Long user_id;

    /** 技能名称 **/
    private String name;

    /** 技能描述 **/
    private String description;

    /** 技能内容，compatibility/metadata/example全部放这里markdown **/
    private String content;

    /** 来源：INTERNAL内部创建，EXTERNAL外部导入 **/
    @TableField("source_type")
    private String source_type;

    /** 外部导入包存储路径（文件树在该目录下） **/
    private String package_path;

    /** 技能版本 **/
    private String version;

    /** 已发布版本号 **/
    @TableField("published_version")
    private String published_version;

    /** 最新更新时间 **/
    private LocalDateTime published_at;

    /** 状态：0禁用，1启用 **/
    private Integer status;

    /** 最新更新人id **/
    @TableField("updated_by")
    private Long updated_by;

    /** 创建时间 **/
    @TableField("created_at")
    private LocalDateTime created_at;

    /** 更新时间 **/
    @TableField("updated_at")
    private LocalDateTime updated_at;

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
    private Boolean is_public;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUser_id() {
        return user_id;
    }

    public void setUser_id(Long user_id) {
        this.user_id = user_id;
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

    public String getSource_type() {
        return source_type;
    }

    public void setSource_type(String source_type) {
        this.source_type = source_type;
    }

    public String getPackage_path() {
        return package_path;
    }

    public void setPackage_path(String package_path) {
        this.package_path = package_path;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public String getPublished_version() {
        return published_version;
    }

    public void setPublished_version(String published_version) {
        this.published_version = published_version;
    }

    public LocalDateTime getPublished_at() {
        return published_at;
    }

    public void setPublished_at(LocalDateTime published_at) {
        this.published_at = published_at;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Long getUpdated_by() {
        return updated_by;
    }

    public void setUpdated_by(Long updated_by) {
        this.updated_by = updated_by;
    }

    public LocalDateTime getCreated_at() {
        return created_at;
    }

    public void setCreated_at(LocalDateTime created_at) {
        this.created_at = created_at;
    }

    public LocalDateTime getUpdated_at() {
        return updated_at;
    }

    public void setUpdated_at(LocalDateTime updated_at) {
        this.updated_at = updated_at;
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

    public Boolean getIs_public() {
        return is_public;
    }

    public void setIs_public(Boolean is_public) {
        this.is_public = is_public;
    }

}