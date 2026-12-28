package com.unionbigdata.teaching.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.unionbigdata.teaching.entity.SkillEntity;
import com.unionbigdata.teaching.vo.SkillListVO;
import com.unionbigdata.teaching.vo.SkillPageQuery;
import com.unionbigdata.teaching.vo.SkillSaveReq;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

public interface ISkillService extends IService<SkillEntity> {
    Long create(SkillSaveReq req, Long loginUserId); // 新建skill

    void update(Long id, SkillSaveReq req, Long loginUserId); // 更新skill并保存

    void publish(Long id, Long loginUserId); // 发布skill

    Page<SkillListVO> page(SkillPageQuery query, Long loginUserId); // 查询

    SkillListVO getDetail(Long id, Long loginUserId);

    Map<String, Object> uploadZip(MultipartFile file, Long loginUserId); // 上传外部包

    void updatePublicSwitch(Long id, Integer isPublic, Long loginUserId);

    void updateStatus(Long id, Integer status, Long loginUserId); //启用 or 禁用

    void delete(Long id, Long loginUserId);

    /** 获取全部标签用于筛选下拉框 */
    List<String> getAllTags(Long loginUserId);
}