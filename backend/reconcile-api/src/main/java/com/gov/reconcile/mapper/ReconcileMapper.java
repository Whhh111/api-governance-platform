package com.gov.reconcile.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ReconcileMapper {
    List<Map<String, Object>> listDiffs(@Param("status") String status, @Param("checkType") String checkType);

    int updateDiffStatus(@Param("status") String status, @Param("id") Long id);

    List<Map<String, Object>> selectRunLogRuns();

    Long countDiff();

    Long countDiff2();

    Long countDiff3();

    List<Map<String, Object>> selectRunLogSummary();

    List<Map<String, Object>> selectDiffSummary();
}
