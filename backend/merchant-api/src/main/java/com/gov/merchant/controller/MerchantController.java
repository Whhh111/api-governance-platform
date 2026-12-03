package com.gov.merchant.controller;

import com.gov.merchant.mapper.ecommerce.MerchantCatalogMapper;
import com.gov.merchant.mapper.merchant.MerchantMapper;
import com.gov.biz.api.dto.CarrierDTO;
import com.gov.biz.api.dto.PickupNoticeCreateDTO;
import com.gov.biz.api.dto.PickupNoticeDTO;
import com.gov.biz.api.dto.ShipmentDTO;
import com.gov.merchant.client.ServiceClient;
import com.gov.merchant.common.ApiResponse;
import com.gov.merchant.security.JwtUtil;
import com.gov.merchant.service.MerchantProductService;
import com.gov.merchant.service.ProductCacheOutbox;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@RestController
@RequestMapping("/mc")
public class MerchantController {

    private final MerchantMapper mapper;
    private final MerchantCatalogMapper ecMapper;
    private final JwtUtil jwtUtil;
    private final ServiceClient serviceClient;
    private final MerchantProductService productService;
    private final ProductCacheOutbox cacheOutbox;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();

    public MerchantController(MerchantMapper mapper,
                              MerchantCatalogMapper ecMapper,
                              JwtUtil jwtUtil, ServiceClient serviceClient, MerchantProductService productService,
                              ProductCacheOutbox cacheOutbox) {
        this.mapper = mapper;
        this.ecMapper = ecMapper;
        this.jwtUtil = jwtUtil;
        this.serviceClient = serviceClient;
        this.productService = productService;
        this.cacheOutbox = cacheOutbox;
    }

    // ---------- 认证 / 概览 ----------

    @PostMapping("/auth/login")
    public Map<String, Object> login(@RequestBody Map<String, Object> body) {
        String username = str(body.get("username"));
        String password = str(body.get("password"));
        List<Map<String, Object>> rows = mapper.selectAccountLogin(username);
        if (rows.isEmpty()) return ApiResponse.fail("账号或密码错误");
        Map<String, Object> account = rows.get(0);
        String credential = str(account.remove("credential"));
        boolean matches = credential.startsWith("$2") ? passwords.matches(password, credential) : credential.equals(password);
        if (!matches) return ApiResponse.fail("账号或密码错误");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("account", account);
        data.put("token", jwtUtil.generate(((Number) account.get("id")).longValue(), username,
                ((Number) account.get("merchant_id")).longValue(), str(account.get("role"))));
        return ApiResponse.ok("登录成功", data);
    }

    @PostMapping("/auth/shop-scope")
    public Map<String, Object> shopScope(@RequestAttribute("accountId") long accountId,
                                         @RequestAttribute("sessionExpiresAt") Date expiresAt,
                                         @RequestBody ShopScope body) {
        var principal = mapper.selectPlatformAccount(accountId);
        if (principal == null) return ApiResponse.fail("仅平台管理员可以进入其他店铺");
        if (body.merchantId() == null || body.merchantId() <= 0) return ApiResponse.fail("请选择有效的店铺");
        var shops = mapper.selectMerchantInfo(body.merchantId());
        if (shops.isEmpty()) return ApiResponse.fail("店铺不存在");
        var shop = shops.get(0);
        Map<String, Object> account = new LinkedHashMap<>(principal);
        account.put("merchant_id", body.merchantId());
        account.put("shop_name", shop.get("shop_name"));
        account.put("warehouse_name", shop.get("warehouse_name"));
        account.put("pickup_address", shop.get("pickup_address"));
        mapper.insertOperationLog(body.merchantId(), principal.get("username"), "shop", "platform_enter",
                str(shop.get("merchant_no")), "平台管理员进入店铺后台");
        String token = jwtUtil.generateShopScope(accountId, str(principal.get("username")), body.merchantId(), expiresAt);
        return ApiResponse.ok(Map.of("account", account, "token", token));
    }

    public record ShopScope(Long merchantId) {}

    @GetMapping("/overview")
    public Map<String, Object> overview(HttpServletRequest request) {
        Long mid = (Long) request.getAttribute("merchantId");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("products", mapper.countProduct(mid));
        data.put("onSale", mapper.countProduct2(mid));
        data.put("pendingShip", mapper.countOrder(mid));
        data.put("orders", mapper.countOrder2(mid));
        data.put("notices", mapper.countDeliveryNotice(mid));
        data.put("pendingNotices", mapper.countDeliveryNotice2(mid));
        data.put("gmv", mapper.selectOrderOverview(mid));
        return ApiResponse.ok(data);
    }

