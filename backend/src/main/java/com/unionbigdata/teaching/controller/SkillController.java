package com.unionbigdata.teaching.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.unionbigdata.teaching.common.Result;
import com.unionbigdata.teaching.service.ISkillService;
import com.unionbigdata.teaching.vo.SkillListVO;
import com.unionbigdata.teaching.vo.SkillPageQuery;
import com.unionbigdata.teaching.vo.SkillSaveReq;
import jakarta.annotation.Resource;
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

    private Long getCurrentUserId() {
        return 1L;
    }

    /**创建skill*/
    @PostMapping
    public Result<Long> create(@RequestBody @Valid SkillSaveReq req) {
        return Result.ok(skillService.create(req, getCurrentUserId()));
    }

    /**保存skill*/
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody @Valid SkillSaveReq req) {
        skillService.update(id, req, getCurrentUserId());
        return Result.ok();
    }

    /**删除skill*/
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        skillService.delete(id, getCurrentUserId());
        return Result.ok();
    }

    /**发布版本*/
    @PostMapping("/{id}/publish")
    public Result<Void> publish(@PathVariable Long id) {
        skillService.publish(id, getCurrentUserId());
        return Result.ok();
    }

    @GetMapping("/page")
    public Result<Page<SkillListVO>> page(SkillPageQuery query) {
        return Result.ok(skillService.page(query, getCurrentUserId()));
    }

    /** 获取标签列表 */
    @GetMapping("/tags")
    public Result<List<String>> tags() {
        return Result.ok(skillService.getAllTags(getCurrentUserId()));
    }

    @GetMapping("/{id}")
    public Result<SkillListVO> detail(@PathVariable Long id) {
        return Result.ok(skillService.getDetail(id, getCurrentUserId()));
    }

    @PostMapping("/upload-zip")
    public Result<Map<String,Object>> uploadZip(@RequestPart MultipartFile file) {
        return Result.ok(skillService.uploadZip(file, getCurrentUserId()));
    }

    /**公开*/
    @PutMapping("/{id}/public")
    public Result<Void> setPublic(@PathVariable Long id, @RequestParam Integer isPublic) {
        skillService.updatePublicSwitch(id, isPublic, getCurrentUserId());
        return Result.ok();
    }
}
