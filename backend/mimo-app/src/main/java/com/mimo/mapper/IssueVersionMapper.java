package com.mimo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mimo.entity.IssueVersion;
import org.apache.ibatis.annotations.Mapper;

import org.apache.ibatis.annotations.Select;
import java.util.List;

@Mapper
public interface IssueVersionMapper extends BaseMapper<IssueVersion> {
    @Select("SELECT v.issue_id, MAX(v.version_no) AS version_no FROM issue_versions v " +
            "JOIN issues i ON i.id = v.issue_id WHERE i.sprint_id = #{sprintId} AND i.deleted = 0 GROUP BY v.issue_id")
    List<IssueVersion> sprintVersions(Long sprintId);
}
