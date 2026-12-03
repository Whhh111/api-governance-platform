package com.gov.reconcile.mapper;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ReconcileServiceMapper {
    Long countReserveCnt();

    List<Map<String, Object>> selectAmountDiffs();

    int insertRunLog(
            @Param("runType") String runType,
            @Param("start") Timestamp start,
            @Param("end") Timestamp end,
            @Param("size") Object size,
            @Param("size6") Object size6,
            @Param("diffCount") int diffCount,
            @Param("summary") String summary);

    Integer countDiff(@Param("checkType") String checkType, @Param("bizNo") String bizNo);

    int insertDiff(
            @Param("checkType") String checkType,
            @Param("bizNo") String bizNo,
            @Param("source") String source,
            @Param("target") String target,
            @Param("sourceValue") String sourceValue,
            @Param("targetValue") String targetValue,
            @Param("severity") String severity,
            @Param("detail") String detail);
}
