package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.AttachmentDTO.AttachmentVO;
import com.mimo.entity.Attachment;
import com.mimo.entity.User;
import com.mimo.mapper.AttachmentMapper;
import com.mimo.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class AttachmentService {

    private final AttachmentMapper attachmentMapper;
    private final UserMapper userMapper;

    @Value("${mimo.upload.dir:./uploads}")
    private String uploadDir;

    /** 定成绝对路径之后缓存下来（见 {@link #uploadRoot()}） */
    private volatile java.nio.file.Path uploadRoot;

    public AttachmentVO upload(Long issueId, Long uploaderId, MultipartFile file) throws IOException {
        Path dir = Paths.get(uploadDir);
        if (!Files.exists(dir)) Files.createDirectories(dir);

        String ext = "";
        String originalName = file.getOriginalFilename();
        if (originalName != null && originalName.contains(".")) {
            ext = originalName.substring(originalName.lastIndexOf("."));
        }
        String storedName = UUID.randomUUID().toString() + ext;
        Path target = dir.resolve(storedName);
        file.transferTo(target);

        Attachment attachment = new Attachment();
        attachment.setIssueId(issueId);
        attachment.setFileName(originalName != null ? originalName : "unknown");
        attachment.setFilePath(target.toString());
        attachment.setFileSize(file.getSize());
        attachment.setFileType(file.getContentType());
        attachment.setUploaderId(uploaderId);
        attachmentMapper.insert(attachment);

        return toVO(attachment);
    }

    public List<AttachmentVO> listByIssue(Long issueId) {
        return attachmentMapper.selectList(
                new LambdaQueryWrapper<Attachment>().eq(Attachment::getIssueId, issueId)
                        .orderByDesc(Attachment::getCreatedAt))
                .stream().map(this::toVO).collect(Collectors.toList());
    }

    public Attachment getById(Long id) {
        Attachment attachment = attachmentMapper.selectById(id);
        if (attachment == null) throw new BusinessException(ResultCode.NOT_FOUND);
        return attachment;
    }

    /**
     * 把库里存的 {@code file_path} 还原成磁盘上的真实路径（v2.22.45 / BUG-248）。
     *
     * <p>为什么必须有这一步：库里存的是 `Paths.get(uploadDir).resolve(name).toString()`，
     * 默认 {@code ./uploads} 时**存进去的就是相对路径**（实测：`file_path = ./uploads/3cc8….txt`）。
     * 后续所有读文件的地方（下载 / 单删 / 按工作项清文件）都是裸的 `Paths.get(filePath)`，
     * 于是"这条相对路径相对谁"完全取决于**当时的进程工作目录**：
     * <ul>
     *   <li>从仓库根启动 jar，文件落在 {@code <repo>/uploads/}；从 {@code backend/} 启动一次，
     *       文件又会落到 {@code <repo>/backend/uploads/}（这台机器上两个目录都在）。</li>
     *   <li>换目录启动之后，老附件在下载时找不到、在"彻底删除"时也删不掉 —— 表现为
     *       "文件下载 404 / 磁盘上留了个删除不掉的文件"，而没人知道该去哪找。</li>
     * </ul>
     *
     * <p>现在的口径：**相对路径一律按上传根目录还原**（只取文件名），绝对路径原样使用；
     * 根目录本身在第一次使用时定成**绝对路径**（{@code mimo.upload.dir}，默认 {@code ./uploads}，
     * 想彻底摆脱"跟着启动目录走"就配成绝对路径 —— 这一条写在操作手册里）。
     * 这样老数据（`./uploads/xxx`）和新数据都能落在同一个根上。
     */
    public java.nio.file.Path resolvePath(String filePath) {
        if (filePath == null || filePath.isBlank()) return null;
        java.nio.file.Path raw = Paths.get(filePath);
        if (raw.isAbsolute()) return raw;
        String name = Paths.get(filePath.replace('\\', '/')).getFileName().toString();
        return uploadRoot().resolve(name);
    }

    /** 上传根目录（第一次用的时候定成绝对路径，一个进程里不会变） */
    private java.nio.file.Path uploadRoot() {
        if (uploadRoot == null) {
            uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
            log.info("附件上传根目录 = {}", uploadRoot);
        }
        return uploadRoot;
    }

    /**
     * 删掉这些工作项的附件**文件**（只动磁盘，不动行）—— v2.22.34 / BUG-225。
     *
     * <p>来历：`IssueService#delete` 一直只删 `attachments` 的行。行没了、文件全留在
     * `uploads/` 里，越删越多（实测：建卡→传附件→删卡之后，文件数没有回到上传前；
     * 开发库一路攒了 165 个 17~21 字节的孤儿文件，而表里一行都没有）。
     *
     * <p>返回删掉的个数。单个文件删不掉只记 warn、不抛 —— 删任务不该因为一个文件而失败。
     */
    public int deleteFilesByIssues(java.util.Collection<Long> issueIds) {
        if (issueIds == null || issueIds.isEmpty()) return 0;
        List<Attachment> list = attachmentMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Attachment>()
                        .in(Attachment::getIssueId, issueIds));
        int deleted = 0;
        for (Attachment a : list) {
            if (a.getFilePath() == null || a.getFilePath().isBlank()) continue;
            try {
                if (Files.deleteIfExists(resolvePath(a.getFilePath()))) deleted++;
            } catch (IOException e) {
                log.warn("删附件文件失败 issueId={} path={}", a.getIssueId(), a.getFilePath(), e);
            }
        }
        return deleted;
    }

    public void delete(Long id) {
        Attachment attachment = attachmentMapper.selectById(id);
        if (attachment == null) throw new BusinessException(ResultCode.NOT_FOUND);
        try {
            Files.deleteIfExists(resolvePath(attachment.getFilePath()));
        } catch (IOException e) { log.error("删除附件文件失败, path={}", attachment.getFilePath(), e); }
        attachmentMapper.deleteById(id);
    }

    private AttachmentVO toVO(Attachment a) {
        User u = userMapper.selectById(a.getUploaderId());
        AttachmentVO vo = new AttachmentVO();
        vo.setId(a.getId());
        vo.setIssueId(a.getIssueId());
        vo.setFileName(a.getFileName());
        vo.setFileSize(a.getFileSize());
        vo.setFileType(a.getFileType());
        vo.setUploaderName(u != null ? u.getUsername() : "");
        vo.setCreatedAt(a.getCreatedAt());
        return vo;
    }
}
