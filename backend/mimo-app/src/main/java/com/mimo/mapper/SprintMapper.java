package com.mimo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mimo.entity.Sprint;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface SprintMapper extends BaseMapper<Sprint> {
    @Select("SELECT * FROM sprints WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    Sprint lockById(@Param("id") Long id);

    @Select("SELECT * FROM sprints WHERE project_id = #{projectId} AND deleted = 0 "
            + "AND (status = 'ACTIVE' OR is_active = 1) ORDER BY id LIMIT 1 FOR UPDATE")
    Sprint lockCurrent(@Param("projectId") Long projectId);
}
