package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 登录成功返回：token 用于后续请求的 Authorization: Bearer 头。
 */
@Data
@Schema(description = "登录结果")
public class LoginVO {

    @Schema(description = "登录令牌")
    private String token;

    @Schema(description = "用户ID", example = "1")
    private Long id;

    @Schema(description = "用户名", example = "admin")
    private String username;

    @Schema(description = "昵称", example = "管理员")
    private String nickname;

    @Schema(description = "头像地址")
    private String avatar;
}
