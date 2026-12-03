package com.gov.platform.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gov.platform.entity.GovService;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ServiceMapper extends BaseMapper<GovService> {
}
