package com.unionbigdata.teaching.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.unionbigdata.teaching.common.Result;
import com.unionbigdata.teaching.service.IUserService;
import com.unionbigdata.teaching.vo.UserVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 用户模块（示例）：完整的 Controller → Service → Mapper → MySQL 调用链，新增模块时照此复制。
 * <p>
 * controller 只做三件事：接收参数、调用 service、包装成 {@link Result} 返回。业务规则写在 service。
 */
@Tag(name = "用户管理")
@RestController
@RequestMapping("/user")
public class UserController {

    private final IUserService userService;

    public UserController(IUserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "根据ID查询用户")
    @GetMapping("/{id}")
    public Result<UserVO> findById(@PathVariable Long id) {
        return Result.ok(userService.findById(id));
    }

    @Operation(summary = "新增用户", description = "content 为新增记录的ID")
    @PostMapping
    public Result<Long> saveUser(@Valid @RequestBody UserVO userVO) {
        return Result.ok(userService.saveUser(userVO));
    }

    @Operation(summary = "根据ID更新用户")
    @PutMapping("/{id}")
    public Result<Void> updateUser(@PathVariable Long id, @Valid @RequestBody UserVO userVO) {
        userService.updateUser(id, userVO);
        return Result.ok();
    }

    @Operation(summary = "根据ID删除用户", description = "content 表示是否真的删除了记录")
    @DeleteMapping("/{id}")
    public Result<Boolean> deleteUser(@PathVariable Long id) {
        return Result.ok(userService.deleteUser(id));
    }

    @Operation(summary = "查询用户列表", description = "keyword 可选，按姓名模糊匹配")
    @GetMapping("/list")
    public Result<List<UserVO>> findUserList(@RequestParam(required = false) String keyword) {
        return Result.ok(userService.findUserList(keyword));
    }

    @Operation(summary = "分页查询用户")
    @GetMapping("/page")
    public Result<IPage<UserVO>> pageUser(@RequestParam(defaultValue = "1") long page,
                                          @RequestParam(defaultValue = "10") long size,
                                          @RequestParam(required = false) String keyword) {
        return Result.ok(userService.pageUser(page, size, keyword));
    }

}
