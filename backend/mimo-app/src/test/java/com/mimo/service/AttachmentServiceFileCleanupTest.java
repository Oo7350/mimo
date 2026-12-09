package com.mimo.service;

import com.mimo.entity.Attachment;
import com.mimo.mapper.AttachmentMapper;
import com.mimo.mapper.UserMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 删工作项时附件文件跟着消失（v2.22.34 / BUG-225）。
 *
 * <p>以前 `IssueService#delete` 只删 `attachments` 的行：行没了、文件留在 uploads/ 里，
 * 用户以为"任务删了附件也没了"，服务器上其实还躺着一份。实测（建卡→传附件→删卡）：
 * 文件数没有回到上传前的值，开发库一路攒了 165 个孤儿文件而表里一行都没有。
 */
@ExtendWith(MockitoExtension.class)
class AttachmentServiceFileCleanupTest {

    @Mock private AttachmentMapper attachmentMapper;
    @Mock private UserMapper userMapper;

    @TempDir Path tempDir;

    private AttachmentService service() {
        AttachmentService s = new AttachmentService(attachmentMapper, userMapper);
        ReflectionTestUtils.setField(s, "uploadDir", tempDir.toString());
        return s;
    }

    private Attachment row(Long issueId, String fileName) throws Exception {
        Path f = tempDir.resolve(fileName);
        Files.writeString(f, "probe");
        Attachment a = new Attachment();
        a.setIssueId(issueId);
        a.setFileName(fileName);
        a.setFilePath(f.toString());
        return a;
    }

    @Test
    @DisplayName("行删掉了，磁盘文件也得删掉（否则 uploads/ 只长不减）")
    void deletesFiles() throws Exception {
        Attachment a1 = row(100L, "a1.txt");
        Attachment a2 = row(100L, "a2.txt");
        when(attachmentMapper.selectList(any())).thenReturn(List.of(a1, a2));

        int deleted = service().deleteFilesByIssues(List.of(100L));

        assertThat(deleted).isEqualTo(2);
        assertThat(Files.exists(Path.of(a1.getFilePath()))).isFalse();
        assertThat(Files.exists(Path.of(a2.getFilePath()))).isFalse();
    }

    @Test
    @DisplayName("文件已经不在了：不抛异常，也不虚报删掉的个数")
    void missingFileIsNotCounted() throws Exception {
        Attachment a = new Attachment();
        a.setIssueId(100L);
        a.setFileName("gone.txt");
        a.setFilePath(tempDir.resolve("gone.txt").toString());
        when(attachmentMapper.selectList(any())).thenReturn(List.of(a));

        assertThat(service().deleteFilesByIssues(List.of(100L))).isZero();
    }

    @Test
    @DisplayName("没有 id / 空集合：直接返回 0，不去碰数据库")
    void emptyInput() {
        AttachmentService s = service();
        assertThat(s.deleteFilesByIssues(null)).isZero();
        assertThat(s.deleteFilesByIssues(Collections.emptyList())).isZero();
    }
}
