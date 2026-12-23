package com.unionbigdata.teaching.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 文档信息。
 * <p>
 * 接口注解：类上 @Tag（分组名），方法上 @Operation(summary)（接口说明），字段上 @Schema(description)。
 * 启动后访问 http://localhost:8080/doc.html 查看 Knife4j 调试界面。
 */
@Configuration
public class SwaggerConfig {

    @Bean
    public OpenAPI openApi() {
        return new OpenAPI().info(new Info()
                .title("智能体平台 API")
                .description("智能体平台后端接口文档")
                .version("v1.0"));
    }

}
