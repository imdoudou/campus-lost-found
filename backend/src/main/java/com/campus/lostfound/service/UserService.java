package com.campus.lostfound.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.lostfound.auth.JwtUtils;
import com.campus.lostfound.common.BusinessException;
import com.campus.lostfound.common.Constants;
import com.campus.lostfound.common.PageResult;
import com.campus.lostfound.dto.*;
import com.campus.lostfound.entity.SysUser;
import com.campus.lostfound.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 用户管理模块：注册、登录、个人资料维护与后台用户管理
 */
@Service
@RequiredArgsConstructor
public class UserService {

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;

    /** 注册：检查用户名重复并校验两次密码一致 */
    @Transactional(rollbackFor = Exception.class)
    public void register(RegisterDTO dto) {
        if (!dto.getPassword().equals(dto.getConfirmPassword())) {
            throw new BusinessException("两次输入的密码不一致");
        }
        long exists = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, dto.getUsername()));
        if (exists > 0) {
            throw new BusinessException("用户名已存在，请更换后重试");
        }
        SysUser user = new SysUser();
        user.setUsername(dto.getUsername().trim());
        // 密码使用 BCrypt 哈希存储，不保存明文
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setRealName(dto.getRealName().trim());
        user.setPhone(blankToNull(dto.getPhone()));
        user.setEmail(blankToNull(dto.getEmail()));
        user.setRole(Constants.ROLE_USER);
        user.setStatus(1);
        userMapper.insert(user);
    }

    /** 登录：校验账号状态与密码哈希 */
    public LoginVO login(LoginDTO dto) {
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, dto.getUsername().trim()));
        if (user == null || !passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            // 统一提示，避免暴露用户名是否存在
            throw new BusinessException("用户名或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() == 0) {
            throw new BusinessException("账号已被禁用，请联系管理员");
        }
        String token = jwtUtils.generate(user.getId(), user.getUsername(), user.getRole());
        return new LoginVO(token, jwtUtils.getExpire(), user);
    }

    public SysUser getById(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw BusinessException.notFound("用户不存在");
        }
        return user;
    }

    /** 维护个人资料（不允许自行修改角色与账号状态） */
    @Transactional(rollbackFor = Exception.class)
    public SysUser updateProfile(Long userId, UserUpdateDTO dto) {
        SysUser user = getById(userId);
        user.setRealName(dto.getRealName().trim());
        user.setPhone(blankToNull(dto.getPhone()));
        user.setEmail(blankToNull(dto.getEmail()));
        userMapper.updateById(user);
        return user;
    }

    /** 修改密码：必须校验原密码 */
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(Long userId, ChangePasswordDTO dto) {
        if (!dto.getNewPassword().equals(dto.getConfirmPassword())) {
            throw new BusinessException("两次输入的新密码不一致");
        }
        SysUser user = getById(userId);
        if (!passwordEncoder.matches(dto.getOldPassword(), user.getPassword())) {
            throw new BusinessException("原密码不正确");
        }
        if (passwordEncoder.matches(dto.getNewPassword(), user.getPassword())) {
            throw new BusinessException("新密码不能与原密码相同");
        }
        SysUser update = new SysUser();
        update.setId(userId);
        update.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        userMapper.updateById(update);
    }

    /** 后台：分页查询用户 */
    public PageResult<SysUser> page(int page, int size, String keyword, String role, Integer status) {
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>()
                .eq(role != null && !role.isBlank(), SysUser::getRole, role)
                .eq(status != null, SysUser::getStatus, status)
                .and(keyword != null && !keyword.isBlank(), w -> w
                        .like(SysUser::getUsername, keyword).or()
                        .like(SysUser::getRealName, keyword).or()
                        .like(SysUser::getPhone, keyword))
                .orderByDesc(SysUser::getCreateTime);
        return PageResult.of(userMapper.selectPage(new Page<>(page, size), wrapper));
    }

    /** 后台：启用或禁用账号 */
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long userId, Integer status, Long operatorId) {
        SysUser user = getById(userId);
        if (user.getId().equals(operatorId)) {
            throw new BusinessException("不能修改自己的账号状态");
        }
        if (Constants.ROLE_ADMIN.equals(user.getRole()) && status == 0) {
            throw new BusinessException("不能禁用管理员账号");
        }
        SysUser update = new SysUser();
        update.setId(userId);
        update.setStatus(status);
        userMapper.updateById(update);
    }

    /** 后台：重置密码为默认密码 123456 */
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(Long userId) {
        getById(userId);
        SysUser update = new SysUser();
        update.setId(userId);
        update.setPassword(passwordEncoder.encode("123456"));
        userMapper.updateById(update);
    }

    /** 后台：修改用户角色 */
    @Transactional(rollbackFor = Exception.class)
    public void updateRole(Long userId, String role, Long operatorId) {
        if (!List.of(Constants.ROLE_USER, Constants.ROLE_ADMIN).contains(role)) {
            throw new BusinessException("角色取值不合法");
        }
        if (userId.equals(operatorId)) {
            throw new BusinessException("不能修改自己的角色");
        }
        SysUser update = new SysUser();
        update.setId(userId);
        update.setRole(role);
        userMapper.updateById(update);
    }

    /** 统计用户数量 */
    public long countAll() {
        return userMapper.selectCount(null);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
