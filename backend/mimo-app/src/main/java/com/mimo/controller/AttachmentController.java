package com.mimo.controller;

import com.mimo.common.Result;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.AttachmentDTO.AttachmentVO;
import com.mimo.entity.Attachment;
import com.mimo.service.AttachmentService;
import com.mimo.service.ProjectAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

@RestController
@RequestMapping("/api/attachments")
@RequiredArgsConstructor
public class AttachmentController {

    private final AttachmentService attachmentService;
    private final ProjectAccessService projectAccessService;

    @PostMapping("/upload")
    public Result<AttachmentVO> upload(
            @RequestParam Long issueId,
            @RequestParam MultipartFile file,
            Authentication auth) throws IOException {
        Long userId = getLongPrincipal(auth);
        // v2.22.30（BUG-209）：写路径漏了鉴权 —— 同文件的 listByIssue / download / delete
        // 都 requireIssue，只有上传完全不看 issueId 的归属。外人只要猜到 issueId（自增，很容易遍历）
        // 就能把文件挂到别人团队的任务上：污染对方附件列表、占对方磁盘。
        projectAccessService.requireIssue(issueId, userId);
        return Result.success(attachmentService.upload(issueId, userId, file));
    }

    @GetMapping("/issue/{issueId}")
    public Result<List<AttachmentVO>> listByIssue(@PathVariable Long issueId,
                                                  Authentication auth) {
        projectAccessService.requireIssue(issueId, getLongPrincipal(auth));
        return Result.success(attachmentService.listByIssue(issueId));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable Long id, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        Attachment attachment = attachmentService.getById(id);
        if (attachment == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "附件不存在");
        }
        projectAccessService.requireIssue(attachment.getIssueId(), userId);
        // v2.22.45（BUG-248）：用同一把尺子解析路径 —— 以前这里也是裸的 `Paths.get(相对路径)`，
        // 换个工作目录启动后端，老附件就再也下载不下来了。
        Path path = attachmentService.resolvePath(attachment.getFilePath());
        Resource resource = new FileSystemResource(path);
        // v2.22.34 / BUG-224：文件名里有中文时，原写法（只塞 filename="..."）会让整个头被容器丢掉，
        // 前端只能退回 "file"（没有扩展名）。改成 RFC 5987 的 filename* + ASCII 兜底。
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        com.mimo.util.ContentDisposition.attachment(attachment.getFileName()))
                .body(resource);
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        Attachment attachment = attachmentService.getById(id);
        if (attachment == null) {
            throw new BusinessException(ResultCode.PROJECT_NOT_FOUND, "附件不存在");
        }
        projectAccessService.requireIssue(attachment.getIssueId(), userId);
        // 仅上传者可删除
        if (!attachment.getUploaderId().equals(userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只能删除自己上传的附件");
        }
        attachmentService.delete(id);
        return Result.successMessage("删除成功");
    }

    private Long getLongPrincipal(Authentication auth) {
        Object p = auth.getPrincipal();
        if (p instanceof Number) return ((Number) p).longValue();
        throw new BusinessException(ResultCode.UNAUTHORIZED, "未登录或登录状态异常");
    }
}
