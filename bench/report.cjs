'use strict';

// node bench/report.cjs plain02 shader02 compat01 hybrid02
const fs = require('node:fs');
const path = require('node:path');

const build = path.resolve(__dirname, '..', 'build');
const order = ['A1', 'B1', 'B2', 'A2'];
const counters = ['visual', 'packedWrites', 'gpu', 'draws', 'upload', 'direct', 'shadow', 'baseline', 'baseShadow'];
const iris = 'irisflw:iris_instancing';
const prefix = /^(plain|shader|compat|hybrid)[A-Za-z0-9_-]*$/;
const paths = {
  plain: { title: '无光影 · GPU 路径', A: 'Flywheel 加速', B: 'Pyrion GPU',
    detail: 'A 使用 Flywheel 原生加速。B 由 Pyrion 批量提交旋转实例。' },
  shader: { title: '光影 · 回退对照', A: '基线回退', B: 'CPU 直绘',
    detail: 'Flywheel 关闭。A 使用基线回退，B 由 Pyrion 直绘主通道和阴影。变化仅反映两种回退路径的差异。' },
  compat: { title: '光影 · 强制 CPU 直绘', A: 'Iris 实例化', B: '强制 CPU 直绘',
    detail: 'A 使用 Iris 实例化加速。B 强制走 Pyrion CPU 直绘，衡量绕开实例化的代价。两段的后端标识仍相同。' },
  hybrid: { title: '光影 · 混合实例化', A: 'Iris 实例化', B: 'Pyrion + Iris',
    detail: 'A、B 都由 Iris 实例化后端提交。B 由 Pyrion 打包实例，并用自己的顶点着色器执行旋转。' }
};
const method = {
  order, scope: '仅反映本机在各自场景下的本次实测结果，场景间不合并。',
  source: 'frames.csv 正式帧，保留全部长帧。A 为原路径，B 为启用 Pyrion。',
  fps: '总帧数 ÷ 总秒数。A、B 各自合并两段原始帧。原始变化为 (B FPS ÷ A FPS − 1) × 100%，兼容测试也保留此值。',
  percentiles: '帧时间按升序取第 ceil(p × N) 个样本，单位为毫秒。数值越低，帧时间越短。',
  evidence: 'B 每帧有 GPU 提交或主通道直绘，且 baseline（主通道）与 baseShadow（阴影）每帧均记录为零，才判定未回退。',
  hybrid: 'packedWrites 是自各阶段启动起累计写入的实例次数。逐帧检查 A = 0、B ≥ 3,188，两组均须使用 irisflw:iris_instancing，pack=true、visual=2,912、gpu=direct=0。累计值不代表单帧提交量。',
  logs: ['Skipping Iris/Flywheel shader after link failure', 'Fail to compile shader pipeline']
};

function checkLog(name) {
  const file = path.join(build, 'checks', name + '.log');
  // This run is known to be invalid even if its original log has since been removed.
  check(name !== 'hybrid01', '已确认着色器编译失败，拒收该组。请使用 hybrid02');
  if (!fs.existsSync(file)) return { checked: false, reason: '缺少运行日志，未检查着色器编译与链接' };
  const data = fs.readFileSync(file);
  const log = data.toString(data[0] === 0xff && data[1] === 0xfe ? 'utf16le' : 'utf8');
  const failure = method.logs.find(marker => log.includes(marker));
  check(!failure, `拒收该组，build/checks/${name}.log 包含 ${failure}`);
  return { checked: true, file: `build/checks/${name}.log` };
}

function check(ok, message) {
  if (!ok) throw new Error(message);
}

// FactoryBench writes unquoted, comma-free fields including the pipe-delimited stats.
function csv(dir, name, required, visit) {
  const lines = fs.readFileSync(path.join(dir, name), 'utf8').replace(/^\uFEFF/, '').trimEnd().split(/\r?\n/);
  const keys = lines[0].split(',');
  for (const key of required) check(keys.includes(key), `${name} 缺少 ${key} 列`);
  const row = Object.create(null);
  for (let i = 1; i < lines.length; i++) {
    if (!lines[i]) continue;
    const values = lines[i].split(',');
    check(values.length === keys.length, `${name} 第 ${i + 1} 行列数异常`);
    for (let j = 0; j < keys.length; j++) row[keys[j]] = values[j];
    visit(row, i + 1);
  }
}

