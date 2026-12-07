package com.example.simulation.controller;

import com.example.simulation.common.ApiResponse;
import com.example.simulation.entity.TopologyElementIcon;
import com.example.simulation.repository.TopologyElementIconRepository;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 图纸图元自定义图标接口。
 *
 * <p>电能 / 热能图纸在编辑模式下，属性面板可为单个图元上传图片；图片以
 * base64 data URL 存进 topology_element_icon 表，按「图纸 + 图元实例」唯一。
 * 覆盖按单个设备生效，同类型其他图元与其他图纸均不受影响。</p>
 */
@CrossOrigin
@RestController
@RequestMapping("/api/topology-element-icon")
@RequiredArgsConstructor
public class TopologyElementIconController {

    /** 单张图片上限：data URL 字符数约 4M，压缩后的图标远小于该值。 */
    private static final int MAX_IMAGE_LENGTH = 4_000_000;
    private static final int MAX_Id_LENGTH = 128;
    private static final int MAX_KIND_LENGTH = 100;

    private final TopologyElementIconRepository repository;

    /** 某张图纸下所有自定义图标（elementId → 图片）。 */
    @GetMapping
    public ApiResponse<List<TopologyElementIcon>> list(@RequestParam Long topologyId) {
        if (topologyId == null || topologyId <= 0) {
            return ApiResponse.error(400, "topologyId 不能为空");
        }
        return ApiResponse.success(repository.findByTopologyId(topologyId));
    }

    /** 上传 / 覆盖某个图元在该图纸中的图标。 */
    @PostMapping
    public ApiResponse<TopologyElementIcon> save(@RequestBody SaveRequest request) {
        if (request == null || request.getTopologyId() == null || request.getTopologyId() <= 0) {
            return ApiResponse.error(400, "topologyId 不能为空");
        }
        String elementId = request.getElementId() == null ? null : request.getElementId().trim();
        if (!StringUtils.hasText(elementId)) {
            return ApiResponse.error(400, "elementId 不能为空");
        }
        if (elementId.length() > MAX_Id_LENGTH) {
            return ApiResponse.error(400, "elementId 长度不能超过 " + MAX_Id_LENGTH);
        }
        String kind = request.getElementKind() == null ? null : request.getElementKind().trim();
        if (kind != null && kind.length() > MAX_KIND_LENGTH) {
            return ApiResponse.error(400, "elementKind 长度不能超过 " + MAX_KIND_LENGTH);
        }
        String image = request.getImageBase64();
        if (!StringUtils.hasText(image)) {
            return ApiResponse.error(400, "imageBase64 不能为空");
        }
        if (!image.startsWith("data:image/")) {
            return ApiResponse.error(400, "图片必须是 data URL（data:image/...;base64,...）");
        }
        if (image.length() > MAX_IMAGE_LENGTH) {
            return ApiResponse.error(400, "图片过大，请压缩后再上传");
        }

        TopologyElementIcon record = repository
                .findByTopologyIdAndElementId(request.getTopologyId(), elementId)
                .orElseGet(TopologyElementIcon::new);
        record.setTopologyId(request.getTopologyId());
        record.setElementId(elementId);
        record.setElementKind(StringUtils.hasText(kind) ? kind : null);
        record.setImageBase64(image);
        record.setImageWidth(request.getImageWidth());
        record.setImageHeight(request.getImageHeight());
        record.setUpdatedAt(LocalDateTime.now());

        if (record.getId() == null) {
            repository.insert(record);
        } else {
            repository.updateById(record);
        }
        return ApiResponse.success("图标保存成功", record);
    }

    /** 清除某个图元在该图纸中的自定义图标，恢复基础库图标。 */
    @DeleteMapping
    public ApiResponse<?> delete(@RequestParam Long topologyId, @RequestParam String elementId) {
        if (topologyId == null || topologyId <= 0) {
            return ApiResponse.error(400, "topologyId 不能为空");
        }
        if (!StringUtils.hasText(elementId)) {
            return ApiResponse.error(400, "elementId 不能为空");
        }
        repository.deleteByTopologyIdAndElementId(topologyId, elementId.trim());
        return ApiResponse.success(null);
    }

    @Data
    public static class SaveRequest {
        private Long topologyId;
        private String elementId;
        private String elementKind;
        private String imageBase64;
        private Integer imageWidth;
        private Integer imageHeight;
    }
}
