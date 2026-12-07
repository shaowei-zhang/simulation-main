package com.example.simulation.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ComponentKindAliasesTest {

    /**
     * component_catalog.kind 存的是工程通用长名，后端负责把短 ID / 历史 ID
     * 解析成长名后再查库，因此解析方向是「短名 -> 长名」。
     */
    @Test
    void resolvesShortAndHistoricalIdsToCanonicalCatalogIds() {
        assertEquals("three-phase-voltage-regulator", ComponentKindAliases.resolve("tpv"));
        assertEquals("neutral-grounding-simulator", ComponentKindAliases.resolve("ngs"));
        assertEquals("busbar-switchgear", ComponentKindAliases.resolve("ms"));
        assertEquals("micro-gas-turbine", ComponentKindAliases.resolve("mgtu"));
        assertEquals("gas-turbine", ComponentKindAliases.resolve("gt"));
        assertEquals("gas-turbine", ComponentKindAliases.resolve("mgt"));
        assertEquals("image-template", ComponentKindAliases.resolve("img"));
    }

    /** 长名本身就是库里的规范值，解析后保持不变。 */
    @Test
    void keepsCanonicalIdsUnchanged() {
        assertEquals("three-phase-voltage-regulator",
                ComponentKindAliases.resolve("three-phase-voltage-regulator"));
        assertEquals("motor-simulator", ComponentKindAliases.resolve("motor-simulator"));
        assertEquals("breaker", ComponentKindAliases.resolve("breaker"));
    }

    /** 未登记的 ID 原样返回，空串同样返回空串。 */
    @Test
    void keepsUnknownAndBlankIdsUnchanged() {
        assertEquals("custom-device", ComponentKindAliases.resolve("custom-device"));
        assertEquals("", ComponentKindAliases.resolve(null));
        assertEquals("", ComponentKindAliases.resolve("  "));
    }
}