function newStats() {
  return {
    flw: [], pack: [], mainFrames: 0, fallbackFrames: 0,
    counts: Object.fromEntries(counters.map(k => [k, { min: null, max: null, seen: 0, positive: 0 }]))
  };
}

function record(stats, values) {
  for (const k of ['flw', 'pack']) {
    const value = values[k] || '?';
    if (!stats[k].includes(value)) stats[k].push(value);
  }
  for (const k of counters) {
    const n = values[k];
    if (n === null) continue;
    const c = stats.counts[k];
    if (!c.seen || n < c.min) c.min = n;
    if (!c.seen || n > c.max) c.max = n;
    c.seen++;
    if (n > 0) c.positive++;
  }
  if ((values.gpu > 0 && (values.draws == null || values.draws > 0)) || values.direct > 0) stats.mainFrames++;
  if (values.baseline > 0 || values.baseShadow > 0) stats.fallbackFrames++;
}

function timing(ns) {
  ns.sort((a, b) => a - b);
  const frames = ns.length;
  const total = ns.reduce((a, b) => a + b, 0);
  const quantile = p => ns[Math.ceil(frames * p / 100) - 1] / 1e6;
  return {
    frames, seconds: total / 1e9, fps: frames * 1e9 / total, meanMs: total / frames / 1e6,
    p50Ms: quantile(50), p95Ms: quantile(95), p99Ms: quantile(99)
  };
}

function readFrames(dir, done) {
  const groups = Object.fromEntries([...order, 'A', 'B'].map(k => [k, { ns: [], stats: newStats() }]));
  let current = -1;
  csv(dir, 'frames.csv', ['phase', 'enabled', 'frame', 'frame_ns', 'stats'], (r, line) => {
    const p = r.phase;
    if (p !== order[current]) current++;
    const ns = Number(r.frame_ns);
    check(p === order[current] && r.enabled === String(p[0] === 'B') &&
      +r.frame === groups[p].ns.length + 1 && Number.isSafeInteger(ns) && ns > 0,
      `frames.csv 第 ${line} 行的 ABBA 顺序、开关、帧号或帧时间异常`);
    const values = Object.create(null);
    for (const field of r.stats.split('|')) {
      const eq = field.indexOf('=');
      if (eq > 0) values[field.slice(0, eq)] = field.slice(eq + 1);
    }
    for (const k of counters) {
      const raw = values[k];
      const n = raw === 'true' ? 1 : raw === 'false' ? 0 : Number(raw);
      values[k] = raw && Number.isSafeInteger(n) && n >= 0 ? n : null;
    }
    for (const g of [groups[p], groups[p[0]]]) {
      g.ns.push(ns);
      record(g.stats, values);
    }
  });
  check(current === 3, '缺少完整的 A1、B1、B2、A2 四段');
  const total = groups.A.ns.length + groups.B.ns.length;
  const expected = done.match(/\bframes\s*=\s*(\d+)/i);
  check(!expected || Number(expected[1]) === total, `DONE 与正式帧数 ${total} 不一致`);
  for (const g of Object.values(groups)) {
    Object.assign(g, timing(g.ns));
    delete g.ns;
  }
  return groups;
}

function readSummary(dir, groups) {
  const sizes = new Set();
  const scenes = new Set();
  const keys = ['shafts', 'small', 'large', 'motors', 'moving'];
  csv(dir, 'summary.csv', ['phase', 'frames', 'width', 'height', ...keys], r => {
    const g = groups[r.phase];
    check(order.includes(r.phase) && !g.size && g.frames === +r.frames, `summary.csv 段名或帧数异常 ${r.phase}`);
    for (const key of ['width', 'height', ...keys]) check(/^\d+$/.test(r[key]), `summary.csv 的 ${key} 无效`);
    g.size = `${r.width} × ${r.height}`;
    g.warmFrames = r.warm_frames ? Number(r.warm_frames) : null;
    g.components = Object.fromEntries(keys.map(k => [k, +r[k]]));
    sizes.add(g.size);
    scenes.add(JSON.stringify(g.components));
  });
  check(order.every(k => groups[k].size), 'summary.csv 缺少采样段');
  const components = groups.A1.components;
  const complete = components.moving > 0 && components.moving ===
    components.shafts + components.small + components.large + components.motors;
  return { sizes: [...sizes], components, stable: scenes.size === 1 && complete };
}

