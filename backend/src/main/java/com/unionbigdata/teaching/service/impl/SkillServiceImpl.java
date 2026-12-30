package com.unionbigdata.teaching.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unionbigdata.teaching.common.BusinessException;
import com.unionbigdata.teaching.common.ErrorCode;
import com.unionbigdata.teaching.entity.AgentSkillEntity;
import com.unionbigdata.teaching.entity.SkillEntity;
import com.unionbigdata.teaching.entity.SysUserEntity;
import com.unionbigdata.teaching.mapper.AgentSkillMapper;
import com.unionbigdata.teaching.mapper.SkillMapper;
import com.unionbigdata.teaching.mapper.SysUserMapper;
import com.unionbigdata.teaching.service.ISkillService;
import com.unionbigdata.teaching.vo.SkillListVO;
import com.unionbigdata.teaching.vo.SkillPageQuery;
import com.unionbigdata.teaching.vo.SkillSaveReq;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
public class SkillServiceImpl extends ServiceImpl<SkillMapper, SkillEntity> implements ISkillService {

    @Resource
    private AgentSkillMapper agentSkillMapper;

    @Resource
    private SysUserMapper sysUserMapper;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public Long create(SkillSaveReq req, Long loginUserId) {
        checkDuplicate(loginUserId, req.getName(), req.getVersion(), null);

        SkillEntity entity = new SkillEntity();
        LocalDateTime now = LocalDateTime.now();

        entity.setUserId(loginUserId);
        entity.setName(req.getName());
        entity.setDescription(req.getDescription());
        entity.setContent(req.getContent());
        entity.setSourceType(req.getSource_type());
        entity.setPackagePath(req.getPackage_path());
        entity.setVersion(req.getVersion());
        entity.setCompatibility(req.getCompatibility());
        entity.setMetadata(req.getMetadata());
        entity.setExample(req.getExample());
        entity.setIsPublic(Boolean.TRUE.equals(req.getIs_public()));

        entity.setPublishedVersion(null);
        entity.setPublishedAt(null);
        entity.setStatus(1);
        entity.setUpdatedBy(loginUserId);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);

