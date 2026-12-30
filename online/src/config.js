'use strict';

/**
 * 运行配置
 * 与 Java 版 application.yml 中的 campus.* 配置项对应，便于两个版本对照。
 * 端口从环境变量 PORT 读取（线上沙箱通过该变量注入唯一对外端口），并绑定 0.0.0.0。
 */

const path = require('path');

const ROOT = path.join(__dirname, '..');

module.exports = {
  /** 服务监听端口：线上由平台注入 PORT */
  port: Number(process.env.PORT) || 3000,

  /** 监听地址：必须绑定 0.0.0.0，否则容器外无法访问 */
  host: '0.0.0.0',

  /** 项目根目录 */
  root: ROOT,

  /** 前端构建产物目录（单端口同时提供静态页面与接口） */
  publicDir: path.join(ROOT, 'public'),

  jwt: {
    /**
     * 与 src/auth.js 保持一致：使用专属变量名 CLF_JWT_SECRET 覆盖，
     * 避免被托管平台注入的同名 JWT_SECRET 覆盖而导致令牌自校验失败。
     */
    secret: process.env.CLF_JWT_SECRET
      || 'campus-lost-found-online-demo-secret-key-for-course-project',
    /** 令牌有效期：7 天（毫秒） */
    expire: 7 * 24 * 3600 * 1000
  },

  upload: {
    /** 上传目录 */
    dir: process.env.UPLOAD_DIR || path.join(ROOT, 'uploads'),
    /** 单文件上限 5MB */
    maxSize: 5 * 1024 * 1024,
    /** 允许的图片类型 */
    allowTypes: ['image/jpeg', 'image/png', 'image/gif', 'image/webp']
  },

  match: {
    /** 候选展示阈值：低于该分数不进入推荐列表 */
    threshold: 60,
    /** 最多返回的候选条数 */
    topN: 10,
    /** 五维权重，与报告中的公式一致 */
    weights: {
      category: 0.25,
      place: 0.20,
      time: 0.20,
      desc: 0.20,
      attr: 0.15
    }
  }
};