// Only the first snapshot contributes to the RPM distribution. All snapshots are checked.
function checkComponents(dir, moving) {
  if (!fs.existsSync(path.join(dir, 'components.csv'))) return null;
  const rpm = Object.create(null);
  const snapshots = new Map();
  let invalid = 0;
  csv(dir, 'components.csv', ['phase', 'rpm', 'expected_abs_rpm'], r => {
    const speed = Math.abs(+r.rpm);
    if (!speed || speed !== +r.expected_abs_rpm) invalid++;
    if (r.phase === 'initial') rpm[speed] = (rpm[speed] || 0) + 1;
    snapshots.set(r.phase, (snapshots.get(r.phase) || 0) + 1);
  });
  const labels = ['initial', ...order.flatMap(p => [p + '_start', p + '_end'])];
  return { rpm, snapshots: Object.fromEntries(snapshots), invalid,
    verified: !invalid && labels.every(k => snapshots.get(k) === moving) };
}

const unique = values => [...new Set(values)];
const off = name => /(?:^|[:/._-])(off|disabled|none|null)$/i.test(name);

function assess(g, scene, type, log) {
  const a = g.A.stats, b = g.B.stats, n = g.B.frames;
  const flw = unique([...a.flw, ...b.flw]);
  const pack = unique([...a.pack, ...b.pack]);
  const hybrid = type === 'hybrid';
  const reasons = [], notes = [];
  const matches = (group, key, test) => {
    const c = group.stats.counts[key];
    return c.seen === group.frames && test(c.min) && test(c.max);
  };
  const zero = n => n === 0, positive = n => n > 0;
  const every = (key, test) => matches(g.A, key, test) && matches(g.B, key, test);
  const atBackend = id => flw.length === 1 && flw[0] === id;
  const fallback = b.fallbackFrames;
  const tracked = b.counts.baseline.seen === n && b.counts.baseShadow.seen === n;
  const main = b.mainFrames;
  if (pack.length !== 1 || pack[0] !== String(type !== 'plain')) reasons.push('光影状态与测试条件不符');
  if (!matches(g.A, 'gpu', zero) || !matches(g.A, 'direct', zero) || a.counts.shadow.positive)
    reasons.push('A 段提交计数异常或缺失');
  if (fallback) reasons.push('B 段检测到基线回退');

  let route = b.counts.direct.positive === n && !b.counts.gpu.positive ? 'CPU 直绘'
    : b.counts.gpu.positive === n && !b.counts.direct.positive ? 'GPU 批量提交'
    : main ? '混合或间歇提交' : '未检测到提交';
  if (hybrid) {
    if (!atBackend(iris)) reasons.push('A、B 必须全程使用 ' + iris);
    if (!every('visual', v => v === 2912)) reasons.push('visual 未全程保持 2,912');
    if (!matches(g.B, 'gpu', zero) || !matches(g.B, 'direct', zero)) reasons.push('B 段 gpu 或 direct 非零或缺失');
    if (!matches(g.A, 'packedWrites', zero)) reasons.push('A 段累计写入非零或缺失');
    if (!matches(g.B, 'packedWrites', v => v >= 3188)) reasons.push('B 段累计写入低于 3,188 或缺失');
    route = reasons.length ? '混合路径未通过核对' : 'Pyrion 打包 · Iris 后端提交';
  } else if (type === 'plain') {
    if (flw.length !== 1 || flw.includes('?') || flw.some(off)) reasons.push('加速后端不一致、关闭或未知');
    if (main !== n || !matches(g.B, 'gpu', positive) || !matches(g.B, 'direct', zero))
      reasons.push('B 段未全程使用 GPU 批量提交');
  } else {
    if (type === 'shader') {
      if (flw.length !== 1 || !off(flw[0])) reasons.push('未确认 Flywheel 全程关闭');
      if (!matches(g.A, 'baseline', positive) || !matches(g.A, 'baseShadow', positive))
        reasons.push('A 段缺少完整的主通道或阴影回退证据');
    } else if (!atBackend(iris)) reasons.push('未确认 Iris 实例化后端');
    if (!matches(g.B, 'direct', positive) || !matches(g.B, 'shadow', positive) || !matches(g.B, 'gpu', zero))
      reasons.push('B 段缺少完整的主通道或阴影直绘证据');
  }

  const pathVerified = reasons.length === 0;
  const noFallback = fallback ? false : pathVerified && tracked ? true : null;
  const status = fallback ? `${fallback} 帧出现基线回退`
    : !pathVerified ? '路径证据不足'
    : tracked ? '逐帧检查未见回退' : '缺少完整回退计数';
  if (scene.sizes.length !== 1 || !scene.stable || scene.audit?.verified === false)
    reasons.push('分辨率、组件数量或转速核对未通过');
  if (!log.checked) notes.push(log.reason + '。');
  const comparable = !reasons.length && (type === 'plain' || hybrid) && (!hybrid || log.checked);
  const delta = (base, test) => 100 * (test / base - 1);
  // These are raw observed differences, including the two CPU compatibility tests.
  const change = {
    fpsPct: delta(g.A.fps, g.B.fps),
    p99Pct: delta(g.A.p99Ms, g.B.p99Ms),
    pair1Pct: delta(g.A1.fps, g.B1.fps),
    pair2Pct: delta(g.A2.fps, g.B2.fps)
  };
  if (change.pair1Pct * change.pair2Pct < 0) notes.push('两组配对的 FPS 变化方向相反，复测后再判断趋势。');
  if (order.some(k => g[k].seconds < 10 || g[k].frames < 300)) notes.push('部分区间少于 10 秒或 300 帧，属短样本。');
  if (!tracked && !fallback) notes.push('回退字段记录不全，无法据此确认未回退。');
  return { flw, pack, route, pathVerified, mainFrames: main, fallbackFrames: fallback, noFallback, status,
    comparable, reasons, change, notes };
}