        this.save(entity);
        return entity.getId();
    }

    @Override
    public void update(Long id, SkillSaveReq req, Long loginUserId) {
        SkillEntity entity = this.getById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, "Skill 不存在，id=" + id);
        }
        requireOwner(entity, loginUserId, "无权编辑该 Skill");

        checkDuplicate(entity.getUserId(), req.getName(), req.getVersion(), id);

        entity.setName(req.getName());
        entity.setDescription(req.getDescription());
        entity.setContent(req.getContent());
        entity.setSourceType(req.getSource_type());
        entity.setPackagePath(req.getPackage_path());
        entity.setVersion(req.getVersion());
        entity.setCompatibility(req.getCompatibility());
        entity.setMetadata(req.getMetadata());
        entity.setExample(req.getExample());
        if (req.getIs_public() != null) {
            entity.setIsPublic(req.getIs_public());
        }

        entity.setUpdatedBy(loginUserId);
        entity.setUpdatedAt(LocalDateTime.now());

        this.updateById(entity);
    }

    @Override
    public void delete(Long id, Long loginUserId) {
        SkillEntity entity = this.getById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, "Skill 不存在，id=" + id);
        }
        requireOwner(entity, loginUserId, "无权删除该 Skill");

        Number bindCount = agentSkillMapper.selectCount(
                new QueryWrapper<AgentSkillEntity>().eq("skill_id", id));
        if (bindCount != null && bindCount.longValue() > 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "该 Skill 已被 Agent 绑定，请先解绑后再删除");
        }

        this.removeById(id);
    }

    @Override
    public void publish(Long id, Long loginUserId) {
        SkillEntity entity = this.getById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, "Skill 不存在，id=" + id);
        }
        requireOwner(entity, loginUserId, "无权发布该 Skill");

        LocalDateTime now = LocalDateTime.now();
        entity.setPublishedVersion(entity.getVersion());
        entity.setPublishedAt(now);
        entity.setUpdatedBy(loginUserId);
        entity.setUpdatedAt(now);

        this.updateById(entity);
    }

    @Override
    public void updateStatus(Long id, Integer status, Long loginUserId) {
        SkillEntity entity = this.getById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, "Skill 不存在，id=" + id);
        }
        requireOwner(entity, loginUserId, "无权操作该 Skill");
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "状态值非法，仅支持 0 禁用 / 1 启用");
        }

        entity.setStatus(status);
        entity.setUpdatedBy(loginUserId);
        entity.setUpdatedAt(LocalDateTime.now());
        this.updateById(entity);
    }

    @Override
    public Page<SkillListVO> page(SkillPageQuery query, Long loginUserId) {
        long pageNum = (query != null && query.getPageNum() != null && query.getPageNum() > 0)
                ? query.getPageNum()
                : 1L;
        long pageSize = (query != null && query.getPageSize() != null && query.getPageSize() > 0)
                ? query.getPageSize()
                : 20L;

        QueryWrapper<SkillEntity> wrapper = new QueryWrapper<>();
        // 可见范围：公开的，或自己创建的（私密仅拥有者可见）
        long uid = loginUserId == null ? 1L : loginUserId;
        wrapper.and(w -> w.eq("is_public", 1).or().eq("user_id", uid));

        if (query != null) {
            String filterType = query.getFilterType();
            if ("public".equalsIgnoreCase(filterType)) {
                wrapper.eq("is_public", 1);
            } else if ("private".equalsIgnoreCase(filterType)) {
                wrapper.eq("is_public", 0);
            }

            String keyword = query.getKeyword();
            if (keyword != null && !keyword.trim().isEmpty()) {
                String kw = keyword.trim();
                wrapper.and(w -> {
                    w.like("name", kw);
                    if (kw.matches("\\d+")) {
                        w.or().eq("id", Long.valueOf(kw));
                    }
                });
            }

            // 标签筛选：匹配 metadata JSON 中的 "tag"
            String tag = query.getTag();
            if (tag != null && !tag.trim().isEmpty()) {
                String quoted = "\"" + tag.trim().replace("\"", "\\\"") + "\"";
                wrapper.like("metadata", quoted);
            }
        }

        wrapper.orderByDesc("updated_at");

        Page<SkillEntity> entityPage = this.page(new Page<>(pageNum, pageSize), wrapper);
        Page<SkillListVO> voPage = new Page<>(entityPage.getCurrent(), entityPage.getSize(), entityPage.getTotal());

        List<SkillListVO> records = new ArrayList<>();
        Map<Long, String> ownerNames = loadOwnerNames(entityPage.getRecords());
        if (entityPage.getRecords() != null) {
            for (SkillEntity entity : entityPage.getRecords()) {
                records.add(toListVO(entity, ownerNames.get(entity.getUserId())));
            }
        }
        voPage.setRecords(records);
        return voPage;
    }

    @Override
    public List<String> getAllTags(Long loginUserId) {
        long uid = loginUserId == null ? 1L : loginUserId;
        List<SkillEntity> all = this.list(new QueryWrapper<SkillEntity>()
                .and(w -> w.eq("is_public", 1).or().eq("user_id", uid)));
        Set<String> tagSet = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        if (all != null) {
            for (SkillEntity entity : all) {
                tagSet.addAll(parseTags(entity.getMetadata()));
            }
        }
        return new ArrayList<>(tagSet);
    }

    @Override
    public SkillListVO getDetail(Long id, Long loginUserId) {
        SkillEntity entity = this.getById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, "Skill 不存在，id=" + id);
        }
        if (!canView(entity, loginUserId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权查看该 Skill");
        }
        return toListVO(entity);
    }

    @Override
    public void updatePublicSwitch(Long id, Integer isPublic, Long loginUserId) {
        SkillEntity entity = this.getById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCode.SKILL_NOT_FOUND, "Skill 不存在，id=" + id);
        }
        requireOwner(entity, loginUserId, "无权修改该 Skill 的公开状态");

        entity.setIsPublic(isPublic != null && isPublic == 1);
        entity.setUpdatedBy(loginUserId);
        entity.setUpdatedAt(LocalDateTime.now());

        this.updateById(entity);
    }

    @Override
    public Map<String, Object> uploadZip(MultipartFile file, Long loginUserId) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "上传文件不能为空");
        }
        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || !originalFilename.toLowerCase().endsWith(".zip")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "仅支持 .zip 格式的 Skill 包");
        }

        String uuid = UUID.randomUUID().toString().replace("-", "");
        Path rootDir = Paths.get(System.getProperty("user.dir"), "uploads", "skill-packages", uuid)
                .toAbsolutePath().normalize();

        int maxFiles = 2000;
        long maxUncompressedBytes = 500L * 1024 * 1024; // 解压后总大小上限 500MB，防 zip bomb
        try {
            Files.createDirectories(rootDir);

            long totalBytes = 0L;
            try (ZipInputStream zis = new ZipInputStream(file.getInputStream(), StandardCharsets.UTF_8)) {
                ZipEntry entry;
                int count = 0;
                while ((entry = zis.getNextEntry()) != null) {
                    String entryName = entry.getName();
                    if (entryName == null || entryName.trim().isEmpty()) {
                        continue;
                    }
                    entryName = entryName.replace("\\", "/");
                    if (entryName.contains("__MACOSX") || entryName.endsWith(".DS_Store")) {
                        continue;
                    }
                    if (++count > maxFiles) {
                        throw new BusinessException(ErrorCode.BAD_REQUEST, "包内文件数量过多，最多支持 " + maxFiles + " 个文件");
                    }

                    Path target = rootDir.resolve(entryName).normalize();
                    if (!target.startsWith(rootDir)) {
                        throw new BusinessException(ErrorCode.BAD_REQUEST, "非法压缩包路径: " + entryName);
                    }

                    if (entry.isDirectory()) {
                        Files.createDirectories(target);
                    } else {
                        if (target.getParent() != null) {
                            Files.createDirectories(target.getParent());
                        }
                        totalBytes += copyWithLimit(zis, target, maxUncompressedBytes - totalBytes);
                    }
                    zis.closeEntry();
                }
            }
        } catch (RuntimeException e) {
            throw e;
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "解压 Skill 包失败: " + e.getMessage());
        }

        List<Map<String, Object>> files = new ArrayList<>();
        List<Map<String, Object>> tree = new ArrayList<>();
        String skillMdContent = "";
        String skillMdPath = "";
        int bestSkillDepth = Integer.MAX_VALUE;

        String rootName = originalFilename.replaceAll("(?i)\\.zip$", "");

        try (Stream<Path> walk = Files.walk(rootDir)) {
            List<Path> paths = walk.filter(p -> !p.equals(rootDir)).sorted().collect(Collectors.toList());
            for (Path p : paths) {
                String rel = rootDir.relativize(p).toString().replace("\\", "/");
                String fileName = p.getFileName().toString();
                boolean isDir = Files.isDirectory(p);
                long size = isDir ? 0 : Files.size(p);
                int level = rel.split("/").length;

                if (!isDir) {
                    Map<String, Object> item = new HashMap<>();
                    item.put("name", fileName);
                    item.put("path", rel);
                    item.put("size", size);
                    item.put("level", level);
                    files.add(item);

                    if (fileName.equalsIgnoreCase("skill.md") && level < bestSkillDepth) {
                        bestSkillDepth = level;
                        skillMdPath = rel;
                        skillMdContent = Files.readString(p, StandardCharsets.UTF_8);
                    }
                }
            }
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "读取解压文件失败: " + e.getMessage());
        }

        Map<String, Map<String, Object>> nodeMap = new HashMap<>();
        List<Map<String, Object>> rootChildren = new ArrayList<>();

        try (Stream<Path> walk = Files.walk(rootDir)) {
            List<Path> paths = walk.filter(p -> !p.equals(rootDir))
                    .sorted(Comparator.comparingInt((Path p) -> {
                        String rel = rootDir.relativize(p).toString().replace("\\", "/");
                        return rel.split("/").length;
                    }).thenComparing(p -> rootDir.relativize(p).toString()))
                    .collect(Collectors.toList());

            for (Path p : paths) {
                String rel = rootDir.relativize(p).toString().replace("\\", "/");
                String[] parts = rel.split("/");
                if (parts.length > 3) {
                    continue;
                }
                String parentPath = parts.length == 1 ? "" : rel.substring(0, rel.lastIndexOf('/'));
                String name = p.getFileName().toString();
                boolean isDir = Files.isDirectory(p);
                long size = 0;
                try {
                    size = isDir ? 0 : Files.size(p);
                } catch (IOException ignored) {
                }

                Map<String, Object> node = new HashMap<>();
                node.put("name", name);
                node.put("path", rel);
                node.put("isDir", isDir);
                node.put("size", size);
                node.put("children", new ArrayList<Map<String, Object>>());
                nodeMap.put(rel, node);

                if (parentPath.isEmpty()) {
                    rootChildren.add(node);
                } else {
                    Map<String, Object> parent = nodeMap.get(parentPath);
                    if (parent != null) {
                        @SuppressWarnings("unchecked")
                        List<Map<String, Object>> children = (List<Map<String, Object>>) parent.get("children");
                        children.add(node);
                    } else {
                        rootChildren.add(node);
                    }
                }
            }
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "构建文件树失败: " + e.getMessage());
        }

        sortTree(rootChildren);

        Map<String, Object> rootNode = new HashMap<>();
        rootNode.put("name", rootName.isEmpty() ? "根目录" : rootName);
        rootNode.put("path", "");
        rootNode.put("isDir", true);
        rootNode.put("children", rootChildren);
        tree.add(rootNode);

        Map<String, Object> parsed = parseSkillMd(skillMdContent, rootName);

        Map<String, Object> result = new HashMap<>();
        result.put("package_path", "uploads/skill-packages/" + uuid);
        result.put("files", files);
        result.put("tree", tree);
        result.put("skillMdPath", skillMdPath);
        result.put("skillMdContent", skillMdContent);
        result.put("parsed", parsed);
        result.putAll(parsed);
        return result;
    }

    /** 流式拷贝单条解压条目，单条不超过 maxBytes，返回本次写入字节数。 */
    private long copyWithLimit(InputStream in, Path target, long maxBytes) throws IOException {
        if (maxBytes <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "解压后的 Skill 包过大，最多支持 500MB");
        }
        byte[] buffer = new byte[8192];
        long written = 0L;
        try (OutputStream out = Files.newOutputStream(target,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
            int n;
            while ((n = in.read(buffer)) != -1) {
                written += n;
                if (written > maxBytes) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "解压后的 Skill 包过大，最多支持 500MB");
                }
                out.write(buffer, 0, n);
            }
        }
        return written;
    }

    @SuppressWarnings("unchecked")
    private void sortTree(List<Map<String, Object>> nodes) {
        nodes.sort((a, b) -> {
            boolean da = Boolean.TRUE.equals(a.get("isDir"));
            boolean db = Boolean.TRUE.equals(b.get("isDir"));
            if (da != db)
                return da ? -1 : 1;
            return String.valueOf(a.get("name")).compareToIgnoreCase(String.valueOf(b.get("name")));
        });
        for (Map<String, Object> n : nodes) {
            Object ch = n.get("children");
            if (ch instanceof List) {
                sortTree((List<Map<String, Object>>) ch);
            }
        }
    }

    private Map<String, Object> parseSkillMd(String content, String fallbackName) {
        Map<String, Object> parsed = new HashMap<>();
        String name = "";
        String description = "";
        String version = "1.0.0";
        String compatibility = "";
        String metadata = "";
        String example = "";

        if (content != null && !content.trim().isEmpty()) {
            String text = content
                    .replace("\uFEFF", "")
                    .replace("\r\n", "\n")
                    .replace("\r", "\n")
                    .trim();

            if (!text.contains("\n") && text.contains("\\n")) {
                text = text.replace("\\n", "\n");
            }

            String[] lines = text.split("\n");
            String firstHeading = "";
            int scanLimit = Math.min(lines.length, 40);

            for (int i = 0; i < scanLimit; i++) {
                String raw = lines[i].trim();
                if (raw.isEmpty())
                    continue;
                if (raw.matches("^\\\\*-{3,}$"))
                    continue;

                if (raw.startsWith("#")) {
                    if (firstHeading.isEmpty()) {
                        firstHeading = raw.replaceFirst("^#+\\s*", "").trim();
                    }
                    break;
                }

                int idx = raw.indexOf(':');
                if (idx <= 0)
                    continue;

                String key = raw.substring(0, idx).trim().toLowerCase();
                String val = raw.substring(idx + 1).trim();
                if ((val.startsWith("\"") && val.endsWith("\"")) ||
                        (val.startsWith("'") && val.endsWith("'"))) {
                    if (val.length() >= 2)
                        val = val.substring(1, val.length() - 1);
                }

                switch (key) {
                    case "name":
                    case "title":
                        if (!val.isEmpty())
                            name = val;
                        break;
                    case "description":
                        if (!val.isEmpty())
                            description = val;
                        break;
                    case "version":
                        if (!val.isEmpty())
                            version = val;
                        break;
                    case "compatibility":
                        compatibility = val;
                        break;
                    case "metadata":
                        metadata = val;
                        break;
                    case "example":
                        example = val;
                        break;
                    default:
                        break;
                }
            }

            if (name.isEmpty() && !firstHeading.isEmpty()) {
                name = firstHeading;
            }
            if (name.isEmpty()) {
                Matcher m = Pattern.compile("(?m)^#\\s+(.+)$").matcher(text);
                if (m.find()) {
                    name = m.group(1).trim();
                }
            }

            if (description.isEmpty()) {
                for (String rawLine : text.split("\n")) {
                    String t = rawLine.trim();
                    if (t.isEmpty())
                        continue;
                    if (t.matches("^\\\\*-{3,}$"))
                        continue;
                    if (t.startsWith("#"))
                        continue;
                    if (t.startsWith("```"))
                        continue;
                    if (t.matches("^(name|title|version|description|compatibility|metadata|example)\\s*:.*"))
                        continue;
                    description = t;
                    break;
                }
            }
        }

        if (name.isEmpty()) {
            name = (fallbackName == null || fallbackName.isEmpty()) ? "外部导入 Skill" : fallbackName;
        }
        if (description.isEmpty()) {
            description = name + " 技能";
        }

        parsed.put("name", name);
        parsed.put("description", description);
        parsed.put("version", version);
        parsed.put("compatibility", compatibility);
        parsed.put("metadata", metadata);
        parsed.put("example", example);
        return parsed;
    }

    /** 仅拥有者可修改；历史数据 user_id 为空时按可修改处理 */
    private void requireOwner(SkillEntity entity, Long loginUserId, String message) {
        if (entity.getUserId() != null && !entity.getUserId().equals(loginUserId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, message);
        }
    }

    /** 公开的或自己创建的 Skill 才可见 */
    private boolean canView(SkillEntity entity, Long loginUserId) {
        return entity.getUserId() == null
                || entity.getUserId().equals(loginUserId)
                || Boolean.TRUE.equals(entity.getIsPublic());
    }

    private void checkDuplicate(Long userId, String name, String version, Long excludeId) {
        QueryWrapper<SkillEntity> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId)
                .eq("name", name)
                .eq("version", version);
        if (excludeId != null) {
            wrapper.ne("id", excludeId);
        }
        Number count = this.count(wrapper);
        if (count != null && count.longValue() > 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "已存在同名同版本的 Skill");
        }
    }

    /** 批量查询拥有者展示名称（sys_user.nickname/username），避免 N+1 查询 */
    private Map<Long, String> loadOwnerNames(List<SkillEntity> entities) {
        Map<Long, String> ownerNames = new HashMap<>();
        if (entities == null || entities.isEmpty()) {
            return ownerNames;
        }
        List<Long> userIds = entities.stream()
                .map(SkillEntity::getUserId)
                .filter(id -> id != null)
                .distinct()
                .toList();
        if (userIds.isEmpty()) {
            return ownerNames;
        }
        sysUserMapper.selectList(new LambdaQueryWrapper<SysUserEntity>()
                        .select(SysUserEntity::getId, SysUserEntity::getUsername, SysUserEntity::getNickname)
                        .in(SysUserEntity::getId, userIds))
                .forEach(user -> ownerNames.put(user.getId(), user.displayName()));
        return ownerNames;
    }

    private SkillListVO toListVO(SkillEntity entity) {
        if (entity == null)
            return null;
        return toListVO(entity, loadOwnerNames(Collections.singletonList(entity)).get(entity.getUserId()));
    }

    private SkillListVO toListVO(SkillEntity entity, String ownerName) {
        if (entity == null)
            return null;

        SkillListVO vo = new SkillListVO();
        vo.setOwnerName(ownerName);
        vo.setId(entity.getId());
        vo.setUser_id(entity.getUserId());
        vo.setName(entity.getName());
        vo.setDescription(entity.getDescription());
        vo.setContent(entity.getContent());
        vo.setSource_type(entity.getSourceType() == null ? "INTERNAL" : entity.getSourceType());
        vo.setPackage_path(entity.getPackagePath());
        vo.setVersion(entity.getVersion());
        vo.setPublished_version(entity.getPublishedVersion());
        vo.setPublished_at(entity.getPublishedAt());
        vo.setStatus(entity.getStatus());
        vo.setCreated_at(entity.getCreatedAt());
        vo.setUpdated_at(entity.getUpdatedAt() != null ? entity.getUpdatedAt() : entity.getCreatedAt());
        vo.setCompatibility(entity.getCompatibility());
        vo.setMetadata(entity.getMetadata());
        vo.setExample(entity.getExample());

        Boolean pub = Boolean.TRUE.equals(entity.getIsPublic());
        vo.setIsPublic(pub);
        vo.setIs_public(pub);
        vo.setTags(parseTags(entity.getMetadata()));
        return vo;
    }

    private List<String> parseTags(String metadata) {
        if (metadata == null || metadata.trim().isEmpty()) {
            return Collections.emptyList();
        }
        try {
            JsonNode node = objectMapper.readTree(metadata);
            JsonNode tagsNode = node.get("tags");
            if (tagsNode != null && tagsNode.isArray()) {
                List<String> list = new ArrayList<>();
                for (JsonNode n : tagsNode) {
                    if (n.isTextual()) {
                        list.add(n.asText());
                    }
                }
                return list;
            }
        } catch (Exception ignored) {
        }
        return Collections.emptyList();
    }
}