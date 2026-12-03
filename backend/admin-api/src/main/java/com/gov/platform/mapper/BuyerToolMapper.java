package com.gov.platform.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface BuyerToolMapper {
    @Select("""
            SELECT t.tool_name AS name, COALESCE(t.tool_description, a.name) AS description,
                   s.name AS service, a.path
              FROM mcp_tool t
              JOIN api a ON a.id = t.api_id
              JOIN service s ON s.id = a.service_id
             WHERE t.enabled = 1 AND t.mode = 'transparent'
               AND a.method = 'GET' AND a.status IN ('published', 'deprecated') AND a.deleted_at IS NULL
               AND s.name IN ('test-api', 'logistics-api') AND s.deleted_at IS NULL AND s.status <> 'archived'
             ORDER BY t.tool_name
            """)
    List<Tool> listEnabled();

    record Tool(String name, String description, String service, String path) {}
}