function readScene(name) {
  const type = name.match(prefix)[1];
  const log = checkLog(name);
  const dir = path.join(build, 'p1-runs', name, 'p1-results');
  const marker = ['DONE.txt', 'DONE'].find(f => fs.existsSync(path.join(dir, f)));
  check(marker, '缺少 DONE 完成标记，请等待实测结束');
  const g = readFrames(dir, fs.readFileSync(path.join(dir, marker), 'utf8'));
  const scene = readSummary(dir, g);
  scene.audit = checkComponents(dir, scene.components.moving);
  const screenshots = ['A1.png', 'B1.png'];
  for (const file of screenshots) check(fs.existsSync(path.join(dir, file)), `缺少 ${file}`);
  return {
    name, type, log, comparison: paths[type], scene, screenshots, phases: order.map(phase => ({ phase, ...g[phase] })),
    summary: { A: g.A, B: g.B }, assessment: assess(g, scene, type, log)
  };
}

const esc = v => String(v).replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;');
const num = (n, digits = 0) => n.toLocaleString('zh-CN', { minimumFractionDigits: digits, maximumFractionDigits: digits });
const pct = n => (n > 0 ? '+' : '') + num(n, 2) + '%';
const label = (p, text = p) => `<b class="key ${p[0]}">${text}</b>`;
const names = values => values.map(esc).join(' / ');
const packs = values => values.map(k => k === 'true' ? '开' : k === 'false' ? '关' : '未知').join(' / ');

function framesTable({phases, summary}) {
  function row(k, g) {
    return `<tr><th scope="row">${label(k)}${k.length === 1 ? ' 汇总' : ''}</th>
      <td>${num(g.frames)}</td><td>${num(g.seconds, 3)}</td><td><strong>${num(g.fps, 2)}</strong></td>
      ${[g.meanMs, g.p50Ms, g.p95Ms, g.p99Ms].map(v => `<td>${num(v, 3)}</td>`).join('')}</tr>`;
  }
  return `<div class="title"><h3>分段与汇总</h3><small>帧时间 / ms · 越低越好</small></div>
    <div class="scroll"><table aria-label="帧率与帧时间"><thead><tr>
    <th>区间</th><th>帧数</th><th>耗时 / s</th><th>FPS</th><th>平均</th><th>P50</th><th>P95</th><th>P99</th>
    </tr></thead><tbody>${phases.map(g => row(g.phase, g)).join('')}</tbody>
    <tfoot>${row('A', summary.A)}${row('B', summary.B)}</tfoot></table></div>`;
}

