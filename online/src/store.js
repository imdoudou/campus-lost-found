'use strict';

/**
 * 轻量数据存储层
 * ===============
 *
 * 在线演示版需要一个能在单端口沙箱内运行的存储方案：沙箱只提供「一个 HTTP 端口 + 本地磁盘」，
 * 不提供 MySQL 等外部数据库服务。因此这里把数据持久化为项目内的 JSON 文件，
 * 首次启动时由 src/seed_data.json（从 MySQL 版 init.sql 导出的同一份种子数据）初始化。
 *
 * 说明：
 *   - 数据规模很小（十几张表、百量级记录），全量驻留内存 + 变更后整文件落盘足够；
 *   - 落盘采用「写临时文件 + 原子重命名」，避免进程中断导致文件损坏；
 *   - 表结构与字段命名与 MySQL 版完全一致（下划线命名），便于与正式版对照。
 */

const fs = require('fs');
const path = require('path');

const DATA_DIR = process.env.DATA_DIR || path.join(__dirname, '..', 'data');
const DB_FILE = path.join(DATA_DIR, 'db.json');
const SEED_FILE = path.join(__dirname, 'seed_data.json');

/** 全部数据表 */
const TABLES = [
  'sys_user',
  'item_category',
  'item_tag',
  'item_post',
  'item_tag_rel',
  'item_image',
  'claim_application',
  'clue_record',
  'match_record',
  'match_ground_truth',
  'notification',
  'operation_log',
  'announcement'
];

let db = null;

/** 去掉时间字符串尾部的微秒部分：2026-10-08 15:30:00.000000 -> 2026-10-08 15:30:00 */
function stripMicro(value) {
  return typeof value === 'string' ? value.replace(/\.\d{6}$/, '') : value;
}

function normalizeDeep(node) {
  if (Array.isArray(node)) return node.map(normalizeDeep);
  if (node && typeof node === 'object') {
    const out = {};
    for (const k of Object.keys(node)) out[k] = normalizeDeep(node[k]);
    return out;
  }
  return stripMicro(node);
}

/** 当前时间，格式与 MySQL DATETIME 一致 */
function now() {
  const d = new Date();
  const p = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} `
    + `${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`;
}

function ensureDir(dir) {
  if (!fs.existsSync(dir)) fs.mkdirSync(dir, { recursive: true });
}

/** 载入数据（文件不存在则用种子数据初始化） */
function load() {
  ensureDir(DATA_DIR);

  let fresh = false;
  if (fs.existsSync(DB_FILE)) {
    try {
      db = JSON.parse(fs.readFileSync(DB_FILE, 'utf8'));
    } catch (e) {
      console.warn('[store] 数据文件损坏，将从种子数据重建：', e.message);
      db = null;
    }
  }

  if (!db || typeof db !== 'object') {
    const seed = JSON.parse(fs.readFileSync(SEED_FILE, 'utf8'));
    db = normalizeDeep(seed);
    fresh = true;
  }

  for (const t of TABLES) {
    if (!Array.isArray(db[t])) db[t] = [];
  }
  if (fresh) save();
  return { fresh };
}

/** 原子落盘 */
function save() {
  ensureDir(DATA_DIR);
  const tmp = DB_FILE + '.tmp';
  fs.writeFileSync(tmp, JSON.stringify(db, null, 1), 'utf8');
  fs.renameSync(tmp, DB_FILE);
}

// ---------------------------------------------------------------------------
// 通用访问接口
// ---------------------------------------------------------------------------

function all(table) {
  return db[table] || [];
}

function find(table, predicate) {
  return all(table).filter(predicate || (() => true));
}

function findOne(table, predicate) {
  return all(table).find(predicate);
}

function findById(table, id) {
  const key = Number(id);
  return all(table).find((r) => Number(r.id) === key);
}

function count(table, predicate) {
  return predicate ? find(table, predicate).length : all(table).length;
}

function nextId(table) {
  const rows = all(table);
  let max = 0;
  for (const r of rows) {
    const v = Number(r.id);
    if (Number.isFinite(v) && v > max) max = v;
  }
  return max + 1;
}

/** 插入一行，自动补 id 与 create_time */
function insert(table, row) {
  const r = Object.assign({}, row);
  if (r.id === undefined || r.id === null) r.id = nextId(table);
  if (r.create_time === undefined || r.create_time === null) r.create_time = now();
  db[table].push(r);
  save();
  return r;
}

/** 按 id 合并更新字段 */
function update(table, id, patch) {
  const row = findById(table, id);
  if (!row) return null;
  for (const k of Object.keys(patch)) row[k] = patch[k];
  if ('update_time' in row || patch.update_time !== undefined) {
    row.update_time = patch.update_time === undefined ? now() : patch.update_time;
  }
  save();
  return row;
}

/** 直接替换整行（用于需要清空字段的场景） */
function replace(table, id, row) {
  const rows = db[table];
  const idx = rows.findIndex((r) => Number(r.id) === Number(id));
  if (idx < 0) return null;
  rows[idx] = row;
  save();
  return row;
}

function remove(table, id) {
  const rows = db[table];
  const idx = rows.findIndex((r) => Number(r.id) === Number(id));
  if (idx < 0) return false;
  rows.splice(idx, 1);
  save();
  return true;
}

/** 按条件批量删除，返回删除条数 */
function removeWhere(table, predicate) {
  const rows = db[table];
  const keep = [];
  let removed = 0;
  for (const r of rows) {
    if (predicate(r)) removed++;
    else keep.push(r);
  }
  if (removed > 0) {
    db[table] = keep;
    save();
  }
  return removed;
}

/** 排序辅助：按某字段降序（字符串比较，适用于统一格式的时间） */
function descBy(field) {
  return (a, b) => String(b[field] || '').localeCompare(String(a[field] || ''));
}

function ascBy(field) {
  return (a, b) => String(a[field] || '').localeCompare(String(b[field] || ''));
}

/** 重置为种子数据（测试用） */
function reset() {
  const seed = JSON.parse(fs.readFileSync(SEED_FILE, 'utf8'));
  db = normalizeDeep(seed);
  save();
}

module.exports = {
  TABLES,
  load,
  save,
  reset,
  now,
  all,
  find,
  findOne,
  findById,
  count,
  nextId,
  insert,
  update,
  replace,
  remove,
  removeWhere,
  descBy,
  ascBy,
  raw: () => db
};
