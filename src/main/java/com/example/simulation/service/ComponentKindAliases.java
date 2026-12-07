package com.example.simulation.service;

import java.util.Locale;
import java.util.Map;

/**
 * 把历史版本的拼音缩写 / 易混淆 ID 解析为 component_catalog 里标准化后的工程通用名。
 * 例：tls / msd -> traction-load-simulator，rlb -> resistive-load-bank。
 * 新 ID 已是通用名时原样返回，因此迁移后的图纸与旧客户端都能命中同一条记录。
 */
final class ComponentKindAliases {

    private static final Map<String, String> ALIASES = Map.ofEntries(
            // 开关 / 触点
            Map.entry("nc", "normally-closed-contact"),
            Map.entry("break-contact", "normally-closed-contact"),
            Map.entry("no", "normally-open-contact"),
            Map.entry("make-contact", "normally-open-contact"),
            // 电机
            Map.entry("im", "induction-motor"),
            Map.entry("async-motor", "induction-motor"),
            Map.entry("sm", "synchronous-motor"),
            Map.entry("sync-motor", "synchronous-motor"),
            // 变流 / 模拟负载
            Map.entry("bc", "bidirectional-converter"),
            Map.entry("converter-bidir", "bidirectional-converter"),
            Map.entry("rlb", "resistive-load-bank"),
            Map.entry("ac-resistive-simulated-load", "resistive-load-bank"),
            Map.entry("rilb", "resistive-inductive-load-bank"),
            Map.entry("ac-rl-simulated-load", "resistive-inductive-load-bank"),
            Map.entry("als", "ac-load-simulator"),
            Map.entry("ac-simulated-load", "ac-load-simulator"),
            Map.entry("dls", "dc-load-simulator"),
            Map.entry("dc-simulated-load", "dc-load-simulator"),
            Map.entry("tls", "traction-load-simulator"),
            Map.entry("msd", "traction-load-simulator"),
            // 直流 / 储能
            Map.entry("dcb", "dc-combiner-box"),
            Map.entry("dc-combiner", "dc-combiner-box"),
            Map.entry("efd", "energy-feedback-device"),
            Map.entry("esdc", "energy-storage-dc-dc-converter"),
            Map.entry("es-dcdc", "energy-storage-dc-dc-converter"),
            Map.entry("lfp", "lfp-battery"),
            // 故障 / 线路 / 母线
            Map.entry("ds", "defect-simulator"),
            Map.entry("dsd", "defect-simulator"),
            Map.entry("fc", "fault-cabinet"),
            Map.entry("fcc", "fault-cabinet"),
            Map.entry("fid", "flexible-interconnection-device"),
            Map.entry("ls", "line-simulator"),
            Map.entry("lls", "line-simulator"),
            Map.entry("ms", "busbar-switchgear"),
            // 接地 / 发电 / 端子
            Map.entry("ngs", "neutral-grounding-simulator"),
            Map.entry("sgsd", "synchronous-generator-simulator"),
            Map.entry("att", "automation-test-terminal"),
            Map.entry("terminal", "automation-test-terminal"),
            Map.entry("tpv", "three-phase-voltage-regulator"),
            // 光伏 / 柱上设备
            Map.entry("pvd", "pv-dc-dc-converter"),
            Map.entry("pv-dcdc", "pv-dc-dc-converter"),
            Map.entry("pvi", "pv-inverter"),
            Map.entry("pvinv", "pv-inverter"),
            Map.entry("pmcb", "pole-mounted-circuit-breaker"),
            Map.entry("fcps", "pole-mounted-circuit-breaker"),
            // 暖通 / 热力
            Map.entry("achp", "air-cooled-heat-pump"),
            Map.entry("bdv", "bidirectional-valve"),
            Map.entry("pmu", "pressure-maintenance-unit"),
            Map.entry("cpmu", "pressure-maintenance-unit"),
            Map.entry("cv", "check-valve"),
            Map.entry("cwst", "chilled-water-storage-tank"),
            Map.entry("hwst", "hot-water-storage-tank"),
            Map.entry("mgtu", "micro-gas-turbine"),
            Map.entry("electrical-component", "micro-gas-turbine"),
            Map.entry("fcu", "fan-coil-unit"),
            Map.entry("fghx", "flue-gas-heat-exchanger"),
            Map.entry("heat-exchanger", "flue-gas-heat-exchanger"),
            Map.entry("ngsrc", "natural-gas-source"),
            Map.entry("hpc", "natural-gas-source"),
            Map.entry("hwlbc", "hot-water-lithium-bromide-chiller"),
            Map.entry("libr", "hot-water-lithium-bromide-chiller"),
            Map.entry("gt", "gas-turbine"),
            Map.entry("mgt", "gas-turbine"),
            Map.entry("phe", "plate-heat-exchanger"),
            // 变压器 / 图片
            Map.entry("t2w", "two-winding-transformer"),
            Map.entry("transformer-2w", "two-winding-transformer"),
            Map.entry("t3w", "three-winding-transformer"),
            Map.entry("transformer-3w", "three-winding-transformer"),
            Map.entry("img", "image-template"),
            Map.entry("element-image-template", "image-template")
    );

    private ComponentKindAliases() {
    }

    static String resolve(String kind) {
        String raw = kind == null ? "" : kind.trim();
        if (raw.isEmpty()) {
            return "";
        }
        return ALIASES.getOrDefault(raw.toLowerCase(Locale.ROOT), raw);
    }
}