function counter(g, key) {
  const c = g.stats.counts[key];
  if (!c.seen) return '—';
  const range = c.min === c.max ? num(c.min) : `${num(c.min)}–${num(c.max)}`;
  return `<span title="${num(c.positive)} 帧大于零，共记录 ${num(c.seen)} 帧">${range}${c.seen < g.frames ? '*' : ''}</span>`;
}

function diagnostics({type, phases, assessment: a, summary: {A, B}, log}) {
  const hybrid = type === 'hybrid';
  const keys = counters.filter(k => k !== 'packedWrites' || hybrid || phases.some(p => p.stats.counts[k].seen));
  const pass = a.noFallback === true ? 'pass' : a.noFallback === false ? 'fail' : 'warn';
  const rows = phases.map(g => `<tr><th scope="row">${label(g.phase)}</th>
    <td>${names(g.stats.flw)}</td><td>${packs(g.stats.pack)}</td>
    ${keys.map(k => `<td>${counter(g,k)}</td>`).join('')}</tr>`).join('');
  const evidence = hybrid
    ? `累计写入范围　A ${counter(A,'packedWrites')}　B ${counter(B,'packedWrites')}`
    : `主通道有提交 ${num(a.mainFrames)} / ${num(B.frames)} 帧`;
  return `<div class="title"><h3>渲染路径核对</h3><b class="badge ${pass}">${a.status}</b></div>
    <p class="evidence">B 段 · ${a.route} · ${evidence}
    · 基线主通道 ${counter(B,'baseline')} · 基线阴影 ${counter(B,'baseShadow')}</p>
    <div class="scroll"><table class="stats" aria-label="各区间渲染计数"><thead><tr>
    <th>区间</th><th>实际后端</th><th>光影</th>${keys.map(k => `<th>${k}</th>`).join('')}
    </tr></thead><tbody>${rows}</tbody></table></div>
    <p class="hint">表中为采样期最小值至最大值，upload 单位为字节。— 表示未记录，* 表示仅部分帧有数据。
    ${hybrid ? method.hybrid + ' B 的两项基线回退计数也须全程为零。' : method.evidence}
    ${log.checked ? '已核对运行日志，未命中指定的着色器编译或链接错误。' : ''}</p>`;
}

function comparison({name, screenshots}) {
  function image(i) {
    const bytes = fs.readFileSync(path.join(build, 'p1-runs', name, 'p1-results', screenshots[i]));
    check(bytes.length > 24 && bytes.readUInt32BE(0) === 0x89504e47, `${name} 的 ${screenshots[i]} 无效`);
    return `<img alt="${name} ${i ? 'B1 启用 Pyrion' : 'A1 基线'}" loading="lazy" src="data:image/png;base64,${bytes.toString('base64')}">`;
  }
  return `<figure>
    <div class="wipe">${image(1)}${image(0)}
      <span class="left">A1 · 基线</span><span class="right">B1 · Pyrion</span>
      <i aria-hidden="true"></i><input type="range" min="0" max="100" value="50" aria-label="拖动分隔线查看 ${name} 两张截图">
    </div>
    <figcaption><div class="buttons"><button data-pos="100">仅 A1</button><button data-pos="50" aria-pressed="true">滑动对比</button><button data-pos="0">仅 B1</button></div>
    <button class="expand" aria-expanded="false">放大查看 ↗</button></figcaption>
  </figure>`;
}

function overview({summary: {A, B}, assessment: a, comparison: c}) {
  const d = a.change;
  const pair = (k, g) => `<div class="meter ${k}">
    <div><b>${k} · ${a.pathVerified ? c[k] : k === 'A' ? '基线' : 'Pyrion'}</b><strong>${num(g.fps, 2)} <small>FPS</small></strong></div>
    <div class="track"><i style="width:${(g.fps / Math.max(A.fps, B.fps) * 100).toFixed(3)}%"></i></div>
  </div>`;
  return `<aside>
    <div class="eyebrow">B 相对 A · 原始 FPS 变化</div>
    <strong class="delta">${pct(d.fpsPct)}</strong><span class="tail">P99 耗时 ${pct(d.p99Pct)}</span>
    ${pair('A', A)}${pair('B', B)}
    <p class="pairs">B1 对 A1　${pct(d.pair1Pct)}　 /　 B2 对 A2　${pct(d.pair2Pct)}</p>
    ${a.pathVerified ? `<p class="detail">${c.detail}</p>` : ''}
    ${a.reasons.length ? `<p class="notice">${a.reasons.join('，')}。</p>` : ''}
    ${a.notes.length ? `<p class="notice">${a.notes.join('')}</p>` : ''}
  </aside>`;
}

