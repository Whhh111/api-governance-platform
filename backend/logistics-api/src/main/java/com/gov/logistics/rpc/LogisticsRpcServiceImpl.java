package com.gov.logistics.rpc;

import com.gov.biz.api.EcommerceRpcService;
import com.gov.biz.api.LogisticsRpcService;
import com.gov.biz.api.dto.CarrierDTO;
import com.gov.biz.api.dto.EcOrderDTO;
import com.gov.biz.api.dto.PickupNoticeCreateDTO;
import com.gov.biz.api.dto.PickupNoticeDTO;
import com.gov.biz.api.dto.ShipmentDTO;
import com.gov.biz.api.dto.TrackingDTO;
import com.gov.logistics.adapter.CarrierAdapter;
import com.gov.logistics.adapter.CarrierAdapterRegistry;
import org.apache.dubbo.config.annotation.DubboReference;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 物流域 RPC 提供方。
 * <p>
 * 供商户服务通过 Dubbo 完成「通知取货 / 受理 / 上门取货 / 更新位置 / 更新 ETA / 推进节点 / 异常上报」；
 * 运单创建后通过 Dubbo 回写电商订单的物流信息。
 */
@DubboService(version = LogisticsRpcService.VERSION)
public class LogisticsRpcServiceImpl implements LogisticsRpcService {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter TS_MIN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final CarrierAdapterRegistry adapterRegistry;

    @DubboReference(version = EcommerceRpcService.VERSION, check = false)
    private EcommerceRpcService ecommerceRpcService;

