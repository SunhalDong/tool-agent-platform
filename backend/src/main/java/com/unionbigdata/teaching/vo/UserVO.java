package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 用户 VO：接口的入参与出参都用它，不直接把数据库实体暴露给前端。
 * <p>
 * 校验注解（@NotBlank、@Min）只在 controller 对 @RequestBody 加了 @Valid 时生效，
 * 校验失败由 GlobalExceptionHandler 转成 {"code":"500","msg":"name 姓名不能为空"}。
 */
@Data
@Schema(description = "用户信息")
public class UserVO {

    @Schema(description = "用户ID（新增时不需要传，由数据库生成）", example = "1")
    private Long id;

    @NotBlank(message = "姓名不能为空")
    @Schema(description = "姓名", example = "张三")
    private String name;

    @Min(value = 0, message = "年龄不能小于 0")
    @Schema(description = "年龄", example = "20")
    private Integer age;

    @Schema(description = "性别：0-女 1-男", example = "1")
    private Integer gender;

}