function overviewTable(scenes) {
  if (scenes.length < 2) return '';
  const rows = scenes.map(({name, comparison: c, assessment: a, summary: {A,B}}) =>
    `<tr><th><a href="#${name}">${name} ↘</a></th>
      <td>${a.pathVerified ? `${c.A} → ${c.B}` : '路径未核实'}</td>
      <td>${num(A.fps,2)}</td><td>${num(B.fps,2)}</td><td><strong>${pct(a.change.fpsPct)}</strong></td>
      <td>${a.comparable ? '硬件加速路径对比' : a.pathVerified ? c.title : '仅列原始值'}</td></tr>`).join('');
  return `<div class="scroll totals"><table aria-label="各组原始帧率变化">
    <thead><tr><th>场景</th><th>A → B</th><th>A FPS</th><th>B FPS</th><th>原始变化</th><th>测试口径</th></tr></thead>
    <tbody>${rows}</tbody></table></div>`;
}

function section(run, index) {
  const {name, scene, assessment: a} = run;
  const c = scene.components;
  const rpm = Object.entries(scene.audit?.rpm || {}).map(([speed, n]) => `${num(n)} 件 × ${speed} RPM`).join(' · ');
  return `<article id="${name}">
    <header><div><h2><small>${String(index + 1).padStart(2,'0')}</small>${name}</h2>
    <p>${run.comparison.title}　/　${scene.sizes.join(' / ')}　/　${scene.stable ? num(c.moving) + ' 件运转' : '组件核对异常'}</p></div>
    <div class="backend"><strong>${names(a.flw)}</strong>　光影包 ${packs(a.pack)}</div></header>
    <div class="hero">${comparison(run)}${overview(run)}</div>
    <div class="inventory">动力轴 ${num(c.shafts)}　 小齿轮 ${num(c.small)}　 大齿轮 ${num(c.large)}　 创造马达 ${num(c.motors)}
    ${rpm ? `<span>${rpm}</span>` : ''}</div>
    ${framesTable(run)}${diagnostics(run)}
  </article>`;
}

