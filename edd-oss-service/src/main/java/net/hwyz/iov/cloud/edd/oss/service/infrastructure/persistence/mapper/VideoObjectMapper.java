package net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.po.VideoObjectPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 视频对象表 Mapper（EDD-OSS-DSN-CR-004 §5）。
 * <p>
 * 直接继承 MyBatis-Plus {@link BaseMapper}。
 *
 * @author hwyz_leo
 */
@Mapper
public interface VideoObjectMapper extends BaseMapper<VideoObjectPo> {

}
