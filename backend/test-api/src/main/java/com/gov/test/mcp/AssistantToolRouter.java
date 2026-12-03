package com.gov.test.mcp;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static com.gov.test.mcp.AssistantTool.*;

final class AssistantToolRouter {
    private static final Pattern ORDER_NUMBER = Pattern.compile("(?i)(?<![a-z0-9])ECF?(?:[0-9]{14}[0-9a-f]{32}|[0-9]{6,19})(?![a-z0-9])");
    private static final Pattern FOLLOW_UP = Pattern.compile("^(那|再|还|上次|刚才|上面|有货|多少钱)|这款|那款|这单|那单|这件|那个|这个|它|同一个");
    private static final Pattern RULES = Pattern.compile("规则|政策|时限|流程|教程|客服(?!电话|热线)|有效期|多久.*(?:关单|取消)|(?:怎么|如何|怎样|能否|可以).{0,6}(?:下单|支付|付款|结算|退款|退货|取消|签收|确认收货)|(?:退款|退货).{0,3}(?:条件|多久到账)|(?:多久|多长时间).{0,4}(?:要|内)?(?:支付|付款)|(?:通常|一般).{0,5}(?:多久|几天).{0,4}(?:发货|送达|送到)");
    private static final Pattern LOGISTICS = Pattern.compile("物流|快递|运单|包裹|运输|配送|送达|送到|送货|到货|签收|收货|发货|承运");
    private static final Pattern ORDERS_PATTERN = Pattern.compile("订单|付款记录|支付记录|实付|交易记录|待付款|待支付|已付款|已支付|已取消|退款中|退款.{0,2}(?:进度|状态|到哪)");
    private static final Pattern PURCHASE_PROGRESS = Pattern.compile("(?:我(?:刚|之前)?买(?:了|的|过)|已买|已购|购买的|下单的|买的东西|买的商品).{0,16}(?:进度|状态|到哪|到了吗|发了没)");
    private static final Pattern PRODUCTS_PATTERN = Pattern.compile("商品|产品|价格|库存|现货|有货|在售|多少钱|便宜|贵|推荐|预算|搜|找|买|想看|手机|电脑|衣服|鞋|家电|耳机|电视|空调|iphone|ipad|macbook|sku|[a-z]{2,}\\s*[0-9]+");
    private static final Pattern PRODUCT_DETAIL_PATTERN = Pattern.compile("商品\\s*(?:id|编号)\\s*[:：#]?\\s*[0-9]|详情|规格|参数");
    private static final Pattern CLAUSES = Pattern.compile("[，,。！？；;\\n]|以及|另外|同时|顺便|并且"
            + "|和(?=(?:我的)?(?:订单|物流|购物车|商城规则|商品销量榜|店铺|个人信息))");
    private static final Pattern TRACKING_NUMBER = Pattern.compile("(?i)(?<![a-z0-9])(?:(?:sf|jd|yto|zto|yt|sto|ems)[0-9]{6,}|[0-9]{10,})(?![a-z0-9])");
    private static final List<Rule> SPECIAL_QUERIES = List.of(
            new Rule("物流统计|运单统计|签收率|配送统计", LOGISTICS_STATS),
            new Rule("分类销量|分类销售", CATEGORY_SALES),
            new Rule("订单趋势|每日订单|每日销售|销量趋势", DAILY_TREND),
            new Rule("经营总览|经营概况|商城统计|全站统计", CATALOG_STATS),
            new Rule("销量榜|排行榜|畅销", SALES_RANKING),
            new Rule("热销|爆款", TOP_PRODUCTS)
    );

    record Selection(Set<AssistantTool> tools, Set<String> orderNumbers) {}

    private record Rule(Pattern pattern, AssistantTool tool) {
        Rule(String pattern, AssistantTool tool) {
            this(Pattern.compile(pattern), tool);
        }
    }

