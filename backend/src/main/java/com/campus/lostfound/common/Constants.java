package com.campus.lostfound.common;

/**
 * 系统常量定义（角色、信息类型、业务状态等）
 */
public final class Constants {

    private Constants() {
    }

    /** 角色：普通用户 */
    public static final String ROLE_USER = "USER";
    /** 角色：系统管理员 */
    public static final String ROLE_ADMIN = "ADMIN";

    /** 信息类型：失物 */
    public static final String TYPE_LOST = "LOST";
    /** 信息类型：招领 */
    public static final String TYPE_FOUND = "FOUND";

    /** 信息状态：待审核 */
    public static final String POST_PENDING = "PENDING";
    /** 信息状态：已通过审核 */
    public static final String POST_APPROVED = "APPROVED";
    /** 信息状态：已驳回 */
    public static final String POST_REJECTED = "REJECTED";
    /** 信息状态：已撤回 */
    public static final String POST_WITHDRAWN = "WITHDRAWN";
    /** 信息状态：已关闭（物品已归还） */
    public static final String POST_CLOSED = "CLOSED";

    /** 认领状态：无申请 */
    public static final String CLAIM_NONE = "NONE";
    /** 认领状态：有待审核申请 */
    public static final String CLAIM_PENDING = "PENDING";
    /** 认领状态：认领已通过，待交接 */
    public static final String CLAIM_CLAIMED = "CLAIMED";
    /** 认领状态：已完成归还 */
    public static final String CLAIM_FINISHED = "FINISHED";

    /** 申请状态：待审核 */
    public static final String APPLY_PENDING = "PENDING";
    /** 申请状态：审核通过 */
    public static final String APPLY_APPROVED = "APPROVED";
    /** 申请状态：审核拒绝 */
    public static final String APPLY_REJECTED = "REJECTED";
    /** 申请状态：已完成归还 */
    public static final String APPLY_FINISHED = "FINISHED";
    /** 申请状态：已撤销 */
    public static final String APPLY_CANCELED = "CANCELED";

    /** 通知类型 */
    public static final String NOTIFY_AUDIT = "AUDIT";
    public static final String NOTIFY_MATCH = "MATCH";
    public static final String NOTIFY_CLAIM = "CLAIM";
    public static final String NOTIFY_SYSTEM = "SYSTEM";
}
