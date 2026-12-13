import base64, json, os, sys
SCREEN_IMG = os.environ.get("SCREEN_IMG")
root = sys.argv[1]; out = sys.argv[2]
A = f"{root}/src/main/resources/assets/retrotech"
def b64(p): return "data:image/png;base64," + base64.b64encode(open(p, "rb").read()).decode()
import os
data = {
    "models": {f[:-5]: json.load(open(f"{A}/models/block/{f}")) for f in sorted(os.listdir(f"{A}/models/block"))},
    "tex": {f[:-4]: b64(f"{A}/textures/block/{f}") for f in sorted(os.listdir(f"{A}/textures/block")) if f.endswith(".png")},
}
html = r"""<!DOCTYPE html><html lang="ru"><head><meta charset="utf-8"><title>RetroTech — Computer preview</title>
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>
html,body{margin:0;height:100%;background:#16142a;font-family:ui-monospace,Menlo,Consolas,monospace;color:#e8e2f0;overflow:hidden}
#c{display:block;width:100%;height:100%}
.ui{position:fixed;left:16px;right:16px;bottom:16px;display:flex;gap:8px;flex-wrap:wrap}
button{font:inherit;font-size:13px;background:#2a2648;color:#e8e2f0;border:2px solid #8e8bd6;padding:8px 12px;cursor:pointer;box-shadow:3px 3px 0 #0c0b18}
button:hover{background:#3a3560}button.on{background:#8e8bd6;color:#16142a}
.t{position:fixed;left:16px;top:14px;font-size:13px;opacity:.8;line-height:1.5}
.t b{color:#b2b0e8;font-size:16px}
</style></head><body>
<canvas id="c"></canvas>
<div class="t"><b>RetroTech · Computer</b><br>4 расцветки · 21 элемент · 32px на блок · NeoForge 1.21.1</div>
<div class="ui">__COLORBTNS__
<button id="nt">☾ Ночь</button><button id="rt" class="on">↻ Вращение</button><button id="gr">▦ Сетка блока</button></div>
<script type="importmap">{"imports":{"three":"https://cdn.jsdelivr.net/npm/three@0.160.0/build/three.module.js","three/addons/":"https://cdn.jsdelivr.net/npm/three@0.160.0/examples/jsm/"}}</script>
<script type="module">
import * as THREE from 'three';
import {OrbitControls} from 'three/addons/controls/OrbitControls.js';
const DATA = __DATA__;
const cv = document.getElementById('c');
const R = new THREE.WebGLRenderer({canvas:cv, antialias:true, preserveDrawingBuffer:true});
R.setPixelRatio(Math.min(devicePixelRatio,2)); R.outputColorSpace = THREE.SRGBColorSpace;
const scene = new THREE.Scene();
const cam = new THREE.PerspectiveCamera(32, 1, 0.1, 200);
cam.position.set(-18, 16, -30);
const ctl = new OrbitControls(cam, cv); ctl.target.set(0, 4.5, 0); ctl.enableDamping = true; ctl.autoRotate = true; ctl.autoRotateSpeed = 1.2;
const st = {color:'honey', mode:'off', night:false};

function loadImg(src){return new Promise(r=>{const i=new Image();i.onload=()=>r(i);i.src=src;});}
const imgs = {}; for (const k in DATA.tex) imgs[k] = await loadImg(DATA.tex[k]);
function canvasTex(img){const c=document.createElement('canvas');c.width=img.width;c.height=img.width;const g=c.getContext('2d');g.imageSmoothingEnabled=false;g.drawImage(img,0,0);
 const t=new THREE.CanvasTexture(c);t.magFilter=THREE.NearestFilter;t.minFilter=THREE.NearestFilter;t.colorSpace=THREE.SRGBColorSpace;t.generateMipmaps=false;return {t,c,g,img,frames:img.height/img.width};}
const TEX = {}; for (const k in imgs) TEX[k] = canvasTex(imgs[k]);
let SCR=null; if (DATA.screen){ const si=await loadImg(DATA.screen); SCR=new THREE.Texture(si); SCR.needsUpdate=true; SCR.colorSpace=THREE.SRGBColorSpace; SCR.minFilter=THREE.LinearMipmapLinearFilter; SCR.magFilter=THREE.LinearFilter; SCR.anisotropy=8; }
function resolve(model, ref){let v=ref; while(v.startsWith('#')) v = model.textures[v.slice(1)]; return v.split('block/')[1];}

const SH = {up:1, down:.5, north:.8, south:.8, east:.6, west:.6};
function faceVerts(f,a,b){const [x0,y0,z0]=a,[x1,y1,z1]=b;
 return {north:[[x1,y1,z0],[x0,y1,z0],[x0,y0,z0],[x1,y0,z0]], south:[[x0,y1,z1],[x1,y1,z1],[x1,y0,z1],[x0,y0,z1]],
  east:[[x1,y1,z1],[x1,y1,z0],[x1,y0,z0],[x1,y0,z1]], west:[[x0,y1,z0],[x0,y1,z1],[x0,y0,z1],[x0,y0,z0]],
  up:[[x0,y1,z0],[x1,y1,z0],[x1,y1,z1],[x0,y1,z1]], down:[[x0,y0,z1],[x1,y0,z1],[x1,y0,z0],[x0,y0,z0]]}[f];}

function build(model){
 const g = new THREE.Group(); const buckets = {};
 for (const el of model.elements){
  const emis = !!el.neoforge_data;
  for (const f in el.faces){
   const fc = (SCR && el.name==='glass') ? {uv:[0,0,16,16], texture:'#SCR'} : el.faces[f]; const isScr = fc.texture==='#SCR'; const tk = isScr ? 'SCR' : resolve(model, fc.texture); const key = tk+(emis||isScr?'|E':'');
   const B = buckets[key] ||= {tk, emis: emis||isScr, pos:[], uv:[], col:[], idx:[]};
   let v = faceVerts(f, el.from, el.to); if (el.rotation && el.rotation.angle){ const r=el.rotation, a=r.angle*Math.PI/180, o=r.origin; v=v.map(p=>{const q=new THREE.Vector3(p[0]-o[0],p[1]-o[1],p[2]-o[2]); q.applyAxisAngle(new THREE.Vector3(r.axis==='x'?1:0,r.axis==='y'?1:0,r.axis==='z'?1:0),a); return [q.x+o[0],q.y+o[1],q.z+o[2]];}); } const [u0,v0,u1,v1] = fc.uv;
   const uvs = [[u0,v0],[u1,v0],[u1,v1],[u0,v1]];
   const s = (el.shade===false||isScr)?1:SH[f]; const base = B.pos.length/3;
   for (let i=0;i<4;i++){ B.pos.push(v[i][0]-8, v[i][1], v[i][2]-8); B.uv.push(uvs[i][0]/16, 1-uvs[i][1]/16); B.col.push(s,s,s); }
   B.idx.push(base,base+2,base+1, base,base+3,base+2);
  }
 }
 for (const k in buckets){ const B=buckets[k]; const geo=new THREE.BufferGeometry();
  geo.setAttribute('position',new THREE.Float32BufferAttribute(B.pos,3)); geo.setAttribute('uv',new THREE.Float32BufferAttribute(B.uv,2));
  geo.setAttribute('color',new THREE.Float32BufferAttribute(B.col,3)); geo.setIndex(B.idx);
  const m = new THREE.MeshBasicMaterial({map: B.tk==='SCR' ? SCR : TEX[B.tk].t, vertexColors:true}); m.userData.emis=B.emis;
  g.add(new THREE.Mesh(geo,m)); }
 return g;
}
const M = {}; for (const k in DATA.models){ M[k]=build(DATA.models[k]); M[k].visible=false; scene.add(M[k]); }

// floor: 3x3 pixel-ish planks
const fc=document.createElement('canvas');fc.width=fc.height=48;const fg=fc.getContext('2d');
for(let y=0;y<48;y++)for(let x=0;x<48;x++){const plank=Math.floor(y/12);const n=(Math.sin(x*12.9898+y*78.233+plank)*43758.5)%1;
 const b=0.82+Math.abs(n)*0.12-((y%12===11)?0.25:0)-(((x+plank*17)%48===0)?0.2:0); fg.fillStyle=`rgb(${Math.floor(150*b)},${Math.floor(112*b)},${Math.floor(78*b)})`;fg.fillRect(x,y,1,1);}
const ft=new THREE.CanvasTexture(fc);ft.magFilter=ft.minFilter=THREE.NearestFilter;ft.wrapS=ft.wrapT=THREE.RepeatWrapping;ft.repeat.set(3,3);ft.colorSpace=THREE.SRGBColorSpace;
const floorMat=new THREE.MeshBasicMaterial({map:ft});
const floor=new THREE.Mesh(new THREE.BoxGeometry(48,2,48),floorMat);floor.position.y=-1;scene.add(floor);
const grid=new THREE.LineSegments(new THREE.EdgesGeometry(new THREE.BoxGeometry(16,16,16)),new THREE.LineBasicMaterial({color:0x8e8bd6}));grid.position.y=8;grid.visible=false;scene.add(grid);
// screen glow (fake bloom sprite)
const gc=document.createElement('canvas');gc.width=gc.height=64;const gg=gc.getContext('2d');const rg=gg.createRadialGradient(32,32,0,32,32,32);
rg.addColorStop(0,'rgba(170,140,255,.55)');rg.addColorStop(1,'rgba(170,140,255,0)');gg.fillStyle=rg;gg.fillRect(0,0,64,64);
const glow=new THREE.Sprite(new THREE.SpriteMaterial({map:new THREE.CanvasTexture(gc),blending:THREE.AdditiveBlending,depthWrite:false,transparent:true}));
glow.position.set(2,6.25,-4.5);glow.scale.set(12,10,1);scene.add(glow);

function apply(){
 const key='computer_'+st.color; for (const k in M) M[k].visible = k===key; const on = st.mode!=='off'; glow.visible=on&&st.night;
 const amb = st.night ? 0.28 : 1;
 for (const g of Object.values(M)) g.traverse(o=>{ if(o.material){ o.material.color.setScalar(o.material.userData.emis?1:amb); }});
 floorMat.color.setScalar(st.night ? (on?0.36:0.22) : 1);
 scene.background = new THREE.Color(st.night ? 0x0d0c1a : 0x9db4e6);
 document.querySelectorAll('.c').forEach(b=>b.classList.toggle('on',b.dataset.c===st.color)); document.querySelectorAll('.m').forEach(b=>b.classList.toggle('on',b.dataset.m===st.mode));
 document.getElementById('nt').classList.toggle('on',st.night);
}
document.querySelectorAll('.c').forEach(b=>b.onclick=()=>{st.color=b.dataset.c;apply();}); document.querySelectorAll('.m').forEach(b=>b.onclick=()=>{st.mode=b.dataset.m;apply();});
document.getElementById('nt').onclick=()=>{st.night=!st.night;apply();};
document.getElementById('rt').onclick=e=>{ctl.autoRotate=!ctl.autoRotate;e.target.classList.toggle('on',ctl.autoRotate);};
document.getElementById('gr').onclick=e=>{grid.visible=!grid.visible;e.target.classList.toggle('on',grid.visible);};
window.__set=(o)=>{Object.assign(st,o);apply();};
apply();

const FT={}; for (const k in TEX) if (k.startsWith('screen_') && TEX[k].frames>1) FT[k] = k.startsWith('screen_game')?200:(k.startsWith('screen_terminal')?250:300);
function frame(ms){
 for (const k in FT){ const s=TEX[k]; const f=Math.floor(ms/FT[k])%s.frames; if(s.lf!==f){ s.g.clearRect(0,0,32,32); s.g.drawImage(s.img,0,-f*32); s.t.needsUpdate=true; s.lf=f; } }
 const w=cv.clientWidth,h=cv.clientHeight; if(cv.width!==Math.floor(w*R.getPixelRatio())){R.setSize(w,h,false);cam.aspect=w/h;cam.updateProjectionMatrix();}
 ctl.update(); R.render(scene,cam);
}
window.__frame=frame; window.__cam=cam; window.__ctl=ctl;
if(!window.__noloop) R.setAnimationLoop(t=>frame(t));
</script></body></html>"""
NAMES = {"cream": "Классика", "honey": "Мёд", "sky": "Голубой", "sakura": "Сакура"}
btns = "".join(f'<button data-c="{k}" class="c">{v}</button>' for k, v in NAMES.items())
data["screen"] = b64(SCREEN_IMG) if SCREEN_IMG else None
open(out, "w").write(html.replace("__DATA__", json.dumps(data)).replace("__COLORBTNS__", btns))
