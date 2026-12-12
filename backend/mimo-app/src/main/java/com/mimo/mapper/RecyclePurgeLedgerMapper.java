package com.mimo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mimo.entity.RecyclePurgeLedger;
import org.apache.ibatis.annotations.Mapper;

/**
 * 回收站保留期台账（v2.22.42）。
 *
 * <p>只有实体查询就够：按 (target_type, target_id) 取一行、按 purged_at 判空统计。
 * 唯一键 `uk_target` 由数据库兜幂等，这里不额外造锁。
 */
@Mapper
public interface RecyclePurgeLedgerMapper extends BaseMapper<RecyclePurgeLedger> {
}