    @GetMapping("/discovery")
    public Map<String, Object> discovery() {
        return ApiResponse.ok(serviceClient.discoveryInfo());
    }

    // ---------- 电商商户侧：商品 ----------

    @GetMapping("/products")
    public Map<String, Object> products(HttpServletRequest request,
                                        @RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) String status) {
        Long mid = (Long) request.getAttribute("merchantId");
        return ApiResponse.ok(mapper.listProducts(mid, keyword, status));
    }

    @GetMapping("/products/categories")
    public Map<String, Object> productCategories() {
        return ApiResponse.ok(ecMapper.listCategories());
    }

    @PostMapping("/products")
    public Map<String, Object> createProduct(HttpServletRequest request,
                                            @RequestBody MerchantProductService.CreateProduct body) {
        Long mid = (Long) request.getAttribute("merchantId");
        Long productId;
        try {
            productId = productService.create(mid, body);
        } catch (DuplicateKeyException e) {
            return ApiResponse.fail("商品编码已存在");
        } catch (IllegalArgumentException e) {
            return ApiResponse.fail(e.getMessage());
        }
        log(request, "product", "create", String.valueOf(productId), "新增商品 " + body.name().strip());
        return ApiResponse.ok("商品已新增", Map.of("productId", productId));
    }

    /** 从电商库同步商品到商户台账 */
    @PostMapping("/products/sync")
    public Map<String, Object> syncProducts(HttpServletRequest request) {
        Long mid = (Long) request.getAttribute("merchantId");
        List<Map<String, Object>> rows = ecMapper.selectProductSyncProducts(mid);
        int n = 0;
        for (Map<String, Object> p : rows) {
            mapper.insertProduct(mid, p.get("id"), p.get("sku"), p.get("name"), p.get("category_name"), p.get("brand"), p.get("price"), p.get("stock"), p.get("sales"), p.get("status"));
            n++;
        }
        log(request, "product", "sync", null, "同步电商商品 " + n + " 条");
        return ApiResponse.ok("已同步 " + n + " 个商品");
    }

    @PutMapping("/products/{id}")
    public Map<String, Object> updateProduct(HttpServletRequest request, @PathVariable Long id,
                                             @RequestBody Map<String, Object> body) {
        Long mid = (Long) request.getAttribute("merchantId");
        try {
            long eventId = productService.update(mid, id, body);
            cacheOutbox.tryImmediately(eventId);
        } catch (IllegalArgumentException e) {
            return ApiResponse.fail(e.getMessage());
        }
        log(request, "product", "update", String.valueOf(id), "更新商品信息 " + body);
        return ApiResponse.ok("商品已更新");
    }

    // ---------- 电商商户侧：订单 / 发货 ----------

    @GetMapping("/orders")
    public Map<String, Object> orders(HttpServletRequest request,
                                      @RequestParam(required = false) String status,
                                      @RequestParam(required = false) String orderNo) {
        Long mid = (Long) request.getAttribute("merchantId");
        return ApiResponse.ok(mapper.listOrders(mid, status, str(orderNo).strip()));
    }

    @GetMapping("/orders/notifications")
    @Transactional(transactionManager = "merchantTxManager", readOnly = true)
    public Map<String, Object> orderNotifications(HttpServletRequest request) {
        Long mid = (Long) request.getAttribute("merchantId");
        return ApiResponse.ok(Map.of("total", mapper.countOrderNotifications(mid),
                "orders", mapper.listOrderNotifications(mid)));
    }

    /** 保留旧客户端的刷新入口，订单列表直接读取电商订单。 */
    @PostMapping("/orders/sync")
    public Map<String, Object> syncOrders(HttpServletRequest request) {
        Long mid = (Long) request.getAttribute("merchantId");
        return ApiResponse.ok("已刷新，当前共有 " + mapper.countOrder2(mid) + " 笔本店订单");
    }

    /** 电商商户通知物流上门取货（Dubbo RPC） */
    @PostMapping("/delivery-notices")
    @Transactional("merchantTxManager")
    public Map<String, Object> createNotice(HttpServletRequest request, @RequestBody Map<String, Object> body) {
        Long mid = (Long) request.getAttribute("merchantId");
        String orderNo = str(body.get("orderNo")).strip();
        if (orderNo.isBlank()) return ApiResponse.fail("订单号不能为空");
        String orderStatus = mapper.lockPickupOrder(mid, orderNo);
        if (orderStatus == null) return ApiResponse.fail("该订单不属于当前店铺");
        if (!"paid".equals(orderStatus)) return ApiResponse.fail("只有已支付且待发货的订单才能通知取货");
        String pickupState = mapper.findPickupState(mid, orderNo);
        if ("mixed".equals(pickupState)) return ApiResponse.fail("历史跨店订单需要协调发货");
        if ("requested".equals(pickupState)) return ApiResponse.fail("该订单已有待处理取货通知");

        Map<String, Object> merchant = merchantInfo(mid);
        String noticeNo = "DN" + nowNum();
        String carrierCode = str(body.get("carrierCode"));
        String carrierName = "";
        if (!carrierCode.isBlank()) {
            try {
                for (CarrierDTO c : serviceClient.carriers()) {
                    if (carrierCode.equals(c.getCode())) { carrierName = str(c.getName()); break; }
                }
            } catch (Exception ignored) { }
        }
        final String cn = carrierName;
        String warehouse = str(body.get("warehouseName"));
        if (warehouse.isBlank()) warehouse = str(merchant.get("warehouse_name"));
        String address = str(body.get("pickupAddress"));
        if (address.isBlank()) address = str(merchant.get("pickup_address"));

        // 通过 Dubbo 调物流服务创建取货通知
        PickupNoticeCreateDTO dto = new PickupNoticeCreateDTO();
        dto.setOrderNo(orderNo);
        dto.setMerchantId(mid);
        dto.setCarrierCode(carrierCode);
        dto.setWarehouseName(warehouse);
        dto.setPickupAddress(address);
        dto.setContactName(str(body.get("contactName")));
        dto.setContactPhone(str(body.get("contactPhone")));
        dto.setExpectPickupAt(str(body.get("expectPickupAt")));
        dto.setRemark(str(body.get("remark")));

        String logisticsNoticeNo = null;
        try {
            PickupNoticeDTO created = serviceClient.createPickupNotice(dto);
            logisticsNoticeNo = created == null ? null : created.getNoticeNo();
        } catch (Exception e) {
            return ApiResponse.fail("通知物流失败：" + e.getMessage());
        }

        mapper.insertDeliveryNotice(noticeNo, mid, orderNo, carrierCode, cn, warehouse, address, str(body.get("contactName")), str(body.get("contactPhone")), parseTime(body.get("expectPickupAt")), str(body.get("remark")), logisticsNoticeNo, request.getAttribute("username"));
        log(request, "notice", "create", noticeNo, "通知物流上门取货，订单 " + orderNo);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("noticeNo", noticeNo);
        data.put("logisticsNoticeNo", logisticsNoticeNo);
        return ApiResponse.ok("已通知物流上门取货", data);
    }

    @GetMapping("/delivery-notices")
    public Map<String, Object> notices(HttpServletRequest request,
                                       @RequestParam(required = false) String status) {
        Long mid = (Long) request.getAttribute("merchantId");
        return ApiResponse.ok(mapper.listNotices(mid, status));
    }

    @GetMapping("/carriers")
    public Map<String, Object> carriers() {
        try {
            return ApiResponse.ok(serviceClient.carriers());
        } catch (Exception e) {
            return ApiResponse.fail("承运商查询失败：" + e.getMessage());
        }
    }

    // ---------- 物流商户侧：运单 / 位置 / ETA / 节点 ----------

    @GetMapping("/logistics/shipments")
    public Map<String, Object> logisticsShipments(@RequestParam(required = false) String status,
                                                   @RequestParam(required = false) String orderNo,
                                                   @RequestParam(required = false) String trackingNo,
                                                   @RequestParam(required = false) String shipmentNo) {
        try {
            return ApiResponse.ok(serviceClient.shipments(status, str(orderNo).strip(),
                    str(trackingNo).strip(), str(shipmentNo).strip()));
        } catch (Exception e) { return ApiResponse.fail("物流服务调用失败：" + e.getMessage()); }
    }

    @GetMapping("/logistics/shipments/{id}")
    public Map<String, Object> logisticsShipment(@PathVariable Long id) {
        try {
            // 保持原契约：{ shipment, tracking }
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("shipment", serviceClient.shipment(id));
            data.put("tracking", serviceClient.tracking(id));
            return ApiResponse.ok(data);
        } catch (Exception e) { return ApiResponse.fail("物流服务调用失败：" + e.getMessage()); }
    }

    @PutMapping("/logistics/shipments/{id}/location")
    public Map<String, Object> updateLocation(HttpServletRequest request, @PathVariable Long id,
                                              @RequestBody Map<String, Object> body) {
        try {
            ShipmentDTO d = serviceClient.updateLocation(id, str(body.get("location")), str(body.get("currentNode")));
            log(request, "logistics", "location", String.valueOf(id), "更新位置：" + body);
            return ApiResponse.ok("位置已更新", d);
        } catch (Exception e) { return ApiResponse.fail("更新失败：" + e.getMessage()); }
    }

    @PutMapping("/logistics/shipments/{id}/eta")
    public Map<String, Object> updateEta(HttpServletRequest request, @PathVariable Long id,
                                         @RequestBody Map<String, Object> body) {
        try {
            ShipmentDTO d = serviceClient.updateEta(id, str(body.get("estimatedDelivery")));
            log(request, "logistics", "eta", String.valueOf(id), "更新预计送达：" + body);
            return ApiResponse.ok("预计送达已更新", d);
        } catch (Exception e) { return ApiResponse.fail("更新失败：" + e.getMessage()); }
    }

    @PostMapping("/logistics/shipments/{id}/advance")
    public Map<String, Object> advance(HttpServletRequest request, @PathVariable Long id) {
        try {
            ShipmentDTO d = serviceClient.advance(id);
            log(request, "logistics", "advance", String.valueOf(id), "推进物流节点");
            return ApiResponse.ok("节点已推进", d);
        } catch (Exception e) { return ApiResponse.fail("推进失败：" + e.getMessage()); }
    }

    @PostMapping("/logistics/shipments/{id}/exception")
    public Map<String, Object> exception(HttpServletRequest request, @PathVariable Long id,
                                         @RequestBody Map<String, Object> body) {
        try {
            ShipmentDTO d = serviceClient.reportException(id, str(body.get("reason")));
            log(request, "logistics", "exception", String.valueOf(id), "异常上报：" + body);
            return ApiResponse.ok("异常已上报", d);
        } catch (Exception e) { return ApiResponse.fail("上报失败：" + e.getMessage()); }
    }

    @GetMapping("/logistics/pickup-notices")
    public Map<String, Object> pickupNotices(@RequestParam(required = false) String status) {
        try {
            return ApiResponse.ok(serviceClient.pickupNotices(status));
        } catch (Exception e) { return ApiResponse.fail("物流服务调用失败：" + e.getMessage()); }
    }

    @PostMapping("/logistics/pickup-notices/{id}/accept")
    public Map<String, Object> acceptNotice(HttpServletRequest request, @PathVariable Long id) {
        try {
            PickupNoticeDTO d = serviceClient.acceptNotice(id);
            log(request, "logistics", "accept", String.valueOf(id), "受理取货通知");
            return ApiResponse.ok("已受理", d);
        } catch (Exception e) { return ApiResponse.fail("受理失败：" + e.getMessage()); }
    }

    @PostMapping("/logistics/pickup-notices/{id}/pickup")
    public Map<String, Object> pickup(HttpServletRequest request, @PathVariable Long id) {
        try {
            ShipmentDTO d = serviceClient.pickupByNotice(id);
            log(request, "logistics", "pickup", String.valueOf(id), "上门取货并生成运单");
            return ApiResponse.ok("取货完成", d);
        } catch (Exception e) { return ApiResponse.fail("取货失败：" + e.getMessage()); }
    }

    @GetMapping("/logs")
    public Map<String, Object> logs(HttpServletRequest request) {
        Long mid = (Long) request.getAttribute("merchantId");
        return ApiResponse.ok(mapper.selectOperationLogLogs(mid));
    }

    // ---------- 内部方法 ----------

    private Map<String, Object> merchantInfo(Long mid) {
        List<Map<String, Object>> rows = mapper.selectMerchantInfo(mid);
        return rows.isEmpty() ? Map.of() : rows.get(0);
    }

    private void log(HttpServletRequest request, String module, String action, String targetNo, String detail) {
        mapper.insertOperationLog(request.getAttribute("merchantId"), request.getAttribute("username"), module, action, targetNo, detail);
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

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }
}
