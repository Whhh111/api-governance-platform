package com.gov.logistics.adapter;

import org.springframework.stereotype.Component;

/**
 * 内置承运商适配器：编码与 lg_carrier.code 一一对应。
 * 每家只有差异化参数（面单前缀、基础运费、时效），逻辑统一走基类。
 */
class BuiltinAdapters {

    private BuiltinAdapters() { }

    @Component
    static class Sf extends AbstractMockCarrierAdapter {
        Sf() { super("SF", "顺丰速运", "SF", "18.00", "2.00", 48); }
    }

    @Component
    static class Jd extends AbstractMockCarrierAdapter {
        Jd() { super("JD", "京东物流", "JD", "15.00", "1.50", 48); }
    }

    @Component
    static class Yto extends AbstractMockCarrierAdapter {
        Yto() { super("YTO", "圆通速递", "YTO", "8.00", "1.00", 72); }
    }

    @Component
    static class Zto extends AbstractMockCarrierAdapter {
        Zto() { super("ZTO", "中通快递", "ZTO", "8.00", "1.00", 72); }
    }

    @Component
    static class Yt extends AbstractMockCarrierAdapter {
        Yt() { super("YT", "韵达速递", "YT", "7.00", "1.00", 72); }
    }

    @Component
    static class Sto extends AbstractMockCarrierAdapter {
        Sto() { super("STO", "申通快递", "STO", "7.00", "1.00", 72); }
    }

    @Component
    static class Ems extends AbstractMockCarrierAdapter {
        Ems() { super("EMS", "中国邮政EMS", "EMS", "12.00", "1.20", 96); }
    }
}