    static Selection select(String question, JsonNode history) {
        String current = question.toLowerCase(Locale.ROOT);
        String previous = "";
        if (matches(FOLLOW_UP, current) && history.size() >= 2) {
            previous = history.path(history.size() - 2).path("content").asText().toLowerCase(Locale.ROOT);
        }
        Set<String> orderNumbers = findOrderNumbers(current);
        if (orderNumbers.isEmpty()) orderNumbers = findOrderNumbers(previous);
        EnumSet<AssistantTool> selected = EnumSet.noneOf(AssistantTool.class);
        for (String clause : CLAUSES.split(current)) {
            route(clause.strip(), !orderNumbers.isEmpty(), selected);
        }
        if (selected.isEmpty() && !previous.isEmpty()) route(previous, !orderNumbers.isEmpty(), selected);
        if (!previous.isEmpty() && selected.contains(PRODUCTS) && matches(PRODUCT_DETAIL_PATTERN, previous)) {
            selected.add(PRODUCT_DETAIL);
        }
        return new Selection(selected, orderNumbers);
    }

    private static void route(String clause, boolean hasOrderNumber, EnumSet<AssistantTool> tools) {
        if (matches(RULES, clause)) {
            tools.add(KNOWLEDGE);
            return;
        }
        for (Rule rule : SPECIAL_QUERIES) {
            if (matches(rule.pattern(), clause)) {
                tools.add(rule.tool());
                return;
            }
        }
        routeBusinessQuery(clause, hasOrderNumber, tools);
    }

    private static void routeBusinessQuery(String clause, boolean hasOrderNumber, EnumSet<AssistantTool> tools) {
        boolean purchaseProgress = matches(PURCHASE_PROGRESS, clause);
        boolean orders = purchaseProgress || matches(ORDERS_PATTERN, clause) || matches(ORDER_NUMBER, clause);
        boolean logistics = purchaseProgress || matches(LOGISTICS, clause);
        boolean hasTrackingNumber = matches(TRACKING_NUMBER, clause);
        logistics = logistics || (hasTrackingNumber && !orders && (clause.contains("单号") || TRACKING_NUMBER.matcher(clause).matches()));
        boolean cart = clause.contains("购物车");
        if (logistics) {
            if (clause.matches(".*(?:哪些快递|承运商列表|查询承运商|有哪些承运商|快递公司列表|客服热线|客服电话).*")
                    && !hasOrderNumber && !hasTrackingNumber) {
                tools.add(CARRIERS);
            } else if (clause.matches(".*运单\\s*id.*")) {
                tools.add(SHIPMENT_DETAIL);
            } else if (hasTrackingNumber) {
                tools.add(TRACKING);
            } else if (hasOrderNumber) {
                tools.add(SHIPMENT_BY_ORDER);
            } else {
                tools.add(TRACKING);
                tools.add(SHIPMENTS);
            }
        }
        if (orders && (purchaseProgress || !logistics || clause.matches(".*(?:实付|金额|付款|订单详情|订单状态|订单和物流|物流和订单).*"))) {
            tools.add(ORDERS);
            if (clause.matches(".*(?:详情|付款|支付|订单\\s*id|订单明细).*")) tools.add(ORDER_DETAIL);
        }
        if (cart) tools.add(CART);
        if (clause.matches(".*(?:我的资料|个人资料|个人信息|会员|昵称|账号信息|我的账号).*")) tools.add(PROFILE);
        if (clause.matches(".*(?:分类|品类).*")) tools.add(CATEGORIES);
        if (clause.matches(".*(?:店铺|店家|商家).*")) {
            tools.add(SHOPS);
            if (clause.matches(".*(?:店铺\\s*id|店铺详情|店铺介绍).*")) tools.add(SHOP_DETAIL);
        }
        if ((!cart && !orders && !logistics && matches(PRODUCTS_PATTERN, clause))
                || clause.matches(".*(?:商品库存|商品价格|商品详情|推荐商品).*")) {
            tools.add(PRODUCTS);
            if (matches(PRODUCT_DETAIL_PATTERN, clause)) tools.add(PRODUCT_DETAIL);
        }
    }

    private static boolean matches(Pattern pattern, String text) {
        return pattern.matcher(text).find();
    }

    private static Set<String> findOrderNumbers(String text) {
        return ORDER_NUMBER.matcher(text).results().map(match -> match.group().toUpperCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }
}
