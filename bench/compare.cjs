'use strict';
const fs = require('node:fs');
const path = require('node:path');
const check = require('node:assert/strict');
const root = path.resolve(__dirname,'../build');
const ids = process.argv.slice(2);
check.equal(ids.length,2);
function sample(id,n) {
  check.match(id, n ? /^verifyOn\d+$/ : /^verifyOff\d+$/);
  const log=fs.readFileSync(path.join(root,'checks',id+'.log'),'utf8');
  check.match(log,/Using shaderpack: ComplementaryReimagined_r5\.10\.1.zip/);
  check.match(log,/Flywheel 1\.0\.7 /);
  check.doesNotMatch(log,/Fail to compile shader pipeline|Skipping Iris\/Flywheel shader|GL_INVALID_|P1 attached/);
  const dir=path.join(root,'p1-runs',id,'p1-results');
  const read=f=>fs.readFileSync(path.join(dir,f),'utf8').trim();
  check(!fs.existsSync(path.join(dir,'FAILED.txt')));
  const backend=n?'irisflw:iris_instancing':'flywheel:off';
  check(log.includes('Pyrion Link State[backend='+backend+', shader=true, visualizing='+!!n));
  const totals=read('summary.csv').split(/\r?\n/).slice(1);
  check.equal(totals.length,2);
  const t=[];
  const phases=totals.map((line,i)=>{
    const v=line.split(',');
    check.equal(v[0],'A'+(i+1));
    check.equal(v.slice(4,6).join(),'1920,1080');
    check.equal(v.slice(-5).join(),'1340,1008,420,144,2912');
    return {phase:v[0],frames:+v[3],fps:+v[6],elapsed:0};
  });
  for(const row of read('frames.csv').split(/\r?\n/).slice(1)){
    const [s,b,k,ns,_,v]=row.split(',');
    const phase=phases.find(f=>f.phase===s);
    check(phase && b==='false' && +ns>0);
    const c=Object.fromEntries(v.split('|').map(a=>a.split('=')));
    check(c.flw===backend && c.pack==='true' && +c.visual===(n?2912:0) && +c.direct===0 && +c.gpu===0 && +c.packedWrites===0);
    phase.elapsed+=+ns/1e9;
    t.push(+ns/1e6);
  }
  check(phases.every(p=>p.elapsed>=10 && Math.abs(p.frames/p.elapsed-p.fps)<0.001));
  check.equal(t.length,phases[0].frames+phases[1].frames);
  check(read('DONE.txt').endsWith('frames='+t.length));
  t.sort((a,b)=>a-b);
  const quant=p=>+t[Math.ceil(p*t.length)-1].toFixed(3);
  const ms=t.reduce((a,b)=>a+b,0)/t.length;
  return {id,backend,frames:t.length,fps:+(1000/ms).toFixed(2),mean:+ms.toFixed(3),p50:quant(.50),p95:quant(.95),p99:quant(.99),phases};
}
const data=ids.map(sample);
const base=id=>path.join(root,'p1-runs',id,'p1-results');
check(fs.readFileSync(path.join(base(ids[0]),'components.csv')).equals(fs.readFileSync(path.join(base(ids[1]),'components.csv'))));
const dest=path.join(root,'p1-report');
fs.mkdirSync(dest,{recursive:true});
fs.writeFileSync(path.join(dest,'1080p.json'),JSON.stringify(data,null,2));
console.log(data);
const cards=data.map(({id,backend,fps,mean,p50,p95,p99,frames,phases},i)=>`
<article><small>${i?'开启兼容插件':'未装兼容插件'} · ${backend}</small>
<h2>${fps} <small>FPS</small></h2>
<p>平均 ${mean} ms　P50 ${p50}　P95 ${p95}　P99 ${p99}</p>
<a href="../p1-runs/${id}/p1-results/A1.png"><img src="../p1-runs/${id}/p1-results/A1.png" alt="工厂实机截图"></a>
<p>两段各 10 秒　${phases.map(p=>p.fps).join(' / ')} FPS</p>
<a href="../p1-runs/${id}/p1-results/frames.csv">查看 ${frames} 帧原始数据</a> · <a href="../checks/${id}.log">日志</a></article>`).join('');
fs.writeFileSync(path.join(dest,'1080p.html'),`<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>机械动力 · 光影实测</title>
<style>body{background:#102322;color:#e4f4ed;max-width:1300px;margin:auto;padding:5vw;font:16px/1.65 system-ui}section{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(400px,100%),1fr));gap:20px}article{background:#1b3634;padding:24px;border-radius:12px}img{width:100%;border-radius:6px}a,small{color:#9be9cf;font-size:15px}h2{font-size:50px;line-height:1;margin:30px 0 0}p{color:#bdd3cd}</style>
<small>PYRION　 /　 CREATE　 /　 1920 × 1080</small>
<h1>光影下的机械动力工厂</h1><p>两次隔离启动，同一布局、相机、转速和光影配置。两组均加载 Pyrion Link，仅右组加载 Iris Flywheel Compat 2.4.0。最终绘制由游戏原有渲染链路完成。点击截图查看原图。</p>
<section>${cards}</section>
<p>全部 2,912 个组件的坐标、类型和转速记录一致。共 1,340 根轴、1,008 个小齿轮、420 个大齿轮和 144 台马达。视距 8，关闭垂直同步。Complementary Reimagined r5.10.1，开启方块实体投影。帧时间单位为毫秒，数据按客户端帧结束事件统计。</p>
<p>两组依次启动，采用独立预热。结果包含后台负载波动，且两条路径的材质与阴影呈现可能存在差异。只反映这一固定视角的压力测试。</p></html>`);
