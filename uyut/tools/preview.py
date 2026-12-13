"""Builds a three.js preview page of all Uyut models (docs/preview.html). usage: python3 uyut/tools/preview.py uyut"""
import base64, json, os, sys
root = sys.argv[1]
A = f"{root}/src/main/resources/assets/uyut"
def b64(p): return "data:image/png;base64," + base64.b64encode(open(p, "rb").read()).decode()
data = {"models": {f[:-5]: json.load(open(f"{A}/models/block/{f}")) for f in sorted(os.listdir(f"{A}/models/block"))},
        "tex": {f[:-4]: b64(f"{A}/textures/block/{f}") for f in sorted(os.listdir(f"{A}/textures/block"))}}
html = r"""<!DOCTYPE html><html lang="ru"><head><meta charset="utf-8"><title>Uyut — превью</title>
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>html,body{margin:0;height:100%;background:#e9e4dc;font-family:ui-monospace,Menlo,monospace;overflow:hidden}
#c{display:block;width:100%;height:100%}.ui{position:fixed;left:12px;bottom:12px;display:flex;gap:6px}
button{font:inherit;padding:6px 10px;border:2px solid #8a7f72;background:#f7f3ec;cursor:pointer}button.on{background:#8a7f72;color:#fff}</style></head>
<body><canvas id="c"></canvas><div class="ui">__BTNS__</div>
<script type="importmap">{"imports":{"three":"https://cdn.jsdelivr.net/npm/three@0.160.0/build/three.module.js","three/addons/":"https://cdn.jsdelivr.net/npm/three@0.160.0/examples/jsm/"}}</script>
<script type="module">
import * as THREE from 'three';
import {OrbitControls} from 'three/addons/controls/OrbitControls.js';
const DATA = __DATA__;
const SETS = {home:{items:["tv","tv_wall","laptop","console","speaker","fan","aircon","washer","vacuum","router"], colors:["snow","graphite","sky","sakura"]},
 yard:{items:["swing","slide","sandbox","seesaw","spring_rider","fountain","birdhouse","hammock","wheelbarrow","kiddie_pool"], colors:["mint","sun","sky","sakura"]}};
let curSet = 'home';
const R = new THREE.WebGLRenderer({canvas:document.getElementById('c'), antialias:true, preserveDrawingBuffer:true});
R.setPixelRatio(Math.min(devicePixelRatio,2)); R.outputColorSpace = THREE.SRGBColorSpace;
const scene = new THREE.Scene(); scene.background = new THREE.Color('#e9e4dc');
const cam = new THREE.PerspectiveCamera(30, 1, 0.1, 500); cam.position.set(-40, 42, -70);
const ctl = new OrbitControls(cam, R.domElement); ctl.target.set(0, 4, 0);
function img(src){return new Promise(r=>{const i=new Image();i.onload=()=>r(i);i.src=src;});}
const TEX = {};
for (const k in DATA.tex){ const t = new THREE.Texture(await img(DATA.tex[k])); t.needsUpdate=true; t.magFilter=t.minFilter=THREE.NearestFilter; t.generateMipmaps=false; t.colorSpace=THREE.SRGBColorSpace; TEX[k]=t; }
const SH = {up:1, down:.55, north:.82, south:.82, east:.66, west:.66};
function fv(f,a,b){const [x0,y0,z0]=a,[x1,y1,z1]=b;
 return {north:[[x1,y1,z0],[x0,y1,z0],[x0,y0,z0],[x1,y0,z0]], south:[[x0,y1,z1],[x1,y1,z1],[x1,y0,z1],[x0,y0,z1]],
  east:[[x1,y1,z1],[x1,y1,z0],[x1,y0,z0],[x1,y0,z1]], west:[[x0,y1,z0],[x0,y1,z1],[x0,y0,z1],[x0,y0,z0]],
  up:[[x0,y1,z0],[x1,y1,z0],[x1,y1,z1],[x0,y1,z1]], down:[[x0,y0,z1],[x1,y0,z1],[x1,y0,z0],[x0,y0,z0]]}[f];}
function build(name){
 const m = DATA.models[name]; const tk = m.textures.t.split('block/')[1];
 const pos=[], uv=[], col=[], idx=[];
 for (const el of m.elements){
  let rot = null;
  if (el.rotation){ const r=el.rotation; const ax = {x:new THREE.Vector3(1,0,0),y:new THREE.Vector3(0,1,0),z:new THREE.Vector3(0,0,1)}[r.axis];
    rot = {q:new THREE.Quaternion().setFromAxisAngle(ax, r.angle*Math.PI/180), o:new THREE.Vector3(...r.origin)}; }
  for (const f in el.faces){
   const fc = el.faces[f]; const vs = fv(f, el.from, el.to); const [u0,v0,u1,v1] = fc.uv; const b = pos.length/3;
   const uvs = [[u1,v0],[u0,v0],[u0,v1],[u1,v1]];
   if (f==='north'||f==='south'||f==='east'||f==='west'){ uvs[0]=[u0,v0];uvs[1]=[u1,v0];uvs[2]=[u1,v1];uvs[3]=[u0,v1]; }
   if (f==='up'){ uvs[0]=[u0,v0];uvs[1]=[u1,v0];uvs[2]=[u1,v1];uvs[3]=[u0,v1]; }
   if (f==='down'){ uvs[0]=[u0,v0];uvs[1]=[u1,v0];uvs[2]=[u1,v1];uvs[3]=[u0,v1]; }
   for (let i=0;i<4;i++){ let p = new THREE.Vector3(...vs[i]); if (rot) p.sub(rot.o).applyQuaternion(rot.q).add(rot.o);
     pos.push(p.x-8,p.y,p.z-8); uv.push(uvs[i][0]/16, 1-uvs[i][1]/16); col.push(SH[f],SH[f],SH[f]); }
   idx.push(b,b+1,b+2,b,b+2,b+3);
  }
 }
 const g = new THREE.BufferGeometry(); g.setAttribute('position', new THREE.Float32BufferAttribute(pos,3));
 g.setAttribute('uv', new THREE.Float32BufferAttribute(uv,2)); g.setAttribute('color', new THREE.Float32BufferAttribute(col,3)); g.setIndex(idx);
 const mat = new THREE.MeshBasicMaterial({map:TEX[tk], vertexColors:true, side:THREE.DoubleSide, alphaTest:0.5});
 return new THREE.Mesh(g, mat);   // model front (north) = -z, towards the camera
}
let group = null;
window.__set = (color, set)=>{ if (set) curSet = set; if (!SETS[curSet].colors.includes(color)) color = SETS[curSet].colors[0];
 if (group) scene.remove(group); group = new THREE.Group();
 SETS[curSet].items.forEach((n,i)=>{ const m = build(n+'_'+color); m.position.set((i%5)*20-40, 0, Math.floor(i/5)*22-11); group.add(m);
   const fl = new THREE.Mesh(new THREE.PlaneGeometry(16,16), new THREE.MeshBasicMaterial({color:'#d8d0c4'})); fl.rotation.x=-Math.PI/2; fl.position.set((i%5)*20-40,-0.01,Math.floor(i/5)*22-11); group.add(fl);
   if (n==='tv_wall'||n==='aircon'){ const w = new THREE.Mesh(new THREE.PlaneGeometry(16,16), new THREE.MeshBasicMaterial({color:'#efe9df'})); w.position.set((i%5)*20-40,8,Math.floor(i/5)*22-11+8); w.rotation.y=Math.PI; group.add(w);} });
 scene.add(group); document.querySelectorAll('button').forEach(b=>{ const on = b.dataset.s===curSet && (!b.dataset.c || b.dataset.c===color);
   b.classList.toggle('on', on); b.style.display = (b.dataset.c && b.dataset.s!==curSet) ? 'none' : ''; }); };
document.querySelectorAll('button').forEach(b=>b.onclick=()=>__set(b.dataset.c||'', b.dataset.s));
__set('snow','home');
function size(){ const w=innerWidth,h=innerHeight; R.setSize(w,h,false); cam.aspect=w/h; cam.updateProjectionMatrix(); }
addEventListener('resize', size); size();
window.__frame = ()=>{ ctl.update(); R.render(scene, cam); };
window.__solo = (name)=>{ if (group) scene.remove(group); group = new THREE.Group(); group.add(build(name));
 const fl = new THREE.Mesh(new THREE.PlaneGeometry(16,16), new THREE.MeshBasicMaterial({color:'#d8d0c4'})); fl.rotation.x=-Math.PI/2; fl.position.y=-0.01; group.add(fl); scene.add(group); };
window.__setCam = (p,t)=>{ cam.position.set(...p); ctl.target.set(...t); ctl.update(); };
(function loop(){ ctl.update(); R.render(scene,cam); requestAnimationFrame(loop); })();
</script></body></html>"""
btns = '<button data-s="home">Дом</button><button data-s="yard">Двор</button>' + "".join(
    f'<button data-s="{st}" data-c="{c}">{c}</button>' for st, cs in (("home", ("snow", "graphite", "sky", "sakura")), ("yard", ("mint", "sun", "sky", "sakura"))) for c in cs)
os.makedirs(f"{root}/docs", exist_ok=True)
open(f"{root}/docs/preview.html", "w").write(html.replace("__DATA__", json.dumps(data)).replace("__BTNS__", btns))
print("ok")
