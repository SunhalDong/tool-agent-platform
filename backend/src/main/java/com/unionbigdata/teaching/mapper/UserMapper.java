package com.unionbigdata.teaching.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.unionbigdata.teaching.entity.UserEntity;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 继承 BaseMapper 即拥有单表 CRUD：insert / deleteById / updateById / selectById / selectList / selectPage ...
 * 需要手写 SQL 时，在 UserMapper.xml 中按方法名实现。
 */
public interface UserMapper extends BaseMapper<UserEntity> {

    /**
     * 示例：XML 手写 SQL，见同目录 xml/UserMapper.xml。
     * 多个参数必须加 @Param，XML 中用 #{名称} 取值。
     *
     * @param keyword 姓名关键字，可为空（为空时查全部）
     */
    List<UserEntity> findUserList(@Param("keyword") String keyword);

}
