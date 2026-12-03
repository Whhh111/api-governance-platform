package com.gov.logistics.adapter;

import java.math.BigDecimal;

/**
 * 第三方物流适配层：把各承运商接口归一为标准化能力。
 * <p>
 * 业务侧（TMS）只依赖本接口，新增承运商只需新增一个适配器，不侵入业务代码。
 */
public interface CarrierAdapter {

    /** 承运商编码，对应 lg_carrier.code */
    String carrierCode();

    /** 承运商名称 */
    String carrierName();

    /** 创建电子运单（标准能力一） */
    Waybill createWaybill(String orderNo, String receiver, String address, BigDecimal weightKg);

    /** 轨迹订阅查询（标准能力二），返回标准化轨迹点 */
    java.util.List<TrackPoint> queryTrack(String trackingNo);

    /** 取消运单（标准能力三） */
    boolean cancelWaybill(String trackingNo);

    /** 电子运单结果 */
    record Waybill(String trackingNo, BigDecimal freight, int etaHours) { }

    /** 标准化轨迹点 */
    record TrackPoint(String time, String location, String description) { }
}
