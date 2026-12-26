package com.unionbigdata.teaching.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.unionbigdata.teaching.dto.AgentMcpBindRequest;
import com.unionbigdata.teaching.dto.AgentRecentRequest;
import com.unionbigdata.teaching.dto.AgentSaveRequest;
import com.unionbigdata.teaching.dto.AgentSkillBindRequest;
import com.unionbigdata.teaching.dto.AgentTagCreateRequest;
import com.unionbigdata.teaching.dto.AgentToolAuthRequest;
import com.unionbigdata.teaching.dto.AgentVisibilityRequest;
import com.unionbigdata.teaching.vo.AgentDetailVO;
import com.unionbigdata.teaching.vo.AgentListVO;
import com.unionbigdata.teaching.vo.AgentOptionsVO;
import com.unionbigdata.teaching.vo.AgentPublishVO;
import com.unionbigdata.teaching.vo.AgentRecentVO;
import com.unionbigdata.teaching.vo.TagVO;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface IAgentService {

    IPage<AgentListVO> pageAgents(long page, long size, String keyword, Integer status, Integer isPublic,
                                  Long tagId, Long currentUserId);

    AgentDetailVO getAgentDetail(Long id, Long currentUserId);

    Long createAgent(AgentSaveRequest request, Long currentUserId);

    void updateAgent(Long id, AgentSaveRequest request, Long currentUserId);

    void deleteAgent(Long id, Long currentUserId);

    void updateAgentVisibility(Long id, AgentVisibilityRequest request, Long currentUserId);

    void bindMcp(Long id, AgentMcpBindRequest request, Long currentUserId);

    void bindTools(Long id, AgentToolAuthRequest request, Long currentUserId);

    void bindSkills(Long id, AgentSkillBindRequest request, Long currentUserId);

    List<AgentRecentVO> listRecent(Long currentUserId);

    void touchRecent(AgentRecentRequest request, Long currentUserId);

    void removeRecent(Long recentId, Long currentUserId);

    AgentPublishVO publishAgent(Long id, Long currentUserId);

    AgentOptionsVO getOptions(Long currentUserId);

    TagVO createTag(AgentTagCreateRequest request, Long currentUserId);

    String uploadAvatar(MultipartFile file, Long currentUserId);

    Resource loadAvatar(String filename);
}
