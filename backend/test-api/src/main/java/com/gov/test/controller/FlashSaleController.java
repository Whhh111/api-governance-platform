package com.gov.test.controller;

import com.gov.test.common.ApiResponse;
import com.gov.test.order.PendingOrders;
import com.gov.test.service.FlashSaleService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/ec/flash-sale")
class FlashSaleController {
    private static final Set<String> PAY_METHODS = Set.of("alipay", "wechat", "card");
    private final FlashSaleService flash;

    FlashSaleController(FlashSaleService flash) {
        this.flash = flash;
    }

    @GetMapping
    Map<String, Object> activity() {
        return ApiResponse.ok(flash.activity());
    }

    @PostMapping("/orders")
    Map<String, Object> buy(@RequestAttribute("currentUserId") long userId, @RequestBody Request body) {
        String receiver = text(body.receiver());
        String phone = text(body.receiverPhone());
        String address = text(body.address());
        String method = text(body.payMethod());
        if (body.offerId() == null || body.offerId() <= 0 || receiver.isBlank() || receiver.length() > 64
                || address.isBlank() || address.length() > 255 || phone.length() > 20) {
            return ApiResponse.fail("请填写商品及有效的收货信息");
        }
        if (method.isEmpty()) method = "alipay";
        if (!PAY_METHODS.contains(method)) return ApiResponse.fail("请选择有效的支付方式");
        return ApiResponse.ok(flash.buy(userId, body.offerId(), new PendingOrders.Delivery(receiver, phone, address, method)));
    }

    @ExceptionHandler(FlashSaleService.RateLimited.class)
    @ResponseStatus(HttpStatus.TOO_MANY_REQUESTS)
    Map<String, Object> busy() {
        return ApiResponse.fail("抢购请求过于频繁，请稍后重试");
    }

    @ExceptionHandler(IllegalStateException.class)
    Map<String, Object> unavailable(IllegalStateException failure) {
        return ApiResponse.fail(failure.getMessage());
    }

    private static String text(String value) {
        return value == null ? "" : value.strip();
    }

    record Request(Long offerId, String receiver, String receiverPhone, String address, String payMethod) {}
}
