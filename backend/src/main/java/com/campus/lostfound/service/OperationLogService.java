package com.campus.lostfound.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.lostfound.auth.LoginUser;
import com.campus.lostfound.auth.UserContext;
import com.campus.lostfound.common.PageResult;
import com.campus.lostfound.entity.OperationLog;
import com.campus.lostfound.mapper.OperationLogMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 操作日志模块：为关键管理操作保留记录
 */
@Service
@RequiredArgsConstructor
public class OperationLogService {

    private final OperationLogMapper operationLogMapper;

    /** 记录一次操作 */
    public void record(String action, String targetType, Long targetId, String detail) {
        try {
            LoginUser user = UserContext.get();
            OperationLog log = new OperationLog();
            if (user != null) {
                log.setOperatorId(user.getUserId());
                log.setOperatorName(user.getUsername());
            }
            log.setAction(action);
            log.setTargetType(targetType);
            log.setTargetId(targetId);
            log.setDetail(detail);
            log.setIp(currentIp());
            operationLogMapper.insert(log);
        } catch (Exception ignored) {
            // 日志记录失败不应影响主业务
        }
    }

    public PageResult<OperationLog> page(int page, int size, String action, Long operatorId) {
        LambdaQueryWrapper<OperationLog> wrapper = new LambdaQueryWrapper<OperationLog>()
                .eq(action != null && !action.isBlank(), OperationLog::getAction, action)
                .eq(operatorId != null, OperationLog::getOperatorId, operatorId)
                .orderByDesc(OperationLog::getCreateTime);
        return PageResult.of(operationLogMapper.selectPage(new Page<>(page, size), wrapper));
    }

    private String currentIp() {
        try {
            ServletRequestAttributes attributes =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attributes == null) {
                return null;
            }
            HttpServletRequest request = attributes.getRequest();
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
            return request.getRemoteAddr();
        } catch (Exception e) {
            return null;
        }
    }
}
