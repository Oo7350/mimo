package com.mimo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mimo.entity.IssueChangeRequest;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface IssueChangeRequestMapper extends BaseMapper<IssueChangeRequest> {

    @Select("SELECT * FROM issue_change_requests WHERE id = #{id} FOR UPDATE")
    IssueChangeRequest lockById(@Param("id") Long id);

    // ═══════════════ 「我的申请」分页（v2.22.46 / BUG-250） ═══════════════
    //
    // 为什么写 SQL 而不是 wrapper + selectPage：这个列表**跳过工作项已删的申请**
    // （留着点进去就是 404）。若在 Java 里先分页再过滤，第 2 页可能只剩 3 条，
    // 而 total 又按未过滤的总数算 —— 分页器和列表互相打脸。
    // 所以"卡还活着"这个条件必须在同一句 SQL 里，count 与 page 共用同一套 JOIN。

    @Select("<script>"
            + "SELECT r.* FROM issue_change_requests r "
            + "JOIN issues i ON i.id = r.issue_id AND i.deleted = 0 "
            + "WHERE r.applicant_id = #{userId} "
            + "<if test='status != null'>AND r.status = #{status} </if>"
            + "ORDER BY r.created_at DESC, r.id DESC "
            + "LIMIT #{size} OFFSET #{offset}"
            + "</script>")
    List<IssueChangeRequest> pageMine(@Param("userId") Long userId,
                                      @Param("status") String status,
                                      @Param("offset") long offset,
                                      @Param("size") int size);

    @Select("<script>"
            + "SELECT COUNT(*) FROM issue_change_requests r "
            + "JOIN issues i ON i.id = r.issue_id AND i.deleted = 0 "
            + "WHERE r.applicant_id = #{userId} "
            + "<if test='status != null'>AND r.status = #{status} </if>"
            + "</script>")
    long countMine(@Param("userId") Long userId, @Param("status") String status);

    /**
     * 按状态分组计数（一次查完；界面上的「全部 / 待处理 / 已通过…」都用它）。
     *
     * <p>分页之后，页签上的数字不能再是列表长度 ——「这一页 10 条」不是「我提过 10 条」。
     */
    @Select("SELECT r.status AS status, COUNT(*) AS total FROM issue_change_requests r "
            + "JOIN issues i ON i.id = r.issue_id AND i.deleted = 0 "
            + "WHERE r.applicant_id = #{userId} GROUP BY r.status")
    List<Map<String, Object>> countMineByStatus(@Param("userId") Long userId);
}
