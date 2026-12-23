package com.unionbigdata.teaching.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.unionbigdata.teaching.vo.UserVO;

import java.util.List;

/**
 * 用户 service 接口。controller 只依赖接口，具体实现在 service/impl 下。
 */
public interface IUserService {

    /**
     * 根据ID查询用户
     *
     * @param id 用户ID
     * @return 用户信息
     * @throws com.unionbigdata.teaching.common.BusinessException 用户不存在时抛出
     */
    UserVO findById(Long id);

    /**
     * 新增用户
     *
     * @param userVO 用户信息
     * @return 新增记录的ID
     */
    Long saveUser(UserVO userVO);

    /**
     * 根据ID更新用户
     *
     * @param id      用户ID
     * @param userVO  用户信息
     */
    void updateUser(Long id, UserVO userVO);

    /**
     * 根据ID删除用户
     *
     * @param id 用户ID
     * @return 是否真的删除了记录
     */
    boolean deleteUser(Long id);

    /**
     * 查询用户列表
     *
     * @param keyword 姓名关键字，可为空（为空时查全部）
     * @return 用户列表
     */
    List<UserVO> findUserList(String keyword);

    /**
     * 分页查询用户
     *
     * @param page    页码，从 1 开始
     * @param size    每页条数
     * @param keyword 姓名关键字，可为空
     * @return 分页结果：records（当前页数据）、total（总条数）、current（页码）、size（每页条数）
     */
    IPage<UserVO> pageUser(long page, long size, String keyword);

}
