package com.mimo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mimo.entity.Team;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface TeamMapper extends BaseMapper<Team> {
    @Select("SELECT * FROM teams WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    Team lockById(@Param("id") Long id);
}
