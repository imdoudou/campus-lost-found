'use strict';

/**
 * 文件上传服务
 * 对应 Java 版 FileService。
 *
 * 安全措施（参考 OWASP 文件上传安全建议）：
 *   1. 不信任浏览器提交的文件扩展名与 MIME 类型，改为读取文件头字节判断真实类型；
 *   2. 服务端生成随机文件名，避免路径穿越与覆盖已有文件；
 *   3. 限制文件大小与允许的类型；
 *   4. 按日期分目录存储，数据库中只保存相对访问路径。
 */

const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { BizError } = require('../util');

/** 允许的图片类型及其文件头特征 */
const ALLOWED_TYPES = [
  { mime: 'image/jpeg', ext: '.jpg', magic: [0xff, 0xd8, 0xff] },
  { mime: 'image/png', ext: '.png', magic: [0x89, 0x50, 0x4e, 0x47] },
  { mime: 'image/gif', ext: '.gif', magic: [0x47, 0x49, 0x46, 0x38] },
  { mime: 'image/webp', ext: '.webp', magic: [0x52, 0x49, 0x46, 0x46] }
];

/** 通过文件头字节判断真实图片类型 */
function detect(header) {
  if (!header || header.length < 4) return null;
  for (const type of ALLOWED_TYPES) {
    if (header.length < type.magic.length) continue;
    let match = true;
    for (let i = 0; i < type.magic.length; i++) {
      if (header[i] !== type.magic[i]) {
        match = false;
        break;
      }
    }
    if (!match) continue;
    // WEBP 需要额外校验第 8-11 字节是否为 WEBP
    if (type.mime === 'image/webp') {
      if (header.length < 12) return null;
      if (header[8] !== 0x57 || header[9] !== 0x45 || header[10] !== 0x42 || header[11] !== 0x50) {
        continue;
      }
    }
    return type;
  }
  return null;
}

module.exports = function createFileService(deps) {
  const { config } = deps;
  const uploadRoot = path.resolve(config.upload.dir);

  function ensureRoot() {
    if (!fs.existsSync(uploadRoot)) fs.mkdirSync(uploadRoot, { recursive: true });
  }

  /**
   * 保存图片并返回可访问的相对路径，例如 /uploads/2026/10/xxxx.jpg
   * @param {Buffer} buffer 文件内容
   */
  function uploadImage(buffer) {
    if (!buffer || buffer.length === 0) {
      throw new BizError('请选择要上传的图片文件', 400);
    }
    if (buffer.length > config.upload.maxSize) {
      const mb = Math.floor(config.upload.maxSize / 1024 / 1024);
      throw new BizError('图片大小不能超过 ' + mb + 'MB', 400);
    }

    const header = buffer.subarray(0, Math.min(12, buffer.length));
    const type = detect(header);
    if (!type) {
      throw new BizError('只允许上传 JPG、PNG、GIF、WEBP 格式的图片，且文件内容必须为真实图片', 400);
    }

    const now = new Date();
    const subDir = now.getFullYear() + '/'
      + String(now.getMonth() + 1).padStart(2, '0');
    ensureRoot();

    const targetDir = path.resolve(uploadRoot, subDir);
    // 防路径穿越：解析后的目录必须仍在上传根目录之下
    if (!targetDir.startsWith(uploadRoot)) {
      throw new BizError('非法的上传路径', 400);
    }
    if (!fs.existsSync(targetDir)) fs.mkdirSync(targetDir, { recursive: true });

    // 服务端生成文件名，忽略用户提交的文件名
    const fileName = crypto.randomBytes(16).toString('hex') + type.ext;
    fs.writeFileSync(path.join(targetDir, fileName), buffer);

    return {
      url: '/uploads/' + subDir + '/' + fileName,
      name: fileName
    };
  }

  return { uploadImage, uploadRoot, ALLOWED_TYPES };
};