const css = `
:root{--ink:#142733;--muted:#546977;--line:#dee6e6;--a:#4864a2;--b:#00796c;--tint:#edf5f4}
*{box-sizing:border-box}
body{margin:0;background:#f2f5f5;color:var(--ink);font:15px/1.6 "Segoe UI","PingFang SC","Microsoft YaHei",sans-serif;font-variant-numeric:tabular-nums}
main{max-width:1192px;padding:40px 36px;margin:auto}
h1,h2,h3,p,figure{margin:0}
.mast,.title,header,figcaption,.inventory,.meter>div,nav,.brand,.buttons{display:flex;align-items:center;justify-content:space-between;gap:12px;flex-wrap:wrap}
.mast{align-items:end;margin-bottom:22px}
.brand{justify-content:start;font-size:12px;color:var(--b);letter-spacing:.18em;font-weight:800}
.logo{width:24px;height:19px;transform:skew(-20deg);background:repeating-linear-gradient(90deg,currentColor 0 6px,transparent 6px 9px)}
h1{font-size:clamp(26px,4vw,36px);margin:8px 0 2px;letter-spacing:-.03em}
small,.mast p,header p,.hint,footer{font-size:13px;color:var(--muted)}
button,nav a{cursor:pointer;border:1px solid #ccd9db;border-radius:7px;font:inherit;font-size:13px;font-weight:600;background:white;color:var(--ink);padding:6px 12px;text-decoration:none}
button:hover,nav a:hover,button[aria-pressed=true]{border-color:var(--ink);background:var(--ink);color:white}
button:focus-visible,a:focus-visible,.wipe:focus-within{outline:3px solid #29b5a6;outline-offset:2px}
article{margin:0 0 28px;background:#fff;padding:28px;border:1px solid var(--line);border-radius:18px;box-shadow:0 5px 24px #16354407;scroll-margin-top:16px}
header{margin-bottom:20px}
h2{font-size:24px;line-height:1.3;margin-bottom:5px;overflow-wrap:anywhere}
h2 small{display:inline-block;margin-right:14px;border-right:1px solid #bbcbce;padding-right:14px;vertical-align:middle}
.backend{font-size:13px;padding:7px 12px;background:var(--tint);color:#285356;border-radius:7px;overflow-wrap:anywhere}
.backend strong{font:600 14px/1.4 Consolas,monospace}
.hero{display:grid;grid-template-columns:minmax(0,1.68fr) minmax(335px,1fr);gap:24px;align-items:center}
.wide figure{grid-column:1/-1}
.wide aside{grid-column:1/-1}
.wipe{--x:50%;position:relative;overflow:hidden;isolation:isolate;border-radius:12px;background:#15252b;aspect-ratio:16/9}
.wipe img,.wipe input{position:absolute;inset:0;width:100%;height:100%;object-fit:contain}
.wipe img+img{clip-path:inset(0 calc(100% - var(--x)) 0 0)}
.wipe span{position:absolute;top:12px;color:#fff;background:#0c1c2fe0;padding:4px 10px;font-size:12px;border-radius:5px;font-weight:bold}
.left{left:12px}.right{right:12px}
.wipe i{position:absolute;left:var(--x);width:2px;height:100%;background:#fff;box-shadow:0 0 6px #0007;transform:translateX(-50%)}
.wipe i:after{position:absolute;top:50%;left:1px;transform:translate(-50%,-50%);content:"‹ ›";font:700 19px/32px sans-serif;text-align:center;width:32px;white-space:nowrap;background:#fff;border-radius:50%;box-shadow:0 2px 10px #0005}
.wipe input{opacity:0;cursor:ew-resize;touch-action:pan-y;margin:0}
.wipe[data-edge] i,.wipe[data-edge="0"] .left,.wipe[data-edge="100"] .right{display:none}
figcaption{margin-top:12px;gap:6px}.buttons{gap:4px}
.expand{border-color:transparent;color:var(--muted)}
aside{padding:22px 24px;background:#f6f8fa;border-radius:12px}
.eyebrow,.pairs,.notice,.evidence,.inventory{color:var(--muted);font-size:13px}
.delta{font-size:clamp(32px,3vw,42px);letter-spacing:-.04em;line-height:1.25}
.tail{margin-left:16px;font-size:13px;white-space:nowrap;color:var(--muted)}
.detail{font-size:14px;margin-top:10px}
.totals{margin:0 0 24px;background:white}
.totals a{color:var(--b);text-decoration:none}
.totals a:hover{text-decoration:underline}
.totals :is(td,th):nth-child(2){text-align:left}
.totals tr:last-child td,.totals tbody tr:last-child th{border-bottom:none}
.totals tbody tr:hover{background:var(--tint)}
.A{--tone:var(--a)}.B{--tone:var(--b)}
.meter{margin-top:16px;font-size:14px}.meter b{color:var(--tone)}.meter strong{font-size:20px}.meter small{font-weight:500}
.track{margin-top:5px;height:7px;background:#e1e8ec;border-radius:4px}
.track i{height:100%;border-radius:4px;background:var(--tone)}
.pairs{margin-top:16px;border-top:1px solid var(--line);padding-top:12px}
.notice{color:#81510b;margin-top:8px}
.inventory{border-bottom:1px solid var(--line);padding:18px 0;gap:3px}
.title{margin:24px 0 12px}h3{font-size:18px}
.scroll{overflow:auto;border:1px solid var(--line);border-radius:10px}
table{border-collapse:collapse;width:100%;white-space:nowrap;text-align:right;font-size:14px}
th,td{padding:9px 15px;border-bottom:1px solid var(--line)}
thead th{font-size:12px;background:#f4f7f8;color:var(--muted)}
th:first-child,.stats :is(td,th):nth-child(2){text-align:left}
.key{display:inline-block;color:var(--tone);width:25px}
tfoot{background:#f4f8f7;font-weight:600}
tfoot tr:last-child>*,.stats tr:last-child>*{border-bottom:0}
.stats{font-size:13px}.stats :is(th,td){padding:8px 10px}
.badge{font-size:13px;padding:4px 10px;border-radius:6px}
.pass{color:#006654;background:#e3f5ef}.warn{color:#81510b;background:#fff3df}.fail{color:#aa3323;background:#ffebe9}
.evidence{margin:-3px 0 12px;color:var(--ink)}.hint{margin-top:10px}
footer{padding:0 4px 20px}footer strong{color:var(--ink)}footer p{margin-top:6px}
@media(max-width:920px){.hero{grid-template-columns:1fr;gap:14px}main{padding:24px 16px}article{padding:18px}.inventory span{width:100%}}
@media(max-width:540px){main{padding:18px 9px}article{padding:13px;border-radius:12px}aside{padding:15px}th,td{padding:8px 11px}button,nav a{padding:6px 8px;font-size:12px}.tail{margin-left:8px}.title{gap:5px}.title small{font-size:12px}.wipe span{top:6px}.left{left:6px}.right{right:6px}}
@media print{body{background:white}main{padding:0}article{break-before:page;box-shadow:none;padding:8px}article:first-of-type{break-before:auto}.totals+article{break-before:page}nav,figcaption,.wipe input,.wipe i,.wipe span{display:none}.hero,.wipe{display:grid;grid-template-columns:1fr 1fr}.wipe{grid-column:1/-1;aspect-ratio:auto}.wipe img{position:static}.wipe img+img{clip-path:none;order:-1}aside{grid-column:1/-1}th,td,.stats :is(th,td){font-size:9px;padding:5px}.scroll{overflow:visible}tr,figure{break-inside:avoid}}
`;

