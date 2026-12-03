package com.gov.merchant.mapper.merchant;

import org.apache.ibatis.annotations.*;

import java.util.Map;

public interface ProductCacheOutboxMapper {
    @Insert("INSERT INTO ecommerce_demo.ec_product_cache_outbox (product_id) VALUES (#{productId})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    void insert(Map<String, Object> event);

    @Select("""
            <script>
            SELECT id, product_id, first_done, retry_count
              FROM ecommerce_demo.ec_product_cache_outbox
             WHERE CURRENT_TIMESTAMP(3) >= due_at
             <if test="id != null">AND id=#{id} AND first_done=FALSE</if>
             ORDER BY due_at, id LIMIT 1 FOR UPDATE SKIP LOCKED
            </script>
            """)
    Event lockDue(@Param("id") Long id);

    @Update("""
            UPDATE ecommerce_demo.ec_product_cache_outbox
               SET first_done=TRUE, retry_count=0, due_at=TIMESTAMPADD(MICROSECOND, #{delayMicros}, CURRENT_TIMESTAMP(3))
             WHERE id=#{id}
            """)
    void scheduleSecond(@Param("id") long id, @Param("delayMicros") long delayMicros);

    @Update("""
            UPDATE ecommerce_demo.ec_product_cache_outbox
               SET retry_count=LEAST(retry_count+1, 6), due_at=TIMESTAMPADD(SECOND, #{delaySeconds}, CURRENT_TIMESTAMP(3))
             WHERE id=#{id}
            """)
    void retry(@Param("id") long id, @Param("delaySeconds") int delaySeconds);

    @Delete("DELETE FROM ecommerce_demo.ec_product_cache_outbox WHERE id=#{id}")
    void complete(@Param("id") long id);

    record Event(long id, long productId, boolean firstDone, int retryCount) {}
}
