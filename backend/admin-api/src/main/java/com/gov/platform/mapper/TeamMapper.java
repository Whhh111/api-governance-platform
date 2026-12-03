package com.gov.platform.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gov.platform.entity.Team;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface TeamMapper extends BaseMapper<Team> {
}