function bindComparisons() {
  for (const figure of document.querySelectorAll('figure')) {
    const wipe = figure.querySelector('.wipe');
    const slider = figure.querySelector('input');
    const buttons = figure.querySelectorAll('[data-pos]');
    function update() {
      const x = slider.value;
      wipe.style.setProperty('--x', x + '%');
      if (x === '0' || x === '100') wipe.dataset.edge = x;
      else delete wipe.dataset.edge;
      slider.setAttribute('aria-valuetext', 'A1 占 ' + x + '%');
      for (const b of buttons) b.setAttribute('aria-pressed', String(b.dataset.pos === x));
    }
    slider.oninput = update;
    for (const b of buttons) b.onclick = () => { slider.value = b.dataset.pos; update(); };
    const expand = figure.querySelector('.expand');
    expand.onclick = () => {
      const wide = figure.parentElement.classList.toggle('wide');
      expand.setAttribute('aria-expanded', String(wide));
      expand.textContent = wide ? '收起 ↙' : '放大查看 ↗';
    };
    update();
  }
}

function generate(names, out = path.join(build, 'p1-report')) {
  check(names.length, '用法  node bench/report.cjs plain02 shader02 compat01 hybrid02');
  for (const n of names) check(prefix.test(n), `需要无路径的场景名，收到 ${n}`);
  check(unique(names.map(n => n.toLowerCase())).length === names.length, '场景名重复');
  const scenes = names.map(name => {
    try { return readScene(name); }
    catch (e) { throw new Error(`${name} · ${e.message}`); }
  });
  const start = `<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>Pyrion · 大型工厂渲染实测</title>
<style>${css}</style></head><body><main>
<div class="mast"><div><div class="brand"><i class="logo"></i> PYRION ENGINE　/　ABBA</div>
<h1>大型工厂渲染实测</h1><p>${method.scope}</p></div>
</div>${overviewTable(scenes)}`;
  const end = `<footer><strong>统计口径</strong>
  <p>${method.source} ${method.fps} ${method.percentiles}</p>
  <p>截图取 A1 和 B1 的末帧，齿轮相位可能不同。提交计数与世界中运转的组件数含义不同。</p>
  </footer></main><script>(${bindComparisons})();</script></body></html>`;
  fs.mkdirSync(out, { recursive: true });
  // Keep only one scene's base64 image pair in memory at a time.
  const fd = fs.openSync(path.join(out, 'index.html'), 'w');
  try {
    fs.writeFileSync(fd, start);
    scenes.forEach((s, i) => fs.writeFileSync(fd, section(s, i)));
    fs.writeFileSync(fd, end);
  } finally {
    fs.closeSync(fd);
  }
  fs.writeFileSync(path.join(out, 'results.json'), JSON.stringify({ method, scenes }, null, 2) + '\n');
  return out;
}

module.exports = generate;
if (require.main === module) {
  try {
    console.log('报告已生成', generate(process.argv.slice(2)));
  } catch (e) {
    console.error('报告生成失败', e.message);
    process.exitCode = 1;
  }
}
