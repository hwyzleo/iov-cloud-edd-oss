package net.hwyz.iov.cloud.edd.oss.service.adapter.web.vo.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 视频播放预览响应（EDD-OSS-DSN-CR-004 §8.2）。
 * <p>
 * 仅 UPLOADED 返回 {@code playUrl}/{@code coverUrl}；PENDING/DELETED 返回
 * {@code playable=false} 且地址为空。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VideoPreviewResponse {

    private String objectId;
    private String status;
    private boolean playable;
    private String playUrl;
    private String coverUrl;

}
