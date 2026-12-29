package com.mimo.controller;

import com.mimo.common.BusinessException;
import com.mimo.common.Result;
import com.mimo.common.ResultCode;
import com.mimo.service.ProjectAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/knowledge")
@RequiredArgsConstructor
public class KnowledgeController {
    private final JdbcTemplate db;
    private final ProjectAccessService access;

    public record Note(String title, String content, String visibility, Integer version) {}

    private long user(Authentication auth) {
        if (auth != null && auth.getPrincipal() instanceof Number n) return n.longValue();
        throw new BusinessException(ResultCode.UNAUTHORIZED, "请先登录");
    }

    private static final String META = "SELECT n.id,n.title,n.author_id AS authorId,n.version,n.visibility,"
            + "n.updated_at AS updatedAt,u.username AS authorName,(n.author_id=?) AS mine";
    private static final String SOURCE = " FROM knowledge_notes n LEFT JOIN users u ON u.id=n.author_id ";
    private static final String VISIBLE = " WHERE n.deleted_at IS NULL AND (n.author_id=? OR n.visibility='ALL'"
            + " OR (n.visibility='ADMIN' AND ?=1))";

    @GetMapping
    public Result<List<Map<String,Object>>> list(@RequestParam(defaultValue="false") boolean trash, Authentication auth) {
        long uid=user(auth);
        if (trash) return Result.success(db.queryForList(META+SOURCE+
                " WHERE n.author_id=? AND n.deleted_at IS NOT NULL ORDER BY n.deleted_at DESC",uid,uid));
        return Result.success(db.queryForList(META+SOURCE+VISIBLE+" ORDER BY n.updated_at DESC,n.id DESC",
                uid,uid,access.isSystemAdmin(uid)?1:0));
    }

    @GetMapping("/{id}")
    public Result<Map<String,Object>> read(@PathVariable Long id, Authentication auth) {
        long uid=user(auth);
        var rows=db.queryForList(META+",n.content"+SOURCE+VISIBLE+" AND n.id=?",
                uid,uid,access.isSystemAdmin(uid)?1:0,id);
        if(rows.isEmpty()) throw new BusinessException(ResultCode.NOT_FOUND,"文档不存在或不可见");
        return Result.success(rows.get(0));
    }

    private String validate(Note note) {
        if(note.title()==null || note.title().isBlank() || note.title().length()>200)
            throw new BusinessException(ResultCode.BAD_REQUEST,"请填写 1 至 200 字的标题");
        String scope=note.visibility()==null?"PRIVATE":note.visibility();
        if(!Set.of("PRIVATE","ALL","ADMIN").contains(scope))
            throw new BusinessException(ResultCode.BAD_REQUEST,"无效的可见范围");
        return scope;
    }

    @PostMapping
    public Result<Void> create(@RequestBody Note note, Authentication auth) {
        long uid=user(auth);
        String scope=validate(note);
        db.update("INSERT INTO knowledge_notes(author_id,title,content,visibility) VALUES(?,?,?,?)",
                uid,note.title().trim(),note.content()==null?"":note.content(),scope);
        return Result.successMessage("已创建");
    }

    private Result<Void> changed(int count) {
        if(count!=1) throw new BusinessException(ResultCode.BAD_REQUEST,"文档已变化或无权操作，请刷新后重试");
        return Result.successMessage("已更新");
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id,@RequestBody Note note,Authentication auth) {
        long uid=user(auth);
        String scope=validate(note);
        return changed(db.update("UPDATE knowledge_notes SET title=?,content=?,visibility=?,version=version+1"
                +" WHERE id=? AND author_id=? AND deleted_at IS NULL AND version=?",
                note.title().trim(),note.content()==null?"":note.content(),scope,id,uid,note.version()));
    }

    @DeleteMapping("/{id}")
    public Result<Void> remove(@PathVariable Long id,@RequestParam int version,Authentication auth) {
        return changed(db.update("UPDATE knowledge_notes SET deleted_at=NOW(),version=version+1"
                +" WHERE id=? AND author_id=? AND deleted_at IS NULL AND version=?",id,user(auth),version));
    }

    @PostMapping("/{id}/restore")
    public Result<Void> restore(@PathVariable Long id,@RequestParam int version,Authentication auth) {
        return changed(db.update("UPDATE knowledge_notes SET deleted_at=NULL,version=version+1"
                +" WHERE id=? AND author_id=? AND deleted_at IS NOT NULL AND version=?",id,user(auth),version));
    }
}
