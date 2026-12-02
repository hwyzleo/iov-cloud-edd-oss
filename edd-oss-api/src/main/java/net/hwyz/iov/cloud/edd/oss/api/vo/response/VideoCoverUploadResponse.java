package net.hwyz.iov.cloud.edd.oss.api.vo.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 视频封面上传参数（EDD-OSS-DSN-CR-004 §8.1.1）。
 * <p>
 * 预签名地址不落库、不写日志；不返回任何长期凭证。
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VideoCoverUploadResponse {

    /**
     * 服务端生成的封面对象键
     */
    private String objectKey;
    /**
     * 封面预签名 PUT 地址
     */
    private String uploadUrl;

}
