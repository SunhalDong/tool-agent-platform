package com.unionbigdata.teaching.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.unionbigdata.teaching.common.BusinessException;
import com.unionbigdata.teaching.entity.UserEntity;
import com.unionbigdata.teaching.mapper.UserMapper;
import com.unionbigdata.teaching.service.IUserService;
import com.unionbigdata.teaching.vo.UserVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 用户 service 实现。
 * <p>
 * 分层职责：controller 接收请求 -> service 处理业务规则 -> mapper 访问数据库。
 * VO 与 Entity 的互转也放在 service：对外只用 VO，不把数据库实体直接暴露给前端。
 */
@Service
public class UserServiceImpl implements IUserService {

    private final UserMapper userMapper;

    public UserServiceImpl(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public UserVO findById(Long id) {
        return toVO(requireExist(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveUser(UserVO userVO) {
        UserEntity entity = new UserEntity();
        entity.setName(userVO.getName());
        entity.setAge(userVO.getAge());
        entity.setGender(userVO.getGender());
        userMapper.insert(entity);
        // 插入后 MyBatis-Plus 会把数据库生成的主键回填到 entity.id
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateUser(Long id, UserVO userVO) {
        requireExist(id);
        UserEntity entity = new UserEntity();
        entity.setId(id);
        entity.setName(userVO.getName());
        entity.setAge(userVO.getAge());
        entity.setGender(userVO.getGender());
        // 注意：updateById 默认跳过 null 字段（局部更新）。需要把字段清空时，用 LambdaUpdateWrapper 的 set 显式置空。
        userMapper.updateById(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteUser(Long id) {
        // 返回受影响行数，大于 0 表示确实删掉了记录
        return userMapper.deleteById(id) > 0;
    }

    @Override
    public List<UserVO> findUserList(String keyword) {
        // 方式一：XML 手写 SQL（适合联表、复杂条件），见 mapper/xml/UserMapper.xml
        return userMapper.findUserList(keyword).stream().map(this::toVO).toList();
    }

    @Override
    public IPage<UserVO> pageUser(long page, long size, String keyword) {
        // 方式二：条件构造器（适合单表动态条件，不用写 XML）
        // like 的第一个参数是 boolean，为 true 时该条件才生效
        LambdaQueryWrapper<UserEntity> wrapper = new LambdaQueryWrapper<UserEntity>()
                .like(keyword != null && !keyword.isBlank(), UserEntity::getName, keyword)
                .orderByAsc(UserEntity::getId);
        Page<UserEntity> result = userMapper.selectPage(new Page<>(page, size), wrapper);
        // convert 只替换 records 里的元素类型，分页信息（total、current、size）原样保留
        return result.convert(this::toVO);
    }

    /** 按ID查实体，不存在则抛业务异常 */
    private UserEntity requireExist(Long id) {
        UserEntity entity = userMapper.selectById(id);
        if (entity == null) {
            // 业务规则不满足时抛业务异常，GlobalExceptionHandler 会转成 {"code":"500","msg":"..."}
            throw new BusinessException("用户不存在，id=" + id);
        }
        return entity;
    }

    /** Entity -> VO */
    private UserVO toVO(UserEntity entity) {
        UserVO vo = new UserVO();
        vo.setId(entity.getId());
        vo.setName(entity.getName());
        vo.setAge(entity.getAge());
        vo.setGender(entity.getGender());
        return vo;
    }

}
