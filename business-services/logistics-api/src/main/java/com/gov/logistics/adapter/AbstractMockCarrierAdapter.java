package com.gov.logistics.adapter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Random;

/**
 * 模拟承运商适配器基类：统一实现面单号生成规则、运费计算、轨迹模板、取消语义。
 * 真实接入时替换为各承运商开放平台 HTTP 客户端，业务侧无感知。
 */
public abstract class AbstractMockCarrierAdapter implements CarrierAdapter {

    private static final Logger log = LoggerFactory.getLogger(AbstractMockCarrierAdapter.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    protected final String code;
    protected final String name;
    protected final String waybillPrefix;
    protected final BigDecimal baseFreight;
    protected final BigDecimal perKgFreight;
    protected final int etaHours;

    protected AbstractMockCarrierAdapter(String code, String name, String waybillPrefix,
                                         String baseFreight, String perKgFreight, int etaHours) {
        this.code = code;
        this.name = name;
        this.waybillPrefix = waybillPrefix;
        this.baseFreight = new BigDecimal(baseFreight);
        this.perKgFreight = new BigDecimal(perKgFreight);
        this.etaHours = etaHours;
    }

    @Override
    public String carrierCode() { return code; }

    @Override
    public String carrierName() { return name; }

    @Override
    public Waybill createWaybill(String orderNo, String receiver, String address, BigDecimal weightKg) {
        String trackingNo = waybillPrefix + System.currentTimeMillis()
                + String.format("%03d", new Random().nextInt(1000));
        BigDecimal weight = weightKg == null || weightKg.signum() <= 0 ? BigDecimal.ONE : weightKg;
        BigDecimal freight = baseFreight.add(perKgFreight.multiply(weight)).setScale(2, RoundingMode.HALF_UP);
        log.info("[面单] {} 电子面单创建成功 order={} waybill={}", name, orderNo, trackingNo);
        return new Waybill(trackingNo, freight, etaHours);
    }

    @Override
    public List<TrackPoint> queryTrack(String trackingNo) {
        // 模拟承运商轨迹订阅接口：返回标准化的最新轨迹点
        return List.of(
                new TrackPoint(LocalDateTime.now().format(TS), "始发地集散中心", name + " 已揽收快件 " + trackingNo),
                new TrackPoint(LocalDateTime.now().format(TS), "运输干线", "快件运输中，目的地：收货地址所在城市")
        );
    }

    @Override
    public boolean cancelWaybill(String trackingNo) {
        log.info("[面单] {} 取消运单 {}", name, trackingNo);
        return true;
    }
}
