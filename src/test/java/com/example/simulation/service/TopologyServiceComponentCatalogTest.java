package com.example.simulation.service;

import com.example.simulation.entity.ComponentCatalog;
import com.example.simulation.repository.ComponentCatalogRepository;
import com.example.simulation.repository.ComponentImageRepository;
import com.example.simulation.repository.PackagedTopologyRepository;
import com.example.simulation.repository.TopologyDocumentHisRepository;
import com.example.simulation.repository.TopologyDocumentRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TopologyServiceComponentCatalogTest {

    /** 显示名称允许重复：保存时按 kind + 版本直接覆盖，不再返回名称冲突。 */
    @Test
    void savesEvenWhenDisplayNameAlreadyUsedByAnotherKind() {
        ComponentCatalogRepository catalogRepository = mock(ComponentCatalogRepository.class);
        when(catalogRepository.findByKindAndVersion("boiler-copy", "版本1"))
                .thenReturn(Optional.empty());

        TopologyService service = new TopologyService(
                mock(TopologyDocumentRepository.class),
                mock(TopologyDocumentHisRepository.class),
                catalogRepository,
                mock(ComponentImageRepository.class),
                mock(PackagedTopologyRepository.class));

        Map<String, Object> result = service.saveComponentCatalog("boiler-copy", Map.of(
                "name", "锅炉",
                "category", "thermal-equipment",
                "catalogJson", Map.of("name", "锅炉")));

        assertEquals("ok", result.get("status"));
        ArgumentCaptor<ComponentCatalog> captor = ArgumentCaptor.forClass(ComponentCatalog.class);
        verify(catalogRepository).insert(captor.capture());
        assertEquals("锅炉", captor.getValue().getName());
        assertEquals("boiler-copy", captor.getValue().getKind());
        // catalogJson 与行级列必须同时写入，否则前端读 catalog.name 会拿到旧值
        assertEquals(true, captor.getValue().getCatalogJson().contains("\"name\":\"锅炉\""));
    }
}
