package com.unionbigdata.teaching;

import lombok.extern.slf4j.Slf4j;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

/**
 * 启动类。
 * <p>
 * {@code @MapperScan} 扫描 mapper 包下的所有 MyBatis 接口并注册为 Bean，接口上无需再写 @Mapper。
 */
@Slf4j
@SpringBootApplication
@MapperScan("com.unionbigdata.teaching.mapper")
public class AgentApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext application = SpringApplication.run(AgentApplication.class, args);
        Environment env = application.getEnvironment();
        log.info("\n----------------------------------------------------------\n\t" +
                        "Application '{}' is running! Access URLs:\n\t" +
                        "Knife4j: \thttp://localhost:{}/doc.html\n" +
                        "OpenAPI: \thttp://localhost:{}/v3/api-docs\n" +
                        "----------------------------------------------------------",
                env.getProperty("spring.application.name"),
                env.getProperty("server.port"),
                env.getProperty("server.port"));
    }

}
