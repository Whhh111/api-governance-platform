package com.gov.platform.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gov.platform.entity.GovService;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ServiceMapper extends BaseMapper<GovService> {
    List<GovService> countAssets(@Param("ids") List<Long> ids);
}
