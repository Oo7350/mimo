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
                if (Files.deleteIfExists(Paths.get(a.getFilePath()))) deleted++;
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
            Files.deleteIfExists(Paths.get(attachment.getFilePath()));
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
