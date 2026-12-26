package com.unionbigdata.teaching.controller;

import com.unionbigdata.teaching.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 健康检查：确认进程存活与数据库连通。启动后先用它验收环境。
 */
@Tag(name = "健康检查")
@RestController
@RequestMapping("/health")
public class HealthController {
    
    private final JdbcTemplate jdbcTemplate;

    public HealthController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Operation(summary = "健康检查", description = "status 为进程状态，db 为数据库连通性")
    @GetMapping
    public Result<Map<String, Object>> health() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "UP");
        body.put("db", databaseUp() ? "UP" : "DOWN");
        return Result.ok(body);
    }

    private boolean databaseUp() {
        try {
            Integer one = jdbcTemplate.queryForObject("select 1", Integer.class);
            return one != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

}