    public LogisticsRpcServiceImpl(JdbcTemplate jdbc, TransactionTemplate tx, CarrierAdapterRegistry adapterRegistry) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.adapterRegistry = adapterRegistry;
    }

    // ---------- 承运商 ----------

    @Override
    public List<CarrierDTO> listCarriers() {
        return jdbc.queryForList("SELECT * FROM lg_carrier WHERE status='enabled' ORDER BY id")
                .stream().map(this::toCarrier).toList();
    }

    // ---------- 取货通知 ----------

    @Override
    public PickupNoticeDTO createPickupNotice(PickupNoticeCreateDTO dto) {
        if (dto == null || dto.getOrderNo() == null || dto.getOrderNo().isBlank()) {
            throw new IllegalArgumentException("订单号不能为空");
        }
        if (dto.getMerchantId() == null) {
            throw new IllegalArgumentException("商户ID不能为空");
        }
        Integer exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM lg_pickup_notice WHERE order_no=? AND status IN ('pending','accepted')",
                Integer.class, dto.getOrderNo());
        if (exists != null && exists > 0) {
            throw new IllegalStateException("该订单已有待处理取货通知");
        }

        String noticeNo = "PN" + nowNum();
        jdbc.update("INSERT INTO lg_pickup_notice(notice_no,order_no,merchant_id,carrier_code,warehouse_name," +
                        "pickup_address,contact_name,contact_phone,expect_pickup_at,remark,status) " +
                        "VALUES(?,?,?,?,?,?,?,?,?,?,'pending')",
                noticeNo, dto.getOrderNo(), dto.getMerchantId(), nvl(dto.getCarrierCode()),
                nvl(dto.getWarehouseName()), nvl(dto.getPickupAddress()), nvl(dto.getContactName()),
                nvl(dto.getContactPhone()), parseTime(dto.getExpectPickupAt()), nvl(dto.getRemark()));
        return noticeByNo(noticeNo);
    }

    @Override
    public List<PickupNoticeDTO> listPickupNotices(String status) {
        StringBuilder sql = new StringBuilder("SELECT * FROM lg_pickup_notice WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            sql.append("AND status=? ");
            args.add(status);
        }
        sql.append("ORDER BY id DESC LIMIT 100");
        return jdbc.queryForList(sql.toString(), args.toArray()).stream().map(this::toNotice).toList();
    }

    @Override
    public PickupNoticeDTO acceptPickupNotice(Long id) {
        Map<String, Object> n = requireNotice(id);
        if (!"pending".equals(str(n.get("status")))) {
            throw new IllegalStateException("该通知已处理");
        }
        jdbc.update("UPDATE lg_pickup_notice SET status='accepted', accepted_at=? WHERE id=?",
                Timestamp.valueOf(LocalDateTime.now()), id);
        return toNotice(requireNotice(id));
    }

    @Override
    public ShipmentDTO pickupByNotice(Long noticeId) {
        Map<String, Object> n = requireNotice(noticeId);
        if ("picked_up".equals(str(n.get("status")))) {
            throw new IllegalStateException("该通知已完成取货");
        }
        String orderNo = str(n.get("order_no"));
        EcOrderDTO order = ecommerceRpcService.findOrder(orderNo);
        if (order == null) {
            throw new IllegalStateException("电商订单不存在：" + orderNo);
        }
        // 发货守卫：只允许已支付订单揽收
        if (!"paid".equals(order.getStatus())) {
            throw new IllegalStateException("订单当前状态为「" + order.getStatus() + "」，未支付订单不允许发货：" + orderNo);
        }

        String code = nvl(str(n.get("carrier_code")));
        List<Map<String, Object>> carriers = code.isBlank()
                ? jdbc.queryForList("SELECT * FROM lg_carrier WHERE status='enabled' ORDER BY id")
                : jdbc.queryForList("SELECT * FROM lg_carrier WHERE code=? AND status='enabled'", code);
        if (carriers.isEmpty()) {
            throw new IllegalStateException("快递商不存在");
        }

        Long merchantId = n.get("merchant_id") == null ? null : ((Number) n.get("merchant_id")).longValue();
        ShipmentDTO shipment = createShipment(orderNo, order, merchantId, carriers.get(0), noticeId);
        jdbc.update("UPDATE lg_pickup_notice SET status='picked_up', picked_up_at=? WHERE id=?",
                Timestamp.valueOf(LocalDateTime.now()), noticeId);
        return shipment;
    }

    // ---------- 运单 ----------

    @Override
    public List<ShipmentDTO> listShipments(String status, Long merchantId) {
        StringBuilder sql = new StringBuilder("SELECT * FROM lg_shipment WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            sql.append("AND status=? ");
            args.add(status);
        }
        if (merchantId != null) {
            sql.append("AND merchant_id=? ");
            args.add(merchantId);
        }
        sql.append("ORDER BY id DESC LIMIT 100");
        return jdbc.queryForList(sql.toString(), args.toArray()).stream().map(this::toShipment).toList();
    }

    @Override
    public ShipmentDTO findShipment(Long id) {
        return toShipment(requireShipment(id));
    }

    @Override
    public List<TrackingDTO> listTracking(Long shipmentId) {
        return jdbc.queryForList(
                        "SELECT * FROM lg_tracking WHERE shipment_id=? ORDER BY node_time DESC, id DESC", shipmentId)
                .stream().map(this::toTracking).toList();
    }

    @Override
    public ShipmentDTO updateLocation(Long id, String location, String currentNode) {
        if (location == null || location.isBlank()) {
            throw new IllegalArgumentException("位置不能为空");
        }
        Map<String, Object> s = requireShipment(id);
        String trackingNo = str(s.get("tracking_no"));
        String node = (currentNode == null || currentNode.isBlank()) ? "快件到达 " + location : currentNode;
        tx.executeWithoutResult(st -> {
            jdbc.update("UPDATE lg_shipment SET current_location=?, current_node=? WHERE id=?", location, node, id);
            addTrack(id, trackingNo, "location_updated", "快件当前位置更新为：" + location, location, "物流商户");
        });
        return toShipment(requireShipment(id));
    }

    @Override
    public ShipmentDTO updateEta(Long id, String estimatedDelivery) {
        Timestamp eta = parseTime(estimatedDelivery);
        if (eta == null) {
            throw new IllegalArgumentException("预计配送时间不能为空，格式 yyyy-MM-dd HH:mm");
        }
        Map<String, Object> s = requireShipment(id);
        String trackingNo = str(s.get("tracking_no"));
        String etaText = eta.toLocalDateTime().format(TS_MIN);
        tx.executeWithoutResult(st -> {
            jdbc.update("UPDATE lg_shipment SET estimated_delivery=? WHERE id=?", eta, id);
            addTrack(id, trackingNo, "eta_updated", "预计送达时间更新为 " + etaText,
                    str(s.get("current_location")), "物流商户");
        });
        return toShipment(requireShipment(id));
    }

    @Override
    public ShipmentDTO advanceNode(Long id) {
        Map<String, Object> s = requireShipment(id);
        String status = str(s.get("status"));
        String[] flow = { "picked_up", "in_transit", "out_for_delivery", "delivered" };
        int idx = Arrays.asList(flow).indexOf(status);
        if (idx < 0 || idx >= flow.length - 1) {
            throw new IllegalStateException("运单已在最终节点或状态不允许推进");
        }
        String next = flow[idx + 1];
        String[] descs = { "", "快件已发运，运输途中", "快件已到达配送站，正在派送", "快件已送达，等待买家确认收货" };
        String[] locations = { "", "区域转运中心", "目的地配送站", "收货地址所在地" };
        String trackingNo = str(s.get("tracking_no"));
        String desc = descs[idx + 1];
        String loc = locations[idx + 1];
        tx.executeWithoutResult(st -> {
            jdbc.update("UPDATE lg_shipment SET status=?, current_node=?, current_location=?, delivered_at=? WHERE id=?",
                    next, desc, loc,
                    "delivered".equals(next) ? Timestamp.valueOf(LocalDateTime.now()) : null, id);
            addTrack(id, trackingNo, "in_transit".equals(next) ? "departed" : next, desc, loc, "物流商户");
        });
        return toShipment(requireShipment(id));
    }

    @Override
    public ShipmentDTO reportException(Long id, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("异常原因不能为空");
        }
        Map<String, Object> s = requireShipment(id);
        String trackingNo = str(s.get("tracking_no"));
        tx.executeWithoutResult(st -> {
            jdbc.update("UPDATE lg_shipment SET status='exception', exception_reason=?, current_node=? WHERE id=?",
                    reason, "物流异常：" + reason, id);
            addTrack(id, trackingNo, "exception", "物流异常：" + reason,
                    str(s.get("current_location")), "物流商户");
        });
        return toShipment(requireShipment(id));
    }

    // ---------- 内部：运单创建 ----------

    private ShipmentDTO createShipment(String orderNo, EcOrderDTO order, Long merchantId,
                                       Map<String, Object> carrier, Long noticeId) {
        String shipmentNo = "SH" + nowNum();
        // 电子面单走承运商适配层：运单号、运费、时效由适配器给出
        CarrierAdapter adapter = adapterRegistry.get(str(carrier.get("code")));
        CarrierAdapter.Waybill waybill = adapter.createWaybill(orderNo, order.getReceiver(), order.getAddress(), new BigDecimal("1.20"));
        String trackingNo = waybill.trackingNo();
        Long userId = order.getUserId() == null ? 0L : order.getUserId();
        String carrierName = adapter.carrierName();

        tx.executeWithoutResult(st -> {
            jdbc.update("INSERT INTO lg_shipment(shipment_no,order_no,user_id,merchant_id,carrier_code,carrier_name," +
                            "tracking_no,pickup_notice_id,receiver,receiver_phone,address,status,current_node," +
                            "current_location,estimated_delivery,weight_kg,freight,shipped_at) " +
                            "VALUES(?,?,?,?,?,?,?,?,?,?,?,'picked_up','快件已揽收，等待发运',?,?,?,?,?)",
                    shipmentNo, orderNo, userId, merchantId,
                    str(carrier.get("code")), carrierName, trackingNo, noticeId,
                    order.getReceiver(), null, order.getAddress(),
                    "始发地集散中心",
                    Timestamp.valueOf(LocalDateTime.now().plusHours(waybill.etaHours())),
                    new BigDecimal("1.20"), waybill.freight(),
                    Timestamp.valueOf(LocalDateTime.now()));
            Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
            addTrack(id, trackingNo, "picked_up", "快递员已上门取货，快件已揽收", "始发地网点", carrierName);
            addTrack(id, trackingNo, "created", "运单已创建，等待揽收", "始发地网点", "系统");
        });

        // RPC 回写电商订单物流信息
        try {
            ecommerceRpcService.updateOrderLogistics(orderNo, shipmentNo, trackingNo);
        } catch (Exception ignored) {
            // 订单侧回写失败不阻断运单生成，商户可在运单列表再次核对
        }
        return toShipment(shipmentByNo(shipmentNo));
    }

    private void addTrack(Long shipmentId, String trackingNo, String action, String desc,
                          String location, String operator) {
        jdbc.update("INSERT INTO lg_tracking(shipment_id,tracking_no,node_time,location,action,description,operator) " +
                        "VALUES(?,?,?,?,?,?,?)",
                shipmentId, trackingNo, Timestamp.valueOf(LocalDateTime.now()), location, action, desc, operator);
    }

    private Map<String, Object> requireNotice(Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM lg_pickup_notice WHERE id=?", id);
        if (rows.isEmpty()) throw new IllegalStateException("取货通知不存在");
        return rows.get(0);
    }

    private PickupNoticeDTO noticeByNo(String noticeNo) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM lg_pickup_notice WHERE notice_no=?", noticeNo);
        if (rows.isEmpty()) throw new IllegalStateException("取货通知创建失败");
        return toNotice(rows.get(0));
    }

    private Map<String, Object> requireShipment(Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM lg_shipment WHERE id=?", id);
        if (rows.isEmpty()) throw new IllegalStateException("运单不存在");
        return rows.get(0);
    }

    private Map<String, Object> shipmentByNo(String shipmentNo) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM lg_shipment WHERE shipment_no=?", shipmentNo);
        if (rows.isEmpty()) throw new IllegalStateException("运单创建失败");
        return rows.get(0);
    }

    // ---------- 映射 ----------

    private CarrierDTO toCarrier(Map<String, Object> r) {
        CarrierDTO d = new CarrierDTO();
        d.setId(longOf(r.get("id")));
        d.setCode(str(r.get("code")));
        d.setName(str(r.get("name")));
        d.setHotline(str(r.get("hotline")));
        d.setWebsite(str(r.get("website")));
        d.setStatus(str(r.get("status")));
        return d;
    }

    private PickupNoticeDTO toNotice(Map<String, Object> r) {
        PickupNoticeDTO d = new PickupNoticeDTO();
        d.setId(longOf(r.get("id")));
        d.setNoticeNo(str(r.get("notice_no")));
        d.setOrderNo(str(r.get("order_no")));
        d.setMerchantId(longOf(r.get("merchant_id")));
        d.setCarrierCode(str(r.get("carrier_code")));
        d.setWarehouseName(str(r.get("warehouse_name")));
        d.setPickupAddress(str(r.get("pickup_address")));
        d.setContactName(str(r.get("contact_name")));
        d.setContactPhone(str(r.get("contact_phone")));
        d.setExpectPickupAt(timeOf(r.get("expect_pickup_at")));
        d.setRemark(str(r.get("remark")));
        d.setStatus(str(r.get("status")));
        d.setAcceptedAt(timeOf(r.get("accepted_at")));
        d.setPickedUpAt(timeOf(r.get("picked_up_at")));
        d.setCreatedAt(timeOf(r.get("created_at")));
        return d;
    }

    private ShipmentDTO toShipment(Map<String, Object> r) {
        ShipmentDTO d = new ShipmentDTO();
        d.setId(longOf(r.get("id")));
        d.setShipmentNo(str(r.get("shipment_no")));
        d.setOrderNo(str(r.get("order_no")));
        d.setUserId(longOf(r.get("user_id")));
        d.setMerchantId(longOf(r.get("merchant_id")));
        d.setCarrierCode(str(r.get("carrier_code")));
        d.setCarrierName(str(r.get("carrier_name")));
        d.setTrackingNo(str(r.get("tracking_no")));
        d.setPickupNoticeId(longOf(r.get("pickup_notice_id")));
        d.setReceiver(str(r.get("receiver")));
        d.setReceiverPhone(str(r.get("receiver_phone")));
        d.setAddress(str(r.get("address")));
        d.setStatus(str(r.get("status")));
        d.setCurrentNode(str(r.get("current_node")));
        d.setCurrentLocation(str(r.get("current_location")));
        d.setEstimatedDelivery(timeOf(r.get("estimated_delivery")));
        d.setWeightKg(decOf(r.get("weight_kg")));
        d.setFreight(decOf(r.get("freight")));
        d.setSigner(str(r.get("signer")));
        d.setExceptionReason(str(r.get("exception_reason")));
        d.setShippedAt(timeOf(r.get("shipped_at")));
        d.setDeliveredAt(timeOf(r.get("delivered_at")));
        d.setSignedAt(timeOf(r.get("signed_at")));
        d.setCreatedAt(timeOf(r.get("created_at")));
        return d;
    }

    private TrackingDTO toTracking(Map<String, Object> r) {
        TrackingDTO d = new TrackingDTO();
        d.setId(longOf(r.get("id")));
        d.setShipmentId(longOf(r.get("shipment_id")));
        d.setTrackingNo(str(r.get("tracking_no")));
        d.setNodeTime(timeOf(r.get("node_time")));
        d.setLocation(str(r.get("location")));
        d.setAction(str(r.get("action")));
        d.setDescription(str(r.get("description")));
        d.setOperator(str(r.get("operator")));
        return d;
    }

    // ---------- 工具 ----------

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }

    private static String nvl(String s) { return s == null ? "" : s; }

    private static Long longOf(Object o) {
        if (o == null) return null;
        if (o instanceof Number n) return n.longValue();
        try { return Long.valueOf(String.valueOf(o)); } catch (Exception e) { return null; }
    }

    private static BigDecimal decOf(Object o) {
        if (o == null) return null;
        if (o instanceof BigDecimal b) return b;
        if (o instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        try { return new BigDecimal(String.valueOf(o)); } catch (Exception e) { return null; }
    }

    private static String timeOf(Object o) {
        if (o == null) return null;
        if (o instanceof Timestamp t) return t.toLocalDateTime().format(TS);
        if (o instanceof LocalDateTime l) return l.format(TS);
        String s = String.valueOf(o);
        return s.length() > 19 ? s.substring(0, 19) : s;
    }

    private static Timestamp parseTime(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        String s = String.valueOf(o).trim().replace('T', ' ');
        if (s.length() == 10) s += " 00:00:00";
        if (s.length() == 16) s += ":00";
        try { return Timestamp.valueOf(s); } catch (Exception e) { return null; }
    }

    private static String nowNum() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", new Random().nextInt(1000));
    }
}
