package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.WikiDTO;
import com.mimo.entity.Project;
import com.mimo.entity.User;
import com.mimo.entity.WikiAttachment;
import com.mimo.entity.WikiPage;
import com.mimo.entity.WikiVersion;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.UserMapper;
import com.mimo.mapper.WikiAttachmentMapper;
import com.mimo.mapper.WikiPageMapper;
import com.mimo.mapper.WikiVersionMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Wiki 文档系统服务：树形目录 / 页面 CRUD（带版本快照）/ 全文检索 / 附件
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class WikiService {

    private final org.springframework.jdbc.core.JdbcTemplate db;
    private final NotificationService notifications;
    private final WikiPageMapper wikiPageMapper;
    private final WikiVersionMapper wikiVersionMapper;
    private final WikiAttachmentMapper wikiAttachmentMapper;
    private final ProjectMapper projectMapper;
    private final UserMapper userMapper;
    private final TeamService teamService;
    private final ProjectAccessService projectAccessService;
    private final AccessControlService accessControlService;
    private final com.mimo.util.JwtUtil jwtUtil;

    @Value("${mimo.upload.dir:./uploads}")
    private String uploadDir;

    // ============ 树形目录 ============

    /**
     * 目录树（轻量）。
     * 注意：这里必须校验项目成员身份——目录里带标题、作者、更新时间，
     * 以前只校验"项目存在"，任何登录用户换一个 projectId 就能列出别人项目的知识库结构。
     */
    public List<WikiDTO.TreeVO> getTree(Long projectId, Long userId) {
        requireMember(projectId, userId);
        List<WikiPage> pages = wikiPageMapper.listTreeByProject(projectId);
        Map<Long, String> nameMap = loadUserNames(pages.stream()
                .map(WikiPage::getAuthorId).collect(Collectors.toSet()));

        Map<Long, WikiDTO.TreeVO> nodeMap = new HashMap<>();
        List<WikiDTO.TreeVO> roots = new ArrayList<>();
        // 第一遍：全量建节点
        for (WikiPage p : pages) {
            nodeMap.put(p.getId(), toTreeVO(p, nameMap));
        }
        // 第二遍：挂子节点，无父节点或父节点不在本项目的归为根
        for (WikiPage p : pages) {
            WikiDTO.TreeVO vo = nodeMap.get(p.getId());
            WikiDTO.TreeVO parent = nodeMap.get(p.getParentId());
            if (parent != null) {
                parent.getChildren().add(vo);
            } else {
                roots.add(vo);
            }
        }
        return roots;
    }

    // ============ 页面 CRUD ============

    public WikiDTO.PageVO getPage(Long id, Long userId) {
        WikiPage p = mustGet(id);
        requireMember(p.getProjectId(), userId);
        // 浏览量 +1（延迟更新失败不影响读）
        p.setViewCount((p.getViewCount() == null ? 0 : p.getViewCount()) + 1);
        try {
            db.update("UPDATE wiki_pages SET view_count=view_count+1,updated_at=updated_at WHERE id=?",id);
        } catch (Exception e) {
            log.warn("[Wiki] 浏览量更新失败 pageId={}", id, e);
        }
        User author = userMapper.selectById(p.getAuthorId());
        User editor = p.getEditorId() != null && !p.getEditorId().equals(p.getAuthorId())
                ? userMapper.selectById(p.getEditorId()) : author;
        WikiDTO.PageVO result = toPageVO(p, author == null ? null : author.getUsername(),
                editor == null ? null : editor.getUsername());
        result.setSubscribed(db.queryForObject("SELECT COUNT(*) FROM wiki_watch WHERE page_id=? AND user_id=?",Integer.class,id,userId)>0);
        return result;
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public WikiDTO.PageVO create(WikiDTO.CreateRequest req, Long userId) {
        requireMember(req.getProjectId(), userId);
        if (!StringUtils.hasText(req.getTitle())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "页面标题不能为空");
        }
        lockProject(req.getProjectId());
        validateParent(req.getProjectId(),null,req.getParentId());
        WikiPage p = new WikiPage();
        p.setProjectId(req.getProjectId());
        p.setParentId(req.getParentId());
        p.setTitle(req.getTitle().trim());
        p.setContent(req.getContent() == null ? "" : req.getContent());
        p.setAuthorId(userId);
        p.setEditorId(userId);
        p.setVersion(1);
        p.setSortOrder(nextSortOrder(req.getProjectId(), req.getParentId()));
        wikiPageMapper.insert(p);
        User u = userMapper.selectById(userId);
        return toPageVO(p, u == null ? null : u.getUsername(), u == null ? null : u.getUsername());
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public WikiDTO.PageVO update(Long id, WikiDTO.UpdateRequest req, Long userId) {
        WikiPage p = lockedPage(id,userId);


        // 保存当前版本快照（历史版本 = 编辑前的状态）
        if ((req.getTitle()==null || req.getTitle().isBlank() || req.getTitle().trim().equals(p.getTitle()))
                && (req.getContent()==null || req.getContent().equals(p.getContent()))
                && (req.getParentId()==null || req.getParentId().equals(p.getParentId())))
            return toPageVO(p,null,null);
        validateParent(p.getProjectId(),id,req.getParentId());
        saveVersionSnapshot(p, userId, req.getChangeSummary());

        boolean changed = false;
        if (req.getTitle() != null && !req.getTitle().trim().isEmpty() && !req.getTitle().equals(p.getTitle())) {
            p.setTitle(req.getTitle().trim());
            changed = true;
        }
        if (req.getContent() != null && !req.getContent().equals(p.getContent())) {
            p.setContent(req.getContent());
            changed = true;
        }
        if (req.getParentId() != null && !req.getParentId().equals(p.getParentId())) {
            p.setParentId(req.getParentId());
            changed = true;
        }
        if (changed) {
            p.setVersion((p.getVersion() == null ? 1 : p.getVersion()) + 1);
            p.setEditorId(userId);
            wikiPageMapper.updateById(p);
        notifyWatchers(p,userId);
        }
        User u = userMapper.selectById(userId);
        return toPageVO(p, u == null ? null : u.getUsername(), u == null ? null : u.getUsername());
    }

    private void lockProject(Long projectId) {
        db.queryForObject("SELECT id FROM projects WHERE id=? FOR UPDATE",Long.class,projectId);
    }

    private WikiPage lockedPage(Long id,Long uid) {
        Long projectId=db.queryForObject("SELECT MAX(project_id) FROM wiki_pages WHERE id=?",Long.class,id);
        if(projectId==null) throw new BusinessException(ResultCode.NOT_FOUND,"页面不存在");
        requireMember(projectId,uid);
        lockProject(projectId);
        return mustGet(id);
    }

    private void validateParent(Long projectId,Long id,Long parent) {
        Set<Long> seen=new java.util.HashSet<>();
        while(parent!=null) {
            WikiPage row=mustGet(parent);
            if(!seen.add(parent) || parent.equals(id) || !projectId.equals(row.getProjectId()))
                throw new BusinessException(ResultCode.BAD_REQUEST,"不可跨项目移动或形成循环目录");
            parent=row.getParentId();
        }
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void delete(Long id, Long userId) {
        WikiPage p=lockedPage(id,userId);
        Map<Long,List<Long>> children=new HashMap<>();
        for(WikiPage row:wikiPageMapper.listTreeByProject(p.getProjectId()))
            children.computeIfAbsent(row.getParentId(),k->new ArrayList<>()).add(row.getId());
        var pending=new java.util.ArrayDeque<Long>();
        Set<Long> seen=new java.util.HashSet<>();
        pending.add(id);
        while(!pending.isEmpty()){
            Long child=pending.remove();
            if(!seen.add(child))continue;
            db.update("INSERT INTO wiki_trash(page_id,root_id,deleted_by) VALUES(?,?,?)",child,id,userId);
            pending.addAll(children.getOrDefault(child,List.of()));
        }
    }

    public List<Map<String,Object>> trash(Long projectId,Long userId) {
        requireMember(projectId,userId);
        return db.queryForList("SELECT w.id,w.title,t.deleted_at AS deletedAt,"
                +"(SELECT COUNT(*) FROM wiki_trash s WHERE s.root_id=w.id) AS total "
                +"FROM wiki_pages w JOIN wiki_trash t ON w.id=t.page_id AND w.id=t.root_id "
                +"WHERE w.project_id=? ORDER BY t.deleted_at DESC",projectId);
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void recover(Long id,Long userId) {
        WikiPage p=wikiPageMapper.selectById(id);
        if(p==null) throw new BusinessException(ResultCode.NOT_FOUND,"文档不存在");
        requireMember(p.getProjectId(),userId);
        lockProject(p.getProjectId());
        if(db.update("DELETE FROM wiki_trash WHERE root_id=?",id)==0)
            throw new BusinessException(ResultCode.BAD_REQUEST,"该组页面已恢复或不存在");
        if(p.getParentId()!=null && inTrash(p.getParentId()))
            db.update("UPDATE wiki_pages SET parent_id=NULL WHERE id=?",id);
    }

    private boolean inTrash(Long id) {
        return db.queryForObject("SELECT COUNT(*) FROM wiki_trash WHERE page_id=?",Integer.class,id)>0;
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void subscribe(Long id,Long uid,boolean enabled) {
        lockedPage(id,uid);
        if(enabled)db.update("INSERT INTO wiki_watch(page_id,user_id) VALUES(?,?) ON DUPLICATE KEY UPDATE user_id=user_id",id,uid);
        else db.update("DELETE FROM wiki_watch WHERE page_id=? AND user_id=?",id,uid);
    }

    private void notifyWatchers(WikiPage page,Long editor) {
        for(Long uid:db.queryForList("SELECT user_id FROM wiki_watch WHERE page_id=? AND user_id<>?",Long.class,page.getId(),editor)){
            if(!projectAccessService.canAccessProject(page.getProjectId(),uid)) continue;
            var n=new com.mimo.entity.Notification();
            n.setUserId(uid);
            n.setType("WIKI_UPDATED");
            n.setRelatedId(page.getId());
            n.setRelatedType("WIKI");
            n.setTitle("订阅的文档有更新");
            n.setContent(page.getTitle()+" · v"+page.getVersion());
            n.setIsRead(0);
            notifications.create(n);
        }
    }

    public Long projectForPage(Long id,Long uid){
        WikiPage p=mustGet(id);
        requireMember(p.getProjectId(),uid);
        return p.getProjectId();
    }

    /**
     * 移动页面：position = before/after（参照兄弟 targetId）/ inner（作为 targetId 的子节点，追加到末尾）
     * 重新压实新父级下所有兄弟的 sort_order（0..n-1），避免空洞
     */
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public WikiDTO.PageVO movePage(Long id, Long parentId, Long targetId, String position, Long userId) {
        WikiPage p = lockedPage(id,userId);

        if (targetId != null && targetId.equals(id)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "不能移动到自身");
        }
        String pos = position == null ? "inner" : position;
        if (!"before".equals(pos) && !"after".equals(pos) && !"inner".equals(pos)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "无效的移动位置: " + position);
        }

        // 目标父级：inner -> targetId 本身；before/after -> targetId 的父级
        Long newParentId;
        if ("inner".equals(pos)) {
            if (targetId == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "inner 移动需要指定目标父节点");
            }
            WikiPage target = mustGet(targetId);
            if(!p.getProjectId().equals(target.getProjectId())) throw new BusinessException(ResultCode.BAD_REQUEST,"不可跨项目移动");
            requireProject(target.getProjectId());
            newParentId = target.getId();
        } else {
            if (targetId == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "before/after 移动需要指定参照节点");
            }
            WikiPage target = mustGet(targetId);
            if(!p.getProjectId().equals(target.getProjectId())) throw new BusinessException(ResultCode.BAD_REQUEST,"不可跨项目移动");
            if (target.getParentId() == null) {
                newParentId = null;
            } else {
                newParentId = target.getParentId();
            }
        }

        validateParent(p.getProjectId(),id,newParentId);
        // 加载新父级全部兄弟（含自身则先移除）
        List<WikiPage> siblings = wikiPageMapper.selectList(new LambdaQueryWrapper<WikiPage>()
                .eq(WikiPage::getProjectId, p.getProjectId()).notInSql(WikiPage::getId,"SELECT page_id FROM wiki_trash")
                .eq(newParentId != null, WikiPage::getParentId, newParentId)
                .isNull(newParentId == null, WikiPage::getParentId)
                .orderByAsc(WikiPage::getSortOrder).orderByAsc(WikiPage::getId));
        siblings.removeIf(sib -> sib.getId().equals(id));

        // 计算插入位置
        int insertIndex = siblings.size();
        if (!"inner".equals(pos)) {
            for (int i = 0; i < siblings.size(); i++) {
                if (siblings.get(i).getId().equals(targetId)) {
                    insertIndex = "before".equals(pos) ? i : i + 1;
                    break;
                }
            }
        }
        if (insertIndex < 0) insertIndex = 0;
        if (insertIndex > siblings.size()) insertIndex = siblings.size();

        siblings.add(insertIndex, p);
        // 压实 sort_order 并落库（用 LambdaUpdateWrapper 显式 set，parentId=null 移回根级时 updateById 会忽略 null 字段）
        for (int i = 0; i < siblings.size(); i++) {
            WikiPage sib = siblings.get(i);
            wikiPageMapper.update(null, new LambdaUpdateWrapper<WikiPage>()
                    .eq(WikiPage::getId, sib.getId())
                    .set(WikiPage::getParentId, newParentId)
                    .set(WikiPage::getSortOrder, i));
        }
        return toPageVO(p, null, null);
    }

    // ============ 版本历史 ============

    public List<WikiDTO.VersionVO> listVersions(Long pageId, Long userId) {
        WikiPage p = mustGet(pageId);
        requireMember(p.getProjectId(), userId);
        List<WikiVersion> versions = wikiVersionMapper.selectList(
                new LambdaQueryWrapper<WikiVersion>().eq(WikiVersion::getPageId, pageId)
                        .orderByDesc(WikiVersion::getVersion));
        Map<Long, String> nameMap = loadUserNames(versions.stream()
                .map(WikiVersion::getEditorId).collect(Collectors.toSet()));
        return versions.stream().map(v -> toVersionVO(v, nameMap.get(v.getEditorId()))).collect(Collectors.toList());
    }

    public WikiDTO.VersionVO getVersion(Long pageId, Integer version, Long userId) {
        WikiPage p = mustGet(pageId);
        requireMember(p.getProjectId(), userId);
        WikiVersion v = wikiVersionMapper.selectOne(new LambdaQueryWrapper<WikiVersion>()
                .eq(WikiVersion::getPageId, pageId).eq(WikiVersion::getVersion, version));
        if (v == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "版本不存在");
        }
        User editor = userMapper.selectById(v.getEditorId());
        return toVersionVO(v, editor == null ? null : editor.getUsername());
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public WikiDTO.PageVO restoreVersion(Long pageId, Integer version, Long userId) {
        WikiPage p = lockedPage(pageId,userId);

        WikiVersion v = wikiVersionMapper.selectOne(new LambdaQueryWrapper<WikiVersion>()
                .eq(WikiVersion::getPageId, pageId).eq(WikiVersion::getVersion, version));
        if (v == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "版本不存在");
        }
        // 回滚本身也是一次编辑：先快照当前内容
        saveVersionSnapshot(p, userId, "回滚到版本 " + version);
        p.setTitle(v.getTitle());
        p.setContent(v.getContent());
        p.setVersion((p.getVersion() == null ? 1 : p.getVersion()) + 1);
        p.setEditorId(userId);
        wikiPageMapper.updateById(p);
        notifyWatchers(p,userId);
        User u = userMapper.selectById(userId);
        return toPageVO(p, u == null ? null : u.getUsername(), u == null ? null : u.getUsername());
    }

    private void saveVersionSnapshot(WikiPage p, Long userId, String changeSummary) {
        WikiVersion v = new WikiVersion();
        v.setPageId(p.getId());
        v.setVersion(p.getVersion() == null ? 1 : p.getVersion());
        v.setTitle(p.getTitle());
        v.setContent(p.getContent() == null ? "" : p.getContent());
        v.setEditorId(userId);
        v.setChangeSummary(changeSummary);
        wikiVersionMapper.insert(v);
    }

    // ============ 全文检索 ============

    public List<WikiDTO.PageVO> search(Long projectId, String q, Long userId) {
        requireMember(projectId, userId);
        if (!StringUtils.hasText(q)) return List.of();
        List<WikiPage> pages = wikiPageMapper.search(projectId, q.trim());
        Map<Long, String> nameMap = loadUserNames(pages.stream()
                .map(WikiPage::getAuthorId).collect(Collectors.toSet()));
        return pages.stream()
                .map(p -> toPageVO(p, nameMap.get(p.getAuthorId()),
                        nameMap.get(p.getEditorId())))
                .collect(Collectors.toList());
    }

    // ============ 附件 ============

    public List<WikiDTO.AttachmentVO> listAttachments(Long pageId, Long userId) {
        WikiPage p = mustGet(pageId);
        requireMember(p.getProjectId(), userId);
        List<WikiAttachment> list = wikiAttachmentMapper.selectList(
                new LambdaQueryWrapper<WikiAttachment>().eq(WikiAttachment::getPageId, pageId)
                        .orderByDesc(WikiAttachment::getCreatedAt));
        Map<Long, String> nameMap = loadUserNames(list.stream()
                .map(WikiAttachment::getUploaderId).collect(Collectors.toSet()));
        return list.stream().map(a -> toAttachmentVO(a, nameMap.get(a.getUploaderId()))).collect(Collectors.toList());
    }

    @Transactional
    public WikiDTO.AttachmentVO uploadAttachment(Long pageId, MultipartFile file, Long userId) {
        WikiPage p = mustGet(pageId);
        requireMember(p.getProjectId(), userId);
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "文件不能为空");
        }
        String originalName = StringUtils.cleanPath(
                file.getOriginalFilename() == null ? "file" : file.getOriginalFilename());
        // 存储路径: {uploadDir}/wiki/{pageId}/{uuid}-{原始文件名}（绝对路径，避免相对 CWD 漂移）
        Path dir = Paths.get(uploadDir).toAbsolutePath().normalize().resolve("wiki").resolve(String.valueOf(pageId));
        try {
            Files.createDirectories(dir);
            String storedName = UUID.randomUUID().toString().replace("-", "") + "-" + originalName;
            Path target = dir.resolve(storedName);
            file.transferTo(target.toFile());

            WikiAttachment a = new WikiAttachment();
            a.setPageId(pageId);
            a.setFileName(originalName);
            a.setFilePath(Paths.get("wiki").resolve(String.valueOf(pageId)).resolve(storedName).toString());
            a.setFileSize(file.getSize());
            a.setMimeType(file.getContentType());
            a.setUploaderId(userId);
            wikiAttachmentMapper.insert(a);
            return toAttachmentVO(a, null);
        } catch (IOException e) {
            log.error("[Wiki] 附件上传失败 pageId={} name={}", pageId, originalName, e);
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "附件保存失败: " + e.getMessage());
        }
    }

    /** 附件下载：返回磁盘文件路径（权限校验通过后由 Controller 输出流） */
    public java.nio.file.Path getAttachmentFile(Long attachmentId, Long userId) {
        WikiAttachment a = wikiAttachmentMapper.selectById(attachmentId);
        if (a == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "附件不存在");
        }
        WikiPage p = mustGet(a.getPageId());
        requireMember(p.getProjectId(), userId);
        java.nio.file.Path f = Paths.get(uploadDir).toAbsolutePath().normalize().resolve(a.getFilePath());
        if (!Files.exists(f)) {
            throw new BusinessException(ResultCode.NOT_FOUND, "附件文件不存在");
        }
        return f;
    }

    /**
     * 附件下载该用的文件名（v2.22.34 / BUG-224）。
     *
     * <p>磁盘上的名字是 {@code {uuid}-{原始名}}，以前下载头直接用了磁盘名 ——
     * 用户下到的文件带着一串 UUID 前缀。这里回数据库里存的原始名。
     */
    public String getAttachmentFileName(Long attachmentId, Long userId) {
        WikiAttachment a = wikiAttachmentMapper.selectById(attachmentId);
        if (a == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "附件不存在");
        }
        WikiPage p = mustGet(a.getPageId());
        requireMember(p.getProjectId(), userId);
        return (a.getFileName() == null || a.getFileName().isBlank()) ? "file" : a.getFileName();
    }

    @Transactional
    public void deleteAttachment(Long attachmentId, Long userId) {
        WikiAttachment a = wikiAttachmentMapper.selectById(attachmentId);
        if (a == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "附件不存在");
        }
        WikiPage p = mustGet(a.getPageId());
        requireMember(p.getProjectId(), userId);
        deleteFileIfExists(a.getFilePath());
        wikiAttachmentMapper.deleteById(attachmentId);
    }

    private void deleteAttachmentFiles(Long pageId) {
        List<WikiAttachment> list = wikiAttachmentMapper.selectList(
                new LambdaQueryWrapper<WikiAttachment>().eq(WikiAttachment::getPageId, pageId));
        for (WikiAttachment a : list) {
            deleteFileIfExists(a.getFilePath());
        }
    }

    private void deleteFileIfExists(String relativePath) {
        try {
            Path f = Paths.get(uploadDir).toAbsolutePath().normalize().resolve(relativePath);
            Files.deleteIfExists(f);
        } catch (Exception e) {
            log.warn("[Wiki] 附件文件删除失败 path={}", relativePath, e);
        }
    }

    // ============ 内部工具 ============

    /** 校验项目存在 + 用户能访问该项目（系统管理员 / 团队成员 / 团队管理员） */
    private void requireMember(Long projectId, Long userId) {
        Project project = projectMapper.selectById(projectId);
        if (project == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "项目不存在");
        }
        // 注释早就写了"含系统/团队管理员"，但代码只放行了系统管理员（BUG-117 一起修）
        if (!projectAccessService.canAccessProject(project.getId(), userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权访问该项目知识库");
        }
    }

    /** 供 Controller 解析 ?token= query 中的 JWT（图片 <img> 场景） */
    public io.jsonwebtoken.Claims getJwtClaims(String token) {
        try {
            return jwtUtil.parseToken(token);
        } catch (Exception e) {
            return null;
        }
    }

    private void requireProject(Long projectId) {
        if (projectMapper.selectById(projectId) == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "项目不存在");
        }
    }

    private WikiPage mustGet(Long id) {
        WikiPage p = wikiPageMapper.selectById(id);
        if (p == null || inTrash(id)) {
            throw new BusinessException(ResultCode.NOT_FOUND, "页面不存在");
        }
        return p;
    }

    private int nextSortOrder(Long projectId, Long parentId) {
        List<WikiPage> siblings = wikiPageMapper.selectList(new LambdaQueryWrapper<WikiPage>()
                .eq(WikiPage::getProjectId, projectId)
                .eq(parentId != null, WikiPage::getParentId, parentId)
                .isNull(parentId == null, WikiPage::getParentId));
        return siblings.size();
    }

    private Map<Long, String> loadUserNames(Set<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) return Map.of();
        List<User> users = userMapper.selectBatchIds(userIds);
        return users.stream().collect(Collectors.toMap(User::getId, User::getUsername));
    }

    private WikiDTO.PageVO toPageVO(WikiPage p, String authorName, String editorName) {
        WikiDTO.PageVO vo = new WikiDTO.PageVO();
        vo.setId(p.getId());
        vo.setProjectId(p.getProjectId());
        vo.setParentId(p.getParentId());
        vo.setTitle(p.getTitle());
        vo.setContent(p.getContent());
        vo.setVersion(p.getVersion());
        vo.setAuthorId(p.getAuthorId());
        vo.setAuthorName(authorName);
        vo.setEditorId(p.getEditorId());
        vo.setEditorName(editorName);
        vo.setIsPinned(p.getIsPinned());
        vo.setViewCount(p.getViewCount());
        vo.setSortOrder(p.getSortOrder());
        vo.setCreatedAt(p.getCreatedAt() == null ? null : p.getCreatedAt().toString());
        vo.setUpdatedAt(p.getUpdatedAt() == null ? null : p.getUpdatedAt().toString());
        return vo;
    }

    private WikiDTO.TreeVO toTreeVO(WikiPage p, Map<Long, String> nameMap) {
        WikiDTO.TreeVO vo = new WikiDTO.TreeVO();
        vo.setId(p.getId());
        vo.setProjectId(p.getProjectId());
        vo.setParentId(p.getParentId());
        vo.setTitle(p.getTitle());
        vo.setVersion(p.getVersion());
        vo.setAuthorName(nameMap.get(p.getAuthorId()));
        vo.setEditorName(nameMap.get(p.getEditorId()));
        vo.setIsPinned(p.getIsPinned());
        vo.setViewCount(p.getViewCount());
        vo.setSortOrder(p.getSortOrder());
        vo.setUpdatedAt(p.getUpdatedAt() == null ? null : p.getUpdatedAt().toString());
        return vo;
    }

    private WikiDTO.VersionVO toVersionVO(WikiVersion v, String editorName) {
        WikiDTO.VersionVO vo = new WikiDTO.VersionVO();
        vo.setId(v.getId());
        vo.setPageId(v.getPageId());
        vo.setVersion(v.getVersion());
        vo.setTitle(v.getTitle());
        vo.setContent(v.getContent());
        vo.setChangeSummary(v.getChangeSummary());
        vo.setEditorName(editorName);
        vo.setCreatedAt(v.getCreatedAt() == null ? null : v.getCreatedAt().toString());
        return vo;
    }

    private WikiDTO.AttachmentVO toAttachmentVO(WikiAttachment a, String uploaderName) {
        WikiDTO.AttachmentVO vo = new WikiDTO.AttachmentVO();
        vo.setId(a.getId());
        vo.setPageId(a.getPageId());
        vo.setFileName(a.getFileName());
        vo.setFileSize(a.getFileSize());
        vo.setMimeType(a.getMimeType());
        vo.setUploaderName(uploaderName);
        vo.setCreatedAt(a.getCreatedAt() == null ? null : a.getCreatedAt().toString());
        return vo;
    }
}
