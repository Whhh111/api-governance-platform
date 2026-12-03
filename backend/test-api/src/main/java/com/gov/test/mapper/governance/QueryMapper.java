package com.gov.test.mapper.governance;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;

public interface QueryMapper {
    List<Map<String, Object>> listServices(@Param("status") String status, @Param("limit") int limit);

    List<Map<String, Object>> listApis(
            @Param("serviceId") Long serviceId,
            @Param("status") String status,
            @Param("limit") int limit);

    List<Map<String, Object>> selectApiById(@Param("id") Long id);

    List<Map<String, Object>> selectApiRouteRoutes(@Param("limit") int limit);

    List<Map<String, Object>> selectMcpToolTools(@Param("limit") int limit);

    List<Map<String, Object>> selectConsumers(@Param("limit") int limit);

    List<Map<String, Object>> listAudit(@Param("chain") String chain, @Param("limit") int limit);

    Long countService();

    Long countService2();

    Long countService3();

    Long countApi();

    Long countApi2();

    Long countApiRoute();

    Long countMcpTool();

    Long countConsumer();

    Long countAuditLog();
}
