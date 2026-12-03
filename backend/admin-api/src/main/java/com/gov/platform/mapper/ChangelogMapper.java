package com.gov.platform.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gov.platform.entity.Changelog;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ChangelogMapper extends BaseMapper<Changelog> {
}
