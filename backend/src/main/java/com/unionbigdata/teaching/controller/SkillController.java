package com.unionbigdata.teaching.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.unionbigdata.teaching.common.CurrentUserSupport;
import com.unionbigdata.teaching.common.Result;
import com.unionbigdata.teaching.service.ISkillService;
import com.unionbigdata.teaching.vo.SkillListVO;
import com.unionbigdata.teaching.vo.SkillPageQuery;
import com.unionbigdata.teaching.vo.SkillSaveReq;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v3/skill")
public class SkillController {
    @Resource
    private ISkillService skillService;

    @Resource
    private CurrentUserSupport currentUserSupport;

    /**创建skill*/
    @PostMapping
    public Result<Long> create(@RequestBody @Valid SkillSaveReq req, HttpServletRequest request) {
        return Result.ok(skillService.create(req, currentUserSupport.requireUserId(request)));
    }

    /**保存skill*/
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody @Valid SkillSaveReq req, HttpServletRequest request) {
        skillService.update(id, req, currentUserSupport.requireUserId(request));
        return Result.ok();
    }

    /**删除skill*/
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id, HttpServletRequest request) {
        skillService.delete(id, currentUserSupport.requireUserId(request));
        return Result.ok();
    }

    /**发布版本*/
    @PostMapping("/{id}/publish")
    public Result<Void> publish(@PathVariable Long id, HttpServletRequest request) {
        skillService.publish(id, currentUserSupport.requireUserId(request));
        return Result.ok();
    }

    @GetMapping("/page")
    public Result<Page<SkillListVO>> page(SkillPageQuery query, HttpServletRequest request) {
        return Result.ok(skillService.page(query, currentUserSupport.requireUserId(request)));
    }

    /** 获取标签列表 */
    @GetMapping("/tags")
    public Result<List<String>> tags(HttpServletRequest request) {
        return Result.ok(skillService.getAllTags(currentUserSupport.requireUserId(request)));
    }

    @GetMapping("/{id}")
    public Result<SkillListVO> detail(@PathVariable Long id, HttpServletRequest request) {
        return Result.ok(skillService.getDetail(id, currentUserSupport.requireUserId(request)));
    }

    @PostMapping("/upload-zip")
    public Result<Map<String,Object>> uploadZip(@RequestPart MultipartFile file, HttpServletRequest request) {
        return Result.ok(skillService.uploadZip(file, currentUserSupport.requireUserId(request)));
    }

    /**公开*/
    @PutMapping("/{id}/public")
    public Result<Void> setPublic(@PathVariable Long id, @RequestParam Integer isPublic, HttpServletRequest request) {
        skillService.updatePublicSwitch(id, isPublic, currentUserSupport.requireUserId(request));
        return Result.ok();
    }

    /** 启用/禁用 Skill：status 0禁用，1启用 */
    @PutMapping("/{id}/status")
    public Result<Void> setStatus(@PathVariable Long id, @RequestParam Integer status, HttpServletRequest request) {
        skillService.updateStatus(id, status, currentUserSupport.requireUserId(request));
        return Result.ok();
    }
}
