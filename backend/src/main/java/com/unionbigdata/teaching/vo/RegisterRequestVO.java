package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 注册入参。
 */
@Data
@Schema(description = "注册请求")
public class RegisterRequestVO {

    @NotBlank(message = "用户名不能为空")
    @Size(max = 50, message = "用户名长度不能超过 50")
    @Schema(description = "用户名（唯一）", example = "zhangsan")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 100, message = "密码长度需在 6~100 之间")
    @Schema(description = "密码（至少 6 位）", example = "123456")
    private String password;

    @Size(max = 100, message = "昵称长度不能超过 100")
    @Schema(description = "昵称（可选，不填默认使用用户名）", example = "张三")
    private String nickname;
}
