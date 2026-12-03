package com.gov.commerce.mapper;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ReconcileServiceMapper {
    Integer countReconcileDiff(
            @Param("bizType") String bizType,
            @Param("bizNo") String bizNo,
            @Param("diffType") String diffType);

    int insertReconcileDiff(
            @Param("staticId") Object staticId,
            @Param("taskNo") String taskNo,
            @Param("bizType") String bizType,
            @Param("bizNo") String bizNo,
            @Param("diffType") String diffType,
            @Param("localValue") String localValue,
            @Param("remoteValue") String remoteValue);

    List<Map<String, Object>> selectPaidOrders();

    Integer countPays(@Param("no") String no);

    List<Map<String, Object>> selectPayments();

    Integer selectOrderRun(@Param("no") String no);

    List<Map<String, Object>> selectOutbound();

    Integer countWbs(@Param("fulfillNo") Object fulfillNo);

    List<Map<String, Object>> selectStaleLocks();

    int insertReconcileTask(
            @Param("taskId") long taskId,
            @Param("taskNo") String taskNo,
            @Param("bizType") String bizType,
            @Param("reconcileDate") Object reconcileDate,
            @Param("total") int total,
            @Param("diffs") Object diffs,
            @Param("finishTime") Object finishTime);

    int insertReconcileDiff2(
            @Param("id") long id,
            @Param("taskNo") String taskNo,
            @Param("bizType") String bizType,
            @Param("bizNo") String bizNo,
            @Param("diffType") String diffType,
            @Param("localV") String localV,
            @Param("remoteV") String remoteV);

    Long countTasks();

    Long countDiffTotal();

    Long countOpen();

    Long countClosed();

    List<Map<String, Object>> selectByType();

    List<Map<String, Object>> listDiffs(@Param("status") Integer status, @Param("limit") int limit);

    Map<String, Object> selectDiff(@Param("id") long id);

    int updateReconcileDiffHandleStatus(@Param("handleRemark") String handleRemark, @Param("id") long id);

    int updateReconcileDiffHandleStatus2(@Param("handleRemark") Object handleRemark, @Param("id") long id);

    int updateReconcileDiffHandleStatus3(@Param("handleRemark") String handleRemark, @Param("id") long id);

    List<Map<String, Object>> selectReconcileDiffAutoHeal();

    List<Map<String, Object>> selectPays(@Param("bizNo") String bizNo);

    Long selectRefunded(@Param("bizNo") String bizNo);

    int insertRefund(
            @Param("id") long id,
            @Param("refundNo") String refundNo,
            @Param("bizNo") String bizNo,
            @Param("paymentNo") Object paymentNo,
            @Param("rest") long rest,
            @Param("reason") String reason,
            @Param("currentTimeMillis") String currentTimeMillis,
            @Param("refundTime") Timestamp refundTime);

    int updatePaymentStatus(@Param("paymentNo") Object paymentNo);

    int updateAfterSaleRefundStatus(@Param("bizNo") String bizNo);

    Integer countEventOutbox(@Param("bizNo") String bizNo);

    int updateEventOutboxStatus(@Param("bizNo") String bizNo);
}
