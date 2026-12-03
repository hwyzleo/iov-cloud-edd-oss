package net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import net.hwyz.iov.cloud.edd.oss.service.infrastructure.persistence.po.PrivatePackagePo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 私有资源包表 Mapper（EDD-OSS-DSN-CR-005 §5）。
 *
 * @author hwyz_leo
 */
@Mapper
public interface PrivatePackageMapper extends BaseMapper<PrivatePackagePo> {

}
