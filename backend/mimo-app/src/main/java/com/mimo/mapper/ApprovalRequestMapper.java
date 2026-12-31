package com.mimo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mimo.entity.ApprovalRequest;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface ApprovalRequestMapper extends BaseMapper<ApprovalRequest> {

    @Select("SELECT * FROM approval_requests WHERE id = #{id} FOR UPDATE")
    ApprovalRequest lockForDecision(@Param("id") Long id);

    /**
     * 「我的审批申请」按状态计数（v2.22.46 / BUG-250）。
     *
     * <p>分页之后页签上的数字不能再是"本页条数"—— 那回答的是"这一页有几条"，
     * 不是"我提过几条、还有几条在等人批"。
     */
    @Select("SELECT status AS status, COUNT(*) AS total FROM approval_requests "
            + "WHERE requester_id = #{userId} GROUP BY status")
    List<Map<String, Object>> countByStatusForRequester(@Param("userId") Long userId);
}
